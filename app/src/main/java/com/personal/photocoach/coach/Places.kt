package com.personal.photocoach.coach

import org.json.JSONObject
import java.time.Instant
import java.time.MonthDay
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** 알아낸 곳. 이 값은 메모리에만 두고 저장하지 않는다 */
data class Place(val city: String, val cc: String, val lat: Double, val lon: Double, val spot: Town? = null) {
    val country get() = if (cc == "JP") "일본" else "한국"
    /** 한글 이름을 모르는 도시는 나라 이름으로 부른다 */
    val label get() = city.ifBlank { country }
}

data class NudgeText(val look: String, val text: String)
class Town(val name: String, val cc: String, val lat: Double, val lon: Double, val km: Double, val day: NudgeText?, val night: NudgeText?)
private class City(val name: String, val cc: String, val lat: Double, val lon: Double, val people: Int)
private class Season(val cc: String, val from: MonthDay, val to: MonthDay, val nudge: NudgeText)

/** 화면에 띄울 제안 하나 */
data class Nudge(val text: String, val lookId: String, val golden: Boolean)

/** 그날의 해 뜨는 때와 지는 때 (밀리초) */
data class Sun(val rise: Long, val set: Long)

/**
 * 폰 안의 자료만으로 나라와 도시를 알아보고 어울리는 색감을 고른다. 한국과 일본만 안다.
 * 자리표는 places.json(GeoNames), 문장은 nudges.json. 인터넷을 쓰지 않는다.
 */
class PlaceBook(placesJson: String, nudgesJson: String) {
    private val cities: List<City>
    private val spots: List<Town>
    private val seasons: List<Season>
    private val countries: Map<String, Pair<NudgeText?, NudgeText?>>
    private val golden: NudgeText

    /** 문장이 가리키는 색감 id 전부 (시험용) */
    val lookIds: Set<String>

    init {
        val a = JSONObject(placesJson).getJSONArray("cities")
        cities = List(a.length()) { i ->
            val c = a.getJSONArray(i)
            City(c.getString(0), c.getString(1), c.getDouble(2), c.getDouble(3), c.getInt(4))
        }
        val root = JSONObject(nudgesJson)
        fun text(o: JSONObject?) = o?.let { NudgeText(it.getString("look"), it.getString("text")) }
        golden = text(root.getJSONObject("golden"))!!
        val s = root.getJSONArray("spots")
        spots = List(s.length()) { i ->
            val o = s.getJSONObject(i)
            Town(o.getString("name"), o.getString("cc"), o.getDouble("lat"), o.getDouble("lon"), o.getDouble("km"),
                text(o.optJSONObject("day")), text(o.optJSONObject("night")))
        }
        val e = root.getJSONArray("seasons")
        seasons = List(e.length()) { i ->
            val o = e.getJSONObject(i)
            Season(o.getString("cc"), MonthDay.parse("--" + o.getString("from")), MonthDay.parse("--" + o.getString("to")), text(o)!!)
        }
        val n = root.getJSONObject("countries")
        countries = n.keys().asSequence().associateWith { k -> n.getJSONObject(k).let { text(it.optJSONObject("day")) to text(it.optJSONObject("night")) } }
        lookIds = (spots.flatMap { listOf(it.day, it.night) } + seasons.map { it.nudge } +
            countries.values.flatMap { it.toList() } + golden).mapNotNull { it?.look }.toSet()
    }

    /** 어디인지. 한국과 일본 도시에서 [MAX_KM] 넘게 떨어져 있으면 모른다고 한다 */
    fun find(lat: Double, lon: Double): Place? {
        val near = cities.minByOrNull { km(lat, lon, it.lat, it.lon) } ?: return null
        if (km(lat, lon, near.lat, near.lon) > MAX_KM) return null
        spots.filter { it.cc == near.cc }
            .map { it to km(lat, lon, it.lat, it.lon) / it.km }
            .filter { it.second <= 1 }.minByOrNull { it.second }?.first
            ?.let { return Place(it.name, it.cc, lat, lon, it) }
        // 큰 도시 바로 옆 작은 동네보다 큰 도시로 부르되, 멀어지면 가까운 곳이 이긴다
        val best = cities.filter { it.cc == near.cc && km(lat, lon, it.lat, it.lon) < 40 }
            .maxByOrNull { val d = km(lat, lon, it.lat, it.lon) + 4; it.people / (d * d) } ?: near
        return Place(best.name, best.cc, lat, lon)
    }

