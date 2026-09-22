#!/usr/bin/env bash
#!/usr/bin/env python3
"""Host regression tests for tools/ci-run-emulator.sh.

Verifies that the CI emulator lifecycle script adheres to:
1. Positive control (successful boot, identity match, payload rc=0)
2. AVD creation failure fails closed (no || true swallowing)
3. Premature emulator process exit fails immediately without hanging
4. Foreign device isolation (an existing same-API device does not mask failure)
5. Multiple emulators isolation (targets only assigned serial, doesn't kill others)
6. wait-for-device timeout fails closed
7. boot_completed timeout fails closed
8. API mismatch fails closed
9. Test payload failure preserves exit code
10. Cleanup trap preserves original exit code and removes temporary AVD directory
11. KVM check enforcement when REQUIRE_KVM=1
12. ABI mismatch fails closed
13. Foreign AVD failure does NOT send cleanup kill to foreign device
14. Foreign port exit does NOT send cleanup kill to foreign device
15. Ports exhausted fails immediately without invoking avdmanager or killing
16. Foreign AVD name identity mismatch fails closed
17. devices hang bounded execution exits within deadline
18. getprop hang bounded execution exits within deadline
19. cleanup hang bounded execution finishes and preserves payload rc (42)
"""

import os
import pathlib
import signal
import stat
import subprocess
import tempfile
import time
import unittest

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
SCRIPT_PATH = REPO_ROOT / "tools" / "ci-run-emulator.sh"


class TestCiEmulatorLifecycle(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.work_dir = pathlib.Path(self.temp_dir.name)
        self.bin_dir = self.work_dir / "bin"
        self.bin_dir.mkdir()
        self.state_dir = self.work_dir / "state"
        self.state_dir.mkdir()

    def tearDown(self):
        self.temp_dir.cleanup()

    def _create_mock_bin(self, name: str, code: str) -> pathlib.Path:
        path = self.bin_dir / name
        path.write_text(f"#!/usr/bin/env bash\n{code}\n")
        path.chmod(path.stat().st_mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH)
        return path

    def _run_script(
        self,
        args: list[str],
        env_overrides: dict[str, str] | None = None,
        timeout: float = 15.0,
    ) -> subprocess.CompletedProcess:
        env = os.environ.copy()
        env["PATH"] = f"{self.bin_dir}:{env.get('PATH', '')}"
        env["ADB_BIN"] = str(self.bin_dir / "adb")
        env["AVDMANAGER_BIN"] = str(self.bin_dir / "avdmanager")
        env["EMULATOR_BIN"] = str(self.bin_dir / "emulator")
        env["EMULATOR_API"] = "29"
        env["EMULATOR_ABI"] = "x86_64"
        env["EMULATOR_PORT"] = "5560"
        env["EMULATOR_POLL_INTERVAL"] = "0.05"
        env["EMULATOR_WAIT_TIMEOUT"] = "0.4"
        env["EMULATOR_BOOT_TIMEOUT"] = "0.4"
        env["REQUIRE_KVM"] = "0"
        if env_overrides:
            env.update(env_overrides)

        return subprocess.run(
            ["bash", str(SCRIPT_PATH), *args],
            capture_output=True,
            text=True,
            env=env,
            timeout=timeout,
        )

    def test_01_positive_control(self):
        """Positive control: boot=1, API=29, ABI=x86_64, test succeeds -> rc=0."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            f"""
STATE_DIR="{self.state_dir}"
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    SERIAL="$2"; shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        echo "$SERIAL" >> "$STATE_DIR/emu_killed"
        exit 0
    fi
fi
exit 0
""",
        )

        res = self._run_script(["echo", "TEST_SUCCESS"])
        self.assertEqual(res.returncode, 0, f"stdout: {res.stdout}\nstderr: {res.stderr}")
        self.assertIn("TEST_SUCCESS", res.stdout)
        killed = (self.state_dir / "emu_killed").read_text().strip().splitlines()
        self.assertIn("emulator-5560", killed)

    def test_02_avdmanager_failure(self):
        """AVD creation failure must fail closed immediately (rc != 0)."""
        self._create_mock_bin("avdmanager", "exit 7")
        self._create_mock_bin("emulator", "exit 0")
        self._create_mock_bin("adb", "exit 0")
        res = self._run_script(["echo", "should_not_run"])
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("avdmanager create avd failed", res.stderr + res.stdout)

    def test_03_emulator_premature_exit(self):
        """If emulator process dies immediately, detect immediately without hanging."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "echo 'crash' >&2; exit 127")
        self._create_mock_bin("adb", "exit 0")

        t0 = time.time()
        res = self._run_script(["echo", "should_not_run"])
        elapsed = time.time() - t0

        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertLess(elapsed, 2.0)
        self.assertIn("exited prematurely", res.stderr + res.stdout)

    def test_04_foreign_device_not_hijacked(self):
        """An existing device (emulator-5554) with matching API must NOT mask failure of our emulator (emulator-5560)."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "exit 1")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5554	device"
    exit 0
fi
exit 0
""",
        )

        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_PORT": "5560"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)

    def test_05_two_emulators_isolation(self):
        """When two emulators exist, operations and cleanup only affect the assigned serial."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            f"""
