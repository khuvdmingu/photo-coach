package com.personal.photocoach.vlog

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SingleColorLut
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.PostProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 컷을 한 줄로 이어 세로 영상(1080 x 1920) 하나로 만들고 갤러리에 저장한다. 모두 폰 안에서 한다 */
@OptIn(UnstableApi::class)
object VlogExport {
    /**
     * 메인 스레드에서 부른다 (Transformer 가 만든 스레드에서만 다룰 수 있다). 취소하면 만들던 것도 멈춘다.
     * @param stamp 컷마다 왼쪽 아래에 찍은 시각을 넣는다
     * @param look 입힐 색감. null 이면 원래 색
     * @param onSaved 갤러리에 저장된 영상 주소. 옮기는 중에 취소해도 부른다
     */
    suspend fun run(context: Context, clips: List<Clip>, stamp: Boolean, look: LookParams?, onProgress: (Int) -> Unit, onSaved: (Uri) -> Unit) {
        val temp = File(context.cacheDir, "vlog_export.mp4")
        try {
            // 소리가 없는 컷이 섞이면 그 컷만 무음으로 채워 잇는다. 그게 안 되면 예전처럼 모두 소리 없이
            val withSound = withContext(Dispatchers.IO) {
                temp.delete()
                clips.count { hasAudio(it.file) }
            }
            val sound = withSound == clips.size
            val mixed = withSound in 1 until clips.size
            val cube = look?.takeIf { !it.isIdentity }?.let { withContext(Dispatchers.Default) { LookCube.of(it) } }
            fun items(removeAudio: Boolean) = clips.map { c ->
                val effects = mutableListOf<Effect>(
                    Presentation.createForWidthAndHeight(1080, 1920, Presentation.LAYOUT_SCALE_TO_FIT),
                )
                // 시각 글자는 색감에 물들지 않게 나중에 얹는다
                if (cube != null) effects += SingleColorLut.createFromCube(cube)
                if (stamp) effects += OverlayEffect(listOf<TextureOverlay>(timeText(c.label)))
                EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(c.file)))
                    .setRemoveAudio(removeAudio)
                    .setEffects(Effects(emptyList(), effects))
                    .build()
            }
            fun whole(removeAudio: Boolean, force: Boolean) = Composition.Builder(
                EditedMediaItemSequence.Builder(items(removeAudio)).experimentalSetForceAudioTrack(force).build(),
            ).build()
            if (mixed) {
                try {
                    export(context, whole(removeAudio = false, force = true), temp, onProgress)
                } catch (_: ExportException) {
                    withContext(Dispatchers.IO) { temp.delete() }
                    export(context, whole(removeAudio = true, force = false), temp, onProgress)
                }
            } else {
                export(context, whole(removeAudio = !sound, force = false), temp, onProgress)
            }
            // 갤러리로 옮기기 시작하면 '그만두기' 를 눌러도 끝까지 하고 결과를 알린다 (취소했는데 영상만 몰래 남지 않게)
            // 취소된 뒤에는 돌려주는 값이 버려지므로 결과는 이 안에서 [onSaved] 로 넘긴다
            withContext(NonCancellable) {
                onSaved(withContext(Dispatchers.IO) { publish(context, temp, clips.first()) })
            }
        } finally {
            temp.delete()
        }
    }

    private suspend fun export(context: Context, whole: Composition, out: File, onProgress: (Int) -> Unit) = coroutineScope {
        var transformer: Transformer? = null
        val meter = launch {
            val holder = ProgressHolder()
            while (true) {
                delay(300)
                if (transformer?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
            }
        }
        try {
            suspendCancellableCoroutine { cont ->
                val t = Transformer.Builder(context).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                }).build()
                transformer = t
                t.start(whole, out.path)
                cont.invokeOnCancellation { context.mainExecutor.execute { t.cancel() } }
            }
        } finally {
            meter.cancel()
        }
    }

    private fun timeText(label: String): TextOverlay {
        val s = SpannableString(label)
        s.setSpan(ForegroundColorSpan(PostProcess.STAMP), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(android.graphics.Typeface.BOLD), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // 글자의 왼쪽 아래를 화면 왼쪽 아래 안쪽에 맞춘다
        val place = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(-1f, -1f)
            .setBackgroundFrameAnchor(-0.88f, -0.86f)
            .setScale(0.7f, 0.7f)
            .build()
        return TextOverlay.createStaticTextOverlay(s, place)
    }

    private fun hasAudio(f: File): Boolean {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (_: RuntimeException) {
            false
        } finally {
            r.release()
        }
    }

    /** 다 옮긴 뒤에만 갤러리에 보이게 한다. 실패하면 미완성 항목을 지운다 */
    private fun publish(context: Context, file: File, first: Clip): Uri {
        val cr = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "PhotoCoach_vlog_" + first.day + "_" + System.currentTimeMillis() / 1000 + ".mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/PhotoCoach")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(cr.openOutputStream(uri, "w")).use { o -> file.inputStream().use { it.copyTo(o) } }
            check(cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
            return uri
        } catch (e: Exception) {
            runCatching { cr.delete(uri, null, null) }
            throw e
        }
    }
}
