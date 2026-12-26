# -*- coding: utf-8 -*-
"""가상 폰 시험에 쓰는 사람과 음식 사진 여덟 장. 코덱스로 만든 그림이고 실제 인물이 아니다. 앱에는 들어가지 않는다.

  python tools/make_people.py <원본 폴더>     # work/photo-coach-assets/people-2026-12-26 (저장소 밖)
"""
import os
import sys
from PIL import Image

src = sys.argv[1]
out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "androidTest", "assets", "people")
os.makedirs(out, exist_ok=True)
for k in ("sun", "back", "indoor", "group", "passerby", "rain", "far", "food"):
    im = Image.open(os.path.join(src, "t_" + k + ".png")).convert("RGB")
    if k == "group":
        # 가운데 사람 옷에 생긴 상표처럼 보이는 무늬를 바로 옆 천으로 덮는다
        im.paste(im.crop((902, 822, 938, 884)), (868, 822))
    im.thumbnail((960, 960), Image.LANCZOS)
    p = os.path.join(out, k + ".webp")
    im.save(p, quality=80, method=6)
    print(k, im.size, os.path.getsize(p) // 1024, "KB")

# 틀리기 쉬운 사진 백 장(hard-2026-12-26)에서 넷만. 나머지는 tools/subjects_pc.py 로 PC 에서 본다
more = {"tiny": "far2_1", "mother": "duo_3", "hold": "hand_4", "stranger": "street2_2"}
for k, f in more.items():
    im = Image.open(os.path.join(src, "..", "hard-2026-12-26", "second", "cells", f + ".png")).convert("RGB")
    p = os.path.join(out, k + ".webp")
    im.save(p, quality=80, method=6)
    print(k, im.size, os.path.getsize(p) // 1024, "KB")
