#!/bin/bash
# 긴 빌드 기록은 파일에 두고, 안 되면 오류 줄과 끝부분만 보여 준다 (Actions 에서 씀)
#   quiet.sh <이름> <명령...>
set -uo pipefail
LOG="${RUNNER_TEMP:-/tmp}/$1.log"
shift
if "$@" > "$LOG" 2>&1; then
  tail -3 "$LOG"
else
  code=$?
  grep -E '(^e: |error:|Undefined symbols|ld: )' "$LOG" | sort -u | head -60
  grep -E '(^e: |error:|ld: )' "$LOG" | sort -u | head -8 | while IFS= read -r l; do echo "::error::$l"; done
  tail -80 "$LOG"
  exit "$code"
fi
