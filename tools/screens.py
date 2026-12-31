# -*- coding: utf-8 -*-
"""가상 폰에서 앱을 눌러 보며 화면을 찍는다. GitHub Actions(screens.yml)에서만 돌린다.

  python3 tools/screens.py app.apk shots [sturdy | polish | spot | practice | motion | feel | pairs | safe | half]

sturdy 를 붙이면 화면 훑기 대신 막히고 끊기는 때(권한 거절, 다른 앱이 카메라를 가져감, 찍자마자 홈, 저장 공간 없음)만 본다.
polish 를 붙이면 바뀐 밝기 표시, 남는 색온도 느낌, 내 필터 되돌리기만 본다.
spot 을 붙이면 주인공 살리기의 두 분위기만 본다.
motion 을 붙이면 움직임을 녹화해 장면을 이어 붙인 그림(film_이름.jpg)으로 남긴다.
practice 를 붙이면 사람 사진으로 하는 주인공 살리기와 사진으로 연습하기만 본다.
safe 를 붙이면 찍은 것이 깨지거나 사라지는 때(자리가 모자람, 색 입히다 꺼짐, 영상 만들다 바로 가기)만 본다.
글자나 설명(contentDescription)으로 버튼을 찾아 누른다. 못 찾으면 적어 두고 다음으로 넘어간다.
결과: shots/NN_이름.jpg, shots/report.txt (누른 것, 못 찾은 것, 앱이 꺼진 기록)
"""
import math
import os
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.personal.photocoach"
apk, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
for f in os.listdir(out):
    p = os.path.join(out, f)
    shutil.rmtree(p) if os.path.isdir(p) else os.remove(p)
report = []
count = 0


def log(s):
    print(s, flush=True)
    report.append(s)


def adb(*a, raw=False, timeout=60):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return b"" if raw else ""
    return r.stdout if raw else r.stdout.decode("utf-8", "replace")


