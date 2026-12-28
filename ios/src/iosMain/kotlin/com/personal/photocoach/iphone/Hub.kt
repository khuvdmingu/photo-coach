package com.personal.photocoach.iphone

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.ExposureRange
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.WbPreset
import com.personal.photocoach.camera.statsFromPixels
import com.personal.photocoach.data.Flash
import com.personal.photocoach.ios.System
import com.personal.photocoach.ios.toByteArray
import com.personal.photocoach.sensors.MotionState
import com.personal.photocoach.ui.Photo
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.cinterop.COpaquePointer
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * 아이폰 기기 부분. Swift 가 채운다 (ios/App/PhoneCamera.swift, 가상 아이폰에서는 DemoCamera.swift).
 * 모두 메인에서 부른다.
 */
interface CameraDevice {
    fun start()
    fun stop()
    /** 화면에 보이는 배율. [smooth] 면 부드럽게 옮긴다 */
    fun setZoom(ratio: Float, smooth: Boolean)
    fun setExposure(ev: Float)
    /** 세워진 프레임 안의 자리 0..1 */
    fun focusAt(x: Float, y: Float)
    /** 0 은 지금 값 그대로 둔다는 뜻 */
    fun setManual(iso: Int, exposureNs: Long)
    fun clearManual()
    /** 0 은 자동 */
    fun setKelvin(kelvin: Int)
    fun take(shot: Shot)
    /** 0 찍음, 1 초읽기, 2 안내대로 맞음 */
    fun vibrate(kind: Int)
    fun tick()
    fun openSettings()
    fun openPhotos()
}

/** 사진 한 장을 어떻게 저장할지. Swift 가 읽는다 */
class Shot internal constructor(
    /** 저장할 비율(가로 / 세로). 사진은 언제나 바로 세워 저장한다 */
    val aspect: Float,
    /** 가로 사진에서 위아래를 더 자를 영화 비율. 0 이면 안 자른다 */
    val cinema: Float,
    val keepOriginal: Boolean,
    val stamp: Boolean,
    val stampColor: Int,
    /** 찰칵 소리를 끌 수 있으면 끈다 */
    val quiet: Boolean,
    /** off, auto, on */
    val flash: String,
    private val look: LookParams?,
) {
    /** 색감을 입히나 */
    val painted: Boolean get() = look != null

    /** 뒤에서 부른다. 큰 사진이면 잠깐 걸린다 */
    fun paint(base: COpaquePointer, width: Int, height: Int, rowBytes: Int): Boolean {
        val params = look ?: return true
        return runCatching { paintPhoto(params, base, width, height, rowBytes) }.getOrDefault(false)
    }
}

/** 카메라(Swift)와 화면(Compose) 사이. 화면은 여기 값만 보고, Swift 는 여기 함수만 부른다 */
class Hub {
    internal lateinit var device: CameraDevice

    fun attach(device: CameraDevice) {
        this.device = device
    }

    // ---- 화면이 보는 값 ----
    /** 허락을 아직 모르면 null */
    internal val granted = mutableStateOf<Boolean?>(null)
    internal val frame = mutableStateOf<Image?>(null)
    internal val stats = mutableStateOf<FrameStats?>(null)
    internal val info = mutableStateOf(CaptureInfo(null, null))
    internal val motion = mutableStateOf(MotionState())
    internal val zoom = mutableFloatStateOf(1f)
    internal val zoomRange = mutableStateOf(1f..1f)
    internal val stops = mutableStateOf(listOf(1f))
    /** 렌즈가 바뀌는 배율. 첫째는 가장 넓은 렌즈 */
    internal val lenses = mutableStateOf(listOf(1f))
    internal val exposure = ExposureRange(-20, 20, 0.1f)
    internal val exposureIndex = mutableIntStateOf(0)
    internal val isoRange = mutableStateOf<IntRange?>(null)
    internal val shutterRange = mutableStateOf<LongRange?>(null)
    internal val manualOn = mutableStateOf(false)
    internal val wb = mutableStateOf(WbPreset.AUTO)
    internal val kelvin = mutableStateOf<Int?>(null)
    internal val ready = mutableStateOf(false)
    internal val failed = mutableStateOf(false)
    /** 카메라가 멈춘 까닭 (다른 앱이 쓰는 중 등). 다시 켜지면 비운다 */
    internal val trouble = mutableStateOf<String?>(null)
    /** 지난번에 저장하지 못했다가 이번에 넣은 사진 수. 화면이 알리고 0 으로 */
    internal val rescued = mutableIntStateOf(0)
    internal val busy = mutableStateOf(false)
    /** 시각과 배터리 줄이 숨어 있나 (가로로 눕히면 숨는다) */
    internal val statusHidden = mutableStateOf(false)
    internal var onHide: () -> Unit = {}

