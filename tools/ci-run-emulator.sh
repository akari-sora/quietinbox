#!/usr/bin/env bash
# tools/ci-run-emulator.sh
# Controlled Android emulator lifecycle runner for CI and local verification.
#
# Features:
# - Job-isolated AVD directory and unique AVD naming
# - Dedicated console port and serial allocation (5560..5584)
# - No error swallowing: avdmanager failure exits non-zero immediately
# - Strict device ownership tracking: only cleans up devices created and owned by this job
# - Bounded execution: all blocking adb/avd/cleanup commands have deadlines
# - Targeted adb polling: never hangs on untargeted wait-for-device
# - Target serial & port isolation: avoids hijacking or killing foreign devices
# - Identity check: ro.build.version.sdk, ro.product.cpu.abi, and AVD name verified
# - Safe trap cleanup: cleans only the allocated PID and owned serial; preserves original exit code

set -uo pipefail

EMULATOR_API="${EMULATOR_API:-29}"
EMULATOR_ABI="${EMULATOR_ABI:-x86_64}"
EMULATOR_TAG="${EMULATOR_TAG:-google_apis}"
EMULATOR_PORT="${EMULATOR_PORT:-}"
POLL_INTERVAL="${EMULATOR_POLL_INTERVAL:-1}"
WAIT_TIMEOUT="${EMULATOR_WAIT_TIMEOUT:-120}"
BOOT_TIMEOUT="${EMULATOR_BOOT_TIMEOUT:-120}"
REQUIRE_KVM="${REQUIRE_KVM:-0}"
KVM_DEVICE_PATH="${KVM_DEVICE_PATH:-/dev/kvm}"

# Parse optional command-line flags before payload
while [ $# -gt 0 ]; do
  case "$1" in
    --api)
      EMULATOR_API="$2"
      shift 2
      ;;
    --port)
      EMULATOR_PORT="$2"
      shift 2
      ;;
    --require-kvm)
      REQUIRE_KVM=1
      shift
      ;;
    --)
      shift
      break
      ;;
    -h|--help)
      echo "Usage: $0 [--api <sdk_version>] [--port <port>] [--require-kvm] [--] [command ...]"
      exit 0
      ;;
    *)
      break
      ;;
  esac
done

# Locate Android tools
ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
ADB_BIN="${ADB_BIN:-$(which adb 2>/dev/null || echo "$ANDROID_HOME/platform-tools/adb")}"
AVDMANAGER_BIN="${AVDMANAGER_BIN:-$(which avdmanager 2>/dev/null || echo "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager")}"
EMULATOR_BIN="${EMULATOR_BIN:-$(which emulator 2>/dev/null || echo "$ANDROID_HOME/emulator/emulator")}"

# Enforce KVM preflight check if requested
if [ "$REQUIRE_KVM" = "1" ]; then
  if [ ! -e "$KVM_DEVICE_PATH" ]; then
    echo "ERROR: KVM device not found at '$KVM_DEVICE_PATH'. Hardware acceleration required." >&2
    exit 1
  fi
fi

# Helper: run command with a hard deadline/timeout
run_bounded() {
  local timeout_sec="$1"; shift
  if command -v timeout >/dev/null 2>&1; then
    timeout "$timeout_sec" "$@"
  elif command -v gtimeout >/dev/null 2>&1; then
    gtimeout "$timeout_sec" "$@"
  elif command -v python3 >/dev/null 2>&1; then
    python3 -c '
import subprocess, sys
try:
    p = subprocess.run(sys.argv[2:], timeout=float(sys.argv[1]))
    sys.exit(p.returncode)
except subprocess.TimeoutExpired:
    sys.exit(124)
' "$timeout_sec" "$@"
  else
    "$@"
  fi
}

# Calculate command timeouts from WAIT_TIMEOUT
CMD_TIMEOUT=$(awk -v t="$WAIT_TIMEOUT" 'BEGIN { to = t / 2; if (to > 5) to = 5; if (to < 0.08) to = 0.08; print to }')
CLEANUP_TIMEOUT=$(awk -v t="$WAIT_TIMEOUT" 'BEGIN { to = t / 2; if (to > 5) to = 5; if (to < 0.08) to = 0.08; print to }')

# Device ownership state: 0 = not owned (no emu kill on serial), 1 = owned by this job
DEVICE_OWNED=0
SERIAL=""
EMU_PID=""
CLEANUP_DONE=0
RECORDED_EXIT_CODE=0
AVD_DIR=""

