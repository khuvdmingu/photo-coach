# -*- coding: utf-8 -*-
"""가상 폰에서 뽑은 화면 나무(shots/trees)에서 화면 읽기(TalkBack)가 제대로 읽지 못할 것을 찾는다.

  python3 tools/names.py shots/trees

- 이름 없음: 누르거나 끌 수 있는데 읽을 말이 없다
- 이름 겹침: 한 화면에 같은 이름의 버튼이 둘 이상이다
- 상태 없음: 켜고 끄는 것인데 켜짐과 꺼짐을 알리지 않는다
화면에 있는 것만 본다. 실제로 읽는 소리와 차례는 폰에서 들어 봐야 한다.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

APP = "com.personal.photocoach"


def words(n, top=True):
    """화면 읽기가 이 자리에서 읽을 말. 안에 따로 누르는 것이 있으면 그 말은 빼고 읽는다"""
    if not top and (n.get("clickable") == "true" or n.get("checkable") == "true"):
        return []
    own = n.get("content-desc") or n.get("text")
    if own:
        return [own]
    return [w for c in n for w in words(c, False)]


def look(path):
    root = ET.parse(path).getroot()
    names, found = {}, []
    for n in root.iter("node"):
        if n.get("package") != APP:
            continue
        kind = n.get("class", "").split(".")[-1]
        acts = n.get("clickable") == "true" or n.get("checkable") == "true" or kind in ("SeekBar", "Switch", "EditText")
        b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]
        if not acts or len(b) != 4 or b[2] <= b[0] or b[3] <= b[1]:
            continue
        name = " ".join(words(n)).replace("\u00a0", " ").strip()
        where = "%s %s" % (kind, n.get("bounds"))
        if not name:
            found.append(("이름 없음", where))
        else:
            names.setdefault(name, []).append(where)
        if kind in ("Switch", "CheckBox", "RadioButton") and n.get("checkable") != "true" and n.get("selected") != "true":
            found.append(("상태 없음", name + " " + where))
    found += [("이름 겹침", "%s: %s" % (k, ", ".join(v))) for k, v in names.items() if len(v) > 1]
    return found, names


def main():
    folder, total, seen = sys.argv[1], 0, {}
    files = sorted(os.listdir(folder))
    for f in files:
        found, names = look(os.path.join(folder, f))
        total += len(names)
        for kind, what in found:
            seen.setdefault((kind, re.sub(r"\[\d.*?\]\[.*?\]", "", what)), []).append((f[:-4], what))
    for (kind, _), at in sorted(seen.items()):
        print("%s | %s | %d곳: %s" % (kind, at[0][1], len(at), ", ".join(a for a, _ in at[:4])))
    print("화면 %d장, 버튼 %d개, 찾은 것 %d가지" % (len(files), total, len(seen)))


if __name__ == "__main__":
    main()
