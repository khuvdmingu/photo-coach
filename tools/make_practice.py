"""연습 사진(코덱스 원본)을 앱에 넣을 크기로 만든다.

  python tools/make_practice.py <원본 폴더>

원본: work/photo-coach-assets/looks-2026-12-22/practice (저장소 밖). 왼쪽이 아쉬운 쪽, 오른쪽이 권하는 쪽.
관절 자르기는 따로 뽑지 않고 low_angle 의 전신 사진을 발목과 허벅지에서 잘라 만든다.
"""
import os
import sys
from PIL import Image

src = sys.argv[1]
out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "drawable-nodpi")


def load(k):
    return Image.open(os.path.join(src, k + ".png")).convert("RGB")


def save(im, name):
    p = os.path.join(out, name + ".webp")
    im.save(p, quality=82, method=6)
    print(name, im.size, os.path.getsize(p) // 1024, "KB")


def join(a, b, w, h):
    s = Image.new("RGB", (w * 2, h))
    s.paste(a.resize((w, h), Image.LANCZOS), (0, 0))
    s.paste(b.resize((w, h), Image.LANCZOS), (w, 0))
    return s


for k in ("low_angle", "clean_bg", "side_light", "motion_blur"):
    im = load(k)
    n = im.width // 2
    # 가운데 경계가 1~2픽셀 어긋날 수 있어 안쪽으로 조금 자른다
    e = 6
    save(join(im.crop((e, e, n - e, im.height - e)), im.crop((n + e, e, im.width - e, im.height - e)), 640, 640), "pair_" + k)

full = load("low_angle")
full = full.crop((full.width // 2 + 6, 0, full.width, full.height))
cx = full.width * 0.505


def crop(bottom):
    h = full.height * bottom
    w = h * 0.8
    return full.crop((int(cx - w / 2), 0, int(cx + w / 2), int(h)))


save(join(crop(0.905), crop(0.66), 512, 640), "pair_joints")
wb = load("wb")
wb.thumbnail((1080, 810), Image.LANCZOS)
save(wb, "wb_cake")