    /** 미리보기 칸의 비율(가로 / 세로). 화면에 보이는 부분만 재려고 쓴다 */
    @Volatile internal var seenAspect = 0.75f
    @Volatile private var hold = 0
    @Volatile private var waiting = false
    @Volatile private var statsAt = 0L
    private val ring = FrameRing()
    private val tilt = Tilt()
    private var saved: ((ImageBitmap?) -> Unit)? = null
    private var notSaved: ((String, Boolean) -> Unit)? = null

    // ---- Swift 가 부르는 것 ----

    fun permission(granted: Boolean) { this.granted.value = granted }

    /** 카메라가 켜졌다. [switches] 는 렌즈가 바뀌는 배율 */
    fun opened(minZoom: Float, maxZoom: Float, switches: List<Float>, isoMin: Int, isoMax: Int, shutterMin: Long, shutterMax: Long) {
        zoomRange.value = minZoom..maxZoom
        zoom.floatValue = zoom.floatValue.coerceIn(minZoom, maxZoom)
        lenses.value = (listOf(minZoom) + switches).distinct().sorted()
        stops.value = (lenses.value + listOf(1f, 2f)).map { (it * 10).roundToInt() / 10f }
            .filter { it >= minZoom - 0.01f && it <= maxZoom + 0.01f }.distinct().sorted()
        isoRange.value = if (isoMax > isoMin) isoMin..isoMax else null
        shutterRange.value = if (shutterMax > shutterMin) shutterMin..shutterMax else null
        failed.value = false
        trouble.value = null
        ready.value = true
    }

    /** 카메라를 바꾸며 넓은 배율로 되돌아갔다 */
    fun zoomed(ratio: Float) { zoom.floatValue = ratio.coerceIn(zoomRange.value) }

    /** 카메라가 멈췄다. [why] 를 보인다 */
    fun stopped(why: String) {
        ready.value = false
        trouble.value = why
    }

    fun rescued(count: Int) { rescued.intValue += count }

    fun broken() {
        ready.value = false
        trouble.value = null
        failed.value = true
    }

    fun statusBar(hidden: Boolean) { statusHidden.value = hidden }

    /** 앱이 뒤로 갔다 */
    fun hidden() {
        Stage.away = true
        onHide()
    }

    /** 앱이 다시 앞으로 왔다 */
    fun shown() { Stage.away = false }

    /**
     * 카메라 스레드에서 프레임마다 부른다. BGRA, 화면 기준으로 바로 선 그림.
     * 화면이 앞 프레임을 아직 안 가져갔으면 버린다.
     */
    fun frame(base: COpaquePointer, width: Int, height: Int, rowBytes: Int) {
        val now = System.currentTimeMillis()
        val measured = if (now - statsAt < STATS_MS) null else {
            statsAt = now
            statsFromPixels(sample(base, width, height, rowBytes, seenAspect, 72, 96), 72, 96, hold)
        }
        val image = if (waiting) null else {
            waiting = true
            ring.copy(base, width, height, rowBytes)
        }
        if (image == null && measured == null) return
        dispatch_async(dispatch_get_main_queue()) {
            if (measured != null) stats.value = measured
            if (image != null) {
                val old = frame.value
                frame.value = image
                old?.close()
                waiting = false
            }
        }
    }

