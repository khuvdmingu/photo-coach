package com.personal.photocoach.vlog

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * 만들고 있는 영상의 임시 파일들. 메인 스레드에서만 부른다.
 * 갤러리로 옮기는 동안에는 그만둬도 끝까지 가므로, 앱 화면이 새로 만들어지면 앞의 것이 끝나기 전에 또 만들 수 있다.
 * 파일 이름이 같으면 먼저 끝난 쪽이 뒤의 것을 지운다. 그래서 하나씩 따로 쓰고, 모두 끝나야 다 만든 것으로 본다.
 */
class ExportDesk {
    private val open = mutableSetOf<File>()
    private var no = 0
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    fun open(dir: File): File {
        // 만들다가 앱이 꺼져 남은 것은 여기서 치운다. 4K 는 한 개에 수백 MB 다
        dir.listFiles().orEmpty().filter { it.name.startsWith(NAME) && open.none { mine -> it.name.startsWith(mine.name) } }.forEach { it.delete() }
        no += 1
        return File(dir, NAME + "_" + no + ".mp4").also {
            open += it
            _busy.value = true
        }
    }

    /** 그 영상에 깔 배경음악을 적어 둘 자리 */
    fun musicOf(file: File): File = File(file.path + ".wav")

    fun close(file: File) {
        file.delete()
        musicOf(file).delete()
        open -= file
        _busy.value = open.isNotEmpty()
    }

    private companion object {
        const val NAME = "vlog_export"
    }
}
