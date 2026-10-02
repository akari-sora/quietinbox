#!/usr/bin/env python3
"""Execute the public CI CLI with stateful tools; never invoke real Android tools.

The original 19 scenarios remain below. The fake device appears only after the
fake emulator starts and reports the actual generated AVD name. This models the
production identity contract rather than accepting an always-present device.
Extra cases exercise ownership, process-group cancellation and hard deadlines.
"""
from __future__ import annotations

import json
import os
from pathlib import Path
import signal
import socket
import subprocess
import sys
import tempfile
import time
import unittest

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = Path(os.environ.get("QI_EMULATOR_TEST_ENTRY", str(ROOT / "tools/ci-run-emulator.sh")))

# One explicit fake implementation, parameterized only by a case, not the code under test.
TOOL = r'''#!/usr/bin/env python3
import json, os, signal, subprocess, sys, time
from pathlib import Path
name=Path(sys.argv[0]).name
state=Path(os.environ['QI_STUB_STATE']); case=os.environ.get('QI_STUB_CASE','ok')
args=sys.argv[1:]
with (state/'trace').open('a') as f:
 f.write(json.dumps([name,args])+'\n')
def hang():
 signal.signal(signal.SIGTERM, signal.SIG_IGN)
 (state/'hung_pid').write_text(str(os.getpid()))
 while True: time.sleep(.05)
def spawn():
 try: return json.loads((state/'spawn').read_text())
 except (FileNotFoundError,json.JSONDecodeError): return None
def bump(counter):
 p=state/('count_'+counter); n=int(p.read_text()) if p.exists() else 0
 p.write_text(str(n+1)); return n+1
def still_offline():
 # A real emulator registers with adb as offline and becomes a device seconds later.
 if case=='offline_forever': return True
 return case=='offline_then_device' and int((state/'count_devices').read_text() if (state/'count_devices').exists() else '0')<=3
if name=='avdmanager':
 if case=='avd_hang': hang()
 if case in ('avd_fail','foreign_avd_fail'): sys.exit(7)
 (state/'avd_created').write_text(os.environ['ANDROID_AVD_HOME'])
 sys.exit(0)
if name=='emulator':
 if case in ('process_exit','foreign_process_exit'): sys.exit(127)
 data={'pid':os.getpid(),'avd':args[args.index('-avd')+1], 'serial':'emulator-'+args[args.index('-port')+1]}
 (state/'spawn.tmp').write_text(json.dumps(data)); (state/'spawn.tmp').replace(state/'spawn')
 if case=='process_term_ignored': signal.signal(signal.SIGTERM, signal.SIG_IGN)
 while True: time.sleep(.05)
if name=='adb':
 data=spawn()
 if args==['devices']:
  if case=='devices_hang': hang()
  if case=='devices_error': sys.exit(9)
  print('List of devices attached')
  if case=='exhausted':
   for port in range(5560,5585,2): print('emulator-%d\tdevice'%port)
  if case in ('foreign_avd_fail','foreign_process_exit','explicit_foreign'): print('emulator-5560\tdevice')
  if case in ('two','foreign_other'): print('emulator-5554\tdevice')
  if data and case not in ('no_device','foreign_other','exhausted'):
   if case in ('offline_then_device','offline_forever'): bump('devices')
   print(data['serial']+('\toffline' if still_offline() else '\tdevice'))
  sys.exit(0)
 if len(args)<3 or args[0]!='-s': sys.exit(91)
 serial=args[1]; command=args[2:]
 if command==['emu','kill']:
  with (state/'killed').open('a') as f: f.write(serial+'\n')
  if case=='cleanup_hang': hang()
  sys.exit(0)
 if data is None or serial!=data['serial']: sys.exit(92)
 if command==['emu','avd','name']:
  if case in ('identity_missing','property_fallback'): sys.exit(1)
  if case=='identity_error':
   print(data['avd']); sys.exit(3)
  print('foreign-existing-avd' if case=='foreign_identity' else data['avd']); print('OK'); sys.exit(0)
 if command[:2]==['shell','getprop']:
  key=command[2]
  if case=='getprop_hang' and key=='sys.boot_completed': hang()
  if still_offline():
   print('adb: device offline', file=sys.stderr); sys.exit(1)
  if case=='boot_flaps' and key=='sys.boot_completed' and bump('bootprop')<=2:
   print('adb: device offline', file=sys.stderr); sys.exit(1)
  values={'sys.boot_completed':'0' if case=='no_boot' else '1',
          'ro.build.version.sdk':'35' if case=='api_mismatch' else '29',
          'ro.product.cpu.abi':'arm64-v8a' if case=='abi_mismatch' else 'x86_64',
          'ro.boot.qemu.avd_name':data['avd'] if case=='property_fallback' else '',
          'ro.kernel.qemu.avd_name':''}
  print(values.get(key,''))
  if case=='property_error' and key=='ro.build.version.sdk': sys.exit(2)
  sys.exit(0)
 sys.exit(93)
sys.exit(94)
'''


