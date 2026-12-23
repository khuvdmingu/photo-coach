# 가상 듀오를 펼친다. screens.sh 가 불러 쓴다 (DEV, IDS, LIT, lit 를 같이 쓴다).
# simctl 에는 접고 펼치는 명령이 없고 Xcode 의 Device Hub 화면에만 단추가 있어, 그 단추를 이름으로 찾아 눌러 본다.
limit() { perl -e 'alarm shift; exec @ARGV' "$@"; }
desk() { # 맥 화면 전체를 기록에 남긴다
  screencapture -x /tmp/desk.png && sips -Z 1400 -s format jpeg -s formatOptions 45 /tmp/desk.png --out /tmp/p.jpg >/dev/null &&
    echo "@@PIC $1.jpg $(base64 -i /tmp/p.jpg | tr -d '\n')" && cp /tmp/desk.png "$OUT/$1.png"
}
opened() { lit; case "$LIT" in *:2007*|*:2853*) return 0 ;; esac; return 1; }

unfold() {
  local x hub p before=$LIT n line what
  x=$(xcode-select -p)
  echo "::group::도구에 있는 명령"
  xcrun simctl help 2>&1 | grep -iE 'fold|hinge|pose|posture|display|resize' ; xcrun simctl help ui 2>&1 | tail -40
  limit 30 xcrun devicectl help device 2>&1 | head -60
  for n in appResize resize orientation pose; do echo "== $n"; limit 30 xcrun devicectl help device $n 2>&1 | head -40; done
  echo "::endgroup::"
  # 다른 Xcode 의 옛 Device Hub 에는 펼치는 단추가 없다고 한다. 지금 고른 Xcode 안에서만 찾는다
  hub=$(find "${x%/Contents/Developer}" -maxdepth 6 -name "*.app" -not -path "*/Platforms/*" 2>/dev/null | grep -iE '/(device ?hub|simulator)\.app$' | sort | head -1)
  echo "앱: ${hub:-없음}"
  [ -n "$hub" ] || { find "${x%/Contents/Developer}" -maxdepth 6 -name "*.app" 2>/dev/null | head -20; return 1; }
  open "$hub"; sleep 20; desk hub0
  p=$(basename "$hub" .app)
  cat >/tmp/list.scpt <<A
tell application "System Events" to tell process "$p"
  set frontmost to true
  set out to ""
  repeat with b in menu bar items of menu bar 1
    try
      repeat with m in menu items of menu 1 of b
        try
          set out to out & "menu|" & (name of b) & "|" & (name of m) & linefeed
        end try
      end repeat
    end try
  end repeat
  repeat with w from 1 to count of windows
    set all to entire contents of window w
    repeat with i from 1 to count of all
      try
        set e to item i of all
        set out to out & "item|" & w & "|" & i & "|" & (class of e as text) & "|" & (description of e) & "|" & (name of e) & "|" & (help of e) & linefeed
      end try
    end repeat
  end repeat
  return out
end tell
A
  limit 120 osascript /tmp/list.scpt >/tmp/list.txt 2>&1
  echo "::group::$p 에 있는 단추"; cut -c1-200 /tmp/list.txt | head -250; echo "::endgroup::"
  grep -iE 'fold|unfold|hinge|pose|open device|close device|\|open\||\|open$|\|close\|' /tmp/list.txt | head -8 >/tmp/try.txt
  while IFS= read -r line <&3; do
    echo "눌러 본다: $line"
    IFS='|' read -r what a b _ <<<"$line"
    if [ "$what" = menu ]; then
      limit 20 osascript -e "tell application \"System Events\" to tell process \"$p\" to click menu item \"$b\" of menu 1 of menu bar item \"$a\" of menu bar 1" 2>&1 | cut -c1-200
    else
      limit 60 osascript -e "tell application \"System Events\" to tell process \"$p\" to click item $b of (entire contents of window $a)" 2>&1 | cut -c1-200
    fi
    sleep 6
    if opened; then desk hub1; return 0; fi
  done 3</tmp/try.txt
  desk hub1
  LIT=$before
  return 1
}
