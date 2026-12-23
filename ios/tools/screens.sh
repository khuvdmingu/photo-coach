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

# 켜져 있는 화면만 찍는다. 접힌 듀오의 안쪽 화면은 꺼져 있어 새까맣다
lit() {
  local d f=/tmp/lit.png
  LIT=""
  for d in $IDS; do
    rm -f $f
    xcrun simctl io "$DEV" screenshot --display="${d%:*}" $f >/dev/null 2>&1
    [ "$(stat -f%z $f 2>/dev/null || echo 0)" -gt 300000 ] && LIT="$LIT $d"
  done
  echo "켜진 화면:$LIT"
}

# 작은 그림을 기록에도 글자로 남긴다 (보관함이 가득 차 있어도 볼 수 있게). python tools/ci.py pics 폴더
snap() { # $1 = 이름, 나머지 = 앱에 줄 인자
  local name=$1 d n
  [ "$KIND" = duo ] || name="$KIND-$name"
  shift
  xcrun simctl launch --terminate-running-process --stdout=/tmp/app.out --stderr=/tmp/app.err "$DEV" $ID "$@" >/dev/null || fail "앱이 안 열려요: $name"
  sleep "${WAIT:-6}"
  # grep -q 를 바로 잇지 않는다: 먼저 끝나 버리면 앞 명령이 실패로 잡혀 꺼진 줄 안다
  local alive
  alive=$(xcrun simctl spawn "$DEV" launchctl list)
  case "$alive" in *$ID*) ;; *) echo "::error::앱이 꺼졌어요: $name"; crash; BAD="$BAD $name"; return ;; esac
  echo "$name $(grep -ho '@@SCREEN.*' /tmp/app.err /tmp/app.out 2>/dev/null | tail -1)"
  for d in $LIT; do
    n="$name-${d#*:}"
    xcrun simctl io "$DEV" screenshot --display="${d%:*}" "$OUT/$n.png" >/dev/null 2>&1 || { echo "$n 못 찍음"; continue; }
    sips -Z 900 -s format jpeg -s formatOptions 45 "$OUT/$n.png" --out /tmp/p.jpg >/dev/null && echo "@@PIC $n.jpg $(base64 -i /tmp/p.jpg | tr -d '\n')"
  done
}
crash() {
  tail -c 5000 /tmp/app.out /tmp/app.err 2>/dev/null
  xcrun simctl spawn "$DEV" log show --last 1m --style compact --predicate 'process == "PhotoCoach"' 2>/dev/null | grep -iE 'exception|error|fatal|kotlin|terminat' | tail -40
  ls -t ~/Library/Logs/DiagnosticReports/PhotoCoach* 2>/dev/null | head -1 | xargs -I{} head -c 6000 {}
}
BAD=""
READY="-coach.onboarded YES"
xcrun simctl launch "$DEV" $ID $READY -demo window_light.jpg >/dev/null
sleep 6
lit
[ -n "$LIT" ] || fail "켜진 화면이 없어요"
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
  [ -z "$BAD" ] || fail "앱이 꺼진 화면:$BAD"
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

# 안쪽 화면 크기로 그려 줄인 것 (2007x2853 을 3으로 나눈 크기). 여백은 짐작이다: 세로는 위에, 눕히면 오른쪽 띠에 시각이 있다
TALL="-canvas 669x951 -insets 54x0x34x0" WIDE="-canvas 951x669 -insets 0x0x21x84 -landscape YES"
snap inner-tall $READY $TALL -demo window_light.jpg
snap inner-tall-looks $READY $TALL -demo wb_cake.webp -coach.look y1972 -screen looks
snap inner-tall-lab $READY $TALL -demo wb_cake.webp -screen lab
snap inner-tall-term $READY $TALL -demo window_light.jpg -screen term
snap inner-tall-glossary $READY $TALL -screen glossary
snap inner-wide $READY $WIDE -demo window_light.jpg
snap inner-wide-looks $READY $WIDE -demo wb_cake.webp -coach.look y1972 -screen looks
snap inner-wide-compare $READY $WIDE -demo wb_cake.webp -coach.look y1972 -screen compare

# 진짜로 펼쳐 보기. 되면 안쪽 화면이 켜진다
source "$(dirname "$0")/unfold.sh"
if unfold; then
  snap open-camera $READY -demo window_light.jpg
  snap open-looks $READY -demo wb_cake.webp -coach.look y1972 -screen looks
  snap open-lab $READY -demo wb_cake.webp -screen lab
  snap open-wide $READY -demo window_light.jpg -landscape YES
  snap open-wide-looks $READY -demo wb_cake.webp -coach.look y1972 -landscape YES -screen looks
  snap open-settings $READY -screen settings
else
  echo "::notice::가상 듀오를 펼치지 못했어요. 안쪽 화면은 크기만 맞춰 그린 inner- 그림으로 본다"
fi
ls "$OUT"
[ -z "$BAD" ] || fail "앱이 꺼진 화면:$BAD"
