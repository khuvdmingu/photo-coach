"""우표 시트(4x3, 검은 바탕)를 잘라 assets/stamps/(색감 id).webp 로 만든다.

  python tools/cut_stamps.py <시트가 있는 폴더> [확인용 그림.png] [stamps 또는 scenes]

  python tools/cut_stamps.py --pair <시트.png> <색감 id>   (왼쪽이 카메라, 오른쪽이 장면인 두 장짜리 시트)

카메라 우표는 stamps, 색감 목록의 장면 우표는 scenes(원본 work/photo-coach-assets/looks-2026-12-22, 코덱스).

시트는 sheet1.png ~ sheet4.png. 원본은 work/photo-coach-assets/stamps-2026-12-22 (저장소 밖).
"""
import os, sys
import numpy as np
from PIL import Image, ImageDraw

IDS = """y1550 y1839 y1851 y1880 y1900 y1907 y1930 y1936 y1972 y1978 y1988 y1990
y1998 y2005 y2011 y2026 y2026m s_superia s_pro400h s_eterna s_cchrome s_acros s_cneg s_m3
s_m9 s_monochrom s_lauthentic s_lvivid s_gr f_wes f_wkw f_iwai f_matrix f_amelie f_schindler f_br2049
f_fincher f_lalaland f_madmax f_godard f_technicolor f_kubrick f_bong f_parkcw""".split()
W, H, OVER = 264, 208, 4
ASSETS = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", sys.argv[3] if len(sys.argv) > 3 else "stamps")


def runs(line, need, least):
    """line 이 need 를 넘는 구간들"""
    on, res, s = line > need, [], None
    for i, v in enumerate(list(on) + [False]):
        if v and s is None: s = i
        if not v and s is not None:
            if i - s > least: res.append((s, i))
            s = None
    return res


def cut(path, nx=4, ny=3):
    im = Image.open(path).convert("RGB")
    lum = np.asarray(im.convert("L")) > 60
    cols = runs(lum.mean(0), 0.05, im.width // 10)
    rows = runs(lum.mean(1), 0.05, im.height // 10)
    assert len(cols) == nx and len(rows) == ny, (path, cols, rows)
    # 우표 밖으로 나온 그림(즉석 사진 종이)은 다른 줄 높이에 맞춰 자른다
    low = min(b - a for a, b in rows)
    rows = [(a, a + low if b - a > low * 1.04 else b) for a, b in rows]
    for y0, y1 in rows:
        for x0, x1 in cols:
            p = 6
            c = im.crop((x0 - p, y0 - p, x1 + p, y1 + p))
            # 바깥 검정만 번지듯 지운다 (그림 속 검정은 종이 테두리가 막아 준다)
            m = c.convert("L").point(lambda v: 255 if v > 90 else 0)
            for xy in [(0, 0), (m.width - 1, 0), (0, m.height - 1), (m.width - 1, m.height - 1)]:
                if m.getpixel(xy) == 0: ImageDraw.floodfill(m, xy, 128)
            a = m.point(lambda v: 0 if v == 128 else 255)
            c.putalpha(a)
            c = c.crop(a.getbbox())
            c.thumbnail((W - OVER, H - OVER), Image.LANCZOS)
            t = Image.new("RGBA", (W, H))
            t.paste(c, ((W - c.width) // 2, (H - c.height) // 2))
            yield t


if sys.argv[1] == "--pair":
    for kind, t in zip(("stamps", "scenes"), cut(sys.argv[2], 2, 1)):
        p = os.path.join(ASSETS, kind, sys.argv[3] + ".webp")
        t.save(p, quality=84, method=6)
        print(kind, os.path.getsize(p) // 1024, "KB")
    sys.exit()

os.makedirs(out, exist_ok=True)
ids, cells = iter(IDS), []
for n in range(1, 5):
    p = os.path.join(sys.argv[1], f"sheet{n}.png")
    for t in cut(p):
        i = next(ids, None)
        if i is None: break
        t.save(os.path.join(out, i + ".webp"), quality=84, method=6)
        cells.append((i, t))
print(len(cells), "장", sum(os.path.getsize(os.path.join(out, i + ".webp")) for i, _ in cells) // 1024, "KB")
if len(sys.argv) > 2:
    s = Image.new("RGB", (8 * 140, 6 * 128), (28, 25, 22))
    d = ImageDraw.Draw(s)
    for k, (i, t) in enumerate(cells):
        q = t.resize((132, 104), Image.LANCZOS)
        s.paste(q, (k % 8 * 140 + 4, k // 8 * 128 + 4), q)
        d.text((k % 8 * 140 + 8, k // 8 * 128 + 110), i, fill=(247, 241, 232))
    s.save(sys.argv[2])
