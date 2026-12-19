package com.personal.photocoach.camera

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.provider.MediaStore
import android.util.Range
import android.util.Rational
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** 카메라가 장마다 알려 주는 값. 자동 모드에서도 들어온다 */
data class CaptureInfo(
    val iso: Int?,
    /** 셔터가 열린 시간(나노초) */
    val exposureNs: Long?,
    /** 초점 거리(디옵터). 0 이면 무한대(멀리) */
    val focusDiopters: Float?,
)

/** 밝기(노출 보정) 범위. 한 칸이 1/3 EV 인 기기가 많다 */
data class ExposureRange(val minIndex: Int, val maxIndex: Int, val step: Float) {
    fun indexFor(ev: Float): Int = (ev / step).roundToInt().coerceIn(minIndex, maxIndex)
    fun evOf(index: Int): Float = index * step
}

/** 화이트밸런스 프리셋. 용어 카드 '직접 해 보기' 와 색 안내가 쓴다 */
enum class WbPreset(val label: String, val mode: Int) {
    AUTO("자동", CameraMetadata.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("햇빛", CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("흐림", CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    SHADE("그늘", CameraMetadata.CONTROL_AWB_MODE_SHADE),
    INCANDESCENT("전구", CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("형광등", CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT),
}

/** 수동으로 바꿀 수 있는 값의 범위 (기기가 MANUAL_SENSOR 를 지원할 때만) */
data class ManualRange(val iso: Range<Int>, val exposureNs: Range<Long>)

/**
 * CameraX 를 묶어 두는 곳. 미리보기, 프레임 분석, 사진 찍기 세 가지를 한 번에 붙인다.
 * 화면(Compose)은 이 객체의 StateFlow 만 본다.
 */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
class CameraController(private val context: Context) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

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

    // 지금 걸어 둔 Camera2 요청값. 바꿀 때마다 통째로 다시 건다
    private var manualIso: Int? = null
    private var manualExposureNs: Long? = null

    fun bind(owner: LifecycleOwner, previewView: PreviewView) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()

            val previewBuilder = Preview.Builder()
            // 자동 모드에서도 ISO, 셔터, 초점 거리를 받으려고 Camera2 결과를 엿본다
            Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult,
                    ) {
                        _info.value = CaptureInfo(
                            iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
                            exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                            focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE),
                        )
                    }
                },
            )
            val preview = previewBuilder.build()
            preview.setSurfaceProvider(previewView.surfaceProvider)

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor, FrameAnalyzer { _stats.value = it })

            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()
            imageCapture = capture

            provider.unbindAll()
            val cam = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture)
            camera = cam
            readCapabilities(cam)

            cam.cameraInfo.zoomState.observe(owner) { z ->
                _zoom.value = z.zoomRatio
                _zoomRange.value = z.minZoomRatio..z.maxZoomRatio
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun readCapabilities(cam: Camera) {
        val ex = cam.cameraInfo.exposureState
        if (ex.isExposureCompensationSupported) {
            val r = ex.exposureCompensationRange
            val step: Rational = ex.exposureCompensationStep
            _exposure.value = ExposureRange(r.lower, r.upper, step.toFloat())
            _exposureIndex.value = ex.exposureCompensationIndex
        }
        val c2 = Camera2CameraInfo.from(cam.cameraInfo)
        val caps = c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val canManual = caps?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
        val isoRange = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        _manual.value = if (canManual && isoRange != null && expRange != null) ManualRange(isoRange, expRange) else null
    }

    fun setZoom(ratio: Float) {
        val r = _zoomRange.value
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

    /** 직접 해 보기를 닫으면 자동으로 돌린다 */
    fun clearManual() {
        manualIso = null
        manualExposureNs = null
        applyCamera2()
    }

    private fun applyCamera2() {
        val cam = camera ?: return
        val b = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, _wb.value.mode)
        val iso = manualIso
        val exp = manualExposureNs
        if (iso != null && exp != null) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
        }
        Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(b.build())
    }

    /** 폰을 어떻게 들었는지(0, 90, 180, 270 → Surface.ROTATION_*)에 맞춰 사진 방향을 정한다 */
    fun setTargetRotation(surfaceRotation: Int) {
        imageCapture?.targetRotation = surfaceRotation
    }

    /** 사진을 찍어 갤러리의 Pictures/PhotoCoach 에 저장한다 */
    fun takePhoto(onSaved: (Uri?) -> Unit, onFail: (String) -> Unit) {
        val capture = imageCapture ?: return onFail("카메라가 아직 준비 중이에요")
        val name = "PhotoCoach_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoach")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onSaved(outputFileResults.savedUri)
                }

                override fun onError(exception: ImageCaptureException) {
                    onFail("저장하지 못했어요")
                }
            },
        )
    }

    fun release() {
        analysisExecutor.shutdown()
    }
}
