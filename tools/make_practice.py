"""연습 사진(코덱스 원본)을 앱에 넣을 크기로 만든다.

  python tools/make_practice.py <원본 폴더>          # 첫 묶음
  python tools/make_practice.py <원본 폴더> stand    # 어디에 설까요 다섯 가지와 구도 찾기
  python tools/make_practice.py <원본 폴더> hold     # 폰을 어떻게 들까요, 빛 등 열두 가지와 구도 찾기 둘
  python tools/make_practice.py <원본 폴더> more     # 밝기, 초점, 곡선 등 아홉 가지

원본: work/photo-coach-assets/looks-2026-12-22/practice, stand-2026-12-24, people-2026-12-26, practice-2026-12-27 (저장소 밖). 왼쪽이 아쉬운 쪽, 오른쪽이 권하는 쪽.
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


def pair(k, left=0.0, w=640, src_name=None):
    """[left] 는 오른쪽 사진의 왼쪽과 아래를 이만큼 더 잘라 사람을 1/3 선에 맞추는 값. [w] 512 는 세로로 긴 짝"""
    im = load(src_name or k)
    n = im.width // 2
    # 가운데 경계가 1~2픽셀 어긋날 수 있어 안쪽으로 조금 자른다
    e = 6
    d = round(n * left)
    save(join(im.crop((e, e, n - e, im.height - e)), im.crop((n + e + d, e, im.width - e, im.height - e - d)), w, 640), "pair_" + k)


if "stand" in sys.argv[2:]:
    pair("thirds", 0.03)
    for k in ("leading_lines", "natural_frame", "foreground", "negative_space"):
        pair(k)
    # 왼쪽을 잘라 사람을 오른쪽 1/3 선에 세운다. 표시할 자리는 ui/Practice.kt 에 있다
    q = load("quiz").crop((244, 0, 1448, 1086))
    save(q.resize((1080, round(1080 * q.height / q.width)), Image.LANCZOS), "quiz_seaside")
    sys.exit()

if "hold" in sys.argv[2:]:
    for k in ("headroom", "keystone"):
        pair(k, w=512)
    for k in ("dof", "angle", "golden_hour", "flash", "symmetry", "flat_lay", "triangle", "lens", "night"):
        pair(k)
    pair("scale", src_name="scale2")
    g = load("quiz_gate")
    g.thumbnail((1080, 810), Image.LANCZOS)
    save(g, "quiz_gate")
    # 오른쪽과 위를 잘라 사람을 왼쪽 1/3 선에, 눈밭 끝을 아래 1/3 선에 둔다
    s = load("quiz_snow").crop((0, 168, 1018, 1086))
    save(s.resize((1080, round(1080 * s.height / s.width)), Image.LANCZOS), "quiz_snow")
    sys.exit()

if "more" in sys.argv[2:]:
    for k in ("exposure", "hdr", "iso", "focus", "pattern", "layers", "s_curve", "radial", "dutch_angle"):
        pair(k)
    sys.exit()

for k in ("low_angle", "clean_bg", "side_light", "motion_blur"):
    pair(k)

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
