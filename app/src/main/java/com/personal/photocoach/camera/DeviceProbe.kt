package com.personal.photocoach.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.concurrent.thread

data class ExtRow(val mode: CaptureMode, val available: Boolean, val analysis: Boolean)

/** 기기 점검 화면에 보일 것 */
data class DeviceReport(
    val model: String,
    val android: String,
    val extensionsReady: Boolean,
    val rows: List<ExtRow>,
    val ultraHdr: Boolean,
    val raw: Boolean,
    val manual: ManualRange?,
    val kelvin: IntRange?,
    val minFocusCm: Float?,
    val zoom: ClosedFloatingPointRange<Float>?,
    val flash: Boolean,
    /** 뒤 카메라 렌즈마다 초점 거리 (mm) */
    val lenses: List<String>,
    /** 이 앱이 보통 받는 가장 큰 사진 (메가픽셀) */
    val photoMp: Float?,
    /** 고해상도 센서 모드에서 받을 수 있는 가장 큰 사진 (안드로이드 12+, 없으면 null) */
    val photoMaxMp: Float?,
    /** 광학 손떨림 보정(OIS) */
    val ois: Boolean,
    /** 영상 손떨림 보정 (전자식, 미리보기 보정 포함) */
    val videoStab: Boolean,
    /** 4K(3840x2160) 60프레임으로 찍을 수 있는지 (카메라 쪽) */
    val uhd60: Boolean,
    /** HEVC 인코더가 4K 60프레임을 받는지 */
    val hevcUhd60: Boolean,
    /** 10비트 HDR 영상(HLG, HDR10) */
    val hdrVideo: Boolean,
)

