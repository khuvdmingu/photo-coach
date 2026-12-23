#!/bin/bash
# 가상 아이폰에서 화면을 찍는다 (Actions 의 맥에서만). 카메라가 없어 견본 사진으로 대신한다: ios/App/DemoCamera.swift
#   screens.sh <앱> <결과 폴더> [duo|17|new]   기준 기기 듀오(기본), 아이폰 17, 가장 새 바형 Pro
set -uo pipefail
APP=$1 OUT=$2 KIND=${3:-duo} ID=com.khuvdmingu.photocoach
mkdir -p "$OUT"
fail() { echo "::error::$*"; exit 1; }

DEV=$(xcrun simctl list devices available -j | KIND=$KIND python3 -c '
import json, os, re, sys
ds = [(rt, d["name"], d["udid"]) for rt, l in json.load(sys.stdin)["devices"].items() for d in l if d["name"].startswith("iPhone")]
print(sorted({n for _, n, _ in ds}), file=sys.stderr)
kind = os.environ["KIND"]
if kind == "duo": ds = [d for d in ds if "Duo" in d[1]]
elif kind == "17": ds = [d for d in ds if d[1] == "iPhone 17"]
else: ds = sorted((int(re.search(r"\d+", d[1]).group()),) + d for d in ds if re.fullmatch(r"iPhone \d+ Pro", d[1]))
print(sorted(ds)[-1][-1] if ds else "")')
[ -n "$DEV" ] || fail "가상 아이폰이 없어요: $KIND"
xcrun simctl bootstatus "$DEV" -b >/dev/null || fail "안 켜져요"
xcrun simctl list devices | grep "$DEV"
# 듀오의 화면은 둘이다: 바깥 1398x2034, 안쪽 2007x2853. 나머지 번호는 외부 모니터 자리라 찍으면 한참 기다린다
IDS=$(xcrun simctl io "$DEV" enumerate 2>/dev/null | awk '/Screen ID:/{id=$3} /Pixel Size:/{gsub(/[{},]/,""); if ($3>1000 && $3<5000) print id":"$3}' | sort -u)
echo "화면: $IDS"
[ -n "$IDS" ] || fail "화면 번호를 못 읽었어요"

xcrun simctl ui "$DEV" appearance dark
xcrun simctl install "$DEV" "$APP" || fail "설치가 안 돼요"
for p in camera photos-add; do xcrun simctl privacy "$DEV" grant $p $ID || echo "$p 권한은 못 줬어요"; done

# 접고 펼치기는 simctl 에 없어 Simulator 의 메뉴로 해 본다. 못 해도 지금 상태로 찍는다
SIM=$(ls -d "$(xcode-select -p)"/Applications/*.app | grep -iE 'simulator|device' | head -1)
[ -n "$SIM" ] && open "$SIM" && sleep 10
PROC=$(basename "${SIM:-Simulator}" .app)
menu() { perl -e 'alarm 20; exec @ARGV' osascript -e "tell application \"System Events\" to tell process \"$PROC\" to $1" 2>&1; }
echo "Device 메뉴: $(menu 'get name of menu items of menu 1 of menu bar item "Device" of menu bar 1')"

# 작은 그림을 기록에도 글자로 남긴다 (보관함이 가득 차 있어도 볼 수 있게). python tools/ci.py pics 폴더
snap() { # $1 = 이름, 나머지 = 앱에 줄 인자
  local name=$1 d n
  [ "$KIND" = duo ] || name="$KIND-$name"
  shift
  xcrun simctl launch --terminate-running-process "$DEV" $ID "$@" >/dev/null || fail "앱이 안 열려요: $name"
  sleep "${WAIT:-6}"
  # grep -q 를 바로 잇지 않는다: 먼저 끝나 버리면 앞 명령이 실패로 잡혀 꺼진 줄 안다
  local alive
  alive=$(xcrun simctl spawn "$DEV" launchctl list)
  case "$alive" in *$ID*) ;; *) crash; fail "앱이 꺼졌어요: $name" ;; esac
  for d in $IDS; do
    n="$name-${d#*:}"
    xcrun simctl io "$DEV" screenshot --display="${d%:*}" "$OUT/$n.png" >/dev/null 2>&1 || { echo "$n 못 찍음"; continue; }
    sips -Z 900 -s format jpeg -s formatOptions 45 "$OUT/$n.png" --out /tmp/p.jpg >/dev/null && echo "@@PIC $n.jpg $(base64 -i /tmp/p.jpg | tr -d '\n')"
  done
}
crash() {
  xcrun simctl spawn "$DEV" log show --last 1m --style compact --predicate 'process == "PhotoCoach"' 2>/dev/null | grep -iE 'exception|error|fatal|kotlin|terminat' | tail -40
  ls -t ~/Library/Logs/DiagnosticReports/PhotoCoach* 2>/dev/null | head -1 | xargs -I{} head -c 6000 {}
}
READY="-coach.onboarded YES"
snap camera $READY -demo window_light.jpg
if [ "$KIND" != duo ]; then
  snap tip $READY -demo horizon_lesson.jpg -tilt 5 -coach.scene landscape
  snap looks $READY -demo wb_cake.webp -coach.look y1972 -screen looks
  snap lab $READY -demo wb_cake.webp -screen lab
  snap term $READY -demo window_light.jpg -screen term
  snap advanced $READY -demo window_light.jpg -coach.ui_level advanced
  snap wide $READY -demo window_light.jpg -landscape YES
  snap wide-looks $READY -demo wb_cake.webp -coach.look y1972 -landscape YES -screen looks
  snap onboarding -screen onboarding
  xcrun simctl shutdown "$DEV"
  exit 0
fi
snap tip $READY -demo horizon_lesson.jpg -tilt 5 -coach.scene landscape
snap color $READY -demo wb_cake.webp -coach.look y1972
snap looks $READY -demo wb_cake.webp -coach.look y1972 -screen looks
snap compare $READY -demo wb_cake.webp -coach.look y1972 -screen compare
snap lab $READY -demo wb_cake.webp -screen lab
snap term $READY -demo window_light.jpg -screen term
WAIT=10 snap review $READY -demo wb_cake.webp -coach.look y1972 -screen review
snap advanced $READY -demo window_light.jpg -coach.ui_level advanced -coach.histogram YES
snap wide $READY -demo window_light.jpg -landscape YES
snap wide-looks $READY -demo wb_cake.webp -coach.look y1972 -landscape YES -screen looks
snap glossary $READY -screen glossary
snap settings $READY -screen settings
snap onboarding -screen onboarding

# 접은 상태도 (메뉴가 있을 때만)
for m in Fold Unfold "Toggle Fold" Close Open "Fold Device" "Unfold Device"; do
  R=$(menu "click menu item \"$m\" of menu 1 of menu bar item \"Device\" of menu bar 1") || continue
  echo "메뉴 '$m': $R"
  sleep 5
  snap turned-camera $READY -demo window_light.jpg
  snap turned-looks $READY -demo wb_cake.webp -coach.look y1972 -screen looks
  snap turned-wide $READY -demo window_light.jpg -landscape YES
  break
done
ls "$OUT"
