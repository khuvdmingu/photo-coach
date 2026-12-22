# -*- coding: utf-8 -*-
"""가상 폰에서 앱을 눌러 보며 화면을 찍는다. GitHub Actions(screens.yml)에서만 돌린다.

  python3 tools/screens.py app.apk shots

글자나 설명(contentDescription)으로 버튼을 찾아 누른다. 못 찾으면 적어 두고 다음으로 넘어간다.
결과: shots/NN_이름.jpg, shots/report.txt (누른 것, 못 찾은 것, 앱이 꺼진 기록)
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.personal.photocoach"
apk, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
for f in os.listdir(out):
    os.remove(os.path.join(out, f))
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
                got.append((n.get("text", ""), n.get("content-desc", ""), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
        return got
    return []


def find(label, exact=False):
    for t, d, x, y in nodes():
        if any((s == label) if exact else (label in s) for s in (t, d) if s):
            return x, y
    return None


def tap(label, exact=False, wait=1.5, tries=2):
    for _ in range(tries):
        at = find(label, exact)
        if at:
            adb("shell", "input", "tap", str(at[0]), str(at[1]))
            log("누름: " + label)
            time.sleep(wait)
            return True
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


def grab():
    import io
    from PIL import Image
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", raw=True))).convert("RGB")


def look_back(name):
    """한 장 찍고 돌아보기를 누른다. 알림은 5초쯤만 떠 있어서 버튼 찾기(느림) 대신 화면 색으로 알림을 알아본다"""
    at = find("사진 찍기", exact=True)
    if not at:
        log("못 찾음: 사진 찍기")
        return
    adb("shell", "input", "tap", str(at[0]), str(at[1]))
    end = time.time() + 60
    while time.time() < end:
        im = grab()
        w, h = im.size
        # 저장 알림은 한 줄이라 안내 카드보다 낮다: 아래쪽은 카드 색, 위쪽은 카메라 화면
        card = lambda y: max(abs(c - k) for c, k in zip(im.getpixel((int(w * 0.05), int(h * y))), (0x1C, 0x19, 0x16))) < 10
        # 오른쪽 끝에 버튼 글자가 있을 때만 (저장 중 알림에는 없다)
        label = any(min(im.getpixel((x, int(h * 0.718)))) > 150 for x in range(int(w * 0.8), int(w * 0.92), 2))
        if card(0.718) and not card(0.665) and label:
            adb("shell", "input", "tap", str(int(w * 0.86)), str(int(h * 0.718)))
            time.sleep(3)
            shot(name)
            back()
            return
    log("못 찾음: 돌아보기")
    shot(name + "_missed")


def hold(side):
    """폰을 세로로, 또는 가로로 든 것처럼 중력을 바꾼다"""
    v = {"up": "0:9.8:0", "left": "9.8:0:0", "right": "-9.8:0:0"}[side]
    adb("emu", "sensor", "set", "acceleration", v)
    time.sleep(4)


def movie():
    """이어 붙인 영상을 꺼내 길이, 소리, 장면을 본다"""
    names = [n for n in adb("shell", "ls", "/sdcard/Movies/PhotoCoach").split() if n.endswith(".mp4")]
    if not names:
        log("!! 갤러리에 영상이 없음")
        return
    adb("pull", "/sdcard/Movies/PhotoCoach/" + names[-1], "/tmp/v.mp4", timeout=120)
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name,width,height,duration", "-of", "compact", "/tmp/v.mp4"], capture_output=True, text=True)
    log("영상: " + r.stdout.strip().replace("\n", " / "))
    for s in (1, 3, 5):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(s), "-i", "/tmp/v.mp4", "-frames:v", "1", "-vf", "scale=540:-2", os.path.join(out, "90_movie_%ds.jpg" % s)])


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
    look_back("look_back")

    # 색감
    tap("색감 고르기", wait=4)
    until("시대", seconds=20)
    shot("looks_picks")
    tap("시대", exact=True, wait=2, tries=5)
    shot("looks_era")
    until("컬러 네거티브", "세피아 인화", seconds=20)
    if tap("세피아 인화", wait=3):
        shot("look_chosen")
    tap("닫기", exact=True)
    shot("camera_with_look")
    look_back("look_back_color")

    # 이 사진처럼 찍기
    tap("색감 고르기", wait=3)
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

    # 용어 모음, 설정
    if tap("용어 모음", wait=3):
        shot("glossary")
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
        if tap("잇기", exact=True, wait=3):
            shot("vlog_exporting")
            until("영상 보기", "만들지 못했어요", seconds=240)
            shot("vlog_done")
            movie()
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

    # 심화, 간단 단계
    tap("화면 단계", wait=3)
    shot("camera_advanced")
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
