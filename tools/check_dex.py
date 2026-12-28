"""APK 안의 코드를 안드로이드가 거부하지 않을지 본다. 사용: python tools/check_dex.py <apk> [보일 개수]

화면 함수(CameraScreen)가 아주 커지면, 빌드는 통과하는데 도구(D8)가 값을 엉뚱한 자리에서 옮기는 코드를 만들어
앱이 켜지자마자 VerifyError 로 꺼질 수 있다 (12-28). 두 가지를 본다.
 1) 숫자가 든 자리를 객체로 옮기거나 넘기는 곳. 있으면 틀림없이 꺼지므로 실패로 끝난다
 2) 함수마다 쓰는 자리(레지스터)의 수. 256 을 넘으면 1)이 생기기 쉬우니 함수를 나눈다
"""
import struct
import sys
import zipfile

# 명령어마다 차지하는 칸(2바이트)
SIZE = {}
for lo, hi, n in ((0x00, 0x01, 1), (0x02, 0x02, 2), (0x03, 0x03, 3), (0x04, 0x04, 1), (0x05, 0x05, 2), (0x06, 0x06, 3), (0x07, 0x07, 1),
                  (0x08, 0x08, 2), (0x09, 0x09, 3), (0x0a, 0x12, 1), (0x13, 0x13, 2), (0x14, 0x14, 3), (0x15, 0x16, 2), (0x17, 0x17, 3),
                  (0x18, 0x18, 5), (0x19, 0x1a, 2), (0x1b, 0x1b, 3), (0x1c, 0x1c, 2), (0x1d, 0x1e, 1), (0x1f, 0x20, 2), (0x21, 0x21, 1),
                  (0x22, 0x23, 2), (0x24, 0x26, 3), (0x27, 0x28, 1), (0x29, 0x29, 2), (0x2a, 0x2c, 3), (0x2d, 0x3d, 2), (0x3e, 0x43, 1),
                  (0x44, 0x6d, 2), (0x6e, 0x72, 3), (0x73, 0x73, 1), (0x74, 0x78, 3), (0x79, 0x7a, 1), (0x7b, 0x8f, 1), (0x90, 0xaf, 2),
                  (0xb0, 0xcf, 1), (0xd0, 0xe2, 2), (0xe3, 0xf9, 1), (0xfa, 0xfb, 4), (0xfc, 0xfd, 3), (0xfe, 0xff, 2)):
    for op in range(lo, hi + 1):
        SIZE[op] = n


def uleb(b, p):
    r = s = 0
    while True:
        x = b[p]
        p += 1
        r |= (x & 127) << s
        if x < 128:
            return r, p
        s += 7


def methods(d):
    """(이름, 자리 수, 인자 자리 수, 명령 칸들, 예외 처리 시작 자리들)"""
    u4 = lambda o: struct.unpack_from("<I", d, o)[0]
    u2 = lambda o: struct.unpack_from("<H", d, o)[0]
    strs, types, protos, meths = u4(0x3C), u4(0x44), u4(0x4C), u4(0x5C)

    def text(i):
        _, p = uleb(d, u4(strs + 4 * i))
        return d[p:d.index(0, p)].decode("utf-8", "replace")

    def typ(i):
        return text(u4(types + 4 * i))

    d_protos = {}

    def params(i):
        if i not in d_protos:
            off = u4(protos + 12 * i + 8)
            d_protos[i] = [typ(u2(off + 4 + 2 * k)) for k in range(u4(off))] if off else []
        return d_protos[i]

    def callee(i):
        return params(u2(meths + 8 * i + 2))

    for c in range(u4(0x60)):
        off = u4(u4(0x64) + 32 * c + 24)
        if not off:
            continue
        p = off
        n = []
        for _ in range(4):
            v, p = uleb(d, p)
            n.append(v)
        for _ in range(n[0] + n[1]):
            _, p = uleb(d, p)
            _, p = uleb(d, p)
        for group in n[2:]:
            at = 0
            for _ in range(group):
                v, p = uleb(d, p)
                at += v
                _, p = uleb(d, p)
                code, p = uleb(d, p)
                if not code:
                    continue
                regs, ins, _, tries = struct.unpack_from("<4H", d, code)
                size = u4(code + 12)
                insns = struct.unpack_from("<%dH" % size, d, code + 16)
                hand = []
                if tries:
                    t = code + 16 + 2 * size + (2 if size % 2 else 0)
                    base = t + 8 * tries
                    for k in range(tries):
                        start, count, h = struct.unpack_from("<IHH", d, t + 8 * k)
                        q = base + h
                        m, q = sleb(d, q)
                        for _ in range(abs(m)):
                            _, q = uleb(d, q)
                            a, q = uleb(d, q)
                            hand.append((start, start + count, a))
                        if m <= 0:
                            a, q = uleb(d, q)
                            hand.append((start, start + count, a))
                yield typ(u2(meths + 8 * at)) + "." + text(u4(meths + 8 * at + 4)), regs, ins, insns, hand, callee


def sleb(b, p):
    r = s = 0
    while True:
        x = b[p]
        p += 1
        r |= (x & 127) << s
        s += 7
        if x < 128:
            return (r - (1 << s) if x & 64 else r), p


def s16(v):
    return v - 65536 if v > 32767 else v


