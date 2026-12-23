# 가상 듀오를 펼친다. screens.sh 가 불러 쓴다 (DEV, IDS, LIT, lit, OUT 을 같이 쓴다).
# 명령으로 펼치는 길은 없고(simctl, devicectl) Xcode 의 Device Hub 창 아래에 접힘, 반접힘, 펼침 단추가 있다.
# 이름으로는 잘 안 찾아져서 자리로 누른다. Actions 맥의 화면은 늘 1024x768 이고 창도 같은 자리에 열린다.
limit() { perl -e 'alarm shift; exec @ARGV' "$@"; }
desk() { # 맥 화면 전체를 남긴다. 단추 자리가 바뀌면 이 그림을 보고 고친다
  screencapture -x "$OUT/$1.png" && sips -Z 1024 -s format jpeg -s formatOptions 45 "$OUT/$1.png" --out /tmp/p.jpg >/dev/null &&
    echo "@@PIC $1.jpg $(base64 -i /tmp/p.jpg | tr -d '\n')"
}
press() { # $1 $2 = 자리
  echo "누른다: $1,$2 $(limit 20 osascript -e "tell application \"System Events\" to click at {$1, $2}" 2>&1 | cut -c1-200)"
}
press2() { # 위가 안 들으면 마우스를 직접 움직여 누른다
  echo "마우스로: $1,$2 $(limit 20 osascript -l JavaScript -e "
    ObjC.import('CoreGraphics');
    const p = $.CGPointMake($1, $2);
    for (const t of [$.kCGEventMouseMoved, $.kCGEventLeftMouseDown, $.kCGEventLeftMouseUp]) {
      \$.CGEventPost(\$.kCGHIDEventTap, \$.CGEventCreateMouseEvent(null, t, p, \$.kCGMouseButtonLeft)); delay(0.2);
    }" 2>&1 | cut -c1-200)"
}
opened() { sleep 6; lit; case "$LIT" in *:2007*|*:2853*) return 0 ;; esac; return 1; }

unfold() {
  local x hub p before=$LIT how
  x=$(xcode-select -p)
  # 다른 Xcode 의 옛 Device Hub 에는 펼치는 단추가 없다. 지금 고른 Xcode 의 것만 연다
  hub=${x%/Contents/Developer}/Contents/Applications/DeviceHub.app
  [ -d "$hub" ] || { echo "Device Hub 가 없어요: $hub"; return 1; }
  open "$hub"; sleep 20; desk hub0
  for how in press press2; do
    $how 743 682
    if opened; then desk hub1; return 0; fi
  done
  desk hub1
  echo "::group::다른 길 찾기"
  limit 30 xcrun devicectl help device simulate 2>&1 | sed -n '/SUBCOMMANDS/,$p'
  limit 60 osascript -e 'tell application "System Events" to tell process "DeviceHub"
    set frontmost to true
    delay 3
    set out to ""
    repeat with b in menu bar items of menu bar 1
      try
        set AppleScript'"'"'s text item delimiters to ", "
        set out to out & (name of b) & ": " & ((name of menu items of menu 1 of b) as text) & linefeed
      end try
    end repeat
    return out
  end tell' 2>&1 | cut -c1-600
  echo "::endgroup::"
  LIT=$before
  return 1
}