/**
 * 카메라를 켜지 않고 이 폰이 이 앱에 주는 것을 읽는다 (기기 점검 화면).
 * 확장 모드(삼성 처리)를 기기가 주는지, Ultra HDR, RAW, 수동 값 범위, 켈빈 지정이 되는지.
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
object DeviceProbe {
    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (_: Exception) {
        null
    }

    fun load(context: Context, onDone: (DeviceReport?) -> Unit) {
        val main = ContextCompat.getMainExecutor(context)
        val pf = ProcessCameraProvider.getInstance(context)
        pf.addListener({
            val prov = safe { pf.get() }
            if (prov == null) {
                onDone(null)
                return@addListener
            }
            // 코덱 목록은 훑는 데 오래 걸려 화면이 멈춘다. 뒤에서 읽고 나머지는 메인 스레드에서 한다
            val finish = { em: ExtensionsManager? ->
                thread {
                    val hevc = encoderOk(MediaFormat.MIMETYPE_VIDEO_HEVC, 3840, 2160, 60.0)
                    main.execute { onDone(safe { build(prov, em, hevc) }) }
                }
                Unit
            }
            try {
                val ef = ExtensionsManager.getInstanceAsync(context, prov)
                ef.addListener({ finish(safe { ef.get() }) }, main)
            } catch (_: Exception) {
                finish(null)
            }
        }, main)
    }

    private fun build(prov: ProcessCameraProvider, em: ExtensionsManager?, hevcUhd60: Boolean): DeviceReport {
        val base = CameraSelector.DEFAULT_BACK_CAMERA
        val rows = CaptureMode.entries.filter { it.ext != ExtensionMode.NONE }.map { m ->
            val av = em != null && safe { em.isExtensionAvailable(base, m.ext) } == true
            val an = av && em != null && safe { em.isImageAnalysisSupported(base, m.ext) } == true
            ExtRow(m, av, an)
        }
        val info = safe { prov.getCameraInfo(base) }
        val fmts = info?.let { i -> safe { ImageCapture.getImageCaptureCapabilities(i).supportedOutputFormats } } ?: emptySet()
        val c2 = info?.let { safe { Camera2CameraInfo.from(it) } }

        val caps = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) } }
        val canManual = caps?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
        val isoRange = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) } }
        val expRange = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) } }
        val manual = if (canManual && isoRange != null && expRange != null) ManualRange(isoRange, expRange) else null

        val minFocus = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) } } ?: 0f
        var kel: IntRange? = null
        if (Build.VERSION.SDK_INT >= 36 && c2 != null) {
            val modes = safe { c2.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_MODES) }
            val r = safe { c2.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_COLOR_TEMPERATURE_RANGE) }
            if (modes != null && modes.contains(CameraMetadata.COLOR_CORRECTION_MODE_CCT) && r != null) kel = r.lower..r.upper
        }

        val lenses = info?.let { i ->
            safe {
                i.physicalCameraInfos.mapNotNull { pi ->
                    safe {
                        Camera2CameraInfo.from(pi).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                            ?.firstOrNull()?.let { f -> String.format(Locale.US, "%.1fmm", f) }
                    }
                }.sorted()
            }
        } ?: emptyList()
        val zs = info?.zoomState?.value

        // 인스타 릴스 '갤럭시 화질 구린 거, 설정 탓' (12-21 검토): UHD 60, HEVC, 손떨림 보정이
        // 이 앱(다른 회사 앱)에서도 되는지 미리 본다. 2단계(영상) 기본값과 사진 고해상도 판단용.
        val map = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) } }
        val photoMp = map?.let { m -> safe { m.getOutputSizes(ImageFormat.JPEG)?.maxOfOrNull { mp(it) } } }
        val photoMaxMp = if (Build.VERSION.SDK_INT >= 31 && c2 != null) {
            val hi = caps?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR) == true
            val mm = safe { c2.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION) }
            if (hi && mm != null) safe { mm.getOutputSizes(ImageFormat.JPEG)?.maxOfOrNull { mp(it) } } else null
        } else null
        val ois = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) } }
            ?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val vs = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) } }
        val videoStab = vs != null && (
            vs.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON) ||
                vs.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
            )
        val fpsOk = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) } }
            ?.any { it.upper >= 60 } == true
        val uhd60 = fpsOk && map != null && canRecord(map, Size(3840, 2160), 60)
        val dr = c2?.let { safe { it.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES) } }
        val hdrVideo = dr?.let { d ->
            safe {
                val p = d.supportedProfiles
                DynamicRangeProfiles.HLG10 in p || DynamicRangeProfiles.HDR10 in p || DynamicRangeProfiles.HDR10_PLUS in p
            }
        } == true

        return DeviceReport(
            model = Build.MANUFACTURER + " " + Build.MODEL,
            android = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
            extensionsReady = em != null,
            rows = rows,
            ultraHdr = ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR in fmts,
            raw = ImageCapture.OUTPUT_FORMAT_RAW in fmts || ImageCapture.OUTPUT_FORMAT_RAW_JPEG in fmts,
            manual = manual,
            kelvin = kel,
            minFocusCm = if (minFocus > 0f) 100f / minFocus else null,
            zoom = zs?.let { it.minZoomRatio..it.maxZoomRatio },
            flash = info?.hasFlashUnit() == true,
            lenses = lenses,
            photoMp = photoMp,
            photoMaxMp = photoMaxMp,
            ois = ois,
            videoStab = videoStab,
            uhd60 = uhd60,
            hevcUhd60 = hevcUhd60,
            hdrVideo = hdrVideo,
        )
    }

    private fun mp(s: Size): Float = s.width.toFloat() * s.height / 1_000_000f

    /** 영상 녹화 표면으로 그 크기를 fps 이상 낼 수 있는지 */
    private fun canRecord(map: StreamConfigurationMap, size: Size, fps: Int): Boolean = safe {
        val sizes = map.getOutputSizes(MediaRecorder::class.java) ?: return@safe false
        if (sizes.none { it == size }) return@safe false
        val minNs = map.getOutputMinFrameDuration(MediaRecorder::class.java, size)
        minNs > 0 && minNs <= 1_000_000_000L / fps + 1
    } == true

    /** 하드웨어든 소프트웨어든 이 코덱 인코더가 크기와 프레임을 받는지 */
    private fun encoderOk(mime: String, w: Int, h: Int, fps: Double): Boolean = safe {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { ci ->
            ci.isEncoder && ci.supportedTypes.any { it.equals(mime, ignoreCase = true) } &&
                (safe { ci.getCapabilitiesForType(mime).videoCapabilities?.areSizeAndRateSupported(w, h, fps) } == true)
        }
    } == true
}
