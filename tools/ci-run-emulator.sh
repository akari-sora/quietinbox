#!/usr/bin/env bash
# Keep the public CLI; the POSIX supervisor owns processes, deadlines and port leases.
set -euo pipefail
SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
exec python3 -S "$SCRIPT_DIR/ci-run-emulator.py" "$@"