def broken(insns, hand, callee):
    """0 이 아닌 숫자가 든 자리를 객체로 쓰는 명령의 자리들. 확실한 것만: 어느 길로 와도 숫자일 때"""
    NUM = 1  # 0 이 아닌 숫자. 그 밖은 모두 '모름'으로 두고 적지 않는다
    seen = {0: {}}
    work = [0]
    bad = set()
    while work:
        pc = work.pop()
        state = dict(seen[pc])
        w = insns[pc]
        op = w & 255
        hi = w >> 8
        a, b = hi & 15, hi >> 4
        n = SIZE[op]
        nxt = [pc + n]
        dst = None
        val = None
        if op in (0x07, 0x08, 0x09):
            src = b if op == 7 else insns[pc + 1] if op == 8 else insns[pc + 2]
            if state.get(src) == NUM:
                bad.add(pc)
            dst = a if op == 7 else hi if op == 8 else insns[pc + 1]
        elif op in (0x01, 0x02, 0x03):
            src = b if op == 1 else insns[pc + 1] if op == 2 else insns[pc + 2]
            dst = a if op == 1 else hi if op == 2 else insns[pc + 1]
            val = state.get(src)
        elif op == 0x12:
            dst, val = a, NUM if b else None
        elif op in (0x13, 0x15):
            dst, val = hi, NUM if insns[pc + 1] else None
        elif op == 0x14:
            dst, val = hi, NUM if insns[pc + 1] or insns[pc + 2] else None
        elif 0x6E <= op <= 0x72 or 0x74 <= op <= 0x78:
            if op <= 0x72:
                q = insns[pc + 2]
                regs = [q & 15, q >> 4 & 15, q >> 8 & 15, q >> 12, a][:b]
            else:
                regs = list(range(insns[pc + 2], insns[pc + 2] + hi))
            kinds = [] if op in (0x71, 0x77) else ["L"]
            for t in callee(insns[pc + 1]):
                kinds += [t, ""] if t in "JD" else [t]
            for r, t in zip(regs, kinds):
                if t[:1] in ("L", "[") and state.get(r) == NUM:
                    bad.add(pc)
        elif op in (0x0E, 0x0F, 0x10, 0x11, 0x27):
            nxt = []
        elif op == 0x28:
            nxt = [pc + (hi - 256 if hi > 127 else hi)]
        elif op == 0x29:
            nxt = [pc + s16(insns[pc + 1])]
        elif op == 0x2A:
            nxt = [pc + struct.unpack("<i", struct.pack("<HH", insns[pc + 1], insns[pc + 2]))[0]]
        elif 0x32 <= op <= 0x3D:
            nxt.append(pc + s16(insns[pc + 1]))
        elif op in (0x2B, 0x2C):
            t = pc + struct.unpack("<i", struct.pack("<HH", insns[pc + 1], insns[pc + 2]))[0]
            k = insns[t + 1]
            first = t + 4 if op == 0x2B else t + 2 + 2 * k
            nxt += [pc + struct.unpack("<i", struct.pack("<HH", insns[first + 2 * i], insns[first + 2 * i + 1]))[0] for i in range(k)]
        # 그 밖에 값을 적는 명령은 '모름'으로 지운다
        elif 0x0A <= op <= 0x0D or op in (0x16, 0x17, 0x18, 0x19, 0x1A, 0x1B, 0x1C, 0x22) or 0x2D <= op <= 0x31 or 0x44 <= op <= 0x4A or 0x60 <= op <= 0x66 or 0x90 <= op <= 0xAF or 0xD8 <= op <= 0xE2 or op in (0xFE, 0xFF):
            dst = hi
        elif op in (0x04, 0x07, 0x20, 0x21, 0x23) or 0x52 <= op <= 0x58 or 0x7B <= op <= 0x8F or 0xB0 <= op <= 0xD7:
            dst = a
        elif op in (0x05,):
            dst = hi
        elif op == 0x06:
            dst = insns[pc + 1]
        before = state
        if dst is not None:
            state = dict(state)
            state.pop(dst, None)
            if op in (0x04, 0x05, 0x06, 0x0B, 0x16, 0x17, 0x18, 0x19) or 0x7D <= op <= 0x8F or 0x90 <= op <= 0xCF or op in (0x45, 0x53, 0x61):
                state.pop(dst + 1, None)
            if val:
                state[dst] = val
        for t in nxt:
            merge(seen, work, t, state)
        for s, e, h in hand:
            if s <= pc < e:
                merge(seen, work, h, before)
    return sorted(bad)


def merge(seen, work, t, state):
    if t not in seen:
        seen[t] = state
        work.append(t)
        return
    old = seen[t]
    new = {k: v for k, v in old.items() if state.get(k) == v}
    if len(new) != len(old):
        seen[t] = new
        work.append(t)


def main():
    top = int(sys.argv[2]) if len(sys.argv) > 2 else 5
    rows, wrong = [], []
    with zipfile.ZipFile(sys.argv[1]) as z:
        for name in z.namelist():
            if name.endswith(".dex"):
                for m, regs, _, insns, hand, callee in methods(z.read(name)):
                    if not m.startswith("Lcom/personal/"):
                        continue
                    rows.append((regs, len(insns), m))
                    if regs > 16:
                        wrong += ["%s 0x%X" % (m, pc) for pc in broken(insns, hand, callee)]
    rows.sort(reverse=True)
    for regs, size, m in rows[:top]:
        print("자리 %4d  명령 %6d  %s" % (regs, size, m))
    if not rows:
        sys.exit("앱의 코드를 찾지 못했어요")
    if wrong:
        print("\n".join(wrong[:20]))
        sys.exit("앱이 켜지자마자 꺼질 코드가 있어요 (%d곳). 큰 화면 함수를 나누세요" % len(wrong))
    print("함수 %d개 이상 없음" % len(rows))


if __name__ == "__main__":
    main()
