#!/usr/bin/env bash
# Start the Java4Shell check service in the background. Usage: scripts/run.sh [port]
set -euo pipefail
cd "$(dirname "$0")/.."
PORT="${1:-${PORT:-8080}}"
PID_FILE=".run/check.pid"
mkdir -p .run
if [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
  echo "Already running (PID $(cat "$PID_FILE")). Stop it with scripts/kill.sh"
  exit 0
fi
nohup java examples/detect/Java4ShellCheck.java --serve "$PORT" > .run/check.log 2>&1 &
echo $! > "$PID_FILE"
echo "Started PID $! on http://localhost:$PORT (GET /health, GET /check). Log: .run/check.log"
