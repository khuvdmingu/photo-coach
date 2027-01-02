package com.personal.photocoach.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Range
import android.util.Rational
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.personal.photocoach.ui.smallFrame
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import com.personal.photocoach.data.Flash
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.Ratio
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import androidx.lifecycle.Observer
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** 카메라가 장마다 알려 주는 값. 삼성 처리(확장 모드)에서는 안 들어올 수 있다 */
data class CaptureInfo(
    val iso: Int?,
    /** 셔터가 열린 시간(나노초) */
    val exposureNs: Long?,
    /** 초점 거리(디옵터). 0 이면 무한대(멀리) */
    val focusDiopters: Float?,
    /** 지금 렌즈의 조리개(f 값). 3배, 5배 망원은 1배보다 어둡다 */
    val aperture: Float? = null,
)

/** 밝기(노출 보정) 범위. 한 칸이 1/3 EV 인 기기가 많다 */
data class ExposureRange(val minIndex: Int, val maxIndex: Int, val step: Float) {
    fun indexFor(ev: Float): Int = (ev / step).roundToInt().coerceIn(minIndex, maxIndex)
    fun evOf(index: Int): Float = index * step
}

/** 화이트밸런스 프리셋 */
enum class WbPreset(val label: String, val mode: Int, val kelvin: Int) {
    AUTO("자동", CameraMetadata.CONTROL_AWB_MODE_AUTO, 0),
    DAYLIGHT("햇빛", CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT, 5500),
    CLOUDY("흐림", CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT, 6500),
    SHADE("그늘", CameraMetadata.CONTROL_AWB_MODE_SHADE, 7500),
    INCANDESCENT("전구", CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT, 2800),
    FLUORESCENT("형광등", CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT, 4000),
}

/** 수동으로 바꿀 수 있는 ISO, 셔터 범위 (기기가 MANUAL_SENSOR 를 지원할 때만) */
data class ManualRange(val iso: Range<Int>, val exposureNs: Range<Long>)

/** 프로 모드에서 직접 정해 둔 값. null 이면 자동. 모드를 바꿨다가 되돌릴 때 쓴다 */
class ProSettings(val iso: Int?, val exposureNs: Long?, val wb: WbPreset, val kelvin: Int?, val focus: Float?)

/** 카메라 화면을 떠날 때 걸어 두었던 배율, 밝기, 프로 값([pro] 는 프로 모드일 때만) */
class CameraSetup(val zoom: Float, val ev: Int, val pro: ProSettings?)

/** 프로 모드에서 더 바꿀 수 있는 것 */
data class ProCaps(
    /** 켈빈 직접 지정 범위 (안드로이드 16 의 CCT 모드). null 이면 프리셋만 */
    val kelvin: IntRange? = null,
    /** 가장 가까이 맞출 수 있는 초점(디옵터). 0 이면 수동 초점이 안 된다 */
    val minFocusDiopters: Float = 0f,
)

/** 지금 실제로 묶인 상태 */
data class BoundState(
    val mode: CaptureMode = CaptureMode.PHOTO,
    /** 삼성 처리(확장 모드)를 실제로 쓰나. 기기가 안 주면 false */
    val usingExtension: Boolean = false,
    /** 프레임 분석이 붙었나. 아니면 미리보기 그림으로 밝기를 잰다 */
    val analysis: Boolean = true,
    val format: Int = ImageCapture.OUTPUT_FORMAT_JPEG,
    val failed: Boolean = false,
    /** 한 번이라도 묶였나 */
    val ready: Boolean = false,
)

/** 묶기는 했는데 카메라를 쓸 수 없는 까닭. 풀리면 저절로 다시 켜지고, 버튼으로 다시 시도할 수도 있다 */
enum class Trouble(val text: String) {
    IN_USE("다른 앱이 카메라를 쓰고 있어요. 그 앱을 닫으면 다시 켜져요."),
    BLOCKED("지금은 폰이 카메라를 막고 있어요. 회사나 학교에서 관리하는 폰이면 막아 두었을 수 있어요."),
    BROKEN("카메라가 멈췄어요. 다시 시도해도 안 되면 폰을 껐다가 켜 주세요.");

    companion object {
        /** 잠깐 뒤에 저절로 풀리는 것(ERROR_OTHER_RECOVERABLE_ERROR)은 알리지 않는다 */
        fun of(code: Int): Trouble? = when (code) {
            CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> IN_USE
            CameraState.ERROR_CAMERA_DISABLED -> BLOCKED
            CameraState.ERROR_OTHER_RECOVERABLE_ERROR -> null
            else -> BROKEN
        }
    }
}

/** 카메라가 까닭 없이 이만큼 닫혀 있으면 멈춘 것으로 본다. 여는 데는 보통 1초가 안 걸린다 */
const val CLOSED_MS = 6000L

