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
    fun newFile(day: LocalDate, time: LocalTime): File {
        val dir = File(root, day.toString()).apply { mkdirs() }
        return File(dir, time.format(NAME) + ".mp4")
    }

    /** 컷이 있는 날, 요즘 것부터 */
    fun days(): List<LocalDate> = root.listFiles().orEmpty()
        .mapNotNull { d -> runCatching { LocalDate.parse(d.name) }.getOrNull()?.takeIf { clips(it).isNotEmpty() } }
        .sortedDescending()

    /** 그날 찍은 컷, 찍은 차례대로 */
    fun clips(day: LocalDate): List<Clip> = File(root, day.toString()).listFiles().orEmpty()
        .filter { it.extension == "mp4" && it.length() > 0 }
        .mapNotNull { f -> runCatching { LocalTime.parse(f.nameWithoutExtension, NAME) }.getOrNull()?.let { Clip(f, day, it) } }
        .sortedBy { it.time }

    fun delete(clip: Clip) {
        clip.file.delete()
        // 빈 날짜 폴더는 남기지 않는다 (비어 있지 않으면 지워지지 않는다)
        clip.file.parentFile?.delete()
    }

    companion object {
        private val NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("HHmmss")

        /** 다음에 찍을 컷의 크기: 넓게, 중간, 가깝게를 차례로 */
        fun nextShot(count: Int): String = if (count > 0 && count % 3 == 0) "again" else listOf("wide", "middle", "close")[count % 3]
    }
}