cleanup() {
  local current_rc=$?
  if [ "$CLEANUP_DONE" -eq 1 ]; then
    return
  fi
  CLEANUP_DONE=1

  # Use recorded exit code if explicit, otherwise propagate current exit code
  local final_rc="$current_rc"
  if [ "$RECORDED_EXIT_CODE" -ne 0 ]; then
    final_rc="$RECORDED_EXIT_CODE"
  fi

  echo "[ci-run-emulator] 正在清理資源 (serial: ${SERIAL:-none}, pid: ${EMU_PID:-none}, owned: ${DEVICE_OWNED})..." >&2

  # 1. Gracefully tell the specific emulator to kill itself ONLY IF we established device ownership
  if [ "$DEVICE_OWNED" -eq 1 ] && [ -n "${SERIAL:-}" ] && [ -x "${ADB_BIN}" ]; then
    run_bounded "$CLEANUP_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" emu kill 2>/dev/null || true
  fi

  # 2. Terminate the spawned emulator process and its children if still alive
  if [ -n "${EMU_PID:-}" ]; then
    pkill -P "$EMU_PID" 2>/dev/null || true
    kill -TERM "$EMU_PID" 2>/dev/null || true
    for _ in 1 2 3 4 5; do
      if ! kill -0 "$EMU_PID" 2>/dev/null; then
        break
      fi
      sleep 0.02
    done
    if kill -0 "$EMU_PID" 2>/dev/null; then
      pkill -9 -P "$EMU_PID" 2>/dev/null || true
      kill -9 "$EMU_PID" 2>/dev/null || true
    fi
  fi

  # 3. Clean up the isolated AVD directory
  if [ -n "${AVD_DIR:-}" ] && [ -d "$AVD_DIR" ]; then
    rm -rf "$AVD_DIR" 2>/dev/null || true
  fi

  exit "$final_rc"
}

trap cleanup EXIT INT TERM

# Calculate maximum loop iterations for timeouts
calc_attempts() {
  local timeout="$1"
  local interval="$2"
  awk -v t="$timeout" -v i="$interval" 'BEGIN {
    attempts = int(t / i);
    if (attempts < 1) attempts = 1;
    print attempts;
  }'
}

# Select console port and target serial with strict collision prevention
if [ -z "$EMULATOR_PORT" ]; then
  ATTACHED_DEVICES=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" devices 2>/dev/null || true)
  for p in 5560 5562 5564 5566 5568 5570 5572 5574 5576 5578 5580 5582 5584; do
    if echo "$ATTACHED_DEVICES" | grep -E "^emulator-${p}[[:space:]]" >/dev/null 2>&1; then
      continue
    fi
    if command -v nc >/dev/null 2>&1; then
      if nc -z 127.0.0.1 "$p" 2>/dev/null; then
        continue
      fi
    fi
    EMULATOR_PORT="$p"
    break
  done
  if [ -z "$EMULATOR_PORT" ]; then
    echo "ERROR: 所有候選連接埠 (5560..5584) 均已被佔用，無法啟動新的隔離模擬器" >&2
    RECORDED_EXIT_CODE=1
    exit 1
  fi
fi
SERIAL="emulator-${EMULATOR_PORT}"

# Create isolated temporary AVD directory
JOB_ID="${CI_JOB_ID:-$$}"
RANDOM_SUFFIX="${JOB_ID}_$(date +%s)_${RANDOM:-0}"
AVD_TMP_BASE="${TMPDIR:-/tmp}"
AVD_DIR="$(mktemp -d "${AVD_TMP_BASE}/ci_avd_${RANDOM_SUFFIX}.XXXXXX")"
export ANDROID_AVD_HOME="${AVD_DIR}"
AVD_NAME="ci_avd_${EMULATOR_API}_${RANDOM_SUFFIX}"

# 1. Create AVD without error swallowing
PACKAGE="system-images;android-${EMULATOR_API};${EMULATOR_TAG};${EMULATOR_ABI}"
echo "[ci-run-emulator] 建立 AVD: ${AVD_NAME} (${PACKAGE})..."
if ! run_bounded "$CMD_TIMEOUT" bash -c "echo 'no' | '${AVDMANAGER_BIN}' create avd -n '${AVD_NAME}' -k '${PACKAGE}' --force"; then
  echo "ERROR: avdmanager create avd failed for package '${PACKAGE}'" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# 2. Launch emulator in background with assigned port
echo "[ci-run-emulator] 啟動模擬器 (port: ${EMULATOR_PORT}, serial: ${SERIAL})..."
EMULATOR_LOG="${AVD_DIR}/emulator.log"
"${EMULATOR_BIN}" -avd "${AVD_NAME}" -port "${EMULATOR_PORT}" -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect </dev/null >"${EMULATOR_LOG}" 2>&1 &
EMU_PID=$!

# Brief pause to verify process did not crash immediately
sleep 0.05
if ! kill -0 "$EMU_PID" 2>/dev/null; then
  echo "ERROR: Emulator process $EMU_PID exited prematurely during startup" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# 3. Wait for device to appear in adb devices under our specific SERIAL
echo "[ci-run-emulator] 等待裝置 ${SERIAL} 出現 (timeout: ${WAIT_TIMEOUT}s)..."
max_wait_attempts=$(calc_attempts "$WAIT_TIMEOUT" "$POLL_INTERVAL")
wait_attempt=0
device_found=0