    /**
     * 지금 띄울 제안. 노을이 먼저, 그다음 장소와 철.
     * @param placeDone 오늘 장소 제안을 이미 했다, @param goldenDone 오늘 노을 제안을 이미 했다
     */
    fun nudge(p: Place, now: Long, zone: ZoneId, placeDone: Boolean, goldenDone: Boolean, lookName: (String) -> String?): Nudge? {
        val sun = sunTimes(p.lat, p.lon, now)
        fun make(t: NudgeText?, min: Int = 0, golden: Boolean = false): Nudge? {
            val look = t?.let { lookName(it.look) } ?: return null
            return Nudge(t.text.replace("{city}", p.label).replace("{look}", look).replace("{min}", min.toString()), t.look, golden)
        }
        if (sun != null && !goldenDone) {
            val left = ((sun.set - now) / 60_000.0).roundToInt()
            if (left in 5..GOLDEN_MIN) make(golden, left, true)?.let { return it }
        }
        if (placeDone) return null
        val night = sun != null && (now > sun.set + TWILIGHT_MS || now < sun.rise - TWILIGHT_MS)
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val md = MonthDay.from(date)
        // 홋카이도와 오키나와(북위 30도 아래)는 벚꽃과 단풍 때가 많이 달라 뺀다
        val season = if (night || p.lat > 41 || p.lat < 30) null else seasons.firstOrNull { it.cc == p.cc && md >= it.from && md <= it.to }?.nudge
        val spot = p.spot?.let { if (night) it.night else it.day }
        // 이름난 도시에서는 철 제안과 도시 제안을 하루씩 번갈아
        if (season != null && (spot == null || date.dayOfYear % 2 == 0)) return make(season)
        return make(spot) ?: make(countries[p.cc]?.let { if (night) it.second else it.first })
    }

    companion object {
        const val MAX_KM = 80.0
        /** 해 지기 몇 분 전부터 노을을 알리나 */
        const val GOLDEN_MIN = 45
        private const val TWILIGHT_MS = 25 * 60_000L

        /** 가까운 거리면 충분히 맞는 어림 (평평하게 펴서 잰다) */
        internal fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double =
            hypot((aLat - bLat) * 111.2, (aLon - bLon) * 111.2 * cos((aLat + bLat) / 2 * PI / 180))

        /**
         * 그곳의 그날 해 뜨고 지는 때. NOAA 가 공개한 어림 식(몇 분 안쪽 오차).
         * 해가 지지 않거나 뜨지 않는 곳이면 null.
         */
        fun sunTimes(lat: Double, lon: Double, now: Long): Sun? {
            val r = PI / 180
            // 경도로 어림한 그곳의 날짜. 기기 시간대가 달라도 맞는다
            val day = floor(now / 86_400_000.0 + lon / 360)
            val jc = (day + 2440588.0 - lon / 360 - 2451545.0) / 36525
            val l = (280.46646 + jc * 36000.76983) % 360
            val m = 357.52911 + jc * 35999.05029
            val c = sin(m * r) * 1.914602 + sin(2 * m * r) * 0.019993
            val tilt = 23.43929 - 0.0130042 * jc
            val dec = asin(sin(tilt * r) * sin((l + c) * r))
            val y = tan(tilt / 2 * r).let { it * it }
            val e = 0.016708634
            val eq = 4 / r * (y * sin(2 * l * r) - 2 * e * sin(m * r) + 4 * e * y * sin(m * r) * cos(2 * l * r))
            val h = cos(90.833 * r) / (cos(lat * r) * cos(dec)) - tan(lat * r) * tan(dec)
            if (h < -1 || h > 1) return null
            val half = acos(h) / r * 4
            val noon = 720 - 4 * lon - eq
            fun at(min: Double) = (day * 86_400_000L + min * 60_000).toLong()
            return Sun(at(noon - half), at(noon + half))
        }
    }
}
