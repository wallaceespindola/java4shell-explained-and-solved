#!/usr/bin/env bash
# Quick Java4Shell (CVE-2026-114938) triage for one Linux host and one java binary.
# Usage: examples/detect/check-host.sh [/path/to/java]
set -uo pipefail
JAVA="${1:-java}"

if grep -qw avx512vbmi /proc/cpuinfo 2>/dev/null; then
  echo "CPU: avx512vbmi present"
else
  echo "CPU: no avx512vbmi (or not Linux x86-64): not exposed on this host"
fi

echo "Runtime: $("$JAVA" -version 2>&1 | head -1)"
"$JAVA" -XX:+PrintFlagsFinal -version 2>/dev/null | grep -E '\b(UseAVX|UseBASE64Intrinsics)\b'
