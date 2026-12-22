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
<<<<<<< HEAD
    r = subprocess.run(["convert", path + ".png", "-resize", "540x", "-quality", "82", path + ".jpg"], capture_output=True) if which("convert") else None
    if r is not None and r.returncode == 0:
        os.remove(path + ".png")
=======
    try:
        from PIL import Image
        im = Image.open(path + ".png").convert("RGB")
        im.resize((540, im.height * 540 // im.width)).save(path + ".jpg", quality=82)
        os.remove(path + ".png")
    except Exception as e:
        log("줄이지 못함: " + repr(e))
>>>>>>> feat/polish
    log("찍음: " + name)
    if not adb("shell", "pidof", APP).strip():
        log("!! 앱이 꺼져 있음 (" + name + ")")


<<<<<<< HEAD
def which(x):
    return subprocess.run(["which", x], capture_output=True).returncode == 0
=======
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
>>>>>>> feat/polish


def swipe_up():
    adb("shell", "input", "swipe", "700", "2200", "700", "900", "500")
    time.sleep(1)


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(1.5)


def launch():
    adb("shell", "am", "start", "-W", "-n", APP + "/.MainActivity")
    time.sleep(5)


<<<<<<< HEAD
=======
def look_back(name):
    """한 장 찍고, 알림이 사라지기 전에 돌아보기를 누른다"""
    tap("사진 찍기", wait=0.5)
    end = time.time() + 60
    while time.time() < end:
        at = find("돌아보기", exact=True)
        if at:
            adb("shell", "input", "tap", str(at[0]), str(at[1]))
            time.sleep(2.5)
            if find("갤러리에서 보기"):
                shot(name)
                tap("닫기", exact=True)
                return
        time.sleep(0.3)
    log("못 찾음: 돌아보기")
    shot(name + "_missed")


>>>>>>> feat/polish
def main():
    log(adb("install", "-r", apk, timeout=240).strip())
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
<<<<<<< HEAD
    tap("사진 찍기", wait=5)
    shot("after_shot")
    if tap("돌아보기", wait=3):
        shot("look_back")
        tap("닫기", exact=True)
=======
    until("좋아요", "1분간 숨기기")
    shot("camera_ready")
    look_back("look_back")
>>>>>>> feat/polish

    # 색감
    tap("색감 고르기", wait=4)
    shot("looks_picks")
    tap("시대", exact=True, wait=2)
    shot("looks_era")
<<<<<<< HEAD
    if tap("즉석", wait=2):
        shot("look_chosen")
    tap("닫기", exact=True)
    shot("camera_with_look")
    tap("사진 찍기", wait=7)
    shot("after_look_shot")
=======
    if tap("은판 사진", wait=2):
        shot("look_chosen")
    tap("닫기", exact=True)
    shot("camera_with_look")
    look_back("look_back_color")
>>>>>>> feat/polish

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
<<<<<<< HEAD
            tap("2초 찍기", wait=6)
            if i == 0:
                shot("vlog_one")
        shot("vlog_three")
        if tap("잇기", exact=True, wait=3):
            shot("vlog_exporting")
            for _ in range(20):
                if find("영상 보기") or find("만들지 못했어요"):
                    break
                time.sleep(4)
=======
            tap("2초 찍기", wait=1)
            if i == 0:
                shot("vlog_recording")
            until("%d컷" % (i + 1), seconds=40)
        shot("vlog_three")
        if tap("잇기", exact=True, wait=3):
            shot("vlog_exporting")
            until("영상 보기", "만들지 못했어요", seconds=240)
>>>>>>> feat/polish
            shot("vlog_done")
        tap("사진으로", wait=5)
        shot("camera_back")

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
