"""안드로이드판 코드와 자료를 아이폰판에서 같이 쓰게 옮긴다.

  python ios/tools/share.py          ios/build/shared 를 새로 만든다 (Gradle 이 컴파일하기 전에 부른다)
  python ios/tools/share.py --check  고칠 자리를 다 찾을 수 있는지만 본다

원본(app/)은 건드리지 않는다. 안드로이드에만 있는 부분만 자르거나 바꿔서 ios/build/shared 에 복사한다.
원본이 바뀌어 고칠 자리를 못 찾으면 멈추고 어디인지 알려 준다. 그때 아래 FILES 를 고친다.
"""
import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "app/src/main/java/com/personal/photocoach"
ASSETS = ROOT / "app/src/main/assets"
DRAWABLE = ROOT / "app/src/main/res/drawable-nodpi"
OUT = ROOT / "ios/build/shared"
PATCH = ROOT / "ios/coach-ios.json"
problems = []


def rep(old, new="", count=1):
    """글자 그대로 바꾸기. 나온 횟수가 다르면 멈춘다"""
    def run(text):
        n = text.count(old)
        if n != count:
            raise ValueError("%d번 있어야 하는데 %d번: %r" % (count, n, old[:80]))
        return text.replace(old, new)
    return run


def cut(start, end, new=""):
    """start 부터 end 바로 앞까지 자르기. end 가 None 이면 끝까지"""
    def run(text):
        if text.count(start) != 1:
            raise ValueError("자를 처음이 %d번: %r" % (text.count(start), start[:80]))
        a = text.index(start)
        b = len(text)
        if end is not None:
            b = text.find(end, a + len(start))
            if b < 0:
                raise ValueError("자를 끝이 없어요: %r" % end[:80])
        return text[:a] + new + text[b:]
    return run


def drop(*names):
    """안드로이드에만 있는 import 줄 빼기"""
    def run(text):
        for name in names:
            text, n = re.subn(r"^import %s(\.[\w.*]+| as \w+)?\n" % re.escape(name), "", text, flags=re.M)
            if n == 0:
                raise ValueError("import 가 없어요: " + name)
        return text
    return run


FIXED = 'com.personal.photocoach.ios.fixed1(%s)'