STATE_DIR="{self.state_dir}"
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5554	device"
    echo "emulator-5562	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    SERIAL="$2"; shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        echo "$SERIAL" >> "$STATE_DIR/killed_serials"
        exit 0
    fi
fi
exit 0
""",
        )

        res = self._run_script(
            ["bash", "-c", 'echo "TARGET=$ANDROID_SERIAL"'],
            {"EMULATOR_PORT": "5562"},
        )
        self.assertEqual(res.returncode, 0, f"stdout: {res.stdout}\nstderr: {res.stderr}")
        self.assertIn("TARGET=emulator-5562", res.stdout)

        killed_file = self.state_dir / "killed_serials"
        self.assertTrue(killed_file.exists())
        killed = killed_file.read_text().strip().splitlines()
        self.assertIn("emulator-5562", killed)
        self.assertNotIn("emulator-5554", killed)

    def test_06_wait_device_timeout(self):
        """If device never appears in adb devices within timeout, fail closed."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin("adb", 'echo "List of devices attached"')

        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_WAIT_TIMEOUT": "0.2"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("Timeout waiting for device", res.stderr + res.stdout)

    def test_07_boot_completed_timeout(self):
        """If sys.boot_completed never returns 1, fail closed on timeout."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        echo "0"
        exit 0
    fi
fi
exit 0
""",
        )

        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_BOOT_TIMEOUT": "0.2"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("Timeout waiting for sys.boot_completed=1", res.stderr + res.stdout)

    def test_08_api_mismatch(self):
        """If ro.build.version.sdk does not match requested EMULATOR_API, fail closed."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "35"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )

        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_API": "29"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("API 版本不匹配", res.stderr + res.stdout)

    def test_09_test_payload_failure_rc_preserved(self):
        """When test payload fails with rc=42, ci-run-emulator must exit with rc=42."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )

        res = self._run_script(["bash", "-c", "exit 42"])
        self.assertEqual(res.returncode, 42)

    def test_10_cleanup_preserves_rc_and_removes_avd(self):
        """Cleanup removes isolated AVD dir and does not override failure rc."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )

        avd_sentinel = self.work_dir / "custom_avd_base"
        avd_sentinel.mkdir()

        res = self._run_script(
            ["bash", "-c", 'echo "AVD_HOME=$ANDROID_AVD_HOME"; exit 17'],
            {"TMPDIR": str(avd_sentinel)},
        )
        self.assertEqual(res.returncode, 17)
        remaining_dirs = list(avd_sentinel.glob("ci_avd_*"))
        self.assertEqual(len(remaining_dirs), 0, f"AVD dirs were not cleaned up: {remaining_dirs}")

    def test_11_kvm_check_when_required(self):
        """When REQUIRE_KVM=1 and /dev/kvm is absent, must fail immediately."""
        res = self._run_script(
            ["echo", "should_not_run"],
            {"REQUIRE_KVM": "1", "KVM_DEVICE_PATH": str(self.work_dir / "nonexistent_kvm")},
        )
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("KVM", res.stderr + res.stdout)

    def test_12_abi_mismatch_fails_closed(self):
        """When ABI is arm64-v8a but x86_64 was requested, must fail closed."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "arm64-v8a"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_ABI": "x86_64"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("ABI 不匹配", res.stderr + res.stdout)

    def test_13_foreign_avd_failure_no_foreign_cleanup(self):
        """When avdmanager fails on an existing port, cleanup must NOT kill the foreign device."""
        self._create_mock_bin("avdmanager", "exit 7")
        self._create_mock_bin("emulator", "exit 0")
        self._create_mock_bin(
            "adb",
            f"""
STATE_DIR="{self.state_dir}"
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    SERIAL="$2"; shift 2
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        echo "$SERIAL" >> "$STATE_DIR/killed"
        exit 0
    fi
fi
exit 0
""",
        )
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_PORT": "5560"})
        self.assertNotEqual(res.returncode, 0)
        self.assertFalse((self.state_dir / "killed").exists(), "Cleanup killed foreign device!")

    def test_14_foreign_port_exit_no_foreign_cleanup(self):
        """When new emulator exits 127 on existing port, cleanup must NOT kill the foreign device."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "exit 127")
        self._create_mock_bin(
            "adb",
            f"""
