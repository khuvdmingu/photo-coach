package com.personal.photocoach.vlog

import android.content.ContentValues
import android.content.Context
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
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
import com.personal.photocoach.ui.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 컷을 한 줄로 이어 세로 영상(1080 x 1920, 선명하게면 2160 x 3840) 하나로 만들고 갤러리에 저장한다. 모두 폰 안에서 한다 */
@OptIn(UnstableApi::class)
object VlogExport {
    /** 제목은 한 줄이라 이만큼만 */
    const val TITLE_MAX = 20

    private val desk = ExportDesk()

    /** 만드는 중인가. 이때 화면을 옮기면 만들던 것이 사라진다 */
    val making: StateFlow<Boolean> = desk.busy

    /**
     * 메인 스레드에서 부른다 (Transformer 가 만든 스레드에서만 다룰 수 있다). 취소하면 만들던 것도 멈춘다.
     * @param stamp 컷마다 왼쪽 아래에 찍은 시각을 넣는다
     * @param look 입힐 색감. null 이면 원래 색
     * @param title 첫 컷 가운데에 넣을 제목. 비었으면 넣지 않는다
     * @param sharp 4K 로 만든다. 4K 로 찍지 않은 컷이 섞였거나 폰이 못 만들면 1080 으로
     * @param music 깔 배경음악. 컷에 담긴 소리와 같이 들린다
     * @param onSaved 갤러리에 저장된 영상 주소와 알릴 말의 열쇠(tips.json 의 vlog). 옮기는 중에 취소해도 부른다
     */
    suspend fun run(context: Context, clips: List<Clip>, stamp: Boolean, look: LookParams?, title: String, sharp: Boolean, music: Music, onProgress: (Int) -> Unit, onSaved: (Uri, String) -> Unit) {
        var muted = false
        var smaller = false
        val temp = desk.open(context.cacheDir)
        try {
            // 소리가 없는 컷이 섞이면 그 컷만 무음으로 채워 잇는다. 그게 안 되면 예전처럼 모두 소리 없이
            val withSound = withContext(Dispatchers.IO) {
                temp.delete()
                clips.count { hasAudio(it.file) }
            }
            val sound = withSound == clips.size
            val mixed = withSound in 1 until clips.size
            val cube = look?.takeIf { !it.isIdentity }?.let { withContext(Dispatchers.Default) { LookCube.of(it) } }
            // 영상보다 길면 끝에 멈춘 그림이 붙으니 아주 조금 짧게 만든다
            var tune: File? = if (music == Music.NONE) null else withContext(Dispatchers.Default) {
                runCatching {
                    val seconds = clips.sumOf { lengthMs(it.file) } / 1000.0 - 0.05
                    desk.musicOf(temp).also { Band.write(Band.play(music, seconds.coerceAtLeast(0.5)), it) }
                }.getOrNull()
            }
            var plain = music != Music.NONE && tune == null
            // 1080 의 몇 배로 만드나
            var k = if (sharp && withContext(Dispatchers.IO) { clips.all { shortSide(it.file) >= 2160 } }) 2 else 1
            fun items(removeAudio: Boolean) = clips.mapIndexed { i, c ->
                val effects = mutableListOf<Effect>(
                    Presentation.createForWidthAndHeight(1080 * k, 1920 * k, Presentation.LAYOUT_SCALE_TO_FIT),
                )
                // 시각 글자는 색감에 물들지 않게 나중에 얹는다
                if (cube != null) effects += SingleColorLut.createFromCube(cube)
                val texts = listOfNotNull<TextureOverlay>(timeText(c.label, k).takeIf { stamp }, titleText(title, k).takeIf { i == 0 && title.isNotBlank() })
                if (texts.isNotEmpty()) effects += OverlayEffect(texts)
                EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(c.file)))
                    .setRemoveAudio(removeAudio)
                    .setEffects(Effects(emptyList(), effects))
                    .build()
            }
            fun whole(removeAudio: Boolean, force: Boolean) = Composition.Builder(
                listOfNotNull(
                    EditedMediaItemSequence.Builder(items(removeAudio)).experimentalSetForceAudioTrack(force).build(),
                    tune?.let { EditedMediaItemSequence.Builder(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(it))).build()).build() },
                ),
            ).build()
            suspend fun make() {
                muted = false
                if (mixed) {
                    try {
                        export(context, whole(removeAudio = false, force = true), temp, onProgress)
                    } catch (e: ExportException) {
                        // 배경음악이 있으면 말소리보다 음악을 먼저 뺀다 (아래에서 음악 없이 다시 만든다)
                        if (tune != null) throw e
                        muted = true
                        withContext(Dispatchers.IO) { temp.delete() }
                        export(context, whole(removeAudio = true, force = false), temp, onProgress)
                    }
                } else {
                    export(context, whole(removeAudio = !sound, force = false), temp, onProgress)
                }
            }
            val want = k
            suspend fun fit() {
                try {
                    make()
                } catch (e: ExportException) {
                    if (k == 1) throw e
                    k = 1
                    smaller = true
                    withContext(Dispatchers.IO) { temp.delete() }
                    make()
                }
            }
            try {
                fit()
            } catch (e: ExportException) {
                // 소리를 섞지 못하는 폰이면 배경음악만 빼고 다시 만든다
                if (tune == null) throw e
                tune = null
                plain = true
                k = want
                smaller = false
                withContext(Dispatchers.IO) { temp.delete() }
                fit()
            }
            // 갤러리로 옮기기 시작하면 '그만두기' 를 눌러도 끝까지 하고 결과를 알린다 (취소했는데 영상만 몰래 남지 않게)
            // 취소된 뒤에는 돌려주는 값이 버려지므로 결과는 이 안에서 [onSaved] 로 넘긴다
            withContext(NonCancellable) {
                val uri = withContext(Dispatchers.IO) { publish(context, temp, clips.first()) }
                onSaved(uri, when {
                    muted && smaller -> "done_muted_smaller"
                    muted -> "done_muted"
                    plain && smaller -> "done_plain_smaller"
                    plain -> "done_plain"
                    smaller -> "done_smaller"
                    else -> "done"
                })
            }
        } finally {
            desk.close(temp)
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
                // 형식을 정하지 않으면 첫 컷을 따라간다. 전화 음질(AMR)로 녹음하는 기기에서 음악까지 뭉개지고, 다른 앱에서 소리가 안 날 수 있다
                val t = Transformer.Builder(context).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(object : Transformer.Listener {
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

    private fun timeText(label: String, k: Int): TextOverlay {
        val s = SpannableString(label)
        s.setSpan(AbsoluteSizeSpan(70 * k), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(ForegroundColorSpan(PostProcess.STAMP), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(Typeface.BOLD), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // 글자의 왼쪽 아래를 화면 왼쪽 아래 안쪽에 맞춘다
        val place = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(-1f, -1f)
            .setBackgroundFrameAnchor(-0.88f, -0.86f)
            .build()
        return TextOverlay.createStaticTextOverlay(s, place)
    }

    /** 첫 컷 가운데의 제목. 길면 한 줄에 들어가게 글자를 줄이고, 밝은 하늘에서도 읽히게 어두운 둘레를 깐다 */
    private fun titleText(title: String, k: Int): TextOverlay {
        val s = SpannableString(title)
        val wide = TextPaint().apply { textSize = 100f; typeface = Typeface.DEFAULT_BOLD }.measureText(title).coerceAtLeast(1f)
        val size = (100f * 1080 * 0.82f / wide).coerceAtMost(96f) * k
        for (span in listOf(
            AbsoluteSizeSpan(size.toInt()), StyleSpan(Typeface.BOLD), ForegroundColorSpan(Photo.Paper.toArgb()),
            object : CharacterStyle() {
                override fun updateDrawState(tp: TextPaint) = tp.setShadowLayer(6f * k, 0f, 0f, 0xB3000000.toInt())
            },
        )) s.setSpan(span, 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return TextOverlay.createStaticTextOverlay(s, StaticOverlaySettings.Builder().build())
    }

    private fun shortSide(f: File): Int {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            fun side(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
            minOf(side(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), side(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
        } catch (_: RuntimeException) {
            0
        } finally {
            r.release()
        }
    }

    private fun lengthMs(f: File): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 2000L
        } catch (_: RuntimeException) {
            2000L
        } finally {
            r.release()
        }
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