def nodes():
    """화면에 있는 것: (글자, 설명, 가운데 x, y)"""
    for _ in range(3):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        text = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            root = ET.fromstring(text[text.index("<?xml"):])
        except (ValueError, ET.ParseError):
            time.sleep(1)
            continue
        got = []
        for n in root.iter("node"):
            b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]
            if len(b) == 4 and b[2] > b[0] and b[3] > b[1]:
                # 줄 끝 낱말을 붙이려고 넣은 붙임 빈칸(keepLastWords)은 보통 빈칸으로 본다
                got.append((n.get("text", "").replace("\u00a0", " "), n.get("content-desc", ""), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
        return got
    return []


def find(label, exact=False, last=False):
    """[last] 는 시트처럼 위에 겹친 것을 찾을 때. 밑에 깔린 화면의 같은 글자가 먼저 나온다"""
    got = nodes()
    for t, d, x, y in reversed(got) if last else got:
        if any((s == label) if exact else (label in s) for s in (t, d) if s):
            return x, y
    return None


def tap(label, exact=False, wait=1.5, tries=2, last=False):
    for _ in range(tries):
        at = find(label, exact, last)
        if at:
            adb("shell", "input", "tap", str(at[0]), str(at[1]))
            log("누름: " + label)
            time.sleep(wait)
            return True
        time.sleep(1.5)
    log("못 찾음: " + label)
    return False


def reach(label, wait=2):
    """가로로 든 시트에서 아래에 가려진 버튼까지 밀어서 누른다 (왼쪽으로 든 화면은 오른쪽으로 밀면 내려간다)"""
    for _ in range(4):
        at = find(label, exact=True, last=True)
        # 시트 끝에 반쯤 걸린 버튼은 가운데가 바깥으로 밀려, 누르면 시트만 닫힌다. 조금 더 밀어 다 보일 때 누른다
        if at and at[0] >= 60:
            return tap(label, exact=True, wait=wait, last=True)
        adb("shell", "input", "swipe", "140", "1180", "520", "1180", "500")
        time.sleep(1.5)
    log("못 찾음: " + label)
    return False


def shot(name):
    global count
    count += 1
    path = os.path.join(out, "%02d_%s" % (count, name))
    png = adb("exec-out", "screencap", "-p", raw=True)
    with open(path + ".png", "wb") as f:
        f.write(png)
    # 저장소가 무거워지지 않게 줄인다. 도구가 없으면 PNG 그대로
    try:
        from PIL import Image
        im = Image.open(path + ".png").convert("RGB")
        im.resize((540, im.height * 540 // im.width)).save(path + ".jpg", quality=82)
        os.remove(path + ".png")
    except Exception as e:
        log("줄이지 못함: " + repr(e))
    log("찍음: " + name)
    # 화면 읽기가 보는 것도 남긴다. tools/names.py 가 이름 없는 버튼과 상태를 말하지 않는 것을 찾는다.
    # 짧은 순간을 보는 갈래에서는 시간을 끌지 않게 뺀다
    if not {"motion", "feel", "micro"} & set(sys.argv[3:]):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        tree = adb("exec-out", "cat", "/sdcard/ui.xml", raw=True)
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        if tree.startswith(b"<?xml"):
            os.makedirs(os.path.join(out, "trees"), exist_ok=True)
            with open(os.path.join(out, "trees", "%02d_%s.xml" % (count, name)), "wb") as f:
                f.write(tree)
        else:
            log("화면 나무를 못 읽음: " + name)
    if not adb("shell", "pidof", APP).strip():
        log("!! 앱이 꺼져 있음 (" + name + ")")


def until(*labels, seconds=60):
    """그 가운데 하나가 보일 때까지. 가상 폰은 느려서 정해진 시간만 기다리면 놓친다"""
    end = time.time() + seconds
    while time.time() < end:
        got = nodes()
        for s in labels:
            if any(s in t or s in d for t, d, _, _ in got):
                return s
        time.sleep(1)
    log("안 나옴: " + ", ".join(labels))
    return None


def swipe_up():
    adb("shell", "input", "swipe", "360", "1100", "360", "450", "500")
    time.sleep(1)


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(1.5)


def launch():
    adb("shell", "am", "start", "-W", "-n", APP + "/.MainActivity")
    time.sleep(5)


def look_back(name):
    """한 장 찍고 돌아보기를 누른다 (개발용 판은 알림이 오래 떠 있다)"""
    tap("사진 찍기", exact=True, wait=2)
    if until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=12):
        if not find("크게 보기", exact=True):
            # 화면을 읽는 사이 알림이 사라지면 눌러도 빈 곳이다. 아래 작은 사진으로 연다
            log("돌아보기가 안 열림. 마지막 사진으로 연다")
            tap("마지막에 찍은 사진 열기", exact=True, wait=8)
        shot(name)
        if name == "look_back" and tap("주인공 살리기", exact=True, wait=6):
            until("새 사진으로 저장", seconds=60)
            shot("spotlight")
            if tap("영화처럼", exact=True, wait=2):
                shot("spotlight_film")
                seen("색을 조금 덜고", "영화처럼 설명")
            tap("원본 보기", exact=True)
            shot("spotlight_before")
            tap("새 사진으로 저장", exact=True, wait=3)
            until("새 사진으로 저장했어요", "저장하지 못했어요", seconds=90)
            shot("spotlight_saved")
            time.sleep(3)
        else:
            tap("닫기", exact=True)
    else:
        shot(name + "_missed")


def series(name="series"):
    """돌아보기에서 자리를 바꿔 세 장 더 찍고 견준다"""
    tap("사진 찍기", exact=True, wait=2)
    if not (until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=8) and reach("자리 바꿔 찍기", wait=3)):
        shot(name + "_missed")
        back()
        return
    shot(name + "_1")
    for s in ("가운데 2번째", "가운데 3번째", "네 장을 비교"):
        tap("사진 찍기", exact=True, wait=2)
        until(s, seconds=60)
    time.sleep(6)
    shot(name + "_four")
    reach("옆으로 돌아")
    shot(name + "_liked")
    # 가로에서는 아래로 밀어 두어서 닫기가 안 보인다. 시트가 남으면 다음 단계가 뒤쪽 버튼 대신 시트만 닫는다
    if not tap("닫기", exact=True, last=True):
        back()


def series_back():
    """자리 바꿔 찍는 가운데 뒤로 가기: 앱은 그대로이고 찍던 것만 그만둬야 한다"""
    tap("사진 찍기", exact=True, wait=2)
    if not (until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=8) and reach("자리 바꿔 찍기", wait=3)):
        shot("series_back_missed")
        back()
        return
    tap("사진 찍기", exact=True, wait=2)
    until("가운데 2번째", seconds=60)
    back()
    shot("series_back")
    # 저장하는 도중에 누른 뒤로 가기
    tap("사진 찍기", exact=True, wait=0)
    back()
    shot("save_back")
    until("돌아보기", "사진 보기", seconds=60)
    shot("save_back_after")


def photos():
    return len([n for n in adb("shell", "ls", "/sdcard/Pictures/PhotoCoach").split() if n.endswith(".jpg")])


def quick_switch():
    """찍자마자 다른 모드를 눌러도 그 사진이 남아야 한다. 화면만 보면 모르니 파일 수를 센다"""
    shutter, night = find("사진 찍기", exact=True), find("야간", exact=True)
    if not (shutter and night):
        log("못 찾음: 찍자마자 모드 바꾸기")
        return
    before = photos()
    adb("shell", "input tap %d %d; input tap %d %d" % (*shutter, *night))
    shot("switch_now")
    time.sleep(15)
    log("찍자마자 야간: 늘어난 사진 %d장" % (photos() - before))
    shot("switch_after")
    tap("사진", exact=True, wait=5)


def cut_off(name, *keys):
    """찍자마자 화면을 떠나도 그 사진이 남아야 한다"""
    at = find("사진 찍기", exact=True)
    if not at:
        log("못 찾음: " + name)
        return
    before = photos()
    adb("shell", "input tap %d %d; " % at + "; ".join("input keyevent " + k for k in keys))
    time.sleep(14)
    adb("shell", "input", "keyevent", "WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    launch()
    log("%s: 늘어난 사진 %d장" % (name, photos() - before))
    shot(name)
    until("좋아요", "1분간 숨기기", "카메라를 열지 못했어요", "다시 시도", seconds=30)


def clip(name, n):
    """2초 찍고 몇 초 만에 컷이 되는지 잰다. 안 되면 녹화 쪽 기록을 남긴다"""
    for tag in ("Recorder", "VideoCapture", "VideoEncoder", "AudioEncoder", "AudioSource", "CameraStateMachine"):
        adb("shell", "setprop", "log.tag." + tag, "VERBOSE")
    adb("logcat", "-c")
    t = time.time()
    tap("2초 찍기", exact=True, wait=0)
    got = until("%d컷" % n, "움직이지 않아요", "끊겨서", "준비하고", "카메라가 멈췄어요", seconds=40)
    log("%s: %s, %.0f초" % (name, got, time.time() - t))
    if got != "%d컷" % n:
        rows = adb("logcat", "-d", "-v", "time").splitlines()
        keep = [r for r in rows if any(k in r for k in ("New public camera state", "Recorder internal state", "W/Recorder", "E/Recorder", "Finalize", "E/VideoEncoder"))]
        log("\n".join("    " + r[:220] for r in keep[:60]))


def camera_uid(state):
    """카메라 서비스에게 이 앱을 막으라고 한다. 다른 앱에게 카메라를 빼앗긴 것과 같은 길이다"""
    log("카메라 " + state + ": " + adb("shell", "cmd", "media.camera", *state.split()).strip())


def sturdy():
    """막히고 끊기는 때"""
    # 권한을 거절했다가 나중에 허용
    adb("shell", "pm", "revoke", APP, "android.permission.CAMERA")
    launch()
    shot("no_permission")
    if tap("카메라 허용하기", exact=True, wait=3):
        shot("permission_ask")
        if tap("Don’t allow", wait=2) or tap("Don't allow", wait=2):
            shot("permission_denied")
        adb("shell", "input", "keyevent", "HOME")
        adb("shell", "pm", "grant", APP, "android.permission.CAMERA")
        launch()
        until("좋아요", "1분간 숨기기", seconds=40)
        shot("permission_later")

    for i in range(3):
        cut_off("home_%d" % (i + 1), "HOME")
    cut_off("sleep", "SLEEP")
    cut_off("call_like_recents", "APP_SWITCH")

    # 다른 앱이 카메라를 가져감
    camera_uid("set-uid-state " + APP + " idle")
    log("막힘 안내: " + str(until("다시 시도", seconds=30)))
    shot("blocked")
    before = photos()
    tap("사진 찍기", exact=True, wait=4)
    shot("blocked_shutter")
    log("막힌 채 찍음: 늘어난 사진 %d장" % (photos() - before))
    camera_uid("reset-uid-state " + APP)
    time.sleep(12)
    shot("unblocked")
    if find("다시 시도", exact=True):
        tap("다시 시도", exact=True, wait=6)
        shot("unblocked_retry")
    tap("사진 찍기", exact=True, wait=12)
    log("풀린 뒤 찍음: 늘어난 사진 %d장" % (photos() - before))
    shot("unblocked_photo")

    # 글자 크기가 바뀌거나 자판(블루투스 리모컨)이 붙어도 찍던 사진이 남나
    at = find("사진 찍기", exact=True)
    before = photos()
    if at:
        adb("shell", "input tap %d %d; settings put system font_scale 1.15" % at)
        time.sleep(12)
        log("찍자마자 글자 크기: 늘어난 사진 %d장" % (photos() - before))
        adb("shell", "settings", "put", "system", "font_scale", "1.0")
        time.sleep(4)
        shot("font_change")

    # 한참 나갔다 돌아왔을 때 멀쩡한 카메라를 멈췄다고 하지 않는지
    for away in (5, 14):
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(away)
        adb("shell", "am", "start", "-W", "-n", APP + "/.MainActivity")
        log("%d초 나갔다 옴, 헛알림: %s" % (away, until("카메라가 멈췄어요", "다시 시도", seconds=9)))

    # 2초 영상에서 막힘. 먼저 막히지 않은 채로 한 컷을 찍어 견준다
    if tap("2초 영상", wait=6):
        clip("영상 막히기 전", 1)
        camera_uid("set-uid-state " + APP + " idle")
        time.sleep(3)
        tap("2초 찍기", exact=True, wait=2)
        shot("vlog_blocked")
        log("영상 막힘 안내: " + str(until("막고 있어요", "카메라가 멈췄어요", "움직이지 않아요", "끊겨서", "준비하고", seconds=25)))
        shot("vlog_blocked_after")
        camera_uid("reset-uid-state " + APP)
        until("다시 시도", seconds=12)
        if find("다시 시도", exact=True):
            tap("다시 시도", exact=True, wait=8)
        shot("vlog_retry")
        clip("영상 풀린 뒤", 2)
        shot("vlog_unblocked")
        clip("영상 한 번 더", 3)
        shot("vlog_third")
        tap("2초 찍기", exact=True, wait=0)
        adb("shell", "input", "keyevent", "HOME")
        time.sleep(3)
        launch()
        shot("vlog_home")
        tap("사진으로", wait=5)

    # 저장 공간이 거의 없을 때. 색감을 입혀 두 번 저장하는 길로
    if tap("색감 고르기", wait=4) and tap("안개 낀 산", wait=4):
        tap("닫기", exact=True, wait=3)
    for keep in (6, 1):
        adb("shell", "rm", "-f", "/data/local/tmp/fill")
        time.sleep(3)
        free = adb("shell", "df", "-k", "/data").split("\n")
        left = int(free[1].split()[3]) if len(free) > 1 else 0
        log("남은 자리 %d MB" % (left // 1024))
        size = left - keep * 1024
        adb("shell", "fallocate", "-l", str(size) + "K", "/data/local/tmp/fill", timeout=120)
        log("채운 뒤: " + adb("shell", "df", "-k", "/data").split("\n")[1])
        before = photos()
        tap("사진 찍기", exact=True, wait=3)
        until("저장 공간", "저장했어요", "저장하지 못했어요", "찍지 못했어요", seconds=50)
        shot("full_%dmb" % keep)
        log("자리 %dMB: 늘어난 사진 %d장" % (keep, photos() - before))
    adb("shell", "rm", "-f", "/data/local/tmp/fill")
    time.sleep(3)
    tap("사진 찍기", exact=True, wait=15)
    shot("full_after")


def seen(label, name=None):
    """화면에 그 글자가 있는지 적는다. 있으면 그 글을 돌려준다"""
    got = next((s for t, d, _, _ in nodes() for s in (t, d) if label in s), None)
    log(("보임: " if got else "안 보임: ") + (name or label) + (" = " + got if got else ""))
    return got


def slide(label, part):
    """설명이 label 인 막대를 왼쪽 끝 0, 오른쪽 끝 1 로 보고 part 자리를 누른다 (막대는 화면 가운데에 있다)"""
    at = find(label, exact=True, last=True)
    if not at:
        log("못 찾음: 막대 " + label)
        return False
    adb("shell", "input", "tap", str(int(at[0] + (part - 0.5) * 520)), str(at[1]))
    log("막대: %s %.2f" % (label, part))
    time.sleep(2)
    return True


def brighten():
    """심화 화면의 용어 카드에서 밝기를 올리고 간단 화면으로 간다 (중간에서 시작해 간단에서 끝난다)"""
    tap("화면 단계", wait=3)
    if tap("밝기", exact=True, wait=3):
        at = find("밝게", exact=True, last=True)
        if at:
            adb("shell", "input", "tap", str(at[0] - 90), str(at[1] - 55))
            time.sleep(2)
        seen("밝기 +", "카드의 밝기")
        back()
    tap("화면 단계", wait=3)


def style(name):
    if tap("설정", exact=True, wait=3):
        for _ in range(6):
            if tap(name, exact=True, wait=1, tries=1):
                break
            swipe_up()
        back()
        time.sleep(4)


def level(name):
    """화면 단계를 그것이 될 때까지 넘긴다"""
    for _ in range(4):
        if find("화면 단계 " + name):
            return
        tap("화면 단계", wait=3)
    log("못 바꿈: 화면 단계 " + name)


def sample_photo():
    """ISO 100, 1/200초, 밝기 +1 이 적힌 사진을 갤러리에 넣는다"""
    from PIL import Image
    from PIL.TiffImagePlugin import IFDRational
    e = Image.Exif()
    e[0x0110] = "Sample"
    e[0x8769] = {0x829A: IFDRational(1, 200), 0x8827: 100, 0x9204: IFDRational(1, 1)}
    Image.new("RGB", (1200, 1600), (120, 150, 180)).save("/tmp/sample.jpg", exif=e)
    adb("push", "/tmp/sample.jpg", "/sdcard/Pictures/sample.jpg")
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    time.sleep(3)


def polish():
    """12-25 더한 것: 바뀐 밝기 표시, 껐다 켜도 남고 영상에도 입히는 색온도 느낌, 내 필터 되돌리기"""
    chip = "누르면 0으로 돌아가요"
    log("== 바뀐 밝기 표시 ==")
    seen(chip, "처음 (없어야 함)")
    brighten()
    seen(chip, "간단 화면")
    shot("ev_simple")
    time.sleep(6)
    shot("ev_simple_later")
    hold("left")
    shot("ev_simple_land")
    hold("up")
    tap("화면 단계", wait=3)
    seen(chip, "중간 화면")
    shot("ev_middle")
    if tap(chip, wait=1):
        shot("ev_reset")
        seen(chip, "누른 뒤 (없어야 함)")
        if tap("되돌리기", exact=True, wait=2):
            seen(chip, "되돌린 뒤")
    for name, file in (("틀 있는 화면", "ev_framed"), ("필름 카메라", "ev_film")):
        style(name)
        brighten()
        seen(chip, name)
        time.sleep(5)
        shot(file)
        tap("화면 단계", wait=3)
        shot(file + "_middle")
    style("열린 화면")

    log("== 프로 값 되돌리기 ==")
    # 가상 폰은 ISO 를 직접 못 바꿔서 색온도로 본다. 가상 폰 사진에는 옮길 값이 없어 밝기 +1 이 적힌 사진을 넣는다
    sample_photo()
    level("심화")
    if tap("프로 모드", exact=True, wait=6) and tap("색온도 ", wait=2) and tap("그늘", exact=True, wait=2):
        seen("색온도 ", "정한 색온도")
        shot("pro_before")
        tap("색감 고르기", wait=4)
        tap("추천", wait=2)
        if tap("이 사진처럼 찍기", wait=4) and tap("Photo taken", wait=4):
            shot("pro_recipe")
            if tap("느낌 맞추기", wait=6):
                shot("pro_followed")
                tap("되돌리기", exact=True, wait=8)
                seen("색온도 ", "되돌린 색온도")
                shot("pro_restored")
            else:
                back()
    level("중간")

    log("== 색온도 느낌 ==")
    warm = "색온도 느낌 따뜻하게"
    tap("색감 고르기", wait=4)
    until("시대", seconds=20)
    time.sleep(5)
    if tap("안개 낀 산", wait=4):
        slide("색온도 느낌", 0.9)
        seen(warm, "고른 뒤")
        shot("warm_look")
    adb("shell", "am", "force-stop", APP)
    launch()
    shot("warm_again")
    tap("색감 고르기", wait=5)
    seen(warm, "껐다 켠 뒤")
    shot("warm_again_sheet")
    # 색감을 다시 누르면 색감만 빠지고 색온도는 남는다. 그때도 막대가 보여야 한다
    tap("안개 낀 산", wait=4)
    seen(warm, "색감을 뺀 뒤")
    shot("warm_only")
    tap("닫기", exact=True, wait=3)
    seen("지금 색을 바꿔 두었어요")
    shot("warm_only_camera")
    if tap("2초 영상", wait=6):
        shot("warm_vlog")
        tap("2초 찍기", wait=1)
        until("1컷", seconds=40)
        if tap("영상 설정", exact=True, wait=3):
            seen("입히기")
            shot("warm_vlog_options")
            tap("닫기", exact=True, wait=2)
        if tap("잇기", exact=True, wait=3):
            until("영상 보기", "만들지 못했어요", seconds=240)
            shot("warm_vlog_done")
            movie("warm")
        tap("사진으로", wait=5)
    tap("색감 고르기", wait=4)
    slide("색온도 느낌", 0.5)
    seen("색온도 느낌 그대로", "막대를 가운데에 놓은 뒤")
    shot("warm_zero")
    tap("닫기", exact=True, wait=3)
    seen("지금 색을 바꿔 두었어요", "가운데로 돌린 뒤 (없어야 함)")

    log("== 내 필터 되돌리기 ==")
    tap("색감 고르기", wait=4)
    if tap("색 만들기", exact=True, wait=3):
        slide("밝기", 0.8)
        tap("저장", exact=True, wait=2)
        saved = seen("내 필터 1")
        shot("filter_saved")
        if saved and tap("지우기", exact=True, wait=2):
            shot("filter_deleted")
            if tap("되돌리기", exact=True, wait=2, last=True):
                shot("filter_back")
                seen("지우기", "되돌린 필터")
        tap("완료", exact=True, wait=3)
    adb("shell", "am", "force-stop", APP)
    launch()
    tap("색감 고르기", wait=4)
    if tap("만든 색 고치기", exact=True, wait=3):
        tap("내 필터", exact=True, wait=2)
        seen("내 필터 1", "껐다 켠 뒤")
        shot("filter_after_restart")
        tap("원래대로", exact=True, wait=2)
        tap("완료", exact=True, wait=2)


def spot():
    """12-26 더한 것: 주인공 살리기의 공연처럼과 영화처럼, 껐다 켜도 남는 고른 분위기"""
    log("== 주인공 살리기 ==")
    look_back("look_back")
    adb("shell", "am", "force-stop", APP)
    launch()
    tap("사진 찍기", exact=True, wait=2)
    if until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=12) and tap("주인공 살리기", exact=True, wait=6):
        until("새 사진으로 저장", seconds=60)
        seen("주인공 쪽은 밝게", "껐다 켠 뒤에도 영화처럼")
        shot("spot_again")
        slide("주인공 살리기 세기", 1.0)
        shot("spot_full")
        tap("공연처럼", exact=True, wait=2)
        seen("어둡고 차갑게", "공연처럼 설명")
        shot("spot_stage")
        hold("left")
        shot("spot_land")
        hold("up")
        tap("닫기", exact=True)


def looks():
    """12-28 더한 것: 색감 즐겨찾기, 색감마다 기억하는 세기, 찍은 사진에 색감 입히기, 처음 고른 모드의 설명"""
    log("== 색감 ==")
    # 알갱이가 움직이는 색감을 고르면 화면 읽기가 멈춘다. 알갱이 없는 것으로 본다
    a, b = "2026 안개 낀 산", "1998 후지 슈퍼리아"
    tap("색감 고르기", wait=3)
    shot("looks")
    tap(a, exact=True, wait=3)
    slide("색감 세기", 0.5)
    seen("세기 5", "반으로 내린 세기")
    tap("피부색 지키기", wait=2)
    shot("looks_skin")
    tap("즐겨찾기에 넣기", exact=True, wait=2)
    seen("즐겨찾기에서 빼기")
    shot("looks_favorite")
    # 추천에는 알갱이 없는 색감이 하나뿐이다. 시대 묶음의 이웃을 고른다
    tap("시대", exact=True, wait=3)
    tap("2026 도시의 초록", exact=True, wait=3)
    seen("세기 100%", "만지지 않은 색감의 세기")
    shot("looks_era")
    tap(a, exact=True, wait=3)
    seen("세기 5", "다시 고른 색감의 세기")
    tap("즐겨찾기", exact=True, wait=3)
    shot("looks_shelf")
    tap("원래대로", exact=True, wait=2)
    tap("닫기", exact=True, wait=2)

    # 화면을 보며 고르는 띠: 넘기고, 밀고, 떠 있는 채로 찍는다
    tap("색감 고르기", wait=3)
    if tap("화면 보며 고르기", exact=True, wait=3):
        shot("strip")
        if not find(a, exact=True):
            log("띠에서 즐겨찾기가 맨 앞이 아님")
        tap(a, exact=True, wait=3)
        shot("strip_on")
        adb("shell", "input", "swipe", "560", "700", "160", "700", "250")
        time.sleep(3)
        seen("색감 고르기. 지금", "민 뒤의 색감")
        shot("strip_swiped")
        hold("left")
        shot("strip_land")
        hold("up")
        tap("사진 찍기", exact=True, wait=2)
        until("돌아보기", "열어 보기", "알림", seconds=60)
        shot("strip_shot")
        # 원래 색 칸은 왼쪽으로 밀려나 있을 수 있다. 화면을 밀어 돌아간다
        for _ in range(4):
            adb("shell", "input", "swipe", "160", "700", "560", "700", "250")
            time.sleep(2)
        shot("strip_none")
        tap("닫기", exact=True, wait=2)
        seen("인물", "띠를 닫은 뒤의 모드 띠")

    def dress(name):
        tap("사진 찍기", exact=True, wait=2)
        if not (until("돌아보기", seconds=25) and tap("돌아보기", exact=True, wait=12)):
            # 석 장, 여섯 장째에는 다른 안내가 나온다. 아래 작은 사진으로 연다
            if not tap("마지막에 찍은 사진 열기", exact=True, wait=10):
                return False
        shot(name + "_review")
        # 가로로 든 돌아보기에서는 아래로 밀어야 버튼이 나온다
        return reach("색감 바꾸기", wait=6) if name.endswith("_land") else tap("색감 바꾸기", exact=True, wait=6)

    if dress("recolor"):
        shot("recolor_open")
        tap(a, exact=True, wait=3, last=True)
        seen("세기 5", "즐겨찾기에서 고른 색감의 세기")
        shot("recolor_on")
        tap("추천", exact=True, wait=2, last=True)
        tap(b, exact=True, wait=3, last=True)
        slide("색온도 느낌", 0.9)
        shot("recolor_warm")
        tap("원본 보기", exact=True, wait=2, last=True)
        shot("recolor_before")
        tap("새 사진으로 저장", exact=True, wait=3, last=True)
        until("새 사진으로 저장했어요", "저장하지 못했어요", seconds=90)
        shot("recolor_saved")
        if tap("사진 보기", exact=True, wait=8):
            shot("recolor_photo")
            back()
            time.sleep(3)
    # 사람 사진에서 피부색 지키기를 켜고 끈 모습. 카메라에서 켜 두었으니 켜진 채로 열려야 한다
    if dress("recolor_person") and person("mother"):
        shot("person_open")
        tap("시대", exact=True, wait=15, last=True)
        shot("person_shelf")
        tap("즐겨찾기", exact=True, wait=4, last=True)
        tap(a, exact=True, wait=3, last=True)
        slide("색감 세기", 0.97)
        shot("person_skin_on")
        tap("피부색 지키기", exact=True, wait=4, last=True)
        shot("person_skin_off")
        shut()
        time.sleep(3)
    hold("left")
    if dress("recolor_land"):
        shot("recolor_land")
        tap("추천", exact=True, wait=8, last=True)
        shot("recolor_land_pick")
    shut()
    hold("up")
    tap("색감 고르기", wait=3)
    tap("추천", wait=2)
    if tap("찍은 사진에 입히기", exact=True, wait=5):
        if tap("Photo taken", wait=6):
            seen("이미 고친 사진", "고친 사진을 골랐을 때의 말")
            shot("recolor_edited")
        shut()
    for m in ("야간", "HDR", "야간"):
        tap(m, exact=True, wait=3)
        seen(m + ": ", m + " 설명")
        shot("mode_" + m)
        time.sleep(40)


def extras():
    """12-28 더한 것: 컷 순서 바꾸기, 타이머로 세 장"""
    log("== 컷 순서, 타이머 세 장 ==")
    if tap("2초 영상", wait=6):
        for i in range(3):
            tap("2초 찍기", wait=1)
            until("%d컷" % (i + 1), seconds=40)
            time.sleep(61 if i < 2 else 1)
        shot("clips_shot")
        if tap("영상 설정", exact=True, wait=4):
            tap("잔잔하게", exact=True, wait=3, last=True)
            shot("music_on")
            tap("닫기", exact=True, wait=3)
        if tap("잇기", exact=True, wait=3):
            until("영상 보기", "만들지 못했어요", seconds=240)
            shot("music_done")
            movie("music")
        if tap("에 찍은 컷", wait=3, last=True):
            shot("clip_last")
            tap("앞으로", exact=True, wait=3)
            shot("clip_middle")
            tap("앞으로", exact=True, wait=3)
            shot("clip_first")
        tap("사진으로", exact=True, wait=6)
    if tap("설정", exact=True, wait=4):
        for _ in range(8):
            if find("타이머로 세 장 찍기", exact=True):
                break
            swipe_up()
        shot("timer_setting")
        tap("타이머로 세 장 찍기", exact=True, wait=2)
        back()
        time.sleep(5)
    before = photos()
    tap("타이머 꺼짐", exact=True, wait=2)
    tap("사진 찍기", exact=True, wait=20)
    log("타이머 세 장: 늘어난 사진 %d장" % (photos() - before))
    shot("timer_three")
    # 세 장을 다 찍기 전에 셔터를 누르면 멈춘다
    before = photos()
    p = find("사진 찍기", exact=True)
    adb("shell", "input", "tap", str(p[0]), str(p[1]))
    time.sleep(4.3)
    adb("shell", "input", "tap", str(p[0]), str(p[1]))
    time.sleep(12)
    log("도중에 멈춤: 늘어난 사진 %d장" % (photos() - before))
    tap("타이머 3초", wait=2)


def lean(deg):
    """폰을 세로로 든 채 deg 도 기울인다 (+ 면 반시계 쪽)"""
    r = math.radians(deg)
    adb("emu", "sensor", "set", "acceleration", "%.3f:%.3f:0" % (9.8 * math.sin(r), 9.8 * math.cos(r)))
    time.sleep(4)


def cutting():
    """12-28 더한 것: 기운 채 찍은 사진을 바로 세우기, 다른 사진을 저절로 맞추고 자르기"""
    log("== 수평과 자르기 ==")
    lean(5)
    shot("cut_lean")
    if snap() and shot("cut_review") is None and tap("바로 세우기", exact=True, wait=8, last=True):
        seen("찍을 때 폰이 기운", "센서로 세웠을 때의 말")
        shot("cut_sensor")
        tap("원본 보기", exact=True, wait=2, last=True)
        shot("cut_before")
        tap("저절로 맞추기", exact=True, wait=4, last=True)
        shot("cut_auto")
        tap("1:1", exact=True, wait=3, last=True)
        adb("shell", "input", "swipe", "360", "500", "520", "500", "400")
        time.sleep(2)
        shot("cut_square")
        tap("새 사진으로 저장", exact=True, wait=3, last=True)
        until("새 사진으로 저장했어요", "저장하지 못했어요", seconds=90)
        shot("cut_saved")
        if tap("사진 보기", exact=True, wait=8):
            shot("cut_photo")
            back()
            time.sleep(3)
    hold("up")
    if snap() and shot("cut_level_review") is None and tap("자르기", exact=True, wait=6, last=True):
        shot("cut_level")
        if person("mother", ready="새 사진으로 저장"):
            tap("저절로 맞추기", exact=True, wait=4, last=True)
            shot("cut_other")
        slide("사진 기울기", 0.8)
        shot("cut_slide")
        # 맞추던 채로 폰을 눕혀도 기울기가 남아 있어야 한다
        hold("left")
        time.sleep(3)
        seen("오른쪽으로", "눕힌 뒤에도 남은 기울기")
        shot("cut_turned")
        hold("up")
        time.sleep(3)
        seen("오른쪽으로", "다시 세운 뒤의 기울기")
        shut()
    hold("left")
    if snap() and tap("자르기", exact=True, wait=6, last=True):
        shot("cut_land")
        shut()
    hold("up")


def ring(x, y, r, a=0, b=360):
    """손가락으로 둥글게 긋는다"""
    at = [(int(x + r * math.cos(math.radians(d))), int(y + r * math.sin(math.radians(d)))) for d in range(a, b + 1, 20)]
    say = ["DOWN"] + ["MOVE"] * (len(at) - 1)
    adb("shell", "; ".join("input motionevent %s %d %d" % (s, p[0], p[1]) for s, p in zip(say, at)) + "; input motionevent UP %d %d" % at[-1])
    time.sleep(1)


def drawing():
    """12-31 더한 것: 사진에서 선을 찾아 그리고, 손으로 더 그리고, 지우고, 되돌리고, 저장하기"""
    log("== 선 그림 ==")
    if not (snap() and shot("line_review") is None and tap("선 그림", exact=True, wait=2, last=True)):
        return
    shot("line_opening")
    until("손가락으로 더 그리거나", "직접 그려 보세요", seconds=90)
    time.sleep(3)
    shot("line_found")
    for name in ("stranger", "food"):
        if person(name):
            until("손가락으로 더 그리거나", "직접 그려 보세요", seconds=90)
            time.sleep(3)
            shot("line_" + name)
    x, y = find("그릴 사진") or (360, 700)
    tap("분홍 펜", exact=True, last=True)
    shot("line_pen")
    ring(x + 60, y - 60, 40)
    tap("파란 펜", exact=True, last=True)
    slide("선 굵기", 0.8)
    ring(x - 60, y + 40, 30, 0, 180)
    shot("line_drawn")
    tap("종이에", exact=True, last=True, wait=2)
    shot("line_paper")
    tap("지우개", exact=True, last=True)
    adb("shell", "input", "swipe", str(x - 120), str(y), str(x + 120), str(y), "600")
    time.sleep(1)
    shot("line_erased")
    tap("되돌리기", exact=True, last=True)
    shot("line_undone")
    # 폰을 눕혔다 세워도 그림이 남아 있어야 한다
    hold("left")
    time.sleep(3)
    shot("line_turned")
    hold("up")
    time.sleep(3)
    tap("새 사진으로 저장", exact=True, wait=3, last=True)
    until("새 사진으로 저장했어요", "저장하지 못했어요", seconds=90)
    shot("line_saved")
    if tap("사진 보기", exact=True, wait=8):
        shot("line_photo")
        back()
        time.sleep(3)
    # 찍은 사진에서 열고 닫았다가 다시 열기
    if snap() and tap("선 그림", exact=True, wait=2, last=True):
        until("손가락으로 더 그리거나", "직접 그려 보세요", seconds=90)
        time.sleep(3)
        x, y = find("그릴 사진") or (360, 700)
        ring(x, y, 50)
        # 돌아보기로 돌아왔다가 같은 사진을 다시 연다. 그리던 것이 남아 있어야 한다
        back()
        time.sleep(4)
        if tap("선 그림", exact=True, wait=3, last=True):
            time.sleep(3)
            shot("line_again")
            tap("모두 지우기", exact=True, last=True)
            shot("line_empty")
            shut()
    # 세 장째에는 돌아보기 대신 도움말이 뜬다. 그 장은 그냥 넘긴다
    tap("사진 찍기", exact=True, wait=20)
    hold("left")
    if snap():
        shot("line_land_review")
        # 고치기 줄도 가로에서는 아래에 가려진다
        reach("선 그림", wait=4)
        until("손가락으로 더 그리거나", "직접 그려 보세요", seconds=90)
        time.sleep(3)
        shot("line_land")
        # 가로에서는 저장 버튼이 아래에 가려진다. 밀어서 누른다
        reach("새 사진으로 저장", wait=3)
        until("새 사진으로 저장했어요", "저장하지 못했어요", seconds=90)
        shot("line_land_saved")
    hold("up")
    # 글자를 크게 쓰는 폰
    adb("shell", "settings", "put", "system", "font_scale", "1.5")
    time.sleep(8)
    if snap():
        shot("line_big_review")
        reach("선 그림", wait=4)
        until("손가락으로 더 그리거나", "직접 그려 보세요", seconds=90)
        time.sleep(3)
        shot("line_big")
        swipe_up()
        shot("line_big_end")
        shut()
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    time.sleep(6)


def snap():
    """한 장 찍고 돌아보기를 연다"""
    tap("사진 찍기", exact=True, wait=2)
    if until("돌아보기", seconds=25) and tap("돌아보기", exact=True, wait=12):
        return True
    return tap("마지막에 찍은 사진 열기", exact=True, wait=10)


def person(name, ready="새 사진으로 저장"):
    """시험용 사람 사진(만든 그림)을 갤러리에 넣고 주인공 살리기의 다른 사진에서 고른다. 방금 넣은 것이 맨 앞에 있다"""
    from PIL import Image
    p = "/tmp/%s.jpg" % name
    Image.open("app/src/androidTest/assets/people/%s.webp" % name).convert("RGB").save(p, quality=95)
    adb("push", p, "/sdcard/Pictures/%s.jpg" % name)
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    time.sleep(3)
    if tap("다른 사진", exact=True, wait=5, last=True) and tap("Photo taken", wait=5):
        until(ready, seconds=60)
        time.sleep(2)
        return True
    shot("person_missed_" + name)
    return False


SHELF = {
    "어디에 설까요?": ("구도 찾기", "3분할", "리딩라인", "프레임 구도", "전경", "여백 두기", "대칭 구도", "스케일", "곡선 구도", "레이어", "반복 무늬"),
    "폰을 어떻게 들까요?": ("로우 앵글", "촬영 각도", "헤드룸", "수평", "세로선 기울어짐", "플랫레이", "광각과 망원", "방사형 구도", "기울여 찍기"),
    "빛은 어디서 오나요?": ("역광", "옆빛", "골든아워", "플래시", "야간 모드", "화이트밸런스", "노출 보정", "HDR", "ISO 감도"),
    "무엇이 달라 보이나요?": ("심도", "인물 왜곡", "배경 정리", "관절 자르기", "움직임 흐림", "삼각형 구도", "초점"),
}


def tile(name, wait=3):
    """사진으로 연습하기에서 그 사진이 있는 줄을 찾고, 옆으로 밀어서 누른다"""
    title = next(t for t, names in SHELF.items() if name in names)
    for step in range(9):
        at = find(title, exact=True)
        if at and 200 < at[1] < 1250:
            break
        # 먼저 맨 위로 올라갔다가 조금씩 내려온다
        a, b = ("450", "1300") if step < 3 else ("1000", "650")
        adb("shell", "input", "swipe", "360", a, "360", b, "400")
        time.sleep(1.2)
    else:
        log("못 찾음: 줄 " + title)
        return False
    y = str(at[1] + 130)
    for step in range(12):
        if find(name, exact=True):
            return tap(name, exact=True, wait=wait)
        a, b = ("600", "180") if step < 5 else ("180", "600")
        adb("shell", "input", "swipe", a, y, b, y, "500")
        time.sleep(1.2)
    log("못 찾음: " + name)
    return False


def practice():
    """12-26 더한 것: 사람이 있는 사진의 주인공 살리기, 새 연습 사진 열두 쌍, 구도 찾기 사진 둘"""
    log("== 사람 사진 ==")
    tap("사진 찍기", exact=True, wait=2)
    if until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=12) and tap("주인공 살리기", exact=True, wait=6):
        until("새 사진으로 저장", seconds=60)
        for name in ("sun", "group", "passerby", "indoor", "food", "tiny", "mother", "hold", "stranger"):
            if person(name):
                tap("영화처럼", exact=True, wait=3)
                shot("person_" + name)
                seen("주인공 쪽은 밝게", "찾았을 때의 영화처럼 설명")
                seen("다른 사람도 함께", "다른 사람 안내")
                if name == "sun":
                    slide("주인공 살리기 세기", 1.0)
                    shot("person_sun_full")
        tap("닫기", exact=True)
    time.sleep(3)
    log("== 사진으로 연습하기 ==")
    if not tap("용어 모음", wait=4):
        return
    shot("shelf")
    swipe_up()
    shot("shelf_2")
    for name in ("대칭 구도", "스케일", "촬영 각도", "헤드룸", "세로선 기울어짐", "플랫레이", "광각과 망원", "골든아워", "플래시", "야간 모드", "심도", "삼각형 구도"):
        if tile(name):
            if name == "헤드룸":
                shot("pair_before")
            # 권하는 쪽의 자리가 용어마다 다르다
            tap("사진 A" if name in ("촬영 각도", "세로선 기울어짐", "광각과 망원", "플래시", "심도") else "사진 B", exact=True, wait=2)
            shot("pair_" + name)
            seen("맞아요", name + " 답")
            back()
    pairs35()
    if tile("구도 찾기"):
        for photo, names in (("gate", ("3분할", "리딩라인", "프레임 구도")), ("snow", ("전경", "3분할", "여백 두기"))):
            tap("다음 사진", exact=True, wait=2, last=True)
            for i, name in enumerate(names):
                tap(name, exact=True, last=True)
                if i:
                    shot("quiz_%s_%d" % (photo, i))
            seen("다 찾았어요", photo)
        tap("다음 사진", exact=True, wait=2, last=True)
        shot("quiz_again")
        back()


def pairs35():
    """12-27 더한 연습 아홉 쌍"""
    for name in ("노출 보정", "HDR", "ISO 감도", "초점", "반복 무늬", "레이어", "곡선 구도", "방사형 구도", "기울여 찍기"):
        if tile(name):
            tap("사진 A" if name in ("노출 보정", "ISO 감도", "반복 무늬", "곡선 구도", "기울여 찍기") else "사진 B", exact=True, wait=2)
            shot("pair_" + name)
            seen("맞아요", name + " 답")
            back()


def shut():
    """연 시트를 닫는다. 돌아보기에서 연 고치기는 닫으면 돌아보기로 가니 그것까지 닫는다"""
    back()
    time.sleep(3)
    if find("크게 보기", exact=True):
        back()
        time.sleep(2)


def plain():
    """12-28 투명한 화면: 꼭 쓰는 것만, 더 보기, 안내 한 줄, 화면을 꽉 채운 비율, 가로"""
    log("== 투명한 화면 ==")
    tap("설정", exact=True, wait=4)
    for _ in range(6):
        if find("투명한 화면", exact=True):
            break
        swipe_up()
    tap("투명한 화면", exact=True, wait=2)
    shot("plain_setting")
    tap("카메라로", wait=8)
    shot("plain")
    lean(5)
    time.sleep(3)
    shot("plain_tip")
    hold("up")
    tap("버튼 더 보기", exact=True, wait=3)
    shot("plain_more")
    for r in ("3:4", "9:16", "1:1"):
        if r == "1:1":
            shot("plain_wide")
        tap("사진 비율 " + r, exact=True, wait=6)
    tap("버튼 접기", exact=True, wait=3)
    time.sleep(6)
    shot("plain_full")
    lean(5)
    time.sleep(3)
    shot("plain_full_tip")
    hold("up")
    tap("사진 비율 전체", exact=True, wait=6)
    tap("색감 고르기", wait=4)
    shot("plain_looks")
    tap("화면 보며 고르기", exact=True, wait=4)
    tap("안개 낀 산", wait=4, last=True)
    shot("plain_strip")
    tap("닫기", exact=True, wait=3)
    shot("plain_with_look")
    if snap():
        shot("plain_review")
        shut()
    hold("left")
    time.sleep(3)
    shot("plain_land")
    hold("up")
    adb("shell", "input", "swipe", "560", "700", "160", "700", "200")
    time.sleep(6)
    shot("plain_mode")
    tap("설정", exact=True, wait=4)
    shot("plain_settings")


def micro():
    """12-28 더한 움직임: 결과 카드 봉투, 바로 서는 사진, 색감 띠와 이름, 돌아보기로 돌아오기"""
    log("== 작은 움직임 ==")
    if snap():
        shot("review_tools")
        go = at("결과 카드", last=True)
        film("card", go, secs=14, fps=10, start=1.2, take=120)
        shot("card_open")
        seen("결과 카드를 새 사진으로", "카드를 만든 뒤의 말")
        tap("닫기", exact=True, wait=3, last=True)
        seen("자리 바꿔 찍기", "카드를 닫은 뒤 돌아보기")
        shot("card_back")
        # 고치기 하나를 닫고 이어서 다른 것을 연다
        if tap("색감 바꾸기", exact=True, wait=6, last=True):
            tap("추천", exact=True, wait=6, last=True)
            film("wash", at("안개 낀 산", last=True), secs=6, fps=9, start=1.0, take=32)
            back()
            time.sleep(3)
            seen("자리 바꿔 찍기", "색감을 닫은 뒤 돌아보기")
        back()
        time.sleep(2)
    lean(7)
    if snap():
        film("level", at("바로 세우기", last=True), secs=8, fps=8, start=1.0, take=48)
        film("square", at("1:1", last=True), secs=5, fps=9, start=1.0, take=24)
        shut()
    hold("up")
    tap("색감 고르기", wait=3)
    film("strip_in", at("화면 보며 고르기"), secs=5, fps=9, start=1.0, take=24)
    film("strip_name", lambda: adb("shell", "input", "swipe", "560", "700", "160", "700", "200"), secs=6, fps=9, start=1.0, take=32)
    shot("strip_after")
    tap("닫기", exact=True, wait=3)


def film(name, act, secs=5, fps=12, start=0.0, take=24, crop=None):
    """[act] 를 하는 동안 화면을 녹화해 [start] 초부터 [take] 장을 한 줄에 여덟 장씩 이어 붙인다. 가상 폰은 느려서 빠르기는 폰과 다르다"""
    adb("shell", "rm", "-f", "/sdcard/m.mp4")
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", str(secs), "--bit-rate", "8000000", "/sdcard/m.mp4"])
    time.sleep(1.2)
    act()
    rec.wait(timeout=secs + 30)
    time.sleep(1)
    adb("pull", "/sdcard/m.mp4", "/tmp/m.mp4", timeout=120)
    vf = (crop + "," if crop else "") + "fps=%d,scale=180:-2,tile=8x%d:padding=4:color=white" % (fps, (take + 7) // 8)
    r = subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(start), "-i", "/tmp/m.mp4", "-frames:v", "1", "-vf", vf, "-q:v", "3",
                        os.path.join(out, "film_" + name + ".jpg")], capture_output=True, text=True)
    log("녹화: " + name + (" " + r.stderr.strip()[-200:] if r.stderr.strip() else ""))


def at(label, last=False):
    """미리 찾아 둔 자리를 바로 누르는 함수. 녹화하는 동안 찾느라 늦지 않게"""
    p = find(label, exact=True, last=last)
    if not p:
        log("못 찾음: " + label)
        return lambda: None
    return lambda: adb("shell", "input", "tap", str(p[0]), str(p[1]))


def pull(y1, y2, ms):
    adb("shell", "input", "swipe", "360", str(y1), "360", str(y2), str(ms))


def motion():
    """12-27 움직임: 찍는 순간, 마지막 사진, 시트 끌어내리기, 고르기 띠, 안내 카드, 타이머"""
    shoot = at("사진 찍기")
    log("찍기 전 마지막 사진: " + str(find("마지막에 찍은 사진 열기", exact=True)))
    film("shot", shoot, start=0.6, take=40)
    until("마지막에 찍은 사진 열기", seconds=40)
    shot("last_photo")
    # 알림이 사라진 뒤에도 돌아보기로 갈 수 있나
    if tap("마지막에 찍은 사진 열기", exact=True, wait=6):
        shot("last_photo_card")
        seen("돌아보기")
        # 사진을 눌러 크게 보고, 두 번 눌러 키우고, 아래로 끌어 닫는다
        if tap("크게 보기", exact=True, wait=4):
            shot("zoom_open")
            film("zoom_double", lambda: adb("shell", "input tap 360 700; sleep 0.1; input tap 360 700"), start=1.0, take=16)
            shot("zoom_in")
            adb("shell", "input tap 360 700; sleep 0.1; input tap 360 700")
            time.sleep(2)
            pull(700, 1200, 400)
            time.sleep(2)
            log("사진을 끌어내린 뒤: " + ("아직 크게 보임 !!" if find("크게 보는 사진", exact=True) else "닫힘"))
            seen("돌아보기", "닫은 뒤 돌아보기")
        # 조금만 끌면 되돌아오고, 많이 끌면 닫힌다
        pull(900, 1000, 600)
        time.sleep(1.5)
        seen("구도선" if find("구도선 끄기") else "닫기", "조금 끌었을 때 시트")
        film("sheet_pull", lambda: pull(820, 1380, 700), start=1.0, take=32)
        time.sleep(1)
        log("많이 끌었을 때 시트: " + ("남아 있음 !!" if find("주인공 살리기", exact=True) else "닫힘"))
        shot("sheet_closed")
    # 색감 시트: 목록을 굴리는 것과 시트를 끄는 것이 엉키지 않나
    if tap("색감 고르기", wait=4):
        pull(1300, 700, 400)
        time.sleep(1.5)
        shot("looks_scrolled")
        pull(1000, 1100, 500)
        time.sleep(1.5)
        log("목록이 내려가 있을 때 끌기: " + ("시트 남음" if find("닫기", exact=True, last=True) else "닫힘 !!"))
        shot("looks_pull_small")
        back()
        time.sleep(1)
    # 초점을 잡고 위로 끌면 밝기, 옆으로 밀면 모드
    def light():
        adb("shell", "input", "tap", "360", "760")
        adb("shell", "input", "swipe", "360", "760", "360", "620", "700")
    film("light", light, secs=5, start=1.0, take=32)
    log("밝기를 끌어 바꾼 뒤: " + ("밝기 표시 보임" if find("누르면 0으로 돌아가요") else "밝기 표시 없음 !!"))
    shot("light_up")
    tap("누르면 0으로 돌아가요", wait=2)
    time.sleep(4)
    film("swipe", lambda: adb("shell", "input", "swipe", "520", "760", "200", "770", "250"), secs=5, start=0.8, take=32)
    shot("swiped")
    adb("shell", "input", "swipe", "200", "760", "520", "770", "250")
    time.sleep(4)
    shot("swiped_back")
    # 볼륨 버튼: 카메라에서는 찍고, 시트가 떠 있으면 찍지 않는다
    n = photos()
    adb("shell", "input", "keyevent", "24")
    time.sleep(8)
    log("볼륨 버튼으로 찍기: %d장에서 %d장" % (n, photos()))
    if tap("색감 고르기", wait=4):
        n = photos()
        adb("shell", "input", "keyevent", "25")
        time.sleep(6)
        log("시트가 떠 있을 때 볼륨 버튼: %d장에서 %d장" % (n, photos()))
        back()
        time.sleep(1)
    # 고르기 띠
    food = at("음식")
    film("choice", food, start=1.0, take=24)
    night = at("야간")
    film("mode", night, start=0.8, take=40)
    tap("사진", exact=True, wait=4)
    # 안내가 있던 자리의 카드가 바뀌는 모습
    film("tip", at("풍경"), start=1.0, take=32)
    # 배율 칩과 끌기
    film("zoom", lambda: pull_x(1200), start=1.0, take=24)
    # 타이머 3초
    if tap("타이머 꺼짐", exact=True, wait=2):
        film("timer", at("사진 찍기"), secs=7, fps=8, start=1.0, take=40)
        until("마지막에 찍은 사진 열기", seconds=40)
        shot("timer_done")
        for _ in range(4):
            if find("타이머 꺼짐", exact=True):
                break
            tap("타이머", wait=2)
    # 가로로 들고 찍으면 작은 사진도 바로 서나
    hold("left")
    film("shot_land", at("사진 찍기"), start=1.0, take=32)
    until("마지막에 찍은 사진 열기", seconds=40)
    shot("land_last")
    hold("up")
    # 앱을 껐다 켜도 마지막 사진이 있고, 지우면 사라지나
    adb("shell", "am", "force-stop", APP)
    launch()
    until("좋아요", "1분간 숨기기", seconds=40)
    seen("마지막에 찍은 사진 열기", "다시 켰을 때 마지막 사진")
    shot("relaunch")
    if tap("마지막에 찍은 사진 열기", exact=True, wait=5):
        shot("relaunch_open")
        launch()
    before = photos()
    adb("shell", "input", "keyevent", "HOME")
    adb("shell", "content", "delete", "--uri", "content://media/external/images/media")
    time.sleep(2)
    launch()
    time.sleep(3)
    log("사진을 지운 뒤 (%d장에서 %d장): %s" % (before, photos(), "마지막 사진 남음 !!" if find("마지막에 찍은 사진 열기", exact=True) else "작은 사진 없음"))
    shot("deleted")
    # 사진에서 오른쪽으로 밀면 2초 영상, 거기서 왼쪽으로 밀면 사진
    adb("shell", "input", "swipe", "200", "760", "520", "770", "250")
    time.sleep(5)
    seen("2초 찍기", "밀어서 2초 영상")
    adb("shell", "input", "swipe", "520", "560", "200", "570", "250")
    time.sleep(5)
    seen("사진 찍기", "밀어서 사진")
    # 앱 아이콘을 길게 눌러 여는 바로 가기
    log("바로 가기: " + " ".join(sorted(set(re.findall(r"id=(vlog|practice)", adb("shell", "dumpsys", "shortcut"))))))
    for name, sign in (("practice", "용어 찾기"), ("vlog", "2초 찍기")):
        adb("shell", "am", "start", "-f", "0x10008000", "-n", APP + "/.ShortcutActivity", "--es", "open", name)
        time.sleep(5)
        seen(sign, "바로 가기 " + name)
    shot("shortcut_vlog")
    tap("사진으로", exact=True, wait=5)
    # 다른 화면에서 돌아올 때 까만 화면 대신 앞 화면이 이어진다
    if tap("설정", exact=True, wait=3):
        film("return", lambda: adb("shell", "input", "keyevent", "4"), start=0.4, take=24)
    # 필름 카메라: 인화지가 작은 사진 자리로
    style("필름 카메라")
    film("print", at("사진 찍기"), secs=12, fps=5, start=1.0, take=48)
    shot("film_after")
    # 용어 모음의 연습: 자리를 그려 나가기
    style("열린 화면")
    glossary()
    # 2초 영상: 버튼이 오므라들고 컷이 들어오는 모습, 만드는 막대
    if tap("2초 영상", wait=6):
        if tap("2초 찍기", exact=True, wait=5):
            film("record", at("2초 찍기"), start=1.0, take=40)
            if tap("에 찍은 컷", wait=3, last=True):
                shot("clip_play")
                film("clip", lambda: None, start=1.0, take=16)
                tap("고른 컷", wait=2)
                shot("clip_closed")
            # 지운 컷 되돌리기
            if tap("에 찍은 컷", wait=2, last=True) and tap("지우기", exact=True, wait=2):
                shot("clip_erased")
                tap("되돌리기", exact=True, wait=2)
                shot("clip_restored")
            if tap("잇기", exact=True, wait=1):
                shot("vlog_making")
                until("영상 보기", "만들지 못했어요", seconds=240)
                shot("vlog_made")
        tap("사진으로", exact=True, wait=5)
    if tap("용어 모음", exact=True, wait=4) and tile("구도 찾기", wait=5):
        for s in ("3분할", "리딩라인", "프레임"):
            p = find(s, last=True)
            if p:
                film("marks", lambda: adb("shell", "input", "tap", str(p[0]), str(p[1])), start=1.0, take=24)
                break
        shot("marks_done")
        back()
        time.sleep(1)
        # 연습에서 카메라로: 한 줄을 띄워 두고 찍으면 끝난다
        if tile("3분할", wait=4):
            shot("practice_go")
            if tap("카메라에서 해 보기", exact=True, wait=7):
                shot("mission")
                tap("사진 찍기", exact=True, wait=0)
                until("견주어 보기", "저장하지 못했어요", seconds=60)
                shot("mission_done")
                if tap("견주어 보기", exact=True, wait=4):
                    shot("mission_review")
                    if tap("한 번 더 해 보기", exact=True, wait=3):
                        shot("mission_again")
                        hold("left")
                        shot("mission_land")
                        hold("up")
                        tap("해 보기 그만두기", exact=True, wait=2)
                if tap("용어 모음", exact=True, wait=4):
                    shot("practice_marked")


def buzz(name, n=8):
    """마지막 진동 기록. 갈래(usage)와 울렸는지(status)를 본다"""
    got = [l.strip() for l in adb("shell", "dumpsys", "vibrator_manager").splitlines() if "photocoach" in l]
    log("진동 " + name + " (" + str(len(got)) + "줄):")
    for l in got[-n:]:
        log("  " + l[:330])


def race():
    """12-27 검토에서 나온 짧은 틈: 찍는 중에 모드를 바꾸고 또 누르기, 찍자마자 나가서 아이콘 바로 가기로 들어오기, 타이머를 세는 중의 뒤로 가기"""
    until("사진 찍기", seconds=40)
    shutter, night, photo = find("사진 찍기", exact=True), find("야간", exact=True), find("사진", exact=True)
    if shutter and night and photo:
        before = photos()
        adb("shell", "input tap %d %d; input tap %d %d; input tap %d %d" % (*shutter, *night, *shutter))
        time.sleep(2)
        shot("race_mode")
        time.sleep(18)
        log("찍고, 야간, 또 찍고: 늘어난 사진 %d장 (잃은 것이 없으면 1이나 2)" % (photos() - before))
        seen("저장하지 못했어요", "잃은 사진")
        tap("사진", exact=True, wait=5)
    until("사진 찍기", seconds=40)
    at = find("사진 찍기", exact=True)
    if at:
        before = photos()
        adb("shell", "input tap %d %d; input keyevent HOME; am start -f 0x10008000 -n %s/.ShortcutActivity --es open practice" % (*at, APP))
        time.sleep(12)
        log("찍자마자 나가서 바로 가기: 늘어난 사진 %d장" % (photos() - before))
        shot("race_shortcut")
        back()
        time.sleep(3)
    # 타이머를 세는 중에 뒤로 가면 앱이 닫히지 않고 타이머만 멈춘다
    until("사진 찍기", seconds=40)
    if tap("타이머 꺼짐", exact=True, wait=2):
        shot("race_timer_on")
        at = find("사진 찍기", exact=True)
        if at:
            before = photos()
            adb("shell", "input tap %d %d; sleep 0.8; input keyevent BACK" % at)
            time.sleep(12)
            log("타이머를 세다가 뒤로: 늘어난 사진 %d장 (0이어야 한다)" % (photos() - before))
            shot("race_timer_off")
        for _ in range(4):
            if find("타이머 꺼짐", exact=True):
                break
            tap("타이머", wait=2)


def saved():
    """갤러리 폴더에 보이는 사진: 이름 → 크기. 아직 만드는 중인 것(.pending)은 빠진다"""
    rows = [r.split() for r in adb("shell", "ls", "-l", "/sdcard/Pictures/PhotoCoach").splitlines()]
    return {r[-1]: int(r[4]) for r in rows if len(r) > 7 and r[-1].endswith(".jpg")}


def whole(name):
    """끝까지 열리는 사진인가"""
    from PIL import Image
    adb("pull", "/sdcard/Pictures/PhotoCoach/" + name, "/tmp/p.jpg")
    try:
        with Image.open("/tmp/p.jpg") as im:
            im.load()
        return True
    except (OSError, SyntaxError):
        return False


def fill(kb):
    """저장 공간을 kb 만 남기고 채운다"""
    adb("shell", "rm", "-f", "/data/local/tmp/fill")
    time.sleep(3)
    left = int(adb("shell", "df", "-k", "/data").split("\n")[1].split()[3])
    adb("shell", "fallocate", "-l", str(left - int(kb)) + "K", "/data/local/tmp/fill", timeout=120)


def half():
    """임시 파일은 다 쓰고 갤러리로 옮기다가 자리가 떨어지는 좁은 틈을 찾는다. 남기는 자리를 조금씩 바꾸며 한 장씩 찍는다"""
    until("사진 찍기", seconds=40)
    before = saved()
    tap("사진 찍기", exact=True, wait=15)
    one = max([v for k, v in saved().items() if k not in before] or [600 * 1024]) // 1024
    free = lambda: int(adb("shell", "df", "-k", "/data").split("\n")[1].split()[3])
    # 갤러리에 보이지 않게 남은 것. 만들다 만 파일은 이름 앞에 .pending 이 붙는다
    hidden = lambda: [r.split()[4] + " " + r.split()[-1] for r in adb("shell", "ls", "-la", "/sdcard/Pictures/PhotoCoach").splitlines() if ".pending" in r]
    total = 0
    for step in range(11):
        keep = one * (1.1 + step * 0.13)
        adb("logcat", "-c")
        p = find("사진 찍기", exact=True)
        before = saved()
        fill(keep)
        room = free()
        adb("shell", "input", "tap", str(p[0]), str(p[1]))
        said = until("저장 공간", "저장했어요", "저장하지 못했어요", "찍지 못했어요", seconds=25)
        time.sleep(1)
        new = {k: v for k, v in saved().items() if k not in before}
        bad = [k for k in new if not whole(k)]
        total += len(bad)
        log("남긴 자리 %d KB (사진 %.2f장, 찍기 직전 %d KB): %s, 새 사진 %s, 깨진 것 %d장" % (keep, keep / one, room, said, list(new.values()), len(bad)))
        log("    숨은 파일: %s" % hidden())
        if said == "저장 공간":
            rows = [r for r in adb("logcat", "-d", "-v", "time").splitlines() if any(k in r for k in ("ENOSPC", "No space", "SQLITE_FULL", "disk is full", "ImageCaptureException", "FileUtil"))]
            log("\n".join("    " + r[:200] for r in rows[:8]))
        if bad:
            shot("half_broken")
        adb("shell", "rm", "-f", "/data/local/tmp/fill")
        time.sleep(3)
    log("깨진 채 남은 사진: 모두 %d장" % total)


def safe():
    """12-27 저녁 검토: 찍은 것이 깨지거나 사라지는 때. 자리가 모자라게 이어 찍기, 색 입히다 꺼지기, 영상 만들다 바로 가기"""
    until("사진 찍기", seconds=40)
    before = saved()
    tap("사진 찍기", exact=True, wait=15)
    sizes = [v for k, v in saved().items() if k not in before]
    if not sizes:
        log("!! 첫 사진이 없음")
        return
    one = max(sizes) // 1024
    log("사진 한 장 %d KB" % one)
    # 한 장씩 채워 가다 처음 실패하는 장은, 임시 파일은 다 쓰고 갤러리로 옮기다가 자리가 떨어지기 쉽다
    for times in (2.4, 3.2, 1.5):
        fill(one * times)
        for i in range(5):
            before = saved()
            tap("사진 찍기", exact=True, wait=2)
            said = until("저장 공간", "저장했어요", "저장하지 못했어요", "찍지 못했어요", seconds=40)
            time.sleep(3)
            new = {k: v for k, v in saved().items() if k not in before}
            bad = [k for k in new if not whole(k)]
            log("자리 %.1f장, %d번째: %s, 새 사진 %d장, 깨진 사진 %d장 %s" % (times, i + 1, said, len(new), len(bad), list(new.values())))
            if said and "저장했어요" not in said:
                shot("safe_full")
                break
            time.sleep(5)
    adb("shell", "rm", "-f", "/data/local/tmp/fill")
    time.sleep(3)
    log("깨진 채 남은 사진: %d장" % len([k for k in saved() if not whole(k)]))

    # 색을 입히는 중에 앱이 꺼진다 (최근 앱에서 밀어 닫기와 같다). 다시 열었을 때 고른 색이 입혀지나
    if tap("색감 고르기", wait=4) and tap("안개 낀 산", wait=4):
        tap("닫기", exact=True, wait=3)
    # 갤러리에 들어오자마자 끊는 것이라 앱이 사진을 받았다는 것을 알기 전일 때도 있다. 여러 번 해 본다
    for n in (1, 1, 1, 2, 1):
        until("사진 찍기", seconds=40)
        p = find("사진 찍기", exact=True)
        before = saved()
        if not p:
            log("못 찾음: 사진 찍기")
            break
        adb("shell", "; ".join(["input tap %d %d; sleep 2.5" % p] * n))
        end = time.time() + 30
        while time.time() < end and len([k for k in saved() if k not in before]) < n:
            time.sleep(0.2)
        adb("shell", "am", "force-stop", APP)
        log("%d장 찍고 꺼짐: %s, 적어 둔 것 %s" % (n, sorted(k for k in saved() if k not in before), adb("shell", "run-as", APP, "ls", "files/color_jobs").split()))
        launch()
        time.sleep(40)
        log("다시 연 뒤: %s" % sorted(k for k in saved() if k not in before))
        shot("safe_reopen")

    # 앞 사진에 색을 입히는 사이에 자리가 떨어져 뒤 사진을 잃는다. 잃었다는 말이 보이나
    until("사진 찍기", seconds=40)
    p, before = find("사진 찍기", exact=True), saved()
    if p:
        adb("shell", "input", "tap", str(p[0]), str(p[1]))
        end = time.time() + 30
        while time.time() < end and len(saved()) <= len(before):
            time.sleep(0.2)
        left = int(adb("shell", "df", "-k", "/data").split("\n")[1].split()[3])
        adb("shell", "fallocate -l %dK /data/local/tmp/fill; input tap %d %d" % (left - one // 2, *p), timeout=120)
        for i in range(5):
            texts = [t for t, _, _, _ in nodes() if "저장" in t]
            log("뒤 사진을 잃은 뒤 %d: %s" % (i + 1, texts))
        shot("safe_lost_second")
        adb("shell", "rm", "-f", "/data/local/tmp/fill")
        time.sleep(10)
        seen("마지막에 찍은 사진 열기", "앞 사진을 여는 버튼")

    # 영상을 만드는 중에 홈으로 나가 아이콘 바로 가기로 다른 화면을 연다
    if tap("2초 영상", wait=6):
        for i in (1, 2, 3):
            clip("컷 %d" % i, i)
        movies = lambda: len([m for m in adb("shell", "ls", "/sdcard/Movies/PhotoCoach").split() if m.endswith(".mp4")])
        before = movies()
        if tap("잇기", exact=True, wait=2):
            adb("shell", "input keyevent HOME; sleep 1; am start -f 0x10008000 -n %s/.ShortcutActivity --es open practice" % APP)
            time.sleep(4)
            shot("safe_export_shortcut")
            until("영상 보기", "만들지 못했어요", seconds=150)
            shot("safe_export_after")
            log("영상 만드는 중 바로 가기: 늘어난 영상 %d개" % (movies() - before))
        # 폰에서 마이크를 막아 둔 채로 한 컷
        if not find("2초 찍기", exact=True):
            launch()
            tap("2초 영상", wait=6)
        log("마이크 막기: " + adb("shell", "cmd", "sensor_privacy", "enable", "0", "microphone").strip())
        time.sleep(2)
        tap("2초 찍기", exact=True, wait=3)
        shot("safe_mic_off")
        time.sleep(6)
        # 안드로이드가 마이크를 풀지 묻는 창을 띄운다. 닫아야 뒤의 글이 읽힌다
        tap("Cancel", exact=True, wait=2)
        seen("소리 없이", "소리가 빠졌다는 말")
        shot("safe_mic_off_after")
        adb("shell", "cmd", "sensor_privacy", "disable", "0", "microphone")


def feel():
    """12-27 셔터 손맛: 막, 눌리는 버튼, 두 박자 진동, 이어 찍기, 야간의 여닫기"""
    names = lambda: sorted(n for n in adb("shell", "ls", "/sdcard/Pictures/PhotoCoach").split() if n.endswith(".jpg"))
    film("feel_shot", at("사진 찍기"), start=0.9, fps=30, take=48)
    until("마지막에 찍은 사진 열기", seconds=40)
    until("사진 찍기", seconds=40)
    buzz("한 장")
    # 누르고 있는 동안 가운데가 들어가 있다가, 떼면 찍힌다
    p = find("사진 찍기", exact=True)
    if p:
        n = photos()
        hold_on = subprocess.Popen(["adb", "shell", "input", "swipe"] + [str(v) for v in (p[0], p[1], p[0], p[1], 5000)])
        time.sleep(2.5)
        shot("feel_held")
        log("누르고 있을 때: %d장에서 %d장" % (n, photos()))
        hold_on.wait(timeout=30)
        time.sleep(8)
        log("뗀 뒤: %d장" % photos())
    # 폰의 터치 진동을 꺼도 셔터는 울려야 한다
    adb("shell", "settings", "put", "system", "haptic_feedback_enabled", "0")
    until("사진 찍기", seconds=40)
    tap("사진 찍기", exact=True, wait=6)
    buzz("터치 진동을 껐을 때", 4)
    adb("shell", "settings", "put", "system", "haptic_feedback_enabled", "1")
    # 색감을 입히는 동안 이어 찍기
    if tap("색감 고르기", wait=4):
        tap("추천", wait=2)
        tap("안개 낀 산", wait=4)
        tap("닫기", exact=True, wait=3)
    until("사진 찍기", seconds=40)
    p = find("사진 찍기", exact=True)
    if p:
        old = names()
        for gap in (0.3, 1.5, 1.5, 1.5, 1.5):
            adb("shell", "input", "tap", str(p[0]), str(p[1]))
            time.sleep(gap)
        shot("feel_burst")
        time.sleep(5)
        end = time.time() + 120
        while time.time() < end and find("사진 저장 중", exact=True):
            time.sleep(3)
        time.sleep(12)
        new = [n for n in names() if n not in old]
        log("다섯 번 이어 누름: 새 사진 %d장 %s" % (len(new), " ".join(new)))
        shot("feel_burst_done")
        seen("마지막에 찍은 사진 열기")
        if tap("마지막에 찍은 사진 열기", exact=True, wait=6):
            shot("feel_burst_last")
            back()
            time.sleep(2)
    race()
    # 야간: 다 찍을 때까지 눌린 채로 있고, 다 찍으면 닫힌다
    if tap("야간", exact=True, wait=6):
        film("feel_night", at("사진 찍기"), secs=8, fps=10, start=0.9, take=56)
        until("마지막에 찍은 사진 열기", seconds=60)
        until("사진 찍기", seconds=60)
        shot("feel_night_done")
        buzz("야간", 4)
        n = photos()
        tap("사진 찍기", exact=True, wait=0)
        for _ in range(6):
            if seen("그대로 들고", "야간을 찍는 동안"):
                break
        time.sleep(15)
        log("야간: %d장에서 %d장" % (n, photos()))
        tap("사진", exact=True, wait=5)
    # 필름 카메라: 인화지가 나올 때 필름이 감긴다
    style("필름 카메라")
    until("사진 찍기", seconds=40)
    film("feel_film", at("사진 찍기"), secs=10, fps=6, start=0.9, take=48)
    buzz("필름 카메라", 9)
    # 설정: 소리와 진동, 세기
    if tap("설정", exact=True, wait=3):
        for _ in range(6):
            if find("진동 세기", exact=True):
                break
            swipe_up()
        shot("feel_settings")
        tap("소리와 진동", exact=True, wait=2)
        shot("feel_settings_both")
        tap("보통", exact=True, wait=2)
        buzz("세기를 고를 때", 3)
        tap("무음", exact=True, wait=2)
        shot("feel_settings_none")
        tap("진동", exact=True, wait=2)
        back()
        time.sleep(4)
    # 2초 영상
    if tap("2초 영상", wait=6):
        tap("2초 찍기", exact=True, wait=6)
        shot("feel_vlog")
    until("사진으로", seconds=20)


def glossary():
    """12-27 용어 모음의 찾기와 갈래"""
    if not tap("용어 모음", exact=True, wait=4):
        return
    shot("glossary")
    if tap("용어 찾기", exact=True, wait=2):
        adb("shell", "input", "text", "iso")
        time.sleep(3)
        shot("glossary_find")
        back()
        time.sleep(1)
        adb("shell", "input", "text", "zzz")
        time.sleep(2)
        shot("glossary_none")
        tap("지우기", exact=True, wait=2)
        back()
        time.sleep(1)
    for _ in range(6):
        if find("모두", exact=True):
            break
        swipe_up()
    shot("glossary_kinds")
    if tap("구도", exact=True, wait=3):
        shot("glossary_frame")
    if tap("안 본 것", exact=True, wait=3):
        shot("glossary_unseen")
    if tap("모두", exact=True, wait=2) and tap("노출 보정(Exposure Compensation)", wait=4):
        for _ in range(4):
            if find("같이 보면 좋은 용어", exact=True) and find("밝기 그래프", exact=True):
                break
            swipe_up()
        shot("term_beside")
        if tap("셔터 속도", exact=True, wait=3, last=True):
            shot("term_next")
        back()
    back()
    time.sleep(2)


def pull_x(y):
    """배율 줄을 옆으로 끈다"""
    p = find("1배", exact=True) or find("2배", exact=True)
    y = p[1] if p else y
    adb("shell", "input", "swipe", "300", str(y), "520", str(y), "900")


def cube():
    """빨강과 파랑을 맞바꾸는 색 표를 가져와 화면 색이 바뀌는지 본다"""
    n = 5
    with open("/tmp/swap.cube", "w") as f:
        f.write('TITLE "swap"\nLUT_3D_SIZE %d\n' % n)
        for b in range(n):
            for g in range(n):
                for r in range(n):
                    f.write("%.4f %.4f %.4f\n" % (b / (n - 1), g / (n - 1), r / (n - 1)))
    adb("push", "/tmp/swap.cube", "/sdcard/Download/swap.cube")
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    if tap("색감 고르기", wait=3) and tap("색 만들기", exact=True, wait=3) and tap("내 필터", exact=True, wait=2):
        shot("lab_mine")
        for t, name in (("빛", "lab_light"), ("색깔별", "lab_bands")):
            tap(t, exact=True, wait=2)
            shot(name)
        tap("내 필터", exact=True, wait=2)
        if tap("필터 파일 가져오기", exact=True, wait=5):
            if not find("swap.cube"):
                # 최근 파일에 없으면 다운로드 폴더로
                tap("Show roots", wait=2)
                tap("Downloads", wait=4)
            tap("swap.cube", wait=5)
            shot("lab_cube")
            tap("원래대로", exact=True, wait=2)
            shot("lab_reset")
        tap("완료", exact=True, wait=3)


def framing():
    """구도 안내를 세로와 가로에서"""
    if tap("구도 안내 켜기", exact=True, wait=6) and until("구도 안내 끄기", seconds=20):
        shot("framing")
        hold("left")
        shot("framing_land")
        hold("up")
        tap("구도 안내 끄기", exact=True, wait=2)


def pro():
    """심화 화면의 프로 막대와 용어 카드"""
    if tap("ISO", exact=True, wait=3):
        shot("term_iso")
        back()
    if tap("프로 모드", exact=True, wait=5):
        shot("pro_iso")
        tap("초점 ", wait=2)
        shot("pro_focus")
        tap("색온도 ", wait=2)
        shot("pro_white")
        hold("left")
        shot("pro_land")
        hold("up")
        tap("사진 모드", exact=True, wait=4)


def big_text():
    """글자를 크게 쓰는 폰. 잘리거나 겹치는 곳을 본다"""
    adb("shell", "settings", "put", "system", "font_scale", "1.5")
    time.sleep(8)
    shot("big_camera")
    look_back("big_look_back")
    if tap("색감 고르기", wait=4):
        shot("big_looks")
        back()
    if tap("용어 모음", wait=3):
        shot("big_glossary")
        if tile("프레임 구도"):
            tap("사진 B", exact=True, wait=2)
            shot("big_stand")
            if tap("카메라에서 해 보기", exact=True, wait=6):
                shot("big_mission")
                tap("사진 찍기", exact=True, wait=0)
                if until("견주어 보기", "저장하지 못했어요", seconds=60) and tap("견주어 보기", exact=True, wait=4):
                    shot("big_mission_review")
                    back()
                tap("용어 모음", wait=3)
            else:
                back()
        if tile("구도 찾기"):
            tap("3분할", exact=True, last=True)
            shot("big_quiz")
            back()
        back()
    if tap("설정", exact=True, wait=3):
        shot("big_settings")
        back()
    if tap("2초 영상", wait=6):
        shot("big_vlog")
        if tap("영상 설정", exact=True, wait=3):
            shot("big_vlog_options")
            back()
        tap("사진으로", wait=5)
    hold("left")
    shot("big_land")
    hold("up")
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    time.sleep(6)


def graph():
    """설정에서 밝기 그래프를 켜고 카메라 화면을 본 뒤 다시 끈다"""
    for name in ("histogram", None):
        if tap("설정", exact=True, wait=3):
            tap("밝기 그래프", wait=1)
            back()
            time.sleep(4)
            if name:
                shot(name)


def result_card(file="91_card"):
    tap("사진 찍기", exact=True, wait=2)
    if until("돌아보기", seconds=60) and tap("돌아보기", exact=True, wait=6) and reach("결과 카드"):
        until("결과 카드를 새 사진으로", "만들지 못했어요", seconds=60)
        shot("card_saved")
        names = [n for n in adb("shell", "ls", "/sdcard/Pictures/PhotoCoach").split() if n.endswith("_card.jpg")]
        if names:
            adb("pull", "/sdcard/Pictures/PhotoCoach/" + names[-1], "/tmp/card.jpg", timeout=120)
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", "/tmp/card.jpg", "-vf", "scale=720:-2", os.path.join(out, file + ".jpg")])
        else:
            log("!! 결과 카드 파일이 없음")
        shut()
    else:
        shot("card_missed")


def hold(side):
    """폰을 세로로, 또는 가로로 든 것처럼 중력을 바꾼다"""
    v = {"up": "0:9.8:0", "left": "9.8:0:0", "right": "-9.8:0:0"}[side]
    adb("emu", "sensor", "set", "acceleration", v)
    time.sleep(4)


def movie(name):
    """이어 붙인 영상을 꺼내 길이, 소리, 장면을 본다"""
    names = [n for n in adb("shell", "ls", "/sdcard/Movies/PhotoCoach").split() if n.endswith(".mp4")]
    if not names:
        log("!! 갤러리에 영상이 없음")
        return
    adb("pull", "/sdcard/Movies/PhotoCoach/" + names[-1], "/tmp/v.mp4", timeout=120)
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name,width,height,duration,sample_rate,channels", "-of", "compact", "/tmp/v.mp4"], capture_output=True, text=True)
    log("영상: " + r.stdout.strip().replace("\n", " / "))
    r = subprocess.run(["ffmpeg", "-hide_banner", "-i", "/tmp/v.mp4", "-af", "volumedetect", "-vn", "-f", "null", "-"], capture_output=True, text=True)
    log("소리: " + ", ".join(l.split("] ")[-1] for l in r.stderr.splitlines() if "_volume" in l))
    for s in (1, 3, 5):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(s), "-i", "/tmp/v.mp4", "-frames:v", "1", "-vf", "scale=540:-2", os.path.join(out, "90_movie_%s_%ds.jpg" % (name, s))])


def advanced():
    """심화 화면과 프로 패널만"""
    tap("화면 단계", wait=3)
    shot("camera_advanced")
    pro()


def fresh():
    """앱 자료를 비우고 처음 안내를 지나 카메라까지 간다"""
    hold("up")
    adb("shell", "pm", "clear", APP)
    for p in ("CAMERA", "RECORD_AUDIO"):
        adb("shell", "pm", "grant", APP, "android.permission." + p)
    launch()
    tap("다음", wait=3)
    tap("카메라 열기", wait=8)
    time.sleep(10)


def main():
    log(adb("install", "-r", apk, timeout=240).strip())
    # 그래픽 칩이 없는 가상 폰이라 화면을 작게 줄여야 색감 셰이더를 버틴다
    adb("shell", "wm", "size", "720x1560")
    adb("shell", "wm", "density", "280")
    time.sleep(3)
    for p in ("CAMERA", "RECORD_AUDIO"):
        adb("shell", "pm", "grant", APP, "android.permission." + p)
    adb("logcat", "-c")
    launch()
    shot("onboarding_1")
    tap("다음", exact=True)
    shot("onboarding_2")
    tap("카메라 열기")
    time.sleep(6)
    shot("camera_middle")

    # 찍고 돌아보기
    until("좋아요", "1분간 숨기기")
    shot("camera_ready")
    # 이것들은 같이 적으면 차례로 다 본다
    some = [f for n, f in (("micro", micro), ("cut", cutting), ("lines", drawing), ("extras", extras), ("plain", plain),
                          ("sturdy", sturdy), ("polish", polish), ("spot", spot), ("looks", looks), ("practice", practice), ("pro", advanced)) if n in sys.argv[3:]]
    if some:
        for i, f in enumerate(some):
            if i:
                fresh()
            f()
        return
    if "pairs" in sys.argv[3:]:
        # 새 연습 쌍만. 목록을 내린 채 찾아도 이름이 맞는 것이 맨 위에 오는지도 본다
        if tap("용어 모음", wait=4):
            shot("shelf")
            pairs35()
            for _ in range(4):
                swipe_up()
            shot("scrolled")
            if tap("용어 찾기", exact=True, wait=2):
                adb("shell", "input", "text", "iso")
                time.sleep(3)
                shot("scrolled_find")
        return
    if "motion" in sys.argv[3:]:
        motion()
        return
    if "feel" in sys.argv[3:]:
        feel()
        return
    if "half" in sys.argv[3:]:
        half()
        return
    if "safe" in sys.argv[3:]:
        safe()
        return
    # 찍은 장수가 3, 6 이면 돌아보기 대신 도움말이 뜬다. 그 장수는 돌아보지 않는다
    look_back("look_back")
    result_card()
    tap("사진 찍기", exact=True, wait=2)
    until("열어 보기", seconds=60)
    time.sleep(8)
    series()

    # 이 사진처럼 찍기
    tap("색감 고르기", wait=3)
    tap("추천", wait=2)
    shot("looks_picks")
    if tap("영화", exact=True, wait=2):
        shot("looks_film")
        tap("추천", wait=2)
    if tap("이 사진처럼 찍기", wait=4):
        shot("photo_picker")
        if tap("Photo taken", wait=4) or tap("Media", wait=4):
            shot("recipe")
            tap("느낌 맞추기", wait=4)
            shot("recipe_applied")
        else:
            back()
    if find("닫기", exact=True):
        tap("닫기", exact=True)

    cube()
    series_back()
    quick_switch()

    # 용어 모음, 설정
    if tap("용어 모음", wait=3):
        shot("glossary")
        for i in (2, 3):
            swipe_up()
            shot("glossary_%d" % i)
        for _ in range(3):
            adb("shell", "input", "swipe", "360", "450", "360", "1300", "300")
        time.sleep(2)
        for i, name in enumerate(("3분할", "리딩라인", "프레임 구도", "전경", "여백 두기")):
            if tile(name):
                if i == 0:
                    shot("stand_before")
                # 권하는 쪽의 자리가 용어마다 다르다
                tap("사진 A" if name in ("리딩라인", "전경") else "사진 B", exact=True, wait=2)
                shot("stand_%d" % (i + 1))
                back()
        if tile("구도 찾기"):
            shot("quiz")
            for i, name in enumerate(("프레임 구도", "3분할", "리딩라인", "전경", "여백 두기")):
                tap(name, exact=True, last=True)
                shot("quiz_%d" % (i + 1))
            back()
        if tile("관절 자르기"):
            shot("practice_pair")
            tap("사진 B", wait=2)
            shot("practice_answer")
            back()
        if tile("화이트밸런스"):
            shot("practice_white")
            back()
        back()
    time.sleep(3)
    if tap("설정", exact=True, wait=3):
        for i in range(1, 6):
            shot("settings_%d" % i)
            swipe_up()
        back()
    time.sleep(3)

    # 2초 영상
    if tap("2초 영상", wait=6):
        shot("vlog_empty")
        for i in range(3):
            tap("2초 찍기", wait=1)
            if i == 0:
                shot("vlog_recording")
            until("%d컷" % (i + 1), seconds=40)
        shot("vlog_three")
        if tap("영상 설정", exact=True, wait=3):
            shot("vlog_options")
            if tap("영상 제목", exact=True, wait=3):
                adb("shell", "input", "text", "Weekend%swalk")
                time.sleep(2)
                shot("vlog_typing")
                adb("shell", "input", "keyevent", "ENTER")
                time.sleep(2)
            tap("닫기", exact=True, wait=2)
        if tap("잇기", exact=True, wait=3):
            shot("vlog_exporting")
            until("영상 보기", "만들지 못했어요", seconds=240)
            shot("vlog_done")
            if tap("영상 설정", exact=True, wait=3):
                shot("vlog_done_options")
                tap("닫기", exact=True, wait=2)
            movie("plain")
        tap("사진으로", wait=5)
        shot("camera_back")

    # 가로로 들기
    for side in ("left", "right"):
        hold(side)
        shot("land_" + side)
    tap("색감 고르기", wait=4)
    shot("land_looks")
    back()
    hold("up")
    shot("portrait_again")
    hold("left")
    look_back("land_look_back")
    result_card("92_card_land")
    series("land_series")
    hold("up")
    framing()
    graph()
    big_text()

    # 심화, 간단 단계
    tap("화면 단계", wait=3)
    shot("camera_advanced")
    pro()
    tap("화면 단계", wait=3)
    shot("camera_simple")

    # 필름 카메라 화면
    if tap("설정", exact=True, wait=3):
        for _ in range(6):
            if tap("필름 카메라", exact=True, wait=1, tries=1):
                break
            swipe_up()
        back()
        time.sleep(4)
        shot("film_body")
        hold("left")
        shot("film_land")
        hold("up")
        tap("색감 고르기", wait=4)
        shot("film_looks")
        tap("필름과 카메라", exact=True, wait=3)
        shot("film_group")
        back()

    # 색감. 알갱이가 움직이는 색감은 화면이 멈추지 않아 버튼을 못 찾으므로 알갱이 없는 것으로 본다
    if tap("설정", exact=True, wait=3):
        for _ in range(6):
            if tap("열린 화면", exact=True, wait=1, tries=1):
                break
            swipe_up()
        back()
        time.sleep(4)
    tap("화면 단계", wait=3)
    tap("색감 고르기", wait=4)
    until("시대", seconds=20)
    time.sleep(6)
    shot("looks_picks")
    # 12-24 더한 색감: 목록의 우표와 입힌 화면
    if tap("필름과 카메라", exact=True, wait=3):
        for _ in range(8):
            if tap("아이폰 따뜻한 색", wait=4, tries=1):
                break
            swipe_up()
        shot("look_iphone")
        tap("추천", wait=3)
    if tap("안개 낀 산", wait=4):
        shot("look_chosen")
    if tap("전후 비교", exact=True, wait=5):
        shot("compare")
        tap("완료", exact=True, wait=3)
        tap("색감 고르기", wait=3)
    tap("닫기", exact=True, wait=3)
    shot("camera_with_look")
    look_back("look_back_color")
    hold("left")
    shot("land_with_look")
    hold("up")
    if tap("2초 영상", wait=6):
        shot("vlog_color")
        if tap("잇기", exact=True, wait=3):
            until("영상 보기", "만들지 못했어요", seconds=240)
            shot("vlog_color_done")
            movie("color")


try:
    main()
except Exception as e:  # 여기까지 찍은 것은 남긴다
    log("!! 멈춤: " + repr(e))
finally:
    crash = adb("logcat", "-d", "-b", "crash")
    log("---- 꺼진 기록 ----")
    log(crash[-6000:] or "없음")
    app_errors = [l for l in adb("logcat", "-d", "*:E").splitlines() if "photocoach" in l.lower() or "CameraX" in l or "Transformer" in l]
    log("---- 앱 오류 줄 ----")
    log("\n".join(app_errors[-60:]))
    with open(os.path.join(out, "report.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(report))