# 파일마다 고칠 것. 빈 목록이면 그대로 쓴다
FILES = {
    "coach/Coach.kt": [],
    "coach/Habits.kt": [],
    "coach/Limits.kt": [],
    "coach/Sky.kt": [],
    "coach/LookBack.kt": [
        rep('"%.1f초".format(java.util.Locale.US, ns / 1e9)', FIXED % "ns / 1e9" + ' + "초"'),
    ],
    "data/Content.kt": [
        drop("android.content.Context"),
        cut("        /** 장소 제안을 켰을 때만 읽는다 */", "        fun parseNow("),
        rep("fun load(context: Context): Content", "fun load(): Content"),
        rep("context.readAsset(", "com.personal.photocoach.ios.assetText(", 3),
        cut("        private fun Context.readAsset", "        internal fun parseTips"),
    ],
    "data/TryNow.kt": [
        drop("java.time.LocalDateTime"),
    ],
    "data/Looks.kt": [],
    "data/LookMemory.kt": [
        drop("java.util.Locale"),
        rep('"%.2f".format(Locale.US, it.value)', "((it.value * 100 + 0.5f).toInt() / 100f).toString()"),
    ],
    "data/Prefs.kt": [
        drop("android.content.Context"),
        rep("class Prefs(context: Context)", "class Prefs(private val sp: com.personal.photocoach.ios.Store)"),
        cut("    private val sp = context", "    private fun str("),
        # 주인공 살리기는 아이폰판에 없다
        drop("com.personal.photocoach.coach.SpotMood"),
        rep('    /** 주인공 살리기에서 마지막으로 고른 분위기 */\n    var spotMood: SpotMood\n        get() = SpotMood.of(sp.getString("spot_mood", null))\n        set(v) = sp.edit().putString("spot_mood", v.key).apply()\n'),
    ],
    "data/Settings.kt": [
        rep("촬영 모드, 타이머, 비율, 구도 버튼과 용어 모음까지 보여요.", "타이머, 비율 버튼과 용어 모음까지 보여요."),
        rep("ISO와 셔터 숫자, 프로 모드까지 다 보여요.", "ISO와 셔터 숫자까지 다 보여요."),
    ],
    "color/Grade.kt": [],
    # 파일에서 색 표를 읽는 부분은 빼고, 저장해 둔 필터를 여는 것만 쓴다
    "color/CubeFile.kt": [
        drop("java.io.BufferedInputStream", "java.io.InputStream", "java.util.Base64"),
        rep("Base64.getEncoder().encodeToString(rgb)", "kotlin.io.encoding.Base64.encode(rgb)"),
        rep("Base64.getDecoder().decode(text)", "kotlin.io.encoding.Base64.decode(text)"),
        cut("/**\n * 영상 편집 프로그램들이", None),
    ],
    "color/ColorLabPanel.kt": [
        drop("androidx.activity.compose.rememberLauncherForActivityResult", "androidx.activity.result.contract.ActivityResultContracts",
             "android.content.Context", "android.net.Uri", "android.provider.OpenableColumns",
             "androidx.compose.ui.platform.LocalContext", "androidx.compose.runtime.rememberCoroutineScope", "kotlinx.coroutines"),
        cut("    val context = LocalContext.current\n", "    Column(\n        modifier.fillMaxWidth().heightIn(max = maxHeight)"),
        rep('                    // 위 글자 줄에 맞게 버튼 안쪽 여백만큼 당긴다\n                    Row(Modifier.offset(x = (-12).dp)) { LinkButton("필터 파일 가져오기") { open.launch(arrayOf("*/*")) } }\n'),
        cut("/** 고른 파일의 이름", "private fun freeName("),
        rep("색을 만지고 저장하거나, 가지고 있는 라이트룸 프리셋(DNG, XMP)이나 색 표(CUBE) 파일을 가져오세요.", "색을 만지고 위의 저장을 누르면 여기에 모여요."),
    ],
    "camera/Comparison.kt": [],
    "camera/LookShader.kt": [
        drop("android.graphics", "android.hardware.HardwareBuffer", "android.media.ImageReader"),
        cut("    /** 미리보기용. [seed]", None, """    /** 미리보기용. 하나를 돌려 쓰니 그리는 쪽(메인)에서만 부른다 */
    fun forPreview(p: LookParams, w: Float, h: Float, seed: Float, comparison: Comparison? = null): RuntimeShader =
        preview.apply { setParams(p, w, h, seed, comparison) }

    /** 저장용. 부를 때마다 새로 만들어 뒤에서 돌려도 미리보기와 섞이지 않는다 */
    fun forSaving(p: LookParams, w: Float, h: Float): RuntimeShader = newShader().apply { setParams(p, w, h, 0f) }
}
"""),
        rep("import com.personal.photocoach.color.Grade\n", "import com.personal.photocoach.ios.RuntimeShader\nimport com.personal.photocoach.color.Grade\n"),
    ],
    "camera/FrameAnalyzer.kt": [
        drop("androidx.camera.core.ImageAnalysis", "androidx.camera.core.ImageProxy"),
        cut("/**\n * 밝기(Y) 판만 4칸마다", "/** 세로 미리보기를 시계 방향으로"),
        cut("fun statsFromBitmap(", "    var sum = 0L", "/** [px] 는 화면에 보이는 부분만 [w] x [h] 로 줄인 ARGB 픽셀 */\n"
            "fun statsFromPixels(px: IntArray, w: Int, h: Int, clockwise: Int): FrameStats {\n"),
    ],
    "device/DeviceProfile.kt": [
        rep('String.format(java.util.Locale.US, "%.1f", z)', FIXED % "z.toDouble()"),
    ],
    "sensors/Motion.kt": [
        drop("android.content.Context", "android.hardware", "kotlinx.coroutines", "kotlin.math"),
        cut("/**\n * 가속도로 기울기를", None),
    ],
    "ui/Tokens.kt": [
        rep("lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)",
            "lineBreak = LineBreak.Paragraph"),
    ],
    "ui/SquircleShape.kt": [],
    "ui/Icons.kt": [],
    "ui/Components.kt": [
        rep("import androidx.activity.compose.BackHandler", "import androidx.compose.ui.backhandler.BackHandler"),
        # 듀오는 시각과 배터리가 옆 띠에 있다. 시트가 그 띠를 덮지 않게 한다
        rep("                    .fillMaxWidth()\n                    .offset {", "                    .besideStrip()\n                    .fillMaxWidth()\n                    .offset {"),
        rep("                    .padding(8.dp)\n                    .fillMaxHeight()", "                    .besideStrip(start = side < 0, end = side > 0)\n                    .padding(8.dp)\n                    .fillMaxHeight()"),
        # 홈 막대 위로 빈 자리가 두 번 겹치지 않게, 글은 막대 아래까지 밀려 내려가게
        rep("                    .navigationBarsPadding()\n"),
        rep("                    .verticalScroll(scroll)\n                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)", "                    .verticalScroll(scroll)\n                    .sheetBottom()\n                    .padding(start = 20.dp, end = 20.dp)"),
        cut("/** [on] 인 동안 화면이 저절로 꺼지지 않게", "/**\n * 새 화면이 열릴 때"),
        rep("text = if (maxLines == 1 || big) text else remember(text) { keepLastWords(text) },", "text = remember(text, big) { com.personal.photocoach.ios.keepWords(text, big) },"),
    ],
    "ui/CompareView.kt": [],
    "ui/Micro.kt": [],
    "ui/CameraParts.kt": [
        drop("com.personal.photocoach.voice.VoiceState", "com.personal.photocoach.camera.ShutterFeedback"),
        # 안드로이드판의 찰과 칵 사이(ShutterFeedback.CLOSE_MS)
        rep("ShutterFeedback.CLOSE_MS", "55"),
        cut("/** 소리 크기까지 여기서만 읽는다.", "/** 피사체 한가운데를 가리지 않고"),
    ],
    "ui/LookStrip.kt": [],
    "ui/LooksSheet.kt": [
        rep("import androidx.compose.ui.platform.LocalConfiguration", "import androidx.compose.ui.platform.LocalWindowInfo"),
        rep("(LocalConfiguration.current.screenHeightDp * 0.5f).dp", "(LocalWindowInfo.current.containerDpSize.height * 0.5f)"),
        # 이 사진처럼 찍기, 찍은 사진에 입히기는 아이폰판에 아직 없다
        rep("val head = if (group == null && !fav) 1 else 0", "val head = 0"),
        cut('        if (group == null && !fav) item(key = "photo") {', "        if (cameras) {"),
        cut("    /** 이미 찍은 사진을 골라 색감을 입히기 */", "    /** 시트를 접고 카메라"),
    ],
    "ui/TermCard.kt": [
        rep('String.format(java.util.Locale.US, "%.1f초", ns / 1e9)', FIXED % "ns / 1e9" + ' + "초"'),
    ],
    "ui/PreviewTouch.kt": [],
    # 배율을 끌다가 칩 배율을 지났는지 보는 셈 하나만 쓴다
    "ui/Moves.kt": [
        cut("import android.content.ContentUris", "/** 배율이 [from] 에서"),
    ],
    "ui/GlossaryScreen.kt": [
        rep("import androidx.activity.compose.BackHandler", "import androidx.compose.ui.backhandler.BackHandler"),
        drop("java.time.LocalDateTime", "androidx.lifecycle.compose.LifecycleResumeEffect"),
        cut("    LifecycleResumeEffect(Unit) {", "    val now = remember(", """    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            hour = LocalDateTime.now().hour
        }
    }
"""),
    ],
    "ui/Practice.kt": [
        drop("android.content.res.Resources", "android.graphics.ImageDecoder", "android.util.LruCache",
             "androidx.compose.ui.graphics.asImageBitmap", "androidx.compose.ui.platform.LocalContext"),
        rep("    val res = LocalContext.current.resources\n"),
        rep("withContext(Dispatchers.IO) { runCatching { sampleOf(res, id, side) }", "withContext(Dispatchers.Default) { runCatching { sampleOf(id, side) }"),
        rep("private fun sampleOf(res: Resources, id: String, side: Int)", "private fun sampleOf(id: String, side: Int)"),
        cut("    val source = ImageDecoder.createSource(res,", "/** 카메라에 떠 있는 해 보기 카드",
            "    return com.personal.photocoach.ios.smallImage(alone ?: pairs.getValue(id).image, rightHalf = alone == null, side)\n}\n\n"),
        rep("import androidx.compose.ui.res.imageResource", "import com.personal.photocoach.ios.imageResource"),
        rep("import androidx.compose.ui.res.painterResource", "import com.personal.photocoach.ios.painterResource"),
    ],
    "ui/Stamp.kt": [
        drop("android.graphics.BitmapFactory", "androidx.compose.ui.graphics.asImageBitmap", "androidx.compose.ui.platform.LocalContext",
             "java.util.concurrent.ConcurrentHashMap"),
        rep("ConcurrentHashMap<String, Loaded>()", "HashMap<String, Loaded>()"),
        rep("    val assets = LocalContext.current.applicationContext.assets\n"),
        # 지도에 적는 일은 메인에서만 한다 (HashMap 은 여러 스레드가 함께 쓰면 깨진다)
        cut("        value = stamps[path] ?: withContext(Dispatchers.IO) {", "    }.value }", """        value = stamps[path] ?: withContext(Dispatchers.Default) {
            Loaded(runCatching { com.personal.photocoach.ios.assetImage(path) }.getOrNull())
        }.also { stamps[path] = it }
"""),
    ],
    "ui/FilmBody.kt": [
        drop("android.graphics.Bitmap", "android.net.Uri", "android.util.Size", "androidx.compose.ui.graphics.asImageBitmap",
             "androidx.compose.ui.platform.LocalContext"),
        cut("/** 방금 찍은 사진 */", None),
    ],
    "ui/OnboardingScreen.kt": [
        drop("android.Manifest", "android.content.pm.PackageManager", "androidx.activity.compose.rememberLauncherForActivityResult",
             "androidx.activity.result.contract.ActivityResultContracts", "androidx.compose.ui.platform.LocalContext",
             "androidx.core.content.ContextCompat"),
        rep("import androidx.activity.compose.BackHandler", "import androidx.compose.ui.backhandler.BackHandler"),
        rep("import androidx.compose.ui.res.painterResource", "import com.personal.photocoach.ios.painterResource"),
        rep("    val context = LocalContext.current\n"),
        # 듀오는 화면이 낮아 설명이 '다음' 버튼 밑으로 잘린다
        rep("aspectRatio(1.78f)", "aspectRatio(com.personal.photocoach.ios.lessonRatio())"),
        rep("                    VGap(24.dp)\n                    HorizonLesson()\n                    VGap(24.dp)", "                    VGap(16.dp)\n                    HorizonLesson()\n                    VGap(16.dp)"),
        # 권한은 카메라 화면이 열리면서 묻는다
        cut("    val ask = rememberLauncherForActivityResult(", "    BackHandler(page > 0)", "    val openCamera = { onDone(scene) }\n"),
    ],
    "ui/SettingsScreen.kt": [
        drop("androidx.activity.compose.rememberLauncherForActivityResult", "androidx.activity.result.contract.ActivityResultContracts",
             "android.content.Intent", "android.net.Uri", "android.provider.Settings", "androidx.compose.runtime.rememberCoroutineScope",
             "com.personal.photocoach.coach.PlaceBook", "com.personal.photocoach.data.Content", "com.personal.photocoach.sensors.Whereabouts",
             "kotlinx.coroutines", "androidx.compose.ui.platform.LocalContext", "com.personal.photocoach.camera.ShutterFeedback",
             "com.personal.photocoach.voice.VoiceExamples"),
        cut("    // 알림이나 세기를 고르면 그대로 한 번 들려주고", "    Column(Modifier.fillMaxSize().background(Ink.Bg)"),
        rep("하늘과 기압으로 날씨 보기", "하늘 색으로 날씨 보기"),
        rep("알아보고, 폰의 기압계로 날씨가 나빠지는 흐름을 봐요. 인터넷을 쓰지 않고, 기압 값과 시각만 이 폰에 12시간 남겨요.", "알아봐요. 인터넷을 쓰지 않아요."),
        cut("                PlaceRows(placeNudge) {", '            Section("화면") {', "            }\n\n"),
        # 화면 모양은 둘뿐이라 고르기 대신 켜고 끈다
        cut('                Sub("화면 모양")', '                Sub("버튼 이름 표시")',
            """                ToggleRow(Ic.MoreHoriz, LayoutStyle.PLAIN.label, LayoutStyle.PLAIN.desc, layout == LayoutStyle.PLAIN) {
                    layout = if (it) LayoutStyle.PLAIN else LayoutStyle.OPEN
                    prefs.layout = layout
                    Ink.plain = it
                }
                VGap(8.dp)
"""),
        rep("찰칵 소리를 내요. 크기는 아래에서 골라요. 폰이 무음이나 진동 모드면 안 나요.", "아이폰의 찰칵 소리를 내요."),
        rep("소리도 진동도 없이 찍어요. 조용한 곳에서 써요.", "진동 없이 찍어요. 한국과 일본에서 산 아이폰은 찰칵 소리를 끌 수 없어요."),
        rep("누르면 톡, 찍히면 찰칵 하고 두 박자로 울려요.", "찍을 때 손에 톡 하고 울려요."),
        rep("찰칵 소리와 진동이 같이 나요. 진짜 카메라를 누르는 느낌이에요. 폰이 무음이나 진동 모드면 진동만 나요.", "아이폰의 찰칵 소리와 진동이 같이 나요."),
        cut("                if (feedback.haptic) {", '                VGap(16.dp)\n                Sub("저장")'),
        rep("                        sample.shot(prefs.feel)\n"),
        cut('                ToggleRow(\n                    Ic.HdrOn, "Ultra HDR"', "                ToggleRow(Ic.Event"),
        rep(" 꺼도 Ultra HDR 사진에 색감을 입히면 원본이 남아요."),
        cut('            Section("말로 바꾸기") {', '            Section("더 보기") {'),
        rep('                LinkRow(Ic.FactCheck, "기기 점검", "이 폰에서 야간, 인물, HDR 처리와 RAW, 켈빈을 쓸 수 있는지 봐요.", onDeviceCheck)\n'),
        cut("/** 장소 제안 켜기, 지금 어디로 보이는지", "@Composable\nfun BackRow("),
    ],
}

