#!/usr/bin/env python3
"""One job-owned emulator, using only the Python standard library on Linux/macOS.

No SDK/image downloads, shared ADB shutdown, or runner configuration changes.
All setup commands have deadlines and isolated process groups. The payload keeps
its exact exit status. A port lease is held through teardown; foreign port races
outside this wrapper are rejected by process + AVD/API/ABI verification.
"""
from __future__ import annotations

import argparse
import fcntl
import math
import os
from pathlib import Path
import re
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
import uuid


class LifecycleError(Exception):
    pass


class Cancelled(BaseException):
    def __init__(self, signum: int):
        self.rc = 128 + signum


def positive(value: str) -> float:
    number = float(value)
    if not math.isfinite(number) or number <= 0:
        raise ValueError("timeouts/intervals must be finite and positive")
    return number


def exit_code(rc: int) -> int:
    return rc if rc >= 0 else 128 - rc


def signal_group(proc: subprocess.Popen, sig: int) -> bool:
    """Signal proc's process group; False once the group is gone.

    Darwin answers EPERM, not ESRCH, while the group leader is exiting or an unreaped zombie.
    Reap the leader and ask again so descendants still in the group are reached.
    """
    try:
        os.killpg(proc.pid, sig)
        return True
    except ProcessLookupError:
        return False
    except PermissionError:
        try:
            proc.wait(timeout=0.05)
        except subprocess.TimeoutExpired:
            pass
    try:
        os.killpg(proc.pid, sig)
        return True
    except ProcessLookupError:
        return False


def stop_group(proc: subprocess.Popen, grace: float = 0.2) -> None:
    """Escalate for descendants too, even when the direct child has already exited."""
    if not signal_group(proc, signal.SIGTERM):
        proc.wait(timeout=grace)
        return
    # Do not let a TERM-ignoring child or inherited output pipe defeat the deadline.
    until = time.monotonic() + grace
    while time.monotonic() < until:
        if not signal_group(proc, 0):
            break
        time.sleep(0.01)
    signal_group(proc, signal.SIGKILL)
    proc.wait(timeout=1)


