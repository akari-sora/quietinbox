# CI lifecycle direct implementation / 2026-09-22

This is an implementation delivery, not another agent task card. The user asked the reviewer to stop the repeated handoff loop and directly complete the remaining safe work.

- Project: `aa22396584/quietinbox` / 86385773
- MR: !7
- Starting source: `43b3daa0f3b764ef63ac68d7182d5da621cfc6a1`
- Implemented source: `1e88e8f8b3019e8162e80b89cd59792d6ea376f1`
- This evidence branch adds documentation/logs only. The MR source remains the implemented source, so the evidence upload does not restart the MR pipeline.

## Completed implementation

Kept `tools/ci-run-emulator.sh` as the public CLI and the existing GitLab workflow unchanged. The wrapper now executes a Python standard-library POSIX supervisor (Linux/macOS); no third-party package or Android system image is downloaded.

1. Each wrapper holds a shared, OS-user-scoped advisory port lease until teardown, checks both console and adjacent ADB ports, and refuses occupied explicit ports or an exhausted candidate range. Other launchers that do not use the lease can still race; process liveness and exact nonempty AVD/API/ABI checks reject a foreign device before payload execution.
2. Setup/query commands run in owned process groups with monotonic deadlines and TERM-to-KILL escalation. A TERM-ignoring descendant or an output pipe cannot turn a command timeout into an unbounded wait. Command arguments are not interpolated into a shell string.
3. Missing identity and nonzero query status do not establish ownership. Console identity can fall back to exact, successful AVD properties. Ownership is rechecked before destructive serial cleanup, with owned process-group termination as the fallback.
4. Cancellation stops the owned payload/emulator groups, releases the lease, deletes only the job's temporary AVD and returns 130/143. Existing payload failure status such as 42 is preserved. Emulator logs are kept outside the temporary AVD in the existing Android report path.
5. The existing nineteen scenario contracts are retained in a stateful tool fixture. The fake device becomes visible only after the fake emulator starts, and reports its real generated AVD name. Fifteen additional cases cover the missing boundary conditions; the tests execute the actual public CLI.

No Android product Kotlin, backup/Room behavior, XML report validator, source resolver, dependency version, CI YAML, runner policy, protected branch or release setting was changed. !8 and !9 are already integrated and were not reimplemented.

## Actual local execution

| Run | Result |
|---|---|
| Complete lifecycle regression, implemented source | 34 tests / 0 failures / 0 errors / 0 skipped, rc=0, 18.101 seconds |
| Fixed-oracle negative-control subset against the original 43b3daa shell | 5 tests / 4 failures / 0 errors / 0 skipped, rc=1; the normal positive control still passes |
| Python syntax compilation and shell syntax check | rc=0 |
| Remote GitLab tree blob versus tested local bytes | All three source/test files match exactly |

The negative subset rejects unknown AVD identity, an explicitly occupied foreign port, nonzero getprop with otherwise valid output, and a failed console query whose stdout happens to contain the expected name. The test file is unchanged between GREEN and baseline RED. The full old-shell experiment encountered legacy blocking behavior and was abandoned; it is not reported as a completed 34-case baseline run.

The current complete host lane is expected to discover 37 XML + 6 documentation + 34 lifecycle cases. Only the 34 lifecycle cases were independently executed in this local checkout; do not report 77 as a local observed pass count. The old remote 54-case success belongs to e6808aae, not this source.

## Reproduce

From the implemented checkout:

```sh
python3 -m unittest discover -s tools/tests -p test_ci_emulator.py -v
python3 -m py_compile tools/ci-run-emulator.py tools/tests/test_ci_emulator.py
bash -n tools/ci-run-emulator.sh
```

For the completed baseline negative control, first materialize the old production file without modifying the tests:

```sh
scratch=$(mktemp -d)
git show 43b3daa0f3b764ef63ac68d7182d5da621cfc6a1:tools/ci-run-emulator.sh > "$scratch/ci-run-emulator.sh"
QI_EMULATOR_TEST_ENTRY="$scratch/ci-run-emulator.sh" PYTHONPATH=tools/tests \
python3 -m unittest -v \
 test_ci_emulator.TestCiEmulatorLifecycle.test_01_positive_control \
 test_ci_emulator.TestCiEmulatorLifecycle.test_20_unknown_avd_identity_never_becomes_owned \
 test_ci_emulator.TestCiEmulatorLifecycle.test_21_explicit_foreign_port_refused_before_creation \
 test_ci_emulator.TestCiEmulatorLifecycle.test_24_property_output_with_nonzero_rc_is_not_identity \
 test_ci_emulator.TestCiEmulatorLifecycle.test_34_identity_output_from_failed_command_is_rejected
# Expected test exit code: 1, with four failures and one positive control.
rm -rf "$scratch"
```

`manifest.json` records the actual raw-byte hashes, source identities and completed run counts. `host-green.log` and `baseline-red.log` are captured output, not generated success summaries.

## Evidence and acceptance boundaries

The tool processes are explicit stubs, not an emulator. No actual adb, avdmanager, SDK image, USB device, Gradle, Room or SQLCipher was executed here. Linux/Python 3.13.5 was used. Source was fetched through the GitLab connector because direct GitLab DNS from this container was unavailable, then matched against Git blobs after upload.

The local agent's D3 report says the real serializer's 31 cases and the real Room suite's five new retention cases passed on API36. This work preserves those results as author-reported platform evidence and does not claim to have independently rerun them. The earlier 7ba486e backup full run had 42/43 followed by a three-case passing rerun; the original failure remains part of that run's history.

The remaining release/merge decision depends on the existing approved runner/toolchain and API29/35 acceptance lanes, plus independent platform validation where required. A pending pipeline is not a pass; no matching runner is not a product-test failure. This delivery does not waive or change these conditions. No new product feature or repeated D/E implementation cycle is requested.
