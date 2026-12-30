package com.personal.photocoach.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 장면. 1단계는 사용자가 위쪽 칩으로 고른다 (자동 판별은 3단계) */
enum class Scene(val id: String, val label: String) {
    LANDSCAPE("landscape", "풍경"),
    PEOPLE("people", "인물"),
    FULLBODY("fullbody", "전신"),
    FOOD("food", "음식"),
    TRAVEL("travel", "여행"),

    /** 물건, 소품, 제품 (정물) */
    OBJECT("object", "오브제"),
    ;

    companion object {
        fun of(id: String?): Scene = entries.firstOrNull { it.id == id } ?: LANDSCAPE
    }
}

/** 안내 단추가 하는 일 */
sealed interface TipAction {
    /** 밝기(노출 보정)를 이 값(EV)으로 맞춘다 */
    data class Exposure(val ev: Float) : TipAction

    /** 배율을 이 값으로 바꾼다 */
    data class Zoom(val ratio: Float) : TipAction

    /** 촬영 모드를 바꾼다 (camera/Modes.kt 의 id: night, portrait, hdr ...) */
    data class Mode(val id: String) : TipAction
}

/**
 * 안내 한 줄. 문장은 assets/coach/tips.json 에 있어서 코드를 안 건드리고 고칠 수 있다.
 * [signal] 은 코드(coach/Signals.kt)가 켜고 끄는 상황 이름이다.
 */
data class Tip(
    val id: String,
    val signal: String,
    val scenes: Set<Scene>,
    /** 클수록 먼저. 50 이상은 '고쳐 볼 것', 50 미만은 '알아 두면 좋은 것' */
    val priority: Int,
    val text: String,
    val why: String,
    val action: TipAction?,
    val actionLabel: String?,
    val term: String?,
) {
    val isWarning: Boolean get() = priority >= 50
}

/** 직접 해 보기 종류 */
enum class TryKind { EXPOSURE, ISO, SHUTTER, WB, ZOOM, NONE }

/**
 * 용어 찾기. 이름이나 영어가 맞는 것이 앞, 뜻풀이에만 있는 것이 뒤.
 * 띄어쓰기와 대소문자는 가리지 않고, 아직 덜 친 글자(조리ㄱ)의 홀로 선 자음과 모음은 뺀다.
 */
fun findTerms(terms: List<Term>, query: String): List<Term> {
    fun flat(s: String) = s.filterNot { it.isWhitespace() }.lowercase()
    val q = flat(query).trimEnd { it in 'ㄱ'..'ㅣ' }
    if (q.isEmpty()) return if (query.isBlank()) terms else emptyList()
    val (named, rest) = terms.partition { q in flat(it.name) || q in flat(it.en) }
    val (plain, others) = rest.partition { q in flat(it.plain) }
    return named + plain + others.filter { q in flat(it.oneLine) || q in flat(it.whenToUse) }
}

/** 용어 카드. assets/coach/terms.json */
data class Term(
    val id: String,
    val name: String,
    /** 영어 이름. 화면에는 '한글(영어)' 로 보인다 */
    val en: String,
    val plain: String,
    val oneLine: String,
    val up: String,
    val down: String,
    val whenToUse: String,
    val tryKind: TryKind,
    val lesson: List<String>,
    /** 사진으로 연습하기의 질문 */
    val ask: String,
    /** 고른 뒤 사진 밑에 나오는 이름. 사진 둘이면 둘째가 권하는 쪽 */
    val choices: List<String>,
    /** 용어 모음에서 묶는 갈래 (terms.json 의 kinds) */
    val kind: String = "",
    /** 카드 맨 아래에서 이어 볼 용어 */
    val see: List<String> = emptyList(),
    /** 카메라에서 해 보기: 몸을 어떻게 움직여 찍을지 한 줄. 비어 있으면 해 볼 것이 없다 */
    val go: String = "",
    /** 해 볼 때 맞춰 둘 장면과 촬영 모드. null 이면 그대로 둔다 */
    val goScene: Scene? = null,
    val goMode: String? = null,
    /** 해 보는 동안 켜 둘 안내선: grid(격자), center(가운데 십자), level(수평선) */
    val goGuide: String? = null,
) {
    /** 노출 보정(Exposure Compensation) */
    val title: String get() = if (en.isBlank() || en == name) name else "$name($en)"
}