class Supervisor:
    def __init__(self, args: argparse.Namespace):
        self.args = args
        self.env = os.environ.copy()
        self.wait_timeout = positive(self.env.get("EMULATOR_WAIT_TIMEOUT", "120"))
        self.boot_timeout = positive(self.env.get("EMULATOR_BOOT_TIMEOUT", "120"))
        self.poll_interval = positive(self.env.get("EMULATOR_POLL_INTERVAL", "1"))
        self.command_timeout = positive(self.env.get("EMULATOR_COMMAND_TIMEOUT", "5"))
        self.create_timeout = positive(self.env.get("EMULATOR_CREATE_TIMEOUT", "60"))
        self.cleanup_timeout = positive(self.env.get("EMULATOR_CLEANUP_TIMEOUT", "5"))
        self.api = str(args.api)
        self.abi = self.env.get("EMULATOR_ABI", "x86_64")
        self.tag = self.env.get("EMULATOR_TAG", "google_apis")
        if not self.api.isdigit() or int(self.api) <= 0:
            raise ValueError("API must be a positive integer")
        for value in (self.abi, self.tag):
            if not re.fullmatch(r"[A-Za-z0-9_.-]+", value):
                raise ValueError("ABI and image tag must be nonempty identifiers")
        if args.port is not None and (args.port % 2 or not 5554 <= args.port <= 5682):
            raise ValueError("console port must be even and within 5554..5682")
        home = Path(self.env.get("ANDROID_HOME", "/opt/android-sdk"))
        self.adb = self.env.get("ADB_BIN") or shutil.which("adb") or str(home / "platform-tools/adb")
        self.avdmanager = self.env.get("AVDMANAGER_BIN") or shutil.which("avdmanager") or str(home / "cmdline-tools/latest/bin/avdmanager")
        self.emulator_bin = self.env.get("EMULATOR_BIN") or shutil.which("emulator") or str(home / "emulator/emulator")
        self.serial = ""
        self.avd_name = "ci_avd_" + self.api + "_" + uuid.uuid4().hex
        self.avd_dir: str | None = None
        self.port_lock: int | None = None
        self.emulator: subprocess.Popen | None = None
        self.emulator_log = None
        self.owned = False

    def call(self, argv: list[str], timeout: float, *, input_data: bytes = b"") -> tuple[int, str]:
        """No shell interpolation; spool output so a noisy tool cannot grow the heap."""
        if timeout <= 0:
            raise LifecycleError("command deadline exhausted")
        with tempfile.TemporaryFile() as inp, tempfile.TemporaryFile() as out, tempfile.TemporaryFile() as err:
            inp.write(input_data)
            inp.seek(0)
            proc = None
            try:
                proc = subprocess.Popen(argv, stdin=inp, stdout=out, stderr=err,
                                        env=self.env, start_new_session=True)
                try:
                    rc = proc.wait(timeout=timeout)
                except subprocess.TimeoutExpired:
                    raise LifecycleError("command deadline exceeded: " + Path(argv[0]).name)
                out.seek(0)
                text = out.read(1_048_577)
                if len(text) > 1_048_576:
                    raise LifecycleError("command output limit exceeded")
                if rc:
                    err.seek(0)
                    # Keep tool diagnostics but never print the caller environment/credentials.
                    sys.stderr.write(err.read(16_384).decode("utf-8", "replace"))
                return exit_code(rc), text.decode("utf-8", "replace")
            finally:
                if proc is not None:
                    stop_group(proc)

    def devices(self, timeout: float) -> dict[str, str]:
        rc, text = self.call([self.adb, "devices"], timeout)
        if rc or "List of devices attached" not in text:
            raise LifecycleError("adb devices failed; refusing unknown port occupancy")
        return {parts[0]: parts[1] for line in text.splitlines()
                if len(parts := line.split()) >= 2 and parts[1] in ("device", "offline", "unauthorized")}

    def acquire_port(self) -> int:
        attached = self.devices(min(self.command_timeout, self.wait_timeout))
        # The root is shared by cooperating jobs of this OS user, NOT per-job TMPDIR.
        root = Path(self.env.get("EMULATOR_LOCK_ROOT", f"/tmp/quietinbox-emulator-ports-{os.getuid()}"))
        root.mkdir(mode=0o700, parents=True, exist_ok=True)
        if root.is_symlink() or root.stat().st_uid != os.getuid():
            raise LifecycleError("unsafe port-lease directory")
        ports = [self.args.port] if self.args.port is not None else range(5560, 5585, 2)
        for port in ports:
            if f"emulator-{port}" in attached:
                continue
            fd = os.open(root / f"{port}.lock", os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
            sockets = []
            retained = False
            try:
                try:
                    fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    for candidate in (port, port + 1):
                        sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
                        sockets.append(sock)
                        sock.bind(("127.0.0.1", candidate))
                except (BlockingIOError, OSError):
                    continue
                self.port_lock = fd
                retained = True
                return port
            finally:
                for sock in sockets:
                    sock.close()
                if not retained:
                    os.close(fd)
        raise LifecycleError("所有候選連接埠 are occupied or leased; refusing to reuse a foreign port")

    def alive(self) -> None:
        if self.emulator is None or self.emulator.poll() is not None:
            raise LifecycleError("Emulator process exited prematurely")

    def remaining(self, deadline: float) -> float:
        self.alive()
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise LifecycleError("emulator phase deadline exhausted")
        return min(self.command_timeout, remaining)

    def property(self, key: str, deadline: float) -> str:
        value = self.try_property(key, deadline)
        if value is None:
            raise LifecycleError("getprop failed: " + key)
        return value

    def try_property(self, key: str, deadline: float) -> str | None:
        rc, text = self.call([self.adb, "-s", self.serial, "shell", "getprop", key], self.remaining(deadline))
        return None if rc else text.strip()

    def avd_identity(self, deadline: float) -> str:
        rc, text = self.call([self.adb, "-s", self.serial, "emu", "avd", "name"], self.remaining(deadline))
        lines = text.strip().splitlines()
        if not rc and lines and lines[0].strip() not in ("", "OK", "KO") and not lines[0].startswith("KO:"):
            return lines[0].strip()
        for key in ("ro.boot.qemu.avd_name", "ro.kernel.qemu.avd_name"):
            value = self.property(key, deadline)
            if value:
                return value
        return ""

    def run(self) -> int:
        if self.args.require_kvm or self.env.get("REQUIRE_KVM", "0") == "1":
            if not Path(self.env.get("KVM_DEVICE_PATH", "/dev/kvm")).exists():
                raise LifecycleError("KVM device unavailable; no emulator was started")
        port = self.acquire_port()
        self.serial = f"emulator-{port}"
        self.avd_dir = tempfile.mkdtemp(prefix="ci_avd_", dir=self.env.get("TMPDIR"))
        self.env["ANDROID_AVD_HOME"] = self.avd_dir
        package = f"system-images;android-{self.api};{self.tag};{self.abi}"
        rc, _ = self.call([self.avdmanager, "create", "avd", "-n", self.avd_name,
                           "-k", package, "--force"], self.create_timeout, input_data=b"no\n")
        if rc:
            raise LifecycleError("avdmanager create avd failed; no image download attempted")
        log_root = Path(self.env.get("EMULATOR_LOG_DIR", "build/reports/androidTests/ci-emulator"))
        log_root.mkdir(parents=True, exist_ok=True)
        self.emulator_log = (log_root / (self.avd_name + ".log")).open("wb")
        self.emulator = subprocess.Popen(
            [self.emulator_bin, "-avd", self.avd_name, "-port", str(port), "-no-window",
             "-no-audio", "-no-boot-anim", "-gpu", "swiftshader_indirect"],
            stdin=subprocess.DEVNULL, stdout=self.emulator_log, stderr=subprocess.STDOUT,
            env=self.env, start_new_session=True,
        )
        print(f"[ci-run-emulator] serial={self.serial} AVD={self.avd_name}", flush=True)
        deadline = time.monotonic() + self.wait_timeout
        while True:
            # A booting emulator is listed as offline before it is a device.
            if self.devices(self.remaining(deadline)).get(self.serial) == "device":
                break
            if time.monotonic() >= deadline:
                raise LifecycleError("Timeout waiting for device")
            time.sleep(min(self.poll_interval, max(0, deadline - time.monotonic())))
        deadline = time.monotonic() + self.boot_timeout
        # adbd restarts while the guest boots, so getprop can fail for a moment; only the deadline,
        # or the emulator process exiting, ends the wait.
        while self.try_property("sys.boot_completed", deadline) != "1":
            if time.monotonic() >= deadline:
                raise LifecycleError("Timeout waiting for sys.boot_completed=1")
            time.sleep(min(self.poll_interval, max(0, deadline - time.monotonic())))
        if self.property("ro.build.version.sdk", deadline) != self.api:
            raise LifecycleError("API 版本不匹配")
        if self.property("ro.product.cpu.abi", deadline) != self.abi:
            raise LifecycleError("ABI 不匹配")
        identity = self.avd_identity(deadline)
        if not identity or identity != self.avd_name:
            raise LifecycleError("AVD 身份不匹配 or unavailable; refusing ownership")
        self.alive()
        self.owned = True
        self.env["ANDROID_SERIAL"] = self.serial
        if not self.args.command:
            return 0
        # The payload streams its output and is bounded by the enclosing CI job. Emulator
        # failure/cancellation still stops only our payload process group immediately.
        payload = None
        try:
            payload = subprocess.Popen(self.args.command, env=self.env, start_new_session=True)
            while True:
                try:
                    return exit_code(payload.wait(timeout=0.1))
                except subprocess.TimeoutExpired:
                    self.alive()
        finally:
            if payload is not None:
                stop_group(payload)

    def cleanup(self) -> None:
        try:
            if self.owned and self.emulator is not None and self.emulator.poll() is None:
                # A serial can be reused after a crash. Recheck identity before destructive adb.
                try:
                    deadline = time.monotonic() + self.cleanup_timeout
                    if self.avd_identity(deadline) == self.avd_name:
                        self.call([self.adb, "-s", self.serial, "emu", "kill"], self.remaining(deadline))
                except (LifecycleError, OSError):
                    pass  # Owned process group is the bounded, serial-independent fallback.
        finally:
            try:
                if self.emulator is not None:
                    stop_group(self.emulator)
            finally:
                if self.emulator_log is not None:
                    self.emulator_log.close()
                try:
                    if self.avd_dir is not None:
                        shutil.rmtree(self.avd_dir)
                finally:
                    if self.port_lock is not None:
                        os.close(self.port_lock)  # Never unlink a shared lock inode.
                        self.port_lock = None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api", default=os.environ.get("EMULATOR_API", "29"))
    parser.add_argument("--port", type=int, default=os.environ.get("EMULATOR_PORT") or None)
    parser.add_argument("--require-kvm", action="store_true")
    parser.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()
    if args.command[:1] == ["--"]:
        args.command = args.command[1:]
    runner = None
    rc = 1
    def interrupted(signum, _frame):
        raise Cancelled(signum)
    old_handlers = {s: signal.signal(s, interrupted) for s in (signal.SIGINT, signal.SIGTERM)}
    try:
        runner = Supervisor(args)
        rc = runner.run()
    except Cancelled as error:
        rc = error.rc
    except (LifecycleError, OSError, ValueError, subprocess.SubprocessError) as error:
        print("ERROR: " + str(error), file=sys.stderr)
    finally:
        # Repeated signals must not interrupt owned-resource cleanup halfway through.
        for signum in old_handlers:
            signal.signal(signum, signal.SIG_IGN)
        if runner is not None:
            try:
                runner.cleanup()
            except (OSError, subprocess.SubprocessError) as error:
                print("ERROR: cleanup: " + str(error), file=sys.stderr)
                if rc == 0:
                    rc = 1
        for signum, handler in old_handlers.items():
            signal.signal(signum, handler)
    return rc


if __name__ == "__main__":
    raise SystemExit(main())