while [ "$wait_attempt" -lt "$max_wait_attempts" ]; do
  if ! kill -0 "$EMU_PID" 2>/dev/null; then
    echo "ERROR: Emulator process $EMU_PID exited prematurely while waiting for device" >&2
    RECORDED_EXIT_CODE=1
    exit 1
  fi
  if run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" devices 2>/dev/null | grep -E "^${SERIAL}[[:space:]]+(device|offline)" >/dev/null 2>&1; then
    device_found=1
    break
  fi
  wait_attempt=$((wait_attempt + 1))
  sleep "$POLL_INTERVAL"
done

if [ "$device_found" -ne 1 ]; then
  echo "ERROR: Timeout waiting for device $SERIAL to appear in adb devices (${WAIT_TIMEOUT}s)" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# 4. Wait for sys.boot_completed=1 on our specific SERIAL
echo "[ci-run-emulator] 等待 ${SERIAL} 開機完成 sys.boot_completed=1 (timeout: ${BOOT_TIMEOUT}s)..."
max_boot_attempts=$(calc_attempts "$BOOT_TIMEOUT" "$POLL_INTERVAL")
boot_attempt=0
boot_completed=0

while [ "$boot_attempt" -lt "$max_boot_attempts" ]; do
  if ! kill -0 "$EMU_PID" 2>/dev/null; then
    echo "ERROR: Emulator process $EMU_PID exited prematurely while waiting for boot" >&2
    RECORDED_EXIT_CODE=1
    exit 1
  fi
  boot_val=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')
  if [ "$boot_val" = "1" ]; then
    boot_completed=1
    break
  fi
  boot_attempt=$((boot_attempt + 1))
  sleep "$POLL_INTERVAL"
done

if [ "$boot_completed" -ne 1 ]; then
  echo "ERROR: Timeout waiting for sys.boot_completed=1 on $SERIAL (${BOOT_TIMEOUT}s)" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# 5. Verify device identity, API, ABI, and AVD name
ACTUAL_API=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r\n')
ACTUAL_ABI=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r\n')

ACTUAL_AVD=""
avd_query=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" emu avd name 2>/dev/null | head -n 1 | tr -d '\r\n')
if [ -n "$avd_query" ] && [ "$avd_query" != "KO" ] && [ "$avd_query" != "OK" ]; then
  ACTUAL_AVD="$avd_query"
fi
if [ -z "$ACTUAL_AVD" ]; then
  ACTUAL_AVD=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" shell getprop ro.boot.qemu.avd_name 2>/dev/null | tr -d '\r\n')
fi
if [ -z "$ACTUAL_AVD" ]; then
  ACTUAL_AVD=$(run_bounded "$CMD_TIMEOUT" "${ADB_BIN}" -s "$SERIAL" shell getprop ro.kernel.qemu.avd_name 2>/dev/null | tr -d '\r\n')
fi

echo "[ci-run-emulator] 模擬器連線完成: serial=${SERIAL}, PID=${EMU_PID}, API=${ACTUAL_API}, ABI=${ACTUAL_ABI}, AVD=${ACTUAL_AVD:-unknown}"

# Verify API
if [ "$ACTUAL_API" != "$EMULATOR_API" ]; then
  echo "ERROR: 模擬器 API 版本不匹配！預期 ${EMULATOR_API}，實際取得 ${ACTUAL_API}" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# Verify ABI
if [ -n "$EMULATOR_ABI" ] && [ "$ACTUAL_ABI" != "$EMULATOR_ABI" ]; then
  echo "ERROR: 模擬器 ABI 不匹配！預期 ${EMULATOR_ABI}，實際取得 ${ACTUAL_ABI}" >&2
  RECORDED_EXIT_CODE=1
  exit 1
fi

# Verify AVD name (must not be a foreign pre-existing AVD)
if [ -n "$ACTUAL_AVD" ]; then
  if [ "$ACTUAL_AVD" != "$AVD_NAME" ]; then
    echo "ERROR: 模擬器 AVD 身份不匹配！預期 ${AVD_NAME}，實際取得 ${ACTUAL_AVD}" >&2
    RECORDED_EXIT_CODE=1
    exit 1
  fi
fi

# Ownership strictly verified: now safe to cleanup via emu kill on this serial
DEVICE_OWNED=1

# 6. Execute payload command if provided
if [ $# -gt 0 ]; then
  echo "[ci-run-emulator] 執行測試指令 (綁定 ANDROID_SERIAL=${SERIAL}): $*"
  export ANDROID_SERIAL="$SERIAL"
  set +e
  "$@"
  PAYLOAD_RC=$?
  set -e
  RECORDED_EXIT_CODE="$PAYLOAD_RC"
  exit "$PAYLOAD_RC"
fi

exit 0