class Content(val tips: List<Tip>, val terms: List<Term>, val looks: List<Look>, val framing: Map<String, List<String>>,
    /** 구도를 추천한 까닭 */
    val reasons: Map<String, String>,
    /** AI 가 알아보는 것의 번호와 화면 이름. 여기 없는 것은 주인공으로 잡지 않는다 */
    val subjects: Map<Int, String>,
    /** 장면마다 어울리는 색감 id 몇 개 */
    val picks: Map<String, List<String>>,
    /** 찍은 뒤 돌아보기 카드의 문장 */
    val review: Map<String, String>,
    /** 이 사진처럼 찍기 카드의 문장 */
    val recipe: Map<String, String>,
    /** 2초 영상 화면의 문장 */
    val vlog: Map<String, String>,
    /** 주인공 살리기 카드의 문장 */
    val spotlight: Map<String, String>,
    /** 한 장에서 구도 찾기의 문장 */
    val quiz: Map<String, String>,
    /** 자리를 바꿔 더 찍기의 문장 */
    val series: Map<String, String>,
    /** 결과 카드의 문장 */
    val card: Map<String, String>,
    /** 용어 갈래의 이름. 순서도 이대로 보인다 */
    val kinds: Map<String, String> = emptyMap(),
    /** 때에 맞춰 권하는 연습 */
    val now: Map<String, TryList> = emptyMap(),
    /** 처음 안내에서 장면마다 무엇을 알려 주는지 */
    val scenes: Map<String, String> = emptyMap(),
    /** 찍은 사진에 색감 입히기의 문장 */
    val recolor: Map<String, String> = emptyMap(),
    /** 수평과 자르기의 문장 */
    val cut: Map<String, String> = emptyMap(),
    /** 선 그림의 문장 */
    val lines: Map<String, String> = emptyMap()) {
    private val termById = terms.associateBy { it.id }
    private val lookById = looks.associateBy { it.id }
    fun term(id: String?): Term? = id?.let { termById[it] }
    /** [t] 와 같이 보면 좋은 용어 */
    fun beside(t: Term): List<Term> = t.see.mapNotNull { termById[it] }
    fun look(id: String?): Look? = id?.let { lookById[it] }

    companion object {
        /** 장소 제안을 켰을 때만 읽는다 */
        fun placeBook(context: Context) =
            com.personal.photocoach.coach.PlaceBook(context.readAsset("coach/places.json"), context.readAsset("coach/nudges.json"))

        fun parseNow(o: JSONObject): Map<String, TryList> = o.keys().asSequence().associateWith {
            val one = o.getJSONObject(it)
            TryList(one.getString("say"), one.getJSONArray("ids").strings())
        }

        fun load(context: Context): Content {
            val root = JSONObject(context.readAsset("coach/tips.json"))
            val tips = parseTips(root)
            val guides = root.getJSONObject("framing")
            val framing = guides.keys().asSequence().associateWith { guides.getJSONArray(it).strings() }
            val termRoot = JSONObject(context.readAsset("coach/terms.json"))
            val terms = parseTerms(termRoot)
            val looks = Looks.parse(context.readAsset("coach/looks.json"))
            val why = root.getJSONObject("reasons")
            val reasons = why.keys().asSequence().associateWith { why.getString(it) }
            val sets = root.getJSONObject("picks")
            val picks = sets.keys().asSequence().associateWith { k -> sets.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
            val names = root.getJSONObject("subjects")
            val subjects = names.keys().asSequence().associate { it.toInt() to names.getString(it) }
            val film = root.getJSONObject("vlog")
            val vlog = film.keys().asSequence().associateWith { film.getString(it) }
            val cook = root.getJSONObject("recipe")
            val recipe = cook.keys().asSequence().associateWith { cook.getString(it) }
            val back = root.getJSONObject("review")
            val review = back.keys().asSequence().associateWith { back.getString(it) }
            val spot = root.getJSONObject("spotlight")
            val spotlight = spot.keys().asSequence().associateWith { spot.getString(it) }
            fun words(name: String) = root.getJSONObject(name).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
            val kinds = termRoot.getJSONObject("kinds")
            return Content(tips, terms, looks, framing, reasons, subjects, picks, review, recipe, vlog, spotlight,
                words("quiz"), words("series"), words("card"), kinds.keys().asSequence().associateWith { kinds.getString(it) },
                parseNow(termRoot.getJSONObject("now")), words("scenes"), words("recolor"), words("cut"), words("lines"))
        }

        private fun Context.readAsset(path: String): String =
            assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

        internal fun parseTips(json: JSONObject): List<Tip> {
            val arr = json.getJSONArray("tips")
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val scenes = o.optJSONArray("scenes").strings()
                val actionObj = o.optJSONObject("action")
                val action: TipAction? = when (actionObj?.optString("type")) {
                    "exposure" -> TipAction.Exposure(actionObj.getDouble("value").toFloat())
                    "zoom" -> TipAction.Zoom(actionObj.getDouble("value").toFloat())
                    "mode" -> TipAction.Mode(actionObj.getString("value"))
                    else -> null
                }
                Tip(
                    id = o.getString("id"),
                    signal = o.getString("signal"),
                    scenes = if (scenes.isEmpty() || "all" in scenes) Scene.entries.toSet()
                    else scenes.map { Scene.of(it) }.toSet(),
                    priority = o.optInt("priority", 50),
                    text = o.getString("text"),
                    why = o.optString("why", ""),
                    action = action,
                    actionLabel = actionObj?.optString("label")?.takeIf { it.isNotBlank() },
                    term = o.optString("term", "").takeIf { it.isNotBlank() },
                )
            }
        }

        private fun parseTerms(root: JSONObject): List<Term> {
            val arr = root.getJSONArray("terms")
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Term(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    en = o.optString("en", ""),
                    plain = o.optString("plain", ""),
                    oneLine = o.getString("oneLine"),
                    up = o.optString("up", ""),
                    down = o.optString("down", ""),
                    whenToUse = o.optString("when", ""),
                    lesson = o.optJSONArray("lesson").strings(),
                    ask = o.optString("ask", ""),
                    kind = o.optString("kind", ""),
                    see = o.optJSONArray("see").strings(),
                    go = o.optString("go", ""),
                    goScene = o.optString("goScene").takeIf { it.isNotEmpty() }?.let { Scene.of(it) },
                    goMode = o.optString("goMode").takeIf { it.isNotEmpty() },
                    goGuide = o.optString("goGuide").takeIf { it.isNotEmpty() },
                    choices = o.optJSONArray("choices").strings(),
                    tryKind = when (o.optString("try")) {
                        "exposure" -> TryKind.EXPOSURE
                        "iso" -> TryKind.ISO
                        "shutter" -> TryKind.SHUTTER
                        "wb" -> TryKind.WB
                        "zoom" -> TryKind.ZOOM
                        else -> TryKind.NONE
                    },
                )
            }
        }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else (0 until length()).map { getString(it) }
    }
}