    /** 위 방향(중력의 반대)과 흔들림. [screenDeg] 는 Tilt.kt 참고 */
    fun moved(x: Double, y: Double, z: Double, spin: Double, screenDeg: Int) {
        tilt.gravity(x, y, z, screenDeg)
        val now = tilt.spin(spin)
        hold = now.holdDeg
        motion.value = now
    }

    fun reading(iso: Float, exposureNs: Long, aperture: Float) {
        info.value = CaptureInfo(iso.roundToInt().takeIf { it > 0 }, exposureNs.takeIf { it > 0 }, null, aperture.takeIf { it > 0f })
    }

    /** 저장이 끝났다. [preview] 는 돌아보기 카드에 보일 작은 JPEG */
    fun photoSaved(preview: NSData?) {
        val done = saved
        finish()
        done?.invoke(preview?.let { data ->
            runCatching {
                val image = Image.makeFromEncoded(data.toByteArray())
                try { image.toComposeImageBitmap() } finally { image.close() }
            }.getOrNull()
        })
    }

    /** [settings] 면 '앱 설정' 버튼을 같이 보인다 */
    fun photoFailed(message: String, settings: Boolean) {
        val fail = notSaved
        finish()
        fail?.invoke(message, settings)
    }

    private fun finish() {
        busy.value = false
        saved = null
        notSaved = null
    }

    // ---- 화면이 부르는 것 ----

    internal fun take(shot: Shot, onSaved: (ImageBitmap?) -> Unit, onFail: (String, Boolean) -> Unit) {
        busy.value = true
        saved = onSaved
        notSaved = onFail
        device.take(shot)
    }

    internal fun shotOf(aspect: Float, cinema: Float?, keepOriginal: Boolean, stamp: Boolean, quiet: Boolean, flash: Flash, look: LookParams) = Shot(
        aspect = aspect,
        cinema = if (aspect > 1f && cinema != null) cinema else 0f,
        keepOriginal = keepOriginal,
        stamp = stamp,
        stampColor = Photo.Stamp.toArgb(),
        quiet = quiet,
        flash = flash.id,
        look = look.takeIf { !it.isIdentity },
    )

    internal fun setZoom(ratio: Float, smooth: Boolean = false) {
        val z = ratio.coerceIn(zoomRange.value)
        if (abs(z - zoom.floatValue) < 0.001f) return
        zoom.floatValue = z
        device.setZoom(z, smooth)
    }

    internal fun setExposureIndex(index: Int) {
        exposureIndex.intValue = index.coerceIn(exposure.minIndex, exposure.maxIndex)
        device.setExposure(exposure.evOf(exposureIndex.intValue))
    }

    internal fun setManual(iso: Int = 0, exposureNs: Long = 0) {
        manualOn.value = true
        device.setManual(iso, exposureNs)
    }

    internal fun clearManual() {
        if (!manualOn.value) return
        manualOn.value = false
        device.clearManual()
    }

    internal fun setWb(p: WbPreset) {
        wb.value = p
        kelvin.value = null
        device.setKelvin(p.kelvin)
    }

    internal fun setKelvin(k: Int?) {
        kelvin.value = k
        device.setKelvin(k ?: wb.value.kelvin)
    }

    /** 카메라 화면을 떠난다. 손으로 맞춘 값은 두고 가지 않는다 */
    internal fun leave() {
        clearManual()
        if (wb.value != WbPreset.AUTO || kelvin.value != null) setWb(WbPreset.AUTO)
        ready.value = false
        device.stop()
    }

    internal fun lensName(z: Float): String {
        val at = lenses.value.indexOfLast { z + 0.01f >= it }.coerceAtLeast(0)
        val start = lenses.value[at]
        return if (start < 0.95f) "초광각" else if (start < 1.5f) "광각(기본)" else "망원"
    }

    private companion object {
        const val STATS_MS = 160L
    }
}