# 아이폰에는 없는 이름. 옮긴 파일에 남아 있으면 컴파일이 깨지니 미리 잡는다
BANNED = re.compile(r"\b(android\.(?!x)|androidx\.(activity|camera|core|media3|exifinterface)\.|java\.|LocalContext|LocalConfiguration|LocalView|LocalActivity|Dispatchers\.IO|R\.raw|삼성|S25)")


def kotlin():
    out = {}
    for name, edits in FILES.items():
        text = (SRC / name).read_text(encoding="utf-8").replace("\r\n", "\n")
        for i, edit in enumerate(edits):
            try:
                text = edit(text)
            except ValueError as e:
                problems.append("%s 의 %d번째 고침: %s" % (name, i + 1, e))
        # Math, System 처럼 자바에만 있는 이름의 대역 (ios/src/.../ios/Platform.kt)
        text = re.sub(r"^(package .+)$", r"\1\n\nimport com.personal.photocoach.ios.*", text, count=1, flags=re.M)
        for n, line in enumerate(text.split("\n"), 1):
            code = re.sub(r"^\s*(\*|//|/\*).*$|//.*$|/\*\*.*\*/", "", line)
            m = BANNED.search(code)
            if m and name != "device/DeviceProfile.kt" and "이 모드에서는 직접" not in code:
                problems.append("%s:%d 에 %s 이(가) 남았어요: %s" % (name, n, m.group(0), line.strip()[:90]))
        out["com/personal/photocoach/" + name] = "// share.py 가 만든 파일. 고칠 때는 app/ 의 원본을 고친다\n" + text
    pics = sorted(p.name for p in DRAWABLE.iterdir() if p.suffix in (".jpg", ".webp"))
    out["com/personal/photocoach/R.kt"] = (
        "// share.py 가 만든 파일\npackage com.personal.photocoach\n\nobject R {\n    @Suppress(\"ClassName\")\n    object drawable {\n"
        + "".join("        const val %s = %d\n" % (Path(p).stem, i) for i, p in enumerate(pics))
        + "    }\n    val files = listOf(" + ", ".join('"%s"' % p for p in pics) + ")\n}\n")
    return out, pics


