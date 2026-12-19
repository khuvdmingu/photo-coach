package com.personal.photocoach.camera

import androidx.camera.extensions.ExtensionMode

/**
 * 촬영 모드. 프로를 뺀 나머지는 CameraX 확장 모드로 삼성 기본 카메라의 처리를 빌려 쓴다.
 * 기기가 그 확장을 안 주면 기본 처리(최고 화질 캡처)로 찍고, 기기 점검 화면에 표시한다.
 */
enum class CaptureMode(val id: String, val label: String, val ext: Int, val desc: String) {
    PHOTO("photo", "사진", ExtensionMode.AUTO, "삼성 자동 처리로 찍어요. 어두우면 야간, 밝기 차이가 크면 HDR 처리를 알아서 골라요."),
    NIGHT("night", "야간", ExtensionMode.NIGHT, "여러 장을 겹쳐 어두운 곳을 밝고 깨끗하게 찍어요. 찍는 동안 1~3초 멈춰 주세요."),
    PORTRAIT("portrait", "인물", ExtensionMode.BOKEH, "사람 뒤 배경을 흐리게 해요. 1~2m 떨어져서 찍어요."),
    HDR("hdr", "HDR", ExtensionMode.HDR, "밝은 하늘과 어두운 땅을 둘 다 살려요."),
    RETOUCH("retouch", "얼굴 보정", ExtensionMode.FACE_RETOUCH, "피부를 매끈하게 다듬어요."),
    PRO("pro", "프로", ExtensionMode.NONE, "ISO, 셔터, 초점, 색온도를 직접 정해요. 삼성 처리는 빠지고 기본 처리로 찍어요."),
    ;

    companion object {
        fun of(id: String?): CaptureMode = entries.firstOrNull { it.id == id } ?: PHOTO
    }
}
