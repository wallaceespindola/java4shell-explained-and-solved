#!/usr/bin/env bash
# Stop the Java4Shell check service started by scripts/run.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
PID_FILE=".run/check.pid"
if [[ ! -f "$PID_FILE" ]]; then
  echo "Not running (no $PID_FILE)"
  exit 0
fi
PID="$(cat "$PID_FILE")"
if kill -0 "$PID" 2>/dev/null; then
  kill "$PID"
  echo "Stopped PID $PID"
else
  echo "PID $PID was not running"
fi
rm -f "$PID_FILE"