/**
 * 카메라 그림이 화면에 들어오고 있나. CameraState 는 이것과 함께 봐야 한다.
 * 다시 묶는 동안 화면이 바쁘면 CameraX(1.5.3)가 마지막 '열림'을 빠뜨리고 '여는 중'만 남긴다:
 * 아직 전달되지 않은 상태가 있는데도 먼저 전달된 '열림'과 같다고 보고 보내지 않는다.
 */
fun PreviewView.streaming(): Boolean = previewStreamState.value == PreviewView.StreamState.STREAMING

/**
 * [rebind] 로 카메라를 다시 묶고, 새 카메라의 그림이 처음 들어올 때까지 기다린다 (길어도 [limit] 밀리초).
 * 다시 묶은 직후에는 앞 카메라의 '그림 들어옴' 이 남아 있어, 지금 값이 아니라 새로 온 알림을 본다.
 */
suspend fun PreviewView.untilNewPicture(limit: Long, rebind: suspend () -> Unit) {
    val fresh = CompletableDeferred<Unit>()
    var old = true // 걸자마자 오는 지금 값은 앞 카메라의 것
    val seen = Observer<PreviewView.StreamState> { if (!old && it == PreviewView.StreamState.STREAMING) fresh.complete(Unit) }
    previewStreamState.observeForever(seen)
    old = false
    try {
        rebind()
        withTimeoutOrNull(limit) { fresh.await() }
    } finally {
        previewStreamState.removeObserver(seen)
    }
}

/** 묶을 때 정하는 것. 바뀌면 다시 묶는다 */
data class BindConfig(val mode: CaptureMode, val ratio: Ratio, val ultraHdr: Boolean, val raw: Boolean)