class TestCiEmulatorLifecycle(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="qi-ci-regression-")
        self.root = Path(self.temp.name)
        self.state = self.root / "state"
        self.state.mkdir()
        self.bin = self.root / "bin"
        self.bin.mkdir()
        for name in ("adb", "emulator", "avdmanager"):
            p = self.bin / name
            p.write_text("#!" + sys.executable + " -S\n" + TOOL.split("\n", 1)[1], encoding="utf-8")
            p.chmod(0o755)
        self.env = os.environ.copy()
        self.env.update(
            ADB_BIN=str(self.bin / "adb"), EMULATOR_BIN=str(self.bin / "emulator"),
            AVDMANAGER_BIN=str(self.bin / "avdmanager"), QI_STUB_STATE=str(self.state),
            EMULATOR_API="29", EMULATOR_ABI="x86_64", EMULATOR_PORT="5560",
            EMULATOR_WAIT_TIMEOUT="1", EMULATOR_BOOT_TIMEOUT="1", EMULATOR_POLL_INTERVAL="0.03",
            EMULATOR_COMMAND_TIMEOUT="0.3", EMULATOR_CREATE_TIMEOUT="0.5",
            EMULATOR_CLEANUP_TIMEOUT="0.5", REQUIRE_KVM="0", TMPDIR=str(self.root),
            EMULATOR_LOG_DIR=str(self.root / "logs"), EMULATOR_LOCK_ROOT=str(self.root / "leases"),
        )
        # Test safety: commands can resolve only to our files, never the installed Android SDK.
        self.procs = []

    def tearDown(self):
        try:
            for proc in self.procs:
                if proc.poll() is None:
                    try:
                        os.killpg(proc.pid, signal.SIGKILL)
                    except ProcessLookupError:
                        pass
                self.kill_owned_stubs()
                try:
                    proc.communicate(timeout=2)
                except subprocess.TimeoutExpired:
                    self.fail("test-owned subprocess output did not close after cleanup")
        finally:
            self.kill_owned_stubs()
            self.temp.cleanup()

    def kill_owned_stubs(self):
        # These PIDs are written only by this test's synthetic tool processes.
        for name in ("spawn", "hung_pid"):
            p = self.state / name
            if p.exists():
                try:
                    pid = json.loads(p.read_text())["pid"] if name=="spawn" else int(p.read_text())
                    os.kill(pid, signal.SIGKILL)
                except (ProcessLookupError, ValueError, KeyError):
                    pass

    def trace(self):
        p = self.state / "trace"
        return [json.loads(line) for line in p.read_text().splitlines()] if p.exists() else []

    def killed(self):
        p = self.state / "killed"
        return p.read_text().splitlines() if p.exists() else []

    def launch(self, case="ok", rc=0, env=None, payload=None):
        values = dict(self.env, QI_STUB_CASE=case)
        values.update(env or {})
        command = payload or [sys.executable, "-S", "-c",
            "import os,pathlib; pathlib.Path(os.environ['QI_STUB_STATE'],'payload').write_text(os.environ['ANDROID_SERIAL']); raise SystemExit(%d)" % rc]
        p = subprocess.Popen(["bash", str(SCRIPT), "--", *command], env=values, cwd=self.root,
                             stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, start_new_session=True)
        self.procs.append(p)
        return p

    def run_case(self, case="ok", rc=0, env=None):
        p = self.launch(case, rc, env)
        start = time.monotonic()
        try:
            out, err = p.communicate(timeout=5)
        except subprocess.TimeoutExpired:
            # This is an assertion failure, never accepted as the script's own timeout.
            try:
                os.killpg(p.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
            self.kill_owned_stubs()
            p.communicate(timeout=2)
            self.fail("External watchdog fired; production did not respect its deadline")
        self.last_elapsed = time.monotonic()-start
        self.assertLess(self.last_elapsed, 4.5)
        self.last_output = out + err
        return p.returncode

    def reject(self, case, env=None):
        self.assertNotEqual(self.run_case(case, env=env), 0, self.last_output)
        self.assertFalse((self.state / "payload").exists())
        self.assertEqual(self.killed(), [])

    # The original nineteen scenario contracts.
    def test_01_positive_control(self):
        self.assertEqual(self.run_case(), 0, self.last_output)
        self.assertEqual((self.state / "payload").read_text(), "emulator-5560")
        self.assertEqual(self.killed(), ["emulator-5560"])

    def test_02_avdmanager_failure(self):
        self.reject("avd_fail")

    def test_03_emulator_premature_exit(self):
        self.reject("process_exit")
        self.assertLess(self.last_elapsed, 2.0)

    def test_04_foreign_device_not_hijacked(self):
        self.reject("foreign_other")

    def test_05_two_emulators_isolation(self):
        self.assertEqual(self.run_case("two", env={"EMULATOR_PORT":"5562"}), 0, self.last_output)
        self.assertEqual(self.killed(), ["emulator-5562"])
        targets = [args[1] for name,args in self.trace() if name=="adb" and args[:1]==["-s"]]
        self.assertEqual(set(targets), {"emulator-5562"})

    def test_06_wait_device_timeout(self):
        self.reject("no_device")

    def test_07_boot_completed_timeout(self):
        self.reject("no_boot")

    def test_08_api_mismatch(self):
        self.reject("api_mismatch")

    def test_09_test_payload_failure_rc_preserved(self):
        self.assertEqual(self.run_case(rc=42), 42, self.last_output)

    def test_10_cleanup_preserves_rc_and_removes_avd(self):
        self.assertEqual(self.run_case(rc=17), 17, self.last_output)
        self.assertEqual(list(self.root.glob("ci_avd_*")), [])

    def test_11_kvm_check_when_required(self):
        self.reject("ok", {"REQUIRE_KVM":"1", "KVM_DEVICE_PATH":str(self.root / "no-kvm")})
        self.assertEqual(self.trace(), [])

    def test_12_abi_mismatch_fails_closed(self):
        self.reject("abi_mismatch")

    def test_13_foreign_avd_failure_no_foreign_cleanup(self):
        self.reject("foreign_avd_fail")

    def test_14_foreign_port_exit_no_foreign_cleanup(self):
        self.reject("foreign_process_exit")

    def test_15_ports_exhausted_fails_before_avdmanager(self):
        self.reject("exhausted", {"EMULATOR_PORT":""})
        self.assertFalse(any(name=="avdmanager" for name,_ in self.trace()))

    def test_16_foreign_identity_avd_name_mismatch_fails(self):
        self.reject("foreign_identity")

    def test_17_devices_hang_bounded_timeout(self):
        self.reject("devices_hang")
        self.assertLess(self.last_elapsed, 2.5)

    def test_18_getprop_hang_bounded_timeout(self):
        self.reject("getprop_hang")
        self.assertLess(self.last_elapsed, 2.5)

    def test_19_cleanup_hang_bounded_payload_rc_preserved(self):
        self.assertEqual(self.run_case("cleanup_hang", rc=42), 42, self.last_output)
        self.assertLess(self.last_elapsed, 2.5)
        self.assertEqual(list(self.root.glob("ci_avd_*")), [])

    # Additional original-contract edges; failures do not call the real Android SDK.
    def test_20_unknown_avd_identity_never_becomes_owned(self):
        self.reject("identity_missing")

    def test_21_explicit_foreign_port_refused_before_creation(self):
        self.reject("explicit_foreign")
        self.assertFalse(any(name=="avdmanager" for name,_ in self.trace()))

    def test_22_term_ignoring_avdmanager_is_killed_within_deadline(self):
        self.reject("avd_hang")

    def test_23_adb_query_error_does_not_mean_ports_are_free(self):
        self.reject("devices_error", {"EMULATOR_PORT":""})
        self.assertFalse(any(name=="avdmanager" for name,_ in self.trace()))

    def test_24_property_output_with_nonzero_rc_is_not_identity(self):
        self.reject("property_error")

    def test_25_console_error_can_use_exact_property_identity(self):
        self.assertEqual(self.run_case("property_fallback"), 0, self.last_output)

    def test_26_invalid_tmpdir_has_no_fallback_to_shared_avd_home(self):
        self.reject("ok", {"TMPDIR":str(self.root / "not-created")})
        self.assertFalse(any(name=="avdmanager" for name,_ in self.trace()))

    def test_27_invalid_port_or_timing_rejected_before_tools(self):
        for settings in ({"EMULATOR_PORT":"5555"}, {"EMULATOR_POLL_INTERVAL":"0"}, {"EMULATOR_WAIT_TIMEOUT":"nan"}):
            with self.subTest(settings=settings):
                self.reject("ok", settings)
                self.assertEqual(self.trace(), [])

    def test_28_occupied_adjacent_adb_port_is_not_ignored(self):
        with socket.socket() as blocker:
            blocker.bind(("127.0.0.1", 5561))
            self.reject("ok")
            self.assertFalse(any(name=="avdmanager" for name,_ in self.trace()))

    def test_29_cancellation_is_nonzero_and_reaps_owned_process(self):
        payload = [sys.executable,"-S","-c", "import os,pathlib,time; pathlib.Path(os.environ['QI_STUB_STATE'],'payload').write_text('ready'); time.sleep(30)"]
        p = self.launch(payload=payload)
        until = time.monotonic()+4
        while not (self.state / "payload").exists() and time.monotonic()<until and p.poll() is None:
            time.sleep(.01)
        self.assertTrue((self.state / "payload").exists())
        p.send_signal(signal.SIGTERM)
        p.communicate(timeout=3)
        self.assertEqual(p.returncode, 143)
        self.assertEqual(list(self.root.glob("ci_avd_*")), [])

    def test_30_term_ignoring_emulator_is_still_reaped(self):
        self.assertEqual(self.run_case("process_term_ignored"), 0, self.last_output)
        pid = json.loads((self.state / "spawn").read_text())["pid"]
        with self.assertRaises(ProcessLookupError):
            os.kill(pid, 0)

    def test_31_port_lease_prevents_a_second_job_using_same_port(self):
        payload = [sys.executable,"-S","-c", "import os,pathlib,time; pathlib.Path(os.environ['QI_STUB_STATE'],'payload').write_text('ready'); time.sleep(30)"]
        first = self.launch(payload=payload)
        until = time.monotonic()+4
        while not (self.state / "payload").exists() and time.monotonic()<until and first.poll() is None:
            time.sleep(.01)
        self.assertTrue((self.state / "payload").exists())
        # A separate fake ADB namespace cannot see job A, so this exercises the shared lease.
        other = self.root / "second"; other.mkdir()
        second = self.launch(env={"QI_STUB_STATE":str(other)}, payload=[sys.executable,"-S","-c","raise SystemExit(0)"])
        out,err=second.communicate(timeout=3)
        self.assertNotEqual(second.returncode,0,out+err)
        self.assertFalse((other / "avd_created").exists())
        first.send_signal(signal.SIGTERM); first.communicate(timeout=3)

    def test_33_quoted_tool_paths_are_passed_as_arguments(self):
        quoted = self.root / "bin with 'quotes'"
        self.bin.rename(quoted)
        for key,name in (("ADB_BIN","adb"),("EMULATOR_BIN","emulator"),("AVDMANAGER_BIN","avdmanager")):
            self.env[key] = str(quoted / name)
        self.assertEqual(self.run_case(), 0, self.last_output)

    def test_34_identity_output_from_failed_command_is_rejected(self):
        self.reject("identity_error")

    def test_35_device_reported_offline_first_is_awaited(self):
        self.assertEqual(self.run_case("offline_then_device"), 0, self.last_output)
        self.assertEqual((self.state / "payload").read_text(), "emulator-5560")

    def test_36_getprop_failing_while_adbd_restarts_is_retried(self):
        self.assertEqual(self.run_case("boot_flaps"), 0, self.last_output)

    def test_37_a_device_that_stays_offline_still_times_out(self):
        self.reject("offline_forever")

    def test_32_payload_arguments_are_not_shell_interpolated(self):
        value="spaces 'quotes' $(not-a-command) ; literal"
        payload = [sys.executable,"-S","-c","import sys; print(sys.argv[1])",value]
        p=self.launch(payload=payload); out,err=p.communicate(timeout=4)
        self.assertEqual(p.returncode,0,out+err)
        self.assertIn(value,out)


if __name__ == "__main__":
    unittest.main()