def coach():
    """tips.json, terms.json, looks.json 에 아이폰용 문구를 덮는다. null 은 지우기"""
    patch = json.loads(PATCH.read_text(encoding="utf-8"))
    out = {}
    for name in ("tips", "terms", "looks"):
        data = json.loads((ASSETS / "coach" / (name + ".json")).read_text(encoding="utf-8"))
        by_id = {x["id"]: x for x in data[name]}
        for key, change in patch[name].items():
            if key not in by_id:
                problems.append("%s.json 에 %s 이(가) 없어요 (coach-ios.json)" % (name, key))
                continue
            for field, value in change.items():
                if value is None:
                    if by_id[key].pop(field, None) is None:
                        problems.append("%s.json 의 %s 에 %s 이(가) 없어요" % (name, key, field))
                else:
                    by_id[key][field] = value
        for x in data[name]:
            said = json.dumps(x, ensure_ascii=False)
            for word in ("0.6배", "S25", "삼성", "갤럭시", "프로 모드", "인물 모드로", "야간 모드로", "HDR 모드", "기압계"):
                if word in said:
                    problems.append("%s.json 의 %s 에 '%s' 이(가) 남았어요" % (name, x["id"], word))
            if name == "looks" and x.get("mode"):
                problems.append("looks.json 의 %s 이(가) 없는 촬영 모드를 권해요" % x["id"])
            if name == "tips" and (x.get("action") or {}).get("type") == "mode":
                problems.append("tips.json 의 %s 이(가) 없는 촬영 모드를 권해요" % x["id"])
        if name == "terms":
            # 아이폰판에서 해 볼 수 없는 연습은 때에 맞춰 권하지 않는다
            able = {x["id"] for x in data["terms"] if x.get("go")}
            for x in data["terms"]:
                if x.get("goMode"):
                    problems.append("terms.json 의 %s 이(가) 없는 촬영 모드로 해 보기를 열어요" % x["id"])
            for part in data["now"].values():
                part["ids"] = [i for i in part["ids"] if i in able]
        out[name + ".json"] = json.dumps(data, ensure_ascii=False, indent=1)
    return out


def main():
    code, pics = kotlin()
    words = coach()
    if problems:
        sys.exit("아이폰판으로 옮기지 못했어요:\n  " + "\n  ".join(problems))
    if "--check" in sys.argv:
        print("맞아요: 코드 %d개, 문구 %d개" % (len(code), len(words)))
        return
    if OUT.exists():
        shutil.rmtree(OUT)
    for name, text in code.items():
        p = OUT / "kotlin" / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(text.encode("utf-8"))
    assets = OUT / "assets"
    (assets / "coach").mkdir(parents=True)
    for name, text in words.items():
        (assets / "coach" / name).write_bytes(text.encode("utf-8"))
    for name in ("stamps", "scenes"):
        shutil.copytree(ASSETS / name, assets / name)
    (assets / "drawable").mkdir()
    for p in pics:
        shutil.copyfile(DRAWABLE / p, assets / "drawable" / p)
    print("옮겼어요: 코드 %d개, 문구 %d개, 그림 %d개" % (len(code), len(words), len(pics)))


main()
