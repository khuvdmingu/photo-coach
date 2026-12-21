# 인스타 릴스 검토: 갤럭시 화질 설정 세 가지

2026-12-21 | 기준 main `67136db` (v0.2.26) | 브랜치 `feat/quality-probe`

## 게시물

ieozoom_studio 릴스 「갤럭시 화질 구린 거, 설정 탓입니다」(2026-10-22, 'AI content' 표시). 사진작가에게 물어봤다는 갤럭시 **기본 카메라 동영상** 설정 세 가지와 덤 하나.

1. 동영상 크기: UHD 60프레임
2. 동영상 형식: HEVC(고효율). 화면에는 HDR(10비트)도 켜져 있다.
3. 동영상 손떨림 보정 켜기
4. 덤: 설정의 '촬영 가이드'(격자와 수평계)를 켜면 수평 맞추기가 쉽다.

캡션 본문은 로그인을 요구해서 읽지 못했다. 위 내용은 영상 화면 글자에서 옮겼다.

## 판단

| 항목 | 판단 | 이유 |
|---|---|---|
| 촬영 가이드(격자, 수평) | 불필요 | 이미 1단계 핵심 기능(3분할, 수평선, 1도 안에서 초록). |
| UHD 60, HEVC, HDR, 손떨림 보정 | 2단계 기본값으로 도입 | 지금 앱은 사진만 찍는다. 2초 브이로그(2단계)를 만들 때 기본값으로 넣는다. |
| 기본 카메라 설정 안내 카드 | 불필요 | 이 앱은 자기 카메라로 찍는다. 다른 앱 설정을 바꾸라는 안내는 앱 목적과 어긋난다. |
| 사진도 '설정 탓'이 있는지 | 시범 (기기 점검으로 먼저 잰다) | 지금 사진은 CameraX `HIGHEST_AVAILABLE_STRATEGY` 로 일반 출력 중 가장 큰 크기를 쓴다. S25 Ultra 의 50MP, 200MP 고해상도 모드는 일반 출력 목록에 없을 수 있다. 폰에서 숫자를 보고 정한다. |

## 이번 브랜치에서 바꾼 것

`camera/DeviceProbe.kt`, `ui/DeviceCheckScreen.kt` 만 고쳤다. 읽기만 하고 촬영 동작은 바꾸지 않았다. 새 권한 없음.

기기 점검 화면에 더한 줄:

- 저장: 사진 크기 최대(일반 출력 JPEG), 고해상도 모드 최대(안드로이드 12+ `ULTRA_HIGH_RESOLUTION_SENSOR` 와 `SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION`)
- 손떨림과 영상 (2단계 준비): 광학 손떨림 보정(OIS), 영상 손떨림 보정(`CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES` 의 ON 또는 PREVIEW_STABILIZATION), 4K 60프레임(녹화 표면 3840x2160 최소 프레임 시간이 1/60초 이하이고 60fps 범위가 있음), HEVC 인코더 4K 60, 10비트 HDR 영상(HLG10, HDR10, HDR10+)

## 폰에서 확인할 것

1. 설정 > 기기 점검에서 새 줄 일곱 개가 뜨는지. 앞 단계 줄들이 그대로인지.
2. '사진 크기 최대'가 12MP 근처이고 '고해상도 모드 최대'가 50MP 또는 200MP 로 나오면 사진 쪽 후속(아래 1번)을 진행한다. 고해상도 모드가 '안 줘요'면 사진 쪽은 접는다.
3. 4K 60, HEVC, 영상 손떨림 보정이 모두 체크면 2단계 기본값을 아래 2번대로 둔다. 하나라도 엑스면 그 값을 기본값에서 뺀다.

## 후속 (구현하지 않음)

1. **사진 고해상도 (시범)**: 기기 점검에서 고해상도가 확인되면 설정에 '큰 사진(50MP)'을 더한다. `ResolutionSelector.Builder().setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)` 를 켤 때만 쓰고, 확장 모드(야간, 인물)와 같이 안 될 수 있으니 사진 모드에서만. 저장 시간, 색감 셰이더 메모리(200MP 는 위험)를 같이 잰다. 용어 카드 '화소(메가픽셀)'에 "크게 찍으면 자르기 좋지만 어두운 곳에서는 기본이 더 깨끗해요"를 넣는다(`terms.json`).
2. **2단계 영상 기본값 (도입)**: CameraX `camera-video` `Recorder` 로 `QualitySelector.from(Quality.UHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD))`, 프레임은 `VideoCapture.Builder.setTargetFrameRate(Range(60, 60))`(안 되면 30), `setVideoStabilizationEnabled(true)` 를 기본으로 켠다. HEVC 는 CameraX 가 HDR(`DynamicRange.HLG_10_BIT`)을 고르면 따라 쓰므로, HDR 을 켜면 HEVC 가 된다. SDR 에서 HEVC 를 강제하는 API 는 CameraX 판에 따라 다르니 구현할 때 확인한다. 2초 클립을 이어붙이는 Media3 Transformer 는 클립들의 코덱과 HDR 여부를 맞춰야 하므로 하루치 안에서는 설정을 고정한다.
3. **용어 카드 (2단계와 함께)**: 'UHD(4K)', '프레임(fps)', 'HEVC', '손떨림 보정'을 쉬운 말로 `terms.json` 에. 예: HEVC "같은 화질을 절반 크기로 담는 영상 형식이에요. 오래된 PC 에서는 안 열릴 수 있어요."
