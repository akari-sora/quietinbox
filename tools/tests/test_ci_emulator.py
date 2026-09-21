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
        env["EMULATOR_API"] = "29"
        env["EMULATOR_PORT"] = "5560"
        env["EMULATOR_POLL_INTERVAL"] = "0.05"
        env["EMULATOR_WAIT_TIMEOUT"] = "1"
        env["EMULATOR_BOOT_TIMEOUT"] = "1"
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
        """Positive control: boot=1, API=29, test succeeds -> rc=0."""
        # mock avdmanager
        self._create_mock_bin(
            "avdmanager",
            """
echo "AVD created successfully"
exit 0
""",
        )
        # mock emulator: runs in background until killed
        self._create_mock_bin(
            "emulator",
            """
sleep 100 &
echo $! > "$STATE_DIR/emu_pid"
wait $!
""",
        )
        # mock adb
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
    SERIAL="$2"
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        echo "1"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.build.version.sdk" ]; then
        echo "29"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.product.cpu.abi" ]; then
        echo "x86_64"
        exit 0
    fi
    if [ "$1" = "emu" ] && [ "$2" = "kill" ]; then
        echo "killed $SERIAL" >> "$STATE_DIR/emu_killed"
        exit 0
    fi
fi
exit 0
""",
        )

        res = self._run_script(["echo", "TEST_SUCCESS"], {"STATE_DIR": str(self.state_dir)})
        self.assertEqual(res.returncode, 0, f"stdout: {res.stdout}\nstderr: {res.stderr}")
        self.assertIn("TEST_SUCCESS", res.stdout)
        self.assertIn("模擬器已連線且開機完成", res.stdout)

    def test_02_avdmanager_failure(self):
        """AVD creation failure must fail closed immediately (rc != 0)."""
        self._create_mock_bin(
            "avdmanager",
            """
echo "Error: Package path is not valid" >&2
exit 1
""",
        )
        res = self._run_script(["echo", "should_not_run"])
        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertIn("avdmanager create avd failed", res.stderr + res.stdout)

    def test_03_emulator_premature_exit(self):
        """If emulator process dies immediately, detect immediately without hanging."""
        self._create_mock_bin("avdmanager", "exit 0")
        # emulator exits immediately with error code 127
        self._create_mock_bin("emulator", "echo 'crash' >&2; exit 127")
        self._create_mock_bin("adb", "exit 0")

        t0 = time.time()
        res = self._run_script(["echo", "should_not_run"])
        elapsed = time.time() - t0

        self.assertNotEqual(res.returncode, 0)
        self.assertNotIn("should_not_run", res.stdout)
        self.assertLess(elapsed, 3.0, "Did not detect premature process exit fast enough")
        self.assertIn("exited prematurely", res.stderr + res.stdout)

    def test_04_foreign_device_not_hijacked(self):
        """An existing device (emulator-5554) with matching API must NOT mask failure of our emulator (emulator-5560)."""
        self._create_mock_bin("avdmanager", "exit 0")
        # our emulator dies immediately
        self._create_mock_bin("emulator", "exit 1")
        # adb has another device running
        self._create_mock_bin(
            "adb",
            """
if [ "$1" = "devices" ]; then
    echo "List of devices attached"
    echo "emulator-5554	device"
    exit 0
fi
if [ "$1" = "-s" ] && [ "$2" = "emulator-5554" ]; then
    if [ "$3" = "shell" ] && [ "$4" = "getprop" ] && [ "$5" = "ro.build.version.sdk" ]; then
        echo "29"
        exit 0
    fi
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
        self._create_mock_bin(
            "emulator",
            """
sleep 100 &
wait $!
""",
        )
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
    SERIAL="$2"
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        echo "1"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.build.version.sdk" ]; then
        echo "29"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.product.cpu.abi" ]; then
        echo "x86_64"
        exit 0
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
            {"EMULATOR_PORT": "5562", "STATE_DIR": str(self.state_dir)},
        )
        self.assertEqual(res.returncode, 0, f"stdout: {res.stdout}\nstderr: {res.stderr}")
        self.assertIn("TARGET=emulator-5562", res.stdout)

        # Verify only emulator-5562 was killed, NOT emulator-5554
        killed_file = self.state_dir / "killed_serials"
        self.assertTrue(killed_file.exists())
        killed = killed_file.read_text().strip().splitlines()
        self.assertIn("emulator-5562", killed)
        self.assertNotIn("emulator-5554", killed)

    def test_06_wait_device_timeout(self):
        """If device never appears in adb devices within timeout, fail closed."""
        self._create_mock_bin("avdmanager", "exit 0")
        self._create_mock_bin("emulator", "sleep 100 & wait $!")
        # adb devices reports empty list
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
if [ "$1" = "-s" ] && [ "$2" = "emulator-5560" ]; then
    if [ "$3" = "shell" ] && [ "$4" = "getprop" ] && [ "$5" = "sys.boot_completed" ]; then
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
if [ "$1" = "-s" ] && [ "$2" = "emulator-5560" ]; then
    if [ "$3" = "shell" ] && [ "$4" = "getprop" ] && [ "$5" = "sys.boot_completed" ]; then
        echo "1"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.build.version.sdk" ]; then
        echo "34"
        exit 0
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
    SERIAL="$2"
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        echo "1"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.build.version.sdk" ]; then
        echo "29"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.product.cpu.abi" ]; then
        echo "x86_64"
        exit 0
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
    SERIAL="$2"
    shift 2
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "sys.boot_completed" ]; then
        echo "1"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.build.version.sdk" ]; then
        echo "29"
        exit 0
    fi
    if [ "$1" = "shell" ] && [ "$2" = "getprop" ] && [ "$3" = "ro.product.cpu.abi" ]; then
        echo "x86_64"
        exit 0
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
        # Check that any subdirectories created inside custom_avd_base were cleaned up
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


if __name__ == "__main__":
    unittest.main()
