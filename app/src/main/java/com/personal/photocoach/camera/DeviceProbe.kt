package com.personal.photocoach.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.os.Build
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.Locale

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
            val finish = { em: ExtensionsManager? -> onDone(safe { build(prov, em) }) }
            try {
                val ef = ExtensionsManager.getInstanceAsync(context, prov)
                ef.addListener({ finish(safe { ef.get() }) }, main)
            } catch (_: Exception) {
                finish(null)
            }
        }, main)
    }

    private fun build(prov: ProcessCameraProvider, em: ExtensionsManager?): DeviceReport {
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
        )
    }
}