STATE_DIR="{self.state_dir}"
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    SERIAL="$2"; shift 2
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        echo "$SERIAL" >> "$STATE_DIR/killed"
        exit 0
    fi
fi
exit 0
""",
        )
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_PORT": "5560"})
        self.assertNotEqual(res.returncode, 0)
        self.assertFalse((self.state_dir / "killed").exists(), "Cleanup killed foreign device!")

    def test_15_ports_exhausted_fails_before_avdmanager(self):
        """When all candidate ports 5560..5584 are in use, fail before calling avdmanager."""
        self._create_mock_bin("avdmanager", f"echo 'avdmanager_ran' >> '{self.state_dir}/trace'; exit 0")
        self._create_mock_bin("emulator", "exit 0")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    echo "emulator-5562	device"
    echo "emulator-5564	device"
    echo "emulator-5566	device"
    echo "emulator-5568	device"
    echo "emulator-5570	device"
    echo "emulator-5572	device"
    echo "emulator-5574	device"
    echo "emulator-5576	device"
    echo "emulator-5578	device"
    echo "emulator-5580	device"
    echo "emulator-5582	device"
    echo "emulator-5584	device"
    exit 0
fi
exit 0
""",
        )
        # unsetting EMULATOR_PORT enables auto-selection; 2.0s gives plenty of margin for adb devices check
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_PORT": "", "EMULATOR_WAIT_TIMEOUT": "2.0"})
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("所有候選連接埠", res.stderr + res.stdout)
        self.assertFalse((self.state_dir / "trace").exists(), "avdmanager was invoked despite exhausted ports!")

    def test_16_foreign_identity_avd_name_mismatch_fails(self):
        """When AVD name returns foreign_preexisting_AVD != ci_avd_..., must fail closed."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "emu" ] && [ "$2" = "avd" ]; then
        echo "foreign_preexisting_AVD"
        echo "OK"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
            ro.boot.qemu.avd_name|ro.kernel.qemu.avd_name) echo "foreign_preexisting_AVD"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )
        res = self._run_script(["echo", "should_not_run"])
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("AVD 身份不匹配", res.stderr + res.stdout)

    def test_17_devices_hang_bounded_timeout(self):
        """When adb devices hangs (exec sleep 30), script exits within deadline."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    exec sleep 30
fi
exit 0
""",
        )
        t0 = time.time()
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_WAIT_TIMEOUT": "0.3"}, timeout=3.0)
        elapsed = time.time() - t0
        self.assertNotEqual(res.returncode, 0)
        self.assertLess(elapsed, 2.5, "Script did not time out on hanging adb devices")

    def test_18_getprop_hang_bounded_timeout(self):
        """When adb getprop hangs (exec sleep 30), script exits within deadline."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        exec sleep 30
    fi
fi
exit 0
""",
        )
        t0 = time.time()
        res = self._run_script(["echo", "should_not_run"], {"EMULATOR_BOOT_TIMEOUT": "0.3"}, timeout=3.0)
        elapsed = time.time() - t0
        self.assertNotEqual(res.returncode, 0)
        self.assertLess(elapsed, 2.5, "Script did not time out on hanging getprop")

    def test_19_cleanup_hang_bounded_payload_rc_preserved(self):
        """When payload exits 42 but cleanup adb emu kill hangs, script exits within deadline with rc=42."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5560	device"
    exit 0
fi
if [ "$1" = "-s" ]; then
    shift 2
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        exec sleep 30
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ]; then
        case "$3" in
            sys.boot_completed) echo "1"; exit 0;;
            ro.build.version.sdk) echo "29"; exit 0;;
            ro.product.cpu.abi) echo "x86_64"; exit 0;;
        esac
    fi
fi
exit 0
""",
        )
        t0 = time.time()
        res = self._run_script(["bash", "-c", "exit 42"], {"EMULATOR_WAIT_TIMEOUT": "0.3"}, timeout=3.0)
        elapsed = time.time() - t0
        self.assertEqual(res.returncode, 42)
        self.assertLess(elapsed, 2.5, "Cleanup hang blocked script termination")


if __name__ == "__main__":
    unittest.main()
