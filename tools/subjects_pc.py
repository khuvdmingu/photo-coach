# -*- coding: utf-8 -*-
"""앱의 주인공 찾기를 이 PC 에서 돌려 본다. numpy 와 Pillow 만 쓰고 따로 설치하는 것은 없다.

  python tools/subjects_pc.py <사진이나 폴더> ... [--sheet 결과.jpg]

앱과 같은 모델 파일(assets/models/subjects.tflite)을 읽어 같은 순서로 계산한다. 폰의 계산과 끝자리가 조금 다를 수 있으므로
규칙을 고를 때만 쓰고, 마지막 확인은 가상 폰으로 한다. 고르는 규칙은 coach/Subjects.kt 와 coach/Spotlight.kt 를 옮긴 것이다.
"""
import glob
import io
import json
import math
import os
import struct
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
TYPES = {0: np.float32, 2: np.int32, 3: np.uint8, 4: np.int64, 9: np.int8}


class Net:
    def __init__(self, path):
        self.b = b = open(path, "rb").read()
        m = self.ind(0)
        g = self.tabs(m, 2)[0]
        codes = []
        for c in self.tabs(m, 1):
            a, d = self.fld(c, 0), self.fld(c, 3)
            codes.append(max(b[a] if a else 0, self.i32(d) if d else 0))
        bufs = self.tabs(m, 4)
        self.t = []
        for t in self.tabs(g, 0):
            shape = self.ints(t, 0)
            kind = b[self.fld(t, 1)] if self.fld(t, 1) else 0
            q = self.fld(t, 4)
            scale = zero = None
            axis = 0
            if q:
                q = self.ind(q)
                v, n = self.vec(q, 2)
                scale = np.frombuffer(b, "<f4", n, v) if n else None
                v, n = self.vec(q, 3)
                zero = np.frombuffer(b, "<i8", n, v) if n else None
                axis = self.i32(self.fld(q, 6)) if self.fld(q, 6) else 0
            v, n = self.vec(bufs[self.u32(self.fld(t, 2)) if self.fld(t, 2) else 0], 0)
            data = None
            if n:
                data = np.frombuffer(b, TYPES[kind], n // np.dtype(TYPES[kind]).itemsize, v).reshape(shape)
                if scale is not None and len(scale):
                    s = [1] * len(shape)
                    if len(scale) > 1:
                        s[axis] = -1
                    data = (data.astype(np.float32) - zero.reshape(s)) * scale.reshape(s)
                    data = data.astype(np.float32)
            self.t.append((shape, kind, scale, zero, data))
        self.ops = []
        for o in self.tabs(g, 3):
            at = self.fld(o, 0)
            opt = self.fld(o, 4)
            self.ops.append((codes[self.u32(at) if at else 0], self.ints(o, 1), self.ints(o, 2), self.ind(opt) if opt else 0))
        self.inputs, self.outputs = self.ints(g, 1), self.ints(g, 2)

    def u32(self, o): return struct.unpack_from("<I", self.b, o)[0]
    def i32(self, o): return struct.unpack_from("<i", self.b, o)[0]
    def ind(self, o): return o + self.u32(o)

    def fld(self, t, n):
        vt = t - self.i32(t)
        size = struct.unpack_from("<H", self.b, vt)[0]
        at = struct.unpack_from("<H", self.b, vt + 4 + 2 * n)[0] if 4 + 2 * n < size else 0
        return t + at if at else 0

    def vec(self, t, n):
        f = self.fld(t, n)
        if not f:
            return 0, 0
        v = self.ind(f)
        return v + 4, self.u32(v)

    def ints(self, t, n):
        v, c = self.vec(t, n)
        return [self.i32(v + 4 * k) for k in range(c)]

    def tabs(self, t, n):
        v, c = self.vec(t, n)
        return [self.ind(v + 4 * k) for k in range(c)]

    def byte(self, t, n):
        f = self.fld(t, n)
        return self.b[f] if f else 0

    def num(self, t, n, d=0):
        f = self.fld(t, n)
        return self.i32(f) if f else d

    def settle(self, i, x):
        """양자화된 칸이면 폰과 같은 눈금으로 반올림한다"""
        _, kind, scale, zero, _ = self.t[i]
        if kind in (3, 9) and scale is not None and len(scale):
            lo, hi = (0, 255) if kind == 3 else (-128, 127)
            x = (np.clip(np.floor(x / scale[0] + 0.5) + zero[0], lo, hi) - zero[0]) * scale[0]
        return x.astype(np.float32)

    def run(self, pixels):
        """pixels: 320 x 320 x 3 의 uint8"""
        v = {i: t[4] for i, t in enumerate(self.t) if t[4] is not None}
        _, _, scale, zero, _ = self.t[self.inputs[0]]
        v[self.inputs[0]] = ((pixels.astype(np.float32) - zero[0]) * scale[0])[None].astype(np.float32)
        for code, ins, outs, opt in self.ops:
            x = v[ins[0]]
            if code in (3, 4):
                w, bias = v[ins[1]], v[ins[2]] if len(ins) > 2 and ins[2] >= 0 else 0
                sw, sh = self.num(opt, 1, 1), self.num(opt, 2, 1)
                act = self.byte(opt, 3 if code == 3 else 4)
                kh, kw = w.shape[1:3]
                if code == 3 and kh == kw == 1 and sw == sh == 1:
                    y = x @ w[:, 0, 0, :].T
                else:
                    p = windows(x[0], kh, kw, sh, sw, self.byte(opt, 0), 0.0)
                    y = (np.einsum("yxckl,oklc->yxo".replace(" ", ""), p, w, optimize=True) if code == 3
                         else np.einsum("yxckl,klc->yxc", p, w[0], optimize=True))[None]
                y = clip(y + bias, act)
            elif code == 0:
                y = clip(x + v[ins[1]], self.byte(opt, 0))
            elif code == 17:
                p = windows(x[0], self.num(opt, 4), self.num(opt, 3), self.num(opt, 2), self.num(opt, 1), self.byte(opt, 0), -np.inf)
                y = p.max(axis=(3, 4))[None]
            elif code == 97:
                h, w = self.t[outs[0]][0][1:3]
                half = 0.5 if self.byte(opt, 1) else 0.0
                yy = np.minimum(((np.arange(h) + half) * x.shape[1] / h).astype(int), x.shape[1] - 1)
                xx = np.minimum(((np.arange(w) + half) * x.shape[2] / w).astype(int), x.shape[2] - 1)
                y = x[:, yy][:, :, xx]
            elif code == 22:
                y = x.reshape(self.t[outs[0]][0])
            elif code == 2:
                y = np.concatenate([v[i] for i in ins], axis=self.num(opt, 0))
            elif code == 14:
                y = 1 / (1 + np.exp(-x))
            elif code in (6, 114):
                y = x
            else:
                raise ValueError("모르는 연산 %d" % code)
            v[outs[0]] = self.settle(outs[0], y)
        a, b = [v[i][0] for i in self.outputs]
        return (a, b) if a.shape[-1] == 90 else (b, a)


def clip(x, act):
    return x if act == 0 else np.maximum(x, 0) if act == 1 else np.clip(x, 0, 6) if act == 3 else x


def windows(x, kh, kw, sh, sw, valid, fill):
    h, w, c = x.shape
    if not valid:
        ph = max((math.ceil(h / sh) - 1) * sh + kh - h, 0)
        pw = max((math.ceil(w / sw) - 1) * sw + kw - w, 0)
        x = np.pad(x, ((ph // 2, ph - ph // 2), (pw // 2, pw - pw // 2), (0, 0)), "constant", constant_values=fill)
        h, w = x.shape[:2]
    a, b, d = x.strides
    return np.lib.stride_tricks.as_strided(x, ((h - kh) // sh + 1, (w - kw) // sw + 1, c, kh, kw), (a * sh, b * sw, d, a, b))


def anchors():
    out = []
    for level in range(3, 8):
        n = (320 + (1 << level) - 1) >> level
        s = 320.0 / n
        for y in range(n):
            for x in range(n):
                for o in range(3):
                    for r in (1.0, 2.0, 0.5):
                        base = 3.0 * s * 2 ** (o / 3.0)
                        out.append(((y + .5) * s, (x + .5) * s, base / math.sqrt(r), base * math.sqrt(r)))
    return np.array(out)


# ---- coach/Subjects.kt ----
def area(b): return max(0, b[2] - b[0]) * max(0, b[3] - b[1])


def overlap(a, b):
    w, h = min(a[2], b[2]) - max(a[0], b[0]), min(a[3], b[3]) - max(a[1], b[1])
    return 0 if w <= 0 or h <= 0 else w * h / (area(a) + area(b) - w * h)


def find(net, im, names, floor=0.45):
    """[(번호, 점수, (왼쪽, 위, 오른쪽, 아래))]"""
    k = 320.0 / max(im.size)
    w, h = max(1, int(im.width * k + .5)), max(1, int(im.height * k + .5))
    px = np.full((320, 320, 3), 128, np.uint8)
    # 안드로이드의 createScaledBitmap 은 줄일 때도 이웃 네 점만 섞는다
    yy, xx = (np.arange(h) + .5) * im.height / h - .5, (np.arange(w) + .5) * im.width / w - .5
    s = np.asarray(im.convert("RGB")).astype(np.float32)
    y0, x0 = np.clip(yy.astype(int), 0, im.height - 1), np.clip(xx.astype(int), 0, im.width - 1)
    y1, x1 = np.minimum(y0 + 1, im.height - 1), np.minimum(x0 + 1, im.width - 1)
    fy, fx = (yy - y0)[:, None, None], (xx - x0)[None, :, None]
    px[:h, :w] = ((s[y0][:, x0] * (1 - fx) + s[y0][:, x1] * fx) * (1 - fy) + (s[y1][:, x0] * (1 - fx) + s[y1][:, x1] * fx) * fy + .5).astype(np.uint8)
    score, box = net.run(px)
    a, kind, best = anchors(), score.argmax(1), score.max(1)
    found = []
    for i in np.where(best > floor)[0]:
        if str(kind[i]) not in names:
            continue
        cy, cx = box[i, 0] * a[i, 2] + a[i, 0], box[i, 1] * a[i, 3] + a[i, 1]
        bh, bw = math.exp(box[i, 2]) * a[i, 2], math.exp(box[i, 3]) * a[i, 3]
        b = tuple(min(1., max(0., q)) for q in ((cx - bw / 2) / w, (cy - bh / 2) / h, (cx + bw / 2) / w, (cy + bh / 2) / h))
        if area(b) > 0.003:
            found.append((int(kind[i]), float(best[i]), b))
    keep = []
    for f in sorted(found, key=lambda f: -f[1]):
        if all(overlap(k[2], f[2]) <= 0.5 for k in keep):
            keep.append(f)
        if len(keep) == 12:
            break
    return keep


def look(net, im, names):
    """전체에서 못 찾으면 아홉 칸으로 겹쳐 나눠 멀리 있는 사람만 한 번 더 찾는다"""
    all_ = find(net, im, names)
    if all_:
        return all_
    found = []
    side, step = .45, .275
    for y in range(3):
        for x in range(3):
            left, top = x * step, y * step
            part = im.crop((int(left * im.width), int(top * im.height), int((left + side) * im.width), int((top + side) * im.height)))
            found += [(0, s[1], (left + s[2][0] * side, top + s[2][1] * side, left + s[2][2] * side, top + s[2][3] * side))
                      for s in find(net, part, names) if s[0] == 0]
    keep = []
    for f in sorted(found, key=lambda f: -f[1]):
        if all(overlap(k[2], f[2]) <= 0.3 for k in keep):
            keep.append(f)
    return keep


def tall(b): return b[3] - b[1] > (b[2] - b[0]) * 1.2


def weight(s):
    b = s[2]
    dx = (b[0] + b[2]) / 2 - .5
    dy = (b[1] + (b[3] - b[1]) * .3 if s[0] == 0 and tall(b) else (b[1] + b[3]) / 2) - .5
    return s[1] * math.sqrt(area(b)) / (1 + 2 * (dx * dx + dy * dy)) * (1.3 if s[0] == 0 else 1)


# ---- coach/Spotlight.kt ----
def mid(x, lo, hi=.5): return min(hi, max(lo, x))


def of(s):
    b = s[2]
    w, h = b[2] - b[0], b[3] - b[1]
    up = s[0] == 0 and tall(b)
    lo = .3 if area(b) < .05 else .2
    return (b[0] + b[2]) / 2, b[1] + h * .24 if up else (b[1] + b[3]) / 2, mid(w * .8, lo), mid(h * (.32 if up else .55), lo)


def family(kind):
    """함께 밝힐 만한 갈래: 사람과 동물, 상 위의 것, 나머지는 같은 종류끼리"""
    return "산 것" if kind == 0 or 15 <= kind <= 24 else "상 위" if 43 <= kind <= 60 else kind


def party(all_, main):
    """주인공과 그 일행. 크기가 비슷하거나, 조금 작아도 주인공과 겹쳐 있으면 일행"""
    m = main[2]
    out = [main]
    for s in all_:
        b = s[2]
        size = area(b) / area(m)
        touch = min(b[2], m[2]) - max(b[0], m[0]) > .03 and min(b[3], m[3]) > max(b[1], m[1])
        if s is not main and family(s[0]) == family(main[0]) and size > (.2 if touch and s[0] == main[0] == 0 else .5):
            out.append(s)
    return out


def hand(s):
    """아래 끝에서 올라온 팔이나 손. 든 것은 그 위에 있다"""
    b = s[2]
    return s[0] == 0 and area(b) >= .05 and b[3] > .97 and b[1] > .5


def auto(all_):
    """(밝힐 자리, 함께 밝힌 것들)"""
    if not all_:
        return None, []
    main = max(all_, key=weight)
    if hand(main):
        b = main[2]
        return ((b[0] + b[2]) / 2, b[1], .3, .35), [main]
    who = party(all_, main)
    if len(who) < 2:
        return of(main), [main]
    each = [of(s) for s in who]
    left, right = min(s[2][0] for s in who), max(s[2][2] for s in who)
    top, low = min(g[1] for g in each), max(g[1] for g in each)
    ry = sum(g[3] for g in each) / len(each) + (low - top) / 2
    least = .3 if all(area(s[2]) < .05 for s in who) else .2
    return ((left + right) / 2, (top + low) / 2, mid((right - left) * .8, least), mid(ry, least)), who


def crowd(all_):
    """일행이 아닌 사람이 눈에 띄게 담겼나"""
    people = [s for s in all_ if s[0] == 0]
    if not people:
        return False
    main = max(people, key=weight)
    who = party(people, main)
    return area(main[2]) >= .05 and not hand(main) and len(who) < 3 and any(s not in who and area(s[2]) / area(main[2]) > .12 for s in people)


def draw(im, name, all_, names, side=300):
    """찾은 것은 흰 네모, 고른 것은 노란 네모, 밝히는 자리는 노란 타원"""
    g, chosen = auto(all_)
    t = im.convert("RGB").copy()
    t.thumbnail((side, side))
    d = ImageDraw.Draw(t)
    font = ImageFont.truetype("C:/Windows/Fonts/malgun.ttf", 11)
    for s in all_:
        b = [s[2][0] * t.width, s[2][1] * t.height, s[2][2] * t.width, s[2][3] * t.height]
        c = "#ffd54a" if s in chosen else "white"
        d.rectangle(b, outline=c)
        d.text((b[0] + 2, b[1]), "%s %.2f" % (names[str(s[0])], s[1]), fill=c, font=font)
    if g:
        x, y, rx, ry = g[0] * t.width, g[1] * t.height, g[2] * t.width, g[3] * t.height
        d.ellipse((x - rx, y - ry, x + rx, y + ry), outline="#ffd54a")
    out = Image.new("RGB", (side + 4, side + 18), "black")
    out.paste(t, (0, 16))
    ImageDraw.Draw(out).text((2, 1), name + ("" if g else "  못 찾음") + ("  다른 사람 안내" if crowd(all_) else ""), fill="#ff8a80" if not g else "white", font=font)
    return out


def main():
    args = sys.argv[1:]
    sheet = args.pop(args.index("--sheet") + 1) if "--sheet" in args else None
    if sheet:
        args.remove("--sheet")
    files = []
    for a in args:
        files += sorted(f for f in glob.glob(os.path.join(a, "*")) if f.lower().endswith((".png", ".jpg", ".webp"))) if os.path.isdir(a) else [a]
    names = json.load(io.open(os.path.join(ROOT, "coach", "tips.json"), encoding="utf-8"))["subjects"]
    net = Net(os.path.join(ROOT, "models", "subjects.tflite"))
    tiles = []
    for f in files:
        im = Image.open(f)
        name = os.path.splitext(os.path.basename(f))[0]
        all_ = look(net, im, names)
        g, _ = auto(all_)
        print("%s: %s" % (name, ", ".join("%s %.2f (%s)" % (names[str(s[0])], s[1], " ".join("%.2f" % q for q in s[2])) for s in all_) or "없음"))
        print("  밝힌 자리 " + ("%.2f %.2f, %.2f x %.2f" % g if g else "없음") + (", 다른 사람 안내" if crowd(all_) else ""), flush=True)
        tiles.append(draw(im, name, all_, names))
    if sheet:
        cols = 8
        w, h = tiles[0].size
        s = Image.new("RGB", (cols * w, (len(tiles) + cols - 1) // cols * h), "black")
        for i, t in enumerate(tiles):
            s.paste(t, (i % cols * w, i // cols * h))
        s.save(sheet, quality=88)


if __name__ == "__main__":
    main()
