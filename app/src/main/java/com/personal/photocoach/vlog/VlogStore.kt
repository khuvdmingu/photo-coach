package com.personal.photocoach.vlog

import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 2초 컷 하나. 파일 이름이 찍은 시각이다 */
data class Clip(val file: File, val day: LocalDate, val time: LocalTime) {
    /** 영상에 넣는 글자: 14:05 */
    val label: String get() = time.format(HM)

    companion object {
        private val HM = DateTimeFormatter.ofPattern("HH:mm")
    }
}

/**
 * 컷을 날짜 폴더에 모아 둔다: vlog/2026-12-22/140533.mp4
 * 앱 안쪽 저장 공간이라 갤러리에는 안 보이고, 이어 붙인 영상만 갤러리에 저장한다. 앱을 지우면 컷도 지워진다.
 */
class VlogStore(private val root: File) {
    init {
        // 찍다가 앱이 죽어 남은 반쪽 컷(.part)은 열 수 없어 잇기를 막으니 지운다. 화면에 들어올 때라 찍는 중인 것은 없다
        root.walk().filter { it.isFile && it.name.endsWith(PART) }.forEach { it.delete() }
        sweep()
    }

    /** 찍는 동안 쓸 자리. 2초를 다 찍으면 [newFile] 이름으로 바꾼다 (목록에는 .mp4 만 보인다) */
    fun partOf(file: File): File = File(file.path + PART)

    /** 여행을 가서 시계가 뒤로 가면 같은 시각의 컷이 이미 있을 수 있다. 덮어쓰지 않게 1초씩 미룬다 */
    fun newFile(day: LocalDate, time: LocalTime): File {
        val dir = File(root, day.toString()).apply { mkdirs() }
        return generateSequence(time) { it.plusSeconds(1) }.map { File(dir, it.format(NAME) + ".mp4") }
            .first { !it.exists() && !File(it.path + GONE).exists() }
    }

    /** 컷이 있는 날, 요즘 것부터 */
    fun days(): List<LocalDate> = root.listFiles().orEmpty()
        .mapNotNull { d -> runCatching { LocalDate.parse(d.name) }.getOrNull()?.takeIf { clips(it).isNotEmpty() } }
        .sortedDescending()

    /** 그날 찍은 컷. 찍은 차례대로이고, [move] 로 옮긴 적이 있으면 그 차례대로. 옮긴 뒤에 찍은 것은 맨 뒤에 붙는다 */
    fun clips(day: LocalDate): List<Clip> = names(day)
        .map { (name, time) -> Clip(File(File(root, day.toString()), name), day, time) }
        .filter { it.file.length() > 0 }

    /** 그날의 차례. 방금 지워 되돌릴 수 있는 컷도 제자리에 든다. 빼면 되돌렸을 때 맨 뒤로 간다 */
    private fun names(day: LocalDate): List<Pair<String, LocalTime>> = File(root, day.toString()).listFiles().orEmpty()
        .map { it.name.removeSuffix(GONE) }.filter { it.endsWith(".mp4") }.distinct()
        .mapNotNull { n -> runCatching { LocalTime.parse(n.removeSuffix(".mp4"), NAME) }.getOrNull()?.let { n to it } }
        .sortedBy { it.second }
        .let { all ->
            val order = orderOf(day).takeIf { it.exists() }?.let { f -> runCatching { f.readLines() }.getOrNull() } ?: return@let all
            all.sortedBy { (n, _) -> order.indexOf(n).let { if (it < 0) order.size else it } }
        }

    private fun orderOf(day: LocalDate) = File(File(root, day.toString()), ORDER)

    /** 컷을 앞(-1)이나 뒤(+1)로 한 칸 옮긴다. 더 갈 데가 없으면 false */
    fun move(clip: Clip, by: Int): Boolean {
        val all = clips(clip.day)
        val at = all.indexOfFirst { it.file == clip.file }
        if (at < 0 || at + by !in all.indices) return false
        val beside = all[at + by].file.name
        val list = names(clip.day).map { it.first }.toMutableList()
        list.remove(clip.file.name)
        list.add(list.indexOf(beside) + if (by > 0) 1 else 0, clip.file.name)
        return write(clip.day, list)
    }

    /** 방금 찍은 컷이 맨 뒤에 오게 한다. 여행지에서 시계가 뒤로 가면 시각만으로는 앞에 끼어든다 */
    fun shot(file: File) {
        val day = runCatching { LocalDate.parse(file.parentFile?.name) }.getOrNull() ?: return
        val list = names(day).map { it.first }.toMutableList()
        if (list.lastOrNull() == file.name || !list.remove(file.name)) return
        write(day, list + file.name)
    }

    private fun write(day: LocalDate, names: List<String>): Boolean {
        // 자리가 모자라 쓰다 말면 앞서 정한 차례까지 잃는다. 다 쓴 다음에 바꿔 넣는다
        val next = File(orderOf(day).path + ".new")
        val done = runCatching { next.writeText(names.joinToString("\n")) }.isSuccess && next.renameTo(orderOf(day))
        if (!done) next.delete()
        return done
    }

    /** 목록에서 빼되 [sweep] 하기 전에는 [restore] 로 되돌릴 수 있다. 지나간 순간은 다시 찍을 수 없어서 */
    fun delete(clip: Clip) {
        sweep()
        clip.file.renameTo(File(clip.file.path + GONE))
    }

    /** 방금 지운 컷을 되돌린다. 이미 비웠으면 false */
    fun restore(clip: Clip): Boolean = File(clip.file.path + GONE).renameTo(clip.file)

    /** 지운 컷을 정말로 없앤다 */
    fun sweep() {
        for (f in root.walk().filter { it.isFile && it.name.endsWith(GONE) }.toList()) {
            f.delete()
            // 빈 날짜 폴더는 남기지 않는다 (비어 있지 않으면 지워지지 않는다). 오늘 폴더는 막 찍으려는 컷의 자리일 수 있어 둔다
            val dir = f.parentFile ?: continue
            // 차례를 적은 것만 남았으면 같이 지운다
            if (dir.listFiles().orEmpty().all { it.name == ORDER }) File(dir, ORDER).delete()
            if (dir.name != LocalDate.now().toString()) dir.delete()
        }
    }

    companion object {
        private val NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("HHmmss")
        private const val PART = ".part"
        private const val GONE = ".gone"
        private const val ORDER = "order.txt"

        /** 영상 제목은 [max] 자까지. 끝에 걸린 그림 글자가 반으로 잘려 깨지지 않게 한다 */
        fun titleOf(text: String, max: Int): String = text.take(max).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }

        /** 다음에 찍을 컷의 크기: 넓게, 중간, 가깝게를 차례로 */
        fun nextShot(count: Int): String = if (count > 0 && count % 3 == 0) "again" else listOf("wide", "middle", "close")[count % 3]
    }
}