/**
 * CameraX 를 묶어 두는 곳. 미리보기, 프레임 분석, 사진 찍기를 한 번에 붙이고
 * 모드(삼성 확장), 비율(ViewPort), 저장 형식(Ultra HDR, RAW)이 바뀌면 다시 묶는다.
 * 화면(Compose)은 이 객체의 StateFlow 만 본다.
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
class CameraController(private val context: Context) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    /** 색 입히기는 화면을 떠나도(설정으로 가도) 끝까지 한다. 그래서 컨트롤러마다 끄지 않는 하나를 같이 쓴다 */
    private val ioExecutor: ExecutorService = POST
    private val main = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    private var provider: ProcessCameraProvider? = null
    private var extensions: ExtensionsManager? = null
    private var starting = false
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    /** 카메라는 화면이 아니라 이것을 따라간다 (찍는 중에 화면을 떠나도 그 사진은 받는다) */
    private var life: CameraLife? = null
    private var previewView: PreviewView? = null
    private var config: BindConfig? = null
    private var zoomLive: LiveData<ZoomState>? = null
    private var stateLive: LiveData<CameraState>? = null
    private var streamLive: LiveData<PreviewView.StreamState>? = null
    private var sampling = false
    private var flashNow = ImageCapture.FLASH_MODE_OFF
    private var imageAnalysis: ImageAnalysis? = null
    private var released = false
    private var rotationNow = Surface.ROTATION_0

    private val _info = MutableStateFlow(CaptureInfo(null, null, null))
    val info: StateFlow<CaptureInfo> = _info

    private val _stats = MutableStateFlow<FrameStats?>(null)
    val stats: StateFlow<FrameStats?> = _stats

    private val _zoom = MutableStateFlow(1f)
    val zoom: StateFlow<Float> = _zoom

    private val _zoomRange = MutableStateFlow(1f..1f)
    val zoomRange: StateFlow<ClosedFloatingPointRange<Float>> = _zoomRange

    private val _exposure = MutableStateFlow<ExposureRange?>(null)
    val exposure: StateFlow<ExposureRange?> = _exposure

    private val _exposureIndex = MutableStateFlow(0)
    val exposureIndex: StateFlow<Int> = _exposureIndex

    private val _manual = MutableStateFlow<ManualRange?>(null)
    /** null 이면 이 기기(이 카메라)는 ISO, 셔터를 직접 못 바꾼다 */
    val manual: StateFlow<ManualRange?> = _manual

    private val _wb = MutableStateFlow(WbPreset.AUTO)
    val wb: StateFlow<WbPreset> = _wb

    private val _kelvin = MutableStateFlow<Int?>(null)
    /** 직접 정한 색온도. null 이면 자동이나 프리셋 */
    val kelvin: StateFlow<Int?> = _kelvin

    private val _focus = MutableStateFlow<Float?>(null)
    /** 직접 정한 초점(디옵터). null 이면 자동 */
    val focus: StateFlow<Float?> = _focus

    private val _pro = MutableStateFlow(ProCaps())
    val pro: StateFlow<ProCaps> = _pro

    private val _bound = MutableStateFlow(BoundState())
    val bound: StateFlow<BoundState> = _bound

    private val _trouble = MutableStateFlow<Trouble?>(null)
    /** null 이 아니면 카메라가 막혀 있어 찍을 수 없다 */
    val trouble: StateFlow<Trouble?> = _trouble

    private val _busy = MutableStateFlow(false)
    /** 셔터를 누른 때부터 저장과 색 처리가 모두 끝날 때까지. 이어 찍으면 마지막 장까지다 */
    val busy: StateFlow<Boolean> = _busy

    private val _ready = MutableStateFlow(true)
    /** 다음 사진을 찍을 수 있다. 앞 사진에 색을 입히는 동안에도 카메라가 비어 있으면 찍는다 */
    val ready: StateFlow<Boolean> = _ready

    /** 색을 입히려고 기다리거나 입히는 중인 사진 수 (메인 스레드에서만 만진다) */
    private var waiting = 0
    private var lastName = ""
    private var sameName = 1

    private val _capturing = MutableStateFlow(false)
    /** 셔터를 누른 때부터 카메라가 사진을 다 넘겨줄 때까지. 이동안 다시 묶으면 찍던 사진을 잃는다 */
    val capturing: StateFlow<Boolean> = _capturing

    private val _manualOn = MutableStateFlow(false)
    /** ISO, 셔터를 직접 정해 둔 상태인가 (자동 노출 꺼짐) */
    val manualOn: StateFlow<Boolean> = _manualOn

    /** 마지막으로 고른 배율. 모드와 배율을 같이 바꾸면 다시 묶은 뒤에 이 값으로 건다 */
    private var wantZoom = 1f

    // 지금 걸어 둔 수동 값
    private var manualIso: Int? = null
    private var manualExposureNs: Long? = null

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            _info.value = CaptureInfo(
                iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
                exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE),
                aperture = result.get(CaptureResult.LENS_APERTURE),
            )
        }
    }

    /** 처음 한 번, 그리고 설정이 바뀔 때마다 부른다 */
    fun bind(owner: LifecycleOwner, previewView: PreviewView, cfg: BindConfig) {
        val viewChanged = previewView !== this.previewView
        if (life?.screen !== owner.lifecycle) {
            life?.end()
            onScreen = false
            life = CameraLife(owner.lifecycle, { _capturing.value }) {
                onScreen = it
                countClosed()
                // 홈이나 갤러리에 다녀오면 CameraX 가 배율과 밝기를 처음 값으로 되돌린다. 화면에 적힌 값으로 다시 건다
                if (it) safe {
                    setZoom(wantZoom)
                    if (_exposureIndex.value != 0) setExposureIndex(_exposureIndex.value)
                }
            }
        }
        this.previewView = previewView
        val changed = cfg != config || viewChanged
        config = cfg
        if (provider != null) {
            if (changed || camera == null) doBind()
            return
        }
        if (starting) return
        starting = true
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (released) return@addListener
            val prov = safe { future.get() }
            if (prov == null) {
                starting = false
                _bound.value = BoundState(failed = true)
                return@addListener
            }
            // 삼성 처리(확장) 준비. 안 되면 기본 처리로 찍는다.
            // provider 는 확장 준비가 끝난 뒤에 둔다: 그 사이 bind() 가 확장 없이 묶어 '쓸 수 없어요' 알림을 잘못 띄우고 두 번 묶지 않게
            val ready = {
                if (!released) {
                    provider = prov
                    doBind()
                }
            }
            try {
                val ef = ExtensionsManager.getInstanceAsync(context, prov)
                ef.addListener({
                    extensions = try {
                        ef.get()
                    } catch (_: Exception) {
                        null
                    }
                    ready()
                }, mainExecutor)
            } catch (_: Exception) {
                ready()
            }
        }, mainExecutor)
    }

    /** 막혔던 카메라를 다시 켜 본다 */
    fun retry() = doBind()

    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (_: Exception) {
        null
    }

    private fun viewPort(r: Ratio): ViewPort {
        val rational = if (r == Ratio.FULL) {
            val b = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            val w = b?.width() ?: context.resources.displayMetrics.widthPixels
            val h = b?.height() ?: context.resources.displayMetrics.heightPixels
            Rational(min(w, h), max(w, h))
        } else {
            Rational(r.w, r.h)
        }
        return ViewPort.Builder(rational, Surface.ROTATION_0).setScaleType(ViewPort.FILL_CENTER).build()
    }

    private class Plan(val selector: CameraSelector, val ext: Boolean, val callback: Boolean, val analysis: Boolean)

    private fun doBind() {
        if (released) return
        val prov = provider ?: return
        val own = life ?: return
        val view = previewView ?: return
        val cfg = config ?: return
        val base = CameraSelector.DEFAULT_BACK_CAMERA
        val em = extensions
        val ext = cfg.mode.ext
        val useExt = ext != ExtensionMode.NONE && em != null && safe { em.isExtensionAvailable(base, ext) } == true
        val plans = mutableListOf<Plan>()
        if (useExt && em != null) {
            val sel = em.getExtensionEnabledCameraSelector(base, ext)
            val analysisOk = safe { em.isImageAnalysisSupported(base, ext) } == true
            plans += Plan(sel, true, true, analysisOk)
            plans += Plan(sel, true, false, analysisOk)
            if (analysisOk) plans += Plan(sel, true, false, false)
        }
        plans += Plan(base, false, true, true)
        plans += Plan(base, false, false, false)

        val aspect = if (cfg.ratio == Ratio.R9_16 || cfg.ratio == Ratio.FULL) {
            AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
        } else {
            AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
        _stats.value = null
        setSampling(false)
        _info.value = CaptureInfo(null, null, null)
        _trouble.value = null
        // 다시 시도한 뒤에는 처음부터 다시 기다린다
        countClosed()

        for (plan in plans) {
            val formats = safe { ImageCapture.getImageCaptureCapabilities(prov.getCameraInfo(plan.selector)).supportedOutputFormats }
                ?: emptySet()
            val preferred = when {
                cfg.raw && ImageCapture.OUTPUT_FORMAT_RAW_JPEG in formats -> ImageCapture.OUTPUT_FORMAT_RAW_JPEG
                cfg.ultraHdr && ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR in formats -> ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR
                else -> ImageCapture.OUTPUT_FORMAT_JPEG
            }
            // RAW, Ultra HDR 조합만 거절당한 것이면 같은 방법을 보통 JPEG 로 한 번 더 (카메라가 아예 안 열리지 않게)
            for (format in listOf(preferred, ImageCapture.OUTPUT_FORMAT_JPEG).distinct()) {
                val cam = try {
                    val pb = Preview.Builder()
                        .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(aspect).build())
                    if (plan.callback) Camera2Interop.Extender(pb).setSessionCaptureCallback(captureCallback)
                    val preview = pb.build()
                    preview.setSurfaceProvider(view.surfaceProvider)

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setAspectRatioStrategy(aspect)
                                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                                .build(),
                        )
                        .setOutputFormat(format)
                        .setFlashMode(flashNow)
                        .setTargetRotation(rotationNow)
                        .build()

                    val group = UseCaseGroup.Builder()
                        .setViewPort(viewPort(cfg.ratio))
                        .addUseCase(preview)
                        .addUseCase(capture)
                    val analysis = if (plan.analysis) {
                        ImageAnalysis.Builder()
                            .setTargetRotation(rotationNow)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build().also { useCase ->
                                useCase.setAnalyzer(analysisExecutor, FrameAnalyzer { _stats.value = it })
                                group.addUseCase(useCase)
                            }
                    } else null

                    prov.unbindAll()
                    val c = prov.bindToLifecycle(own, plan.selector, group.build())
                    camera = c
                    imageAnalysis = analysis
                    imageCapture = capture
                    _bound.value = BoundState(cfg.mode, plan.ext, plan.analysis, format, ready = true)
                    c
                } catch (_: Exception) {
                    null // 다음 방법으로
                } ?: continue
                // 묶은 뒤 준비가 하나 실패했다고 더 약한 방법(확장 없이)으로 다시 묶지 않는다
                setSampling(!plan.analysis)
                safe { readCapabilities(cam) }
                safe {
                    zoomLive?.removeObservers(own)
                    val zl = cam.cameraInfo.zoomState
                    zoomLive = zl
                    zl.observe(own) { z ->
                        _zoom.value = z.zoomRatio
                        _zoomRange.value = z.minZoomRatio..z.maxZoomRatio
                    }
                    // 모드마다 배율 범위가 다르다. 범위 밖 값을 그대로 넣으면 거절당해 1배로 남는다
                    zl.value?.let { wantZoom = wantZoom.coerceIn(it.minZoomRatio, it.maxZoomRatio) }
                    cam.cameraControl.setZoomRatio(wantZoom)
                }
                safe {
                    // 다른 앱이 카메라를 가져가거나 폰이 막으면 화면이 멈춘 까닭을 알린다. 다시 열리면 지운다
                    stateLive?.removeObservers(own)
                    val sl = cam.cameraInfo.cameraState
                    stateLive = sl
                    sl.observe(own) { s ->
                        val error = s.error
                        if (error != null) Trouble.of(error.code)?.let { _trouble.value = it }
                        else if (s.type == CameraState.Type.OPEN) _trouble.value = null
                        watchOpen(s.type == CameraState.Type.OPEN)
                    }
                    // '열림'이 빠져도 그림이 들어오기 시작하면 열린 것이다
                    streamLive?.removeObservers(own)
                    streamLive = view.previewStreamState.also { live ->
                        live.observe(own) {
                            if (it == PreviewView.StreamState.STREAMING) {
                                _trouble.value = null
                                watchOpen(true)
                            }
                        }
                    }
                }
                safe {
                    val ex = _exposure.value
                    if (ex == null) _exposureIndex.value = 0
                    else if (_exposureIndex.value != 0) setExposureIndex(_exposureIndex.value)
                }
                safe { applyCamera2() }
                return
            }
        }
        imageCapture = null
        imageAnalysis = null
        camera = null
        _bound.value = BoundState(mode = cfg.mode, failed = true)
    }

    private fun readCapabilities(cam: Camera) {
        val ex = cam.cameraInfo.exposureState
        if (ex.isExposureCompensationSupported) {
            val r = ex.exposureCompensationRange
            val step: Rational = ex.exposureCompensationStep
            _exposure.value = ExposureRange(r.lower, r.upper, step.toFloat())
        } else {
            _exposure.value = null
        }
        val c2 = Camera2CameraInfo.from(cam.cameraInfo)
        val caps = safe { c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) }
        val canManual = caps?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
        val isoRange = safe { c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) }
        val expRange = safe { c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) }
        _manual.value = if (canManual && isoRange != null && expRange != null) ManualRange(isoRange, expRange) else null

        val minFocus = safe { c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) } ?: 0f
        var kel: IntRange? = null
        if (Build.VERSION.SDK_INT >= 36) {
            val modes = safe { c2.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_MODES) }
            val r = safe { c2.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_COLOR_TEMPERATURE_RANGE) }
            if (modes != null && modes.contains(CameraMetadata.COLOR_CORRECTION_MODE_CCT) && r != null) kel = r.lower..r.upper
        }
        _pro.value = ProCaps(kel, minFocus)
    }

    // ---- 미리보기 그림으로 밝기 재기 (분석이 안 붙었을 때) ----

    private val sampler = object : Runnable {
        override fun run() {
            if (!sampling) return
            if (life?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) != true) {
                main.postDelayed(this, 500)
                return
            }
            // 작게 바로 뜬다: TextureView(COMPATIBLE 모드의 자식)에서 72x96 으로. 안 되면 전체 크기로
            // 화면에 보이는 부분만 (TextureView 는 화면보다 크게 놓여 넘친 곳이 잘린다. 그곳까지 보면 하늘, 역광을 잘못 잰다)
            val tv = previewView?.getChildAt(0) as? TextureView
            val bmp = safe { previewView?.smallFrame(72, 96) } ?: safe { tv?.getBitmap(72, 96) } ?: safe { previewView?.bitmap }
            if (bmp != null) {
                val clockwise = when (rotationNow) {
                    Surface.ROTATION_270 -> 90
                    Surface.ROTATION_180 -> 180
                    Surface.ROTATION_90 -> 270
                    else -> 0
                }
                analysisExecutor.execute {
                    _stats.value = statsFromBitmap(bmp, clockwise)
                    bmp.recycle()
                }
            }
            main.postDelayed(this, 350)
        }
    }

    private fun setSampling(on: Boolean) {
        if (on == sampling) return
        sampling = on
        main.removeCallbacks(sampler)
        if (on) main.post(sampler)
    }

    // ---- 바꾸기 ----

    fun setZoom(ratio: Float) {
        val r = _zoomRange.value
        wantZoom = ratio
        camera?.cameraControl?.setZoomRatio(ratio.coerceIn(r.start, r.endInclusive))
    }

    /** 밝기를 EV 값으로 맞춘다 (자동 노출은 그대로) */
    fun setExposureEv(ev: Float) {
        val range = _exposure.value ?: return
        setExposureIndex(range.indexFor(ev))
    }

    fun setExposureIndex(index: Int) {
        val range = _exposure.value ?: return
        val i = index.coerceIn(range.minIndex, range.maxIndex)
        _exposureIndex.value = i
        camera?.cameraControl?.setExposureCompensationIndex(i)
    }

    fun setWb(preset: WbPreset) {
        _wb.value = preset
        _kelvin.value = null
        applyCamera2()
    }

    /** 켈빈으로 색온도를 정한다. 기기가 CCT 를 안 주면 가까운 프리셋으로 */
    fun setKelvin(k: Int?) {
        val range = _pro.value.kelvin
        if (k == null) {
            _kelvin.value = null
        } else if (range != null) {
            _kelvin.value = k.coerceIn(range.first, range.last)
        } else {
            _kelvin.value = null
            _wb.value = WbPreset.entries.filter { it != WbPreset.AUTO }.minBy { kotlin.math.abs(it.kelvin - k) }
        }
        applyCamera2()
    }

    /** 초점을 직접 정한다 (디옵터, 0 = 멀리). null 이면 자동 */
    fun setFocus(diopters: Float?) {
        val minF = _pro.value.minFocusDiopters
        _focus.value = if (diopters == null || minF <= 0f) null else diopters.coerceIn(0f, minF)
        applyCamera2()
    }

    /** ISO 를 직접 정한다. 셔터는 지금 값을 붙잡아 둔다 (자동 노출을 끈다) */
    fun setManualIso(iso: Int) {
        val m = _manual.value ?: return
        manualIso = iso.coerceIn(m.iso.lower, m.iso.upper)
        if (manualExposureNs == null) manualExposureNs = _info.value.exposureNs ?: 10_000_000L
        applyCamera2()
    }

    /** 셔터 시간을 직접 정한다. ISO 는 지금 값을 붙잡아 둔다 */
    fun setManualExposure(ns: Long) {
        val m = _manual.value ?: return
        manualExposureNs = ns.coerceIn(m.exposureNs.lower, m.exposureNs.upper)
        if (manualIso == null) manualIso = _info.value.iso ?: 100
        applyCamera2()
    }

    /** ISO 와 셔터를 한꺼번에 정한다 (이 사진처럼 찍기). 범위를 모르면 아무것도 하지 않는다 */
    fun setManual(iso: Int, ns: Long): Boolean {
        val m = _manual.value ?: return false
        manualIso = iso.coerceIn(m.iso.lower, m.iso.upper)
        manualExposureNs = ns.coerceIn(m.exposureNs.lower, m.exposureNs.upper)
        applyCamera2()
        return true
    }

    /** ISO, 셔터를 자동으로 */
    fun clearManual() {
        manualIso = null
        manualExposureNs = null
        applyCamera2()
    }

    /** 프로 모드를 떠날 때: 모두 자동으로 */
    fun resetPro() {
        manualIso = null
        manualExposureNs = null
        _kelvin.value = null
        _focus.value = null
        _wb.value = WbPreset.AUTO
        // 찍는 중에 바로 풀면 지금 찍는 사진이 정해 둔 값 대신 자동 밝기로 찍힐 수 있다
        if (_capturing.value) freeAfterShot = true else applyCamera2()
    }

    /** 사진을 다 받으면 프로 값을 푼다 */
    private var freeAfterShot = false

    fun proSettings() = ProSettings(manualIso, manualExposureNs, _wb.value, _kelvin.value, _focus.value)

    /** [proSettings] 로 적어 둔 값으로 되돌린다. 프로 모드로 묶인 뒤에 부른다 */
    fun restorePro(s: ProSettings) {
        manualIso = s.iso
        manualExposureNs = s.exposureNs
        _wb.value = s.wb
        _kelvin.value = s.kelvin
        _focus.value = s.focus
        applyCamera2()
    }

    fun setup(pro: Boolean) = CameraSetup(wantZoom, _exposureIndex.value, if (pro) proSettings() else null)

    /** 용어나 설정을 보고 돌아왔을 때 쓰던 값으로 이어 간다. 카메라를 묶기 전에 부르면 묶으면서 건다 */
    fun resume(s: CameraSetup) {
        wantZoom = s.zoom
        _exposureIndex.value = s.ev
        s.pro?.let(::restorePro)
    }

    private fun applyCamera2() {
        val cam = camera ?: return
        val b = CaptureRequestOptions.Builder()
        val k = _kelvin.value
        if (k != null && Build.VERSION.SDK_INT >= 36 && _pro.value.kelvin != null) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_CCT)
            b.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_COLOR_TEMPERATURE, k)
            b.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_COLOR_TINT, 0)
        } else {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, _wb.value.mode)
        }
        val iso = manualIso
        val exp = manualExposureNs
        _manualOn.value = iso != null && exp != null
        if (iso != null && exp != null) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
        }
        val f = _focus.value
        if (f != null) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, f)
        }
        safe { Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(b.build()) }
    }

    /** 화면을 누른 곳에 초점과 밝기를 맞춘다 (미리보기 좌표) */
    fun focusAt(x: Float, y: Float) {
        val view = previewView ?: return
        val cam = camera ?: return
        if (_focus.value != null) {
            _focus.value = null
            applyCamera2()
        }
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(5, TimeUnit.SECONDS)
            .build()
        safe { cam.cameraControl.startFocusAndMetering(action) }
    }

    fun setFlash(f: Flash) {
        flashNow = when (f) {
            Flash.OFF -> ImageCapture.FLASH_MODE_OFF
            Flash.AUTO -> ImageCapture.FLASH_MODE_AUTO
            Flash.ON -> ImageCapture.FLASH_MODE_ON
        }
        safe { imageCapture?.flashMode = flashNow }
    }

    /** 폰을 어떻게 들었는지(Surface.ROTATION_*)에 맞춰 사진 방향을 정한다 */
    fun setTargetRotation(surfaceRotation: Int) {
        rotationNow = surfaceRotation
        imageCapture?.targetRotation = surfaceRotation
        imageAnalysis?.targetRotation = surfaceRotation
    }

    private fun entry(name: String, mime: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoach")
    }

    /** 카메라가 열려 있나. 묶기 전에는 기다릴 것이 없으니 true */
    private var opened = true

    /** 까닭을 알리지 않고 닫힌 채로 있을 때도 있다. 그대로 두면 화면만 멈춰 있고 다시 켤 버튼이 없다 */
    private val closedCheck = Runnable {
        if (released || opened || _trouble.value != null) return@Runnable
        if (previewView?.streaming() == true) opened = true else _trouble.value = Trouble.BROKEN
    }
    private var onScreen = false

    /** 화면이 앞에 있는 동안만 처음부터 센다. 나가 있던 시간까지 세면 돌아오자마자 멀쩡한 카메라를 멈췄다고 한다 */
    private fun countClosed() {
        main.removeCallbacks(closedCheck)
        if (onScreen && !opened) main.postDelayed(closedCheck, CLOSED_MS)
    }

    private fun watchOpen(now: Boolean) {
        if (now == opened) return
        opened = now
        countClosed()
    }

    /** 찍은 차례. 포기한 사진의 대답이 늦게 와도 지금 찍는 사진을 건드리지 않게 견준다 */
    private var shotNo = 0

    private fun received(no: Int) {
        if (no != shotNo) return settle()
        main.removeCallbacks(giveUp)
        _capturing.value = false
        settle()
        if (freeAfterShot) {
            freeAfterShot = false
            applyCamera2()
        }
        life?.received()
    }

    private fun settle() {
        RECEIVING.set(this, _capturing.value && !released)
        _busy.value = _capturing.value || waiting > 0
        _ready.value = !_capturing.value && waiting < MAX_WAITING
    }

    /** 1초 안에 두 장을 찍어도 원본과 색 입힌 사진의 이름이 짝이 맞게 한다 */
    private fun nextName(): String {
        val now = "PhotoCoach_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        sameName = if (now == lastName) sameName + 1 else 1
        lastName = now
        return if (sameName == 1) now else now + "_" + sameName
    }

    /**
     * 카메라가 끝내 답하지 않으면(다른 앱이 가져갔거나 멈췄으면) 기다리던 사진을 놓는다.
     * 그대로 두면 셔터와 뒤로 가기가 계속 막힌다. 다시 묶으면 기다리던 사진은 onError 로 끝난다.
     */
    private val giveUp = Runnable {
        if (!_capturing.value) return@Runnable
        val no = shotNo
        doBind()
        received(no)
    }

    /**
     * 사진을 찍어 갤러리의 Pictures/PhotoCoach 에 저장한다.
     * 색감이 있으면 저장된 JPEG 에 같은 색을 입혀 다시 쓴다 (RAW 는 손대지 않음).
     * @param onFail 까닭과, 사진을 잃었는지(또는 색을 못 입혔는지). RAW 만 못 남겼으면 false
     */
    fun takePhoto(
        look: LookParams,
        cinema: Float?,
        keepOriginal: Boolean,
        stamp: Boolean,
        label: String,
        onSaved: (Uri?) -> Unit,
        onFail: (String, Boolean) -> Unit,
    ) {
        if (!_ready.value) return
        val capture = imageCapture ?: return onFail("카메라가 아직 준비 중이에요", true)
        _trouble.value?.let { return onFail(it.text, true) }
        val name = nextName()
        val resolver = context.contentResolver
        val jpeg = ImageCapture.OutputFileOptions.Builder(
            resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, entry(name, "image/jpeg"),
        ).build()
        val needPost = !look.isIdentity || cinema != null || stamp
        // 바로 선 사진을 세로 화면(미리보기) 방향으로 되돌리는 각도. 시계 방향
        val screenTurn = when (rotationNow) {
            Surface.ROTATION_270 -> 270
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            else -> 0
        }

        shotNo += 1
        val no = shotNo
        _capturing.value = true
        settle()
        main.postDelayed(giveUp, GIVE_UP_MS + (manualExposureNs ?: 0L) / 1_000_000)
        val job = ColorJob(look, cinema, keepOriginal, label, name, screenTurn, stamp)
        var note: File? = null
        // RAW 를 같이 남기면 파일이 둘이라 저장 알림도 두 번 온다
        val files = ShotFiles(pair = _bound.value.format == ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
        val callback = object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val uri = outputFileResults.savedUri
                // RAW 는 따로 저장만 하고 알림은 JPEG 쪽에서
                val isRaw = outputFileResults.imageFormat == ImageFormat.RAW_SENSOR
                val post = !isRaw && needPost && uri != null
                if (post) waiting += 1
                if (files.saved(isRaw)) received(no) else settle()
                if (isRaw) return
                if (!post || uri == null) {
                    note?.delete()
                    if (released) return
                    onSaved(uri)
                    if (files.onlyPhoto) onFail(RAW_LOST, false)
                    return
                }
                ioExecutor.execute {
                    val out = color(context, uri, job)
                    note?.delete()
                    main.post {
                        waiting -= 1
                        settle()
                        if (released) return@post
                        if (out != null) onSaved(out) else onFail(
                            (if (context.filesDir.usableSpace < LOW_SPACE) "폰 저장 공간이 부족해서 " else "") +
                                (if (look.isIdentity) "날짜를 넣지 못했어요. 원래 사진은 저장했어요." else "색을 입히지 못했어요. 원래 사진은 저장했어요."),
                            true,
                        )
                        if (files.onlyPhoto) onFail(RAW_LOST, false)
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                files.failed()
                if (files.noPhoto) note?.delete()
                received(no)
                if (exception.imageCaptureError != ImageCapture.ERROR_FILE_IO) return tell("사진 한 장을 저장하지 못했어요")
                // 깨진 사진을 치운 다음에 알린다. 먼저 알리면 마지막 사진으로 그것을 집는다
                thread {
                    runCatching { HalfSaved.clear(context, name) }
                    main.post { tell("사진 한 장을 저장하지 못했어요. 폰 저장 공간이 넉넉한지 확인해 주세요.") }
                }
            }

            private fun tell(text: String) {
                if (released) return
                onFail(if (files.onlyPhoto) RAW_LOST else if (files.onlyRaw) "RAW만 저장하고 사진은 저장하지 못했어요" else text, !files.onlyPhoto)
            }
        }

        try {
            if (_bound.value.format == ImageCapture.OUTPUT_FORMAT_RAW_JPEG) {
                val raw = ImageCapture.OutputFileOptions.Builder(
                    resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, entry(name, "image/x-adobe-dng"),
                ).build()
                capture.takePicture(raw, jpeg, mainExecutor, callback)
            } else {
                capture.takePicture(jpeg, mainExecutor, callback)
            }
            // 셔터가 늦어지지 않게 찍으라고 한 다음에 적는다. 사진은 메인 스레드로 오니 이보다 먼저 올 수 없다
            if (needPost) note = ColorJobs.add(context, job)
        } catch (_: Exception) {
            received(no)
            onFail("찍지 못했어요", true)
        }
    }

    fun release() {
        released = true
        RECEIVING.set(this, false)
        previewView = null
        main.removeCallbacks(giveUp)
        main.removeCallbacks(closedCheck)
        // 다른 화면(설정, 용어 모음)으로 가면 카메라를 끈다
        safe { provider?.unbindAll() }
        life?.end()
        life = null
        camera = null
        sampling = false
        main.removeCallbacks(sampler)
        analysisExecutor.shutdown()
        // ioExecutor(POST) 는 끄지 않는다: 남은 색 입히기를 마저 한다
    }

    companion object {
        private val RECEIVING = Receiving()

        /** 카메라가 사진을 넘겨주는 중인가. 카메라 화면 밖(아이콘 바로 가기)에서 화면을 옮겨도 되는지 볼 때 쓴다 */
        val receiving: StateFlow<Boolean> = RECEIVING.on

        private val POST: ExecutorService = Executors.newSingleThreadExecutor()

        private const val RAW_LOST = "사진은 저장했지만 RAW는 저장하지 못했어요"

        private fun color(context: Context, uri: Uri, job: ColorJob): Uri? = try {
            PostProcess.apply(context, uri, job.params, job.cinema, job.keepOriginal, job.label, job.name, job.screenTurn, job.stamp)
        } catch (_: Throwable) {
            null
        }

        private var resumed = false
        private val _caughtUp = MutableStateFlow(0)

        /** 지난번에 못 입힌 색을 이번에 마저 입힌 사진 수. 바뀌면 마지막 사진을 다시 찾는다 */
        val caughtUp: StateFlow<Int> = _caughtUp

        /**
         * 지난번에 앱이 꺼지면서 못 입힌 색을 마저 입힌다. 앱이 켜져 있는 동안 처음 한 번만 한다 (지금 하는 일까지 다시 하지 않게).
         * 색을 입히다가 앱이 꺼진 것일 수도 있으니, 적어 둔 것부터 지우고 한 번만 해 본다.
         */
        fun catchUp(context: Context, look: (String) -> Look?) {
            if (resumed) return
            resumed = true
            val app = context.applicationContext
            for (note in ColorJobs.left(app)) POST.execute {
                val job = runCatching { note.readText() }.getOrNull()?.let { ColorJob.parse(it, look) }
                note.delete()
                val photo = job?.let { runCatching { ColorJobs.photo(app, it) }.getOrNull() } ?: return@execute
                if (color(app, photo, job) != null) _caughtUp.value += 1
            }
        }

        /** 야간 처리도 이 안에는 끝난다. 셔터를 길게 열었으면 그만큼 더 기다린다 */
        private const val GIVE_UP_MS = 40_000L

        /** 색 입히기를 기다리는 사진이 이만큼 쌓이면 다음 사진은 잠깐 쉰다. 한 장에 1~3초 걸린다 */
        private const val MAX_WAITING = 3

        /** 남은 자리가 이보다 적으면 다시 저장하지 못한 까닭을 저장 공간으로 본다 */
        private const val LOW_SPACE = 100L * 1024 * 1024
    }
}
