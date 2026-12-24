# Duet 검토 지시서 (photo-coach)

처음 쓴 날: 2026-12-20. 기준 커밋: main `b3dbfb2` (v0.2.16). 브랜치: `Duet-feedback`.

이 문서는 다른 작업 세션이 읽고 그대로 고치라고 남긴 목록이다. 항목마다 우선순위, 위치(파일:줄), 문제, 근거, 고칠 방법을 적었다. 줄 번호는 `b3dbfb2` 기준이라 고치다 보면 밀린다. 함수 이름으로 찾는다.

## 0. 작업 세션이 먼저 읽을 것

- 이 브랜치(`Duet-feedback`)는 Actions 빌드 대상이 아니다(`android.yml` 의 `branches: [main, 'feat/**']`). 고칠 때는 main 에서 `feat/duet-fixes` 같은 브랜치를 새로 파서 고치고 컴파일을 통과시킨 뒤 main 에 합친다(CLAUDE.md 규칙). 이 문서는 그 브랜치로 가져가도 된다.
- 이 브랜치에 코드로 먼저 넣은 고침이 있으면 아래 "이미 고친 것" 절에 커밋과 함께 적는다. 그 커밋은 cherry-pick 하면 된다.
- 우선순위: **P0** 죽음이나 사진 잃음, **P1** 분명한 버그나 큰 사용성 문제, **P2** 고치면 좋아지는 것, **P3** 다듬기.
- 표시: (확인함) 코드를 읽고 맞는지 본 것, (폰 확인) 코드로는 단정할 수 없어 S25 Ultra 에서 봐야 하는 것.
- 문장(안내, 용어, 색감)은 CLAUDE.md 대로 json 에서 고친다. 코드에 박힌 문장은 W 절에 따로 적었다.
- 기기 확인이 필요한 항목은 지시서 10절 목록 끝에 번호를 이어 붙인다.
- GitHub 기본 브랜치가 아직 `feat/stage1`(v0.1.5)이다. 최신은 main 이다. 기본 브랜치 바꾸기는 사용자 몫(CLAUDE.md).

## 0-0. 12-21 통합 세션이 넣은 것 (`feat/integrate-1221`, 커밋 `9a1c3ba`)

아래 절들은 고치기 전 기록이다. 남은 일은 0-2 표에서 이 표의 항목을 빼고 본다.

| ID | 결과 |
|---|---|
| R10 | 고침. 추적기를 `GuideSession` 이 들고, 저장 중에는 쉬기만 한다. 배율이 바뀌면 옮겨 갔을 자리에서 다시 찾는다. 앱을 나갔다 와도 같은 추적기를 쓴다 |
| R11 | 고치되 방법을 바꿨다. 적힌 대로 `getBitmap(64, 80)` 만 하면 PreviewView 가 잘라낸 부분까지 들어와 꽉 찬 화면 비율에서 구도 좌표가 어긋난다. 잘린 만큼 크게 떠서 같은 자리를 자른다(`smallFrame`). 안 되면 예전 방식 |
| P1, R3 | 고침. 화면 전체를 다시 그리게 한 것은 `info` 가 아니라 `good` 의 `stats != null` 이었다(`info` 는 따로 그려지는 람다 안에서만 읽는다). 들어왔는지만 본다 |
| B27 | 고침. 저장할 때 세로 화면 방향으로 돌려 색을 입히고 되돌린다 |
| B22, B28 | 고침, `VoiceParserTest` 추가. "필름 느낌", "영화처럼" 의 대표 색감은 정하지 않아서 남김 |
| B14 | 멈춘 뒤 `ERROR_CLIENT` 로 다시 듣는 경우를 막음 |
| R2, R8, R13, W17 | 고침 (R13 은 json 을 시험에서 검사해 빌드를 멈춘다) |

일부러 남긴 것: P8(R8 켜기)은 켠 뒤 폰에서 모든 화면을 봐야 해서 따로 한다. U4, U5, R5, R7, R9, R12 와 나머지 P3 는 그대로다.

둘째 판(같은 날 `feat/scene-guide`)에서 더 고친 것: R5, R7(색감과 음성만), R9, R12, B21, B26, W3, W8, W9, W12(묶음 이름), W16, U4(글자 단추와 (i)), U5(글자색만. 그림자는 사용자가 옅게 정해서 그대로), U11(0 배지), R14.
남은 것: P3, P4, P7, P8(R8), P9, W11, W14, W15, U4 나머지(칩, 배율 칩), U9, U11 셔터 범위, U12, R1, R6.

**12-24 점검**: `Duet-feedback` 의 커밋 24개 가운데 문서 21개는 모두 이 문서에 들어 있고, 코드 3개(`b1d04f6`, `eb50f4d`, `50fb4ef`)는 main 이 같은 일을 다른 방법으로 하고 있어(분석 방향 맞추기, 화면을 떠나면 타이머 멈춤, TalkBack 이름) 받지 않는다. `duet-qa-1224` 와 `feat/duet-qa-merge` 는 main 에 다 들어 있다.

## 0-1. 브랜치 맞추기 (12-20 12:25 UTC 기준)

- 작업 세션이 `feat/coach-ux`(커밋 `e71aa07`)를 이 브랜치의 `a4722a8` 위에서 시작했다. 그래서 `efd7460`, `a4722a8` 는 이미 들어 있다.
- 그 뒤 이 브랜치에 넣은 코드 커밋 셋은 `feat/coach-ux` 가 같은 곳을 따로 고쳐서 대부분 겹친다. cherry-pick 하지 말고 아래 표대로만 가져간다.

| 이 브랜치 커밋 | 내용 | feat/coach-ux 에 | 할 일 |
|---|---|---|---|
| `b1d04f6` | B2 하늘 판단: `FrameAnalyzer.summarize`(분석 길)와 `statsFromBitmap`(확장 모드 길) 둘 다 네 칸 | 분석 길은 `ImageAnalysis.setTargetRotation(rotationNow)` 로 프레임 방향을 든 방향에 맞췄고, 확장 모드 길은 `inTopThird(clockwise)`. 둘 다 풀림(코드로 확인, 90/270 짝도 맞음) | 버린다 |
| `b1d04f6` | B8 메모리에 먼저 만들고 덮어쓰기 | IS_PENDING 새 항목 + 원본 지우기로 더 낫게 고침 | 이 브랜치 쪽은 버린다 |
| `eb50f4d` | B6 프로 탭 올리기, B25 ON_STOP 타이머 멈춤 | 둘 다 있음 | 버린다 |
| `50fb4ef` | U1 `press` 의미, 아이콘 이름, 온보딩 스크롤과 뒤로 | 둘 다 따로 있음 | 버린다 |

- 앞으로 이 브랜치에는 코드를 넣지 않고 문서만 고친다(겹침을 막으려고). 새 항목은 기존 절 끝에 붙인다.
- 이 브랜치의 W12 설정 문구 "첫 소개부터 다시 보고, 카메라 말풍선도 다시 떠요."는 `feat/coach-ux` 가 `showCameraHints = true` 를 뺀 뒤로는 맞지 않는다. 그쪽 문구("예시 사진으로 수평을 맞춰 보고 시작 장면을 골라요.")를 쓴다.

## 0-2. main 기준으로 남은 것 (`6c003fe` v0.2.24 를 12:40 UTC 에 대조, 그 뒤 `67f1271` 의 새 코드 R10~R13, W17 을 더함)

`feat/coach-ux` 가 main 에 합쳐졌다. 항목마다 main 코드를 다시 읽고 대조했다(grep 과 해당 줄 읽기). 아래 '남음'만 다음 작업 대상이다.

| 결과 | ID |
|---|---|
| 고쳐짐 | B1, B2, B3, B4, B5, B6, B7, B8, B9(확장 모드에서 수동 막대 막음), B10, B11, B12, B13, B15, B16(용어 모음 돌아가기, 온보딩 뒤로), B17(온보딩 새로 씀), B18, B19, B20, B23(지원 안 하면 단추 숨김), B24, B25, P2, W1, W2(문구를 '양쪽 선'으로), W4, W5, W6, W10, W12 일부, W7(설정 음성 문구), W13, U1, U2(누르는 순간부터 상태 줄 "사진을 저장하고 있어요"와 셔터 아이콘), U3, U6, U7, U8(알림을 안내 칸의 상태 줄로), U10 |
| 남음 (P1~P2) | **R10 구도 추적이 찍을 때, 배율이나 방향을 바꿀 때 주인공을 잃음(P2)**, R11 추적 비트맵 메인 스레드, B14 음성 `ERROR_CLIENT` 넘기기, B22 "이 초점" 타이머, B27 가로 질감 방향, P1 `info`/`stats` 맨 위 구독(R3), P3 썸네일 셰이더 재사용, P8 R8, U4 48dp(7곳만 넓힘), U5 상자 없는 회색 글자(`TextSoft`) |
| 남음 (P3) | R12 추적 무늬 갱신, R13 구도 문구 검사, W17 새 문장, R7 첫 실행 안내가 빠짐, R8 색감 사진 이름, R9 토글 역할, B16 `route` rememberSaveable, B21, B26, B28, P4, P7, P9, W3 '꽉', W8 켈빈 문장, W9 angle 카드, W11 색감 단추 이름, W12 묶음 이름 '필름', W14 코드에 박힌 문장, W15 모드 설명, W16 주석, U9 숨은 조작 안내, U11 뒤로 단추 모양과 셔터 범위, U12 토큰과 간격, R2, R4, R5, R6 |
| 폰 확인 | B5, P5, P6 와 7절 D1~D9 |

- R1(저장 중 셔터 무반응)은 main 에서 상태 줄 "사진을 저장하고 있어요"가 떠서 P3 로 낮춘다. 남은 것은 눌렀을 때 한 번 짧게 흔들기 정도.

## 0-3. 다음 작업 세션이 할 순서 (main `67136db` 기준, 13:20 UTC)

하나씩 `feat/` 브랜치에서 고치고 Actions 를 통과시킨다. 괄호는 이 문서의 ID 다.

1. 구도 추적이 찍을 때마다 주인공을 잃는 것 (R10). `feat/scene-ai` 의 AI 구도를 이어 가기 전에 먼저(R14). `SpotTracker` 를 `GuideSession` 으로 옮기고 키에서 `zoom`, `quarter` 빼기. GuideTest 하나 더.
2. 구도 추적이 미리보기 전체 크기 비트맵을 메인에서 뜨는 것 (R11). 밝기 재기처럼 TextureView `getBitmap(64, 80)` 으로.
3. 화면 맨 위 `info`, `stats` 구독 (P1 남은 부분, R3). `captureCallback` 에서 같은 값이면 안 내보내기, `Readouts` 안에서 collect.
4. 릴리스 R8 켜기 (P8). 21.6MB APK. 켠 뒤 폰에서 모든 화면을 한 번씩.
5. 음성: "이 초점" 타이머, "프로필 사진" 프로 모드, 야경 (B22, B28). `VoiceParserTest` 표가 B28 에 있다.
6. 가로 사진의 질감 방향과 크기 (B27). 저장 셰이더를 미리보기와 같은 방향에서.
7. 48dp 누르는 자리와 카메라 위 회색 글자 (U4, U5).
8. 나머지 P3 는 0-2 표의 아래 줄. 문장(W3, W8, W9, W11, W12, W17)은 json 만 고치면 된다.

## 1. 한눈에 (처음 검토 때의 순서, main `b3dbfb2` 기준. 지금 순서는 0-3)

| 순서 | ID | 우선 | 한 줄 |
|---|---|---|---|
| 1 | B1 | P1 | 폰을 눕히면(음식, 오브제 위에서 찍기) 든 방향이 마구 바뀌어 화면이 빙빙 돌고 사진 방향이 틀어짐 |
| 2 | B2 | P1 | 가로로 들면 '하늘이 날아가요'가 하늘이 아니라 옆쪽을 봄 |
| 3 | B3 | P1 | 용어 카드에서 색(화이트밸런스, 켈빈)을 만지고 닫아도 그대로 남음 |
| 4 | B4 | P1 | 앱을 내려도 센서(50Hz)와 안내 루프가 계속 돎 (배터리) |
| 5 | B5 | P1 | 기본 '사진' 모드가 삼성 확장(AUTO)이라 용어 카드 ISO, 셔터 해 보기가 안 먹을 수 있음 (폰 확인) |
| 6 | U1 | P1 | 버튼 전부 TalkBack 으로 못 씀 (의미 정보 0건) |
| 7 | U2 | P1 | 야간, HDR 로 찍는 1~3초 동안 화면에 아무 표시 없음 |
| 8 | P1 | P1 | 센서, 촬영 값을 화면 맨 위에서 읽어 880줄 CameraScreen 전체가 1초에 50번 넘게 다시 그려짐 |
| 9 | B6 | P1 | 회전하면 프로 패널 탭이 ISO 로 돌아감 |
| 10 | B7 | P1 | 권한을 두 번 거부하면 빠져나갈 길이 없음 |
| 11 | U3 | P1 | 아래 시트, 온보딩이 스크롤되지 않아 글자를 키우면 잘림 |
| 12 | W1 | P1 | 온보딩이 용어 모음 단추를 '왼쪽 아래'라고 함 (실제로는 오른쪽 위) |
| 13 | P2 | P2 | 확장 모드에서 미리보기 전체 해상도 비트맵을 메인 스레드에서 0.35초마다 뜸 |
| 14 | B8 | P2 | 색감 입혀 덮어쓰기 중 실패하면 원본이 지워질 수 있는데 알림은 "원래 사진은 저장했어요" |
| 15 | B23 | P1 | 사진 모드(삼성 확장)에서 '밝기' 고치기 단추가 아무 일도 안 할 수 있음 (폰 확인) |
| 16 | P8 | P2 | 릴리스 빌드에 R8 줄이기가 꺼져 있음 |
| 이후 | 나머지 | P2, P3 | 아래 절 순서대로 |

## 2. 디버그 (B)

### B1 [P1] 폰을 눕히면 든 방향(holdDeg)이 마구 바뀜 (확인함)
- 위치: `sensors/Motion.kt:62-65`
- 문제: 화면이 하늘을 보게 눕히면 중력이 거의 z 축에만 걸려 `gx`, `gy` 가 0 근처가 된다. 그때 `atan2(gx, gy)` 는 잡음만 보고 아무 각도나 내서 `holdDeg` 가 0, 90, 180, 270 을 오간다. 음식, 오브제 위에서 찍기는 이 앱의 핵심 장면이다.
- 결과: 아이콘과 글자가 빙빙 돌고(`CameraScreen.kt:237-249`), 가로 배치로 바뀌었다 돌아오고(`landscape`), `setTargetRotation` 이 흔들려 저장 사진 방향이 아무렇게나 된다(`CameraScreen.kt:283-291`). 45도 근처에서 세워 들 때도 기준이 없어서 0 과 90 사이를 떨 수 있다.
- 고칠 방법:
  1. 눕힌 상태에서는 마지막 방향을 그대로 둔다. `fromFlat < 25f || fromFlat > 155f` 이면 `hold` 를 바꾸지 않는다. 이때 `tiltDeg` 도 바꾸지 않는다.
  2. 히스테리시스를 둔다. 지금 방향에서 60도 넘게 벗어날 때만 바꾼다.
  ```kotlin
  private var holdNow = 0
  // onSensorChanged 안
  val flat = fromFlat < 25f || fromFlat > 155f
  if (!flat) {
      val diff = ((angle + holdNow + 540f) % 360f) - 180f // 지금 방향 기준 각도
      if (kotlin.math.abs(diff) > 60f) holdNow = ((-nearest % 360) + 360) % 360
  }
  val hold = holdNow
  ```
  (부호는 `hold = -nearest` 관계에 맞춰 폰에서 확인. 핵심은 '눕히면 그대로, 바꿀 때는 넉넉히 넘어가야')
- 폰 확인: 음식 장면에서 폰을 식탁 위로 눕혀 1분 두기. 아이콘이 돌지 않아야 하고, 찍은 사진이 들기 전 방향 그대로 저장돼야 한다.

### B2 [P1] 가로로 들면 하늘 판단이 화면 '위 1/3'이 아니라 옆을 봄 (확인함)
- 위치: `camera/FrameAnalyzer.kt:84-98`, `statsFromBitmap` `:147-163`, `coach/Coach.kt:133`
- 문제: 활동이 세로 고정이라 `rotationDegrees` 로 돌린 좌표는 늘 세로 화면 기준이다. 폰을 가로로 들면 실제 하늘은 세로 화면의 왼쪽이나 오른쪽 1/3 에 있다. 그런데 `topMean`, `topClip` 은 세로 기준 위 1/3 만 본다. 풍경은 가로로 많이 찍으니 '하늘이 날아가요'(sky_clipped)가 가장 필요한 때에 안 맞는다.
- 고칠 방법: 위, 아래, 왼쪽, 오른쪽 1/3 네 칸을 다 모아 두고, 코치에서 든 방향으로 고른다.
  - `FrameStats` 에 `sideMean: FloatArray(4)`, `sideClip: FloatArray(4)` (0=위, 1=오른쪽, 2=아래, 3=왼쪽, 세로 화면 기준)를 더한다. `topMean`, `topClip` 은 지운다.
  - `Signals` 에서 `val sky = when (m.holdDeg) { 90 -> 3; 270 -> 1; 180 -> 2; else -> 0 }` 로 칸을 고른다(90 이 왼쪽인지 오른쪽인지는 `Motion.holdDeg` 정의대로 폰에서 확인).
  - 두 곳(`FrameAnalyzer`, `statsFromBitmap`)을 같이 고친다.

### B3 [P1] 용어 카드에서 바꾼 색(화이트밸런스, 켈빈)이 카드를 닫아도 남음 (확인함)
- 위치: `ui/CameraScreen.kt:821-824` (`closeTerm`)
- 근거: 닫을 때 `TryKind.ISO`, `TryKind.SHUTTER` 만 `clearManual()` 한다. `TryKind.WB` 카드에서 '전구'나 켈빈 막대를 만지면 사진 모드에서도 그 색이 계속 걸린다. 되돌리는 곳은 `resetPro()` 뿐인데, 이것은 프로 모드를 떠날 때만 부른다(`setMode`). 사용자는 왜 사진이 파란지 알 수 없다.
- 고칠 방법:
  ```kotlin
  val closeTerm = {
      if (mode != CaptureMode.PRO) when (t?.tryKind) {
          TryKind.ISO, TryKind.SHUTTER -> controller.clearManual()
          TryKind.WB -> { controller.setKelvin(null); controller.setWb(WbPreset.AUTO) }
          else -> Unit
      }
      openTerm = null
  }
  ```
  TermCard 의 WB 칸에도 "카드를 닫으면 자동으로 돌아가요." 한 줄을 ISO, 셔터 칸처럼 넣는다.

### B4 [P1] 앱을 내려도 센서와 루프가 계속 돎 (확인함)
- 위치: `ui/CameraScreen.kt:176-184`(`motion.start()` 를 `DisposableEffect(Unit)` 에서만), `:275-280`(250ms 코치 루프), `:309-318`(90ms 알갱이 루프)
- 문제: 홈으로 나가도 Activity 가 멈출 뿐 화면 구성은 남는다. 중력, 자이로 센서는 `SENSOR_DELAY_GAME`(약 50Hz)으로 계속 돌고, `delay` 로 도는 루프는 프레임 시계를 쓰지 않아서 백그라운드에서도 돈다. CameraX 는 lifecycle 로 꺼지지만 나머지는 아니다.
- 고칠 방법: lifecycle 을 따라 켜고 끈다.
  ```kotlin
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  DisposableEffect(lifecycle) {
      val obs = LifecycleEventObserver { _, e ->
          when (e) {
              Lifecycle.Event.ON_START -> motion.start()
              Lifecycle.Event.ON_STOP -> { motion.stop(); voice.cancel() }
              else -> Unit
          }
      }
      lifecycle.addObserver(obs)
      onDispose { lifecycle.removeObserver(obs); motion.stop(); controller.release(); shutterFx.release(); voice.release() }
  }
  ```
  코치 루프와 알갱이 루프는 `repeatOnLifecycle(Lifecycle.State.STARTED) { ... }` 안에서 돌린다(`lifecycle-runtime-ktx` 이미 있음). `Motion.start()` 를 두 번 불러도 겹치지 않게 시작 여부를 기억한다.

### B5 [P1] 기본 '사진' 모드에서 ISO, 셔터, 색 해 보기가 안 먹을 수 있음 (폰 확인)
- 위치: `camera/Modes.kt:10`(`PHOTO` 가 `ExtensionMode.AUTO`), `camera/CameraController.kt:474-500`(`applyCamera2`), `ui/TermCard.kt:125-160`
- 문제: 사진 모드는 삼성 확장(AUTO) 세션으로 묶인다. 확장 세션에서는 `Camera2CameraControl.setCaptureRequestOptions` 로 넣은 `CONTROL_AE_MODE_OFF`, `SENSOR_SENSITIVITY`, `CONTROL_AWB_MODE` 가 무시되는 기기가 많다(CameraX 확장은 요청 옵션을 거의 넘기지 않는다). 그러면 용어 카드의 "직접 해 보기"가 아무 변화 없이 막대만 움직인다. 세션 콜백도 안 붙어서(`Plan(callback=false)`로 떨어지면) ISO, 셔터 숫자가 '-'로 남는다.
- 확인: 사진 모드에서 ISO 카드 막대를 끝까지 밀어 화면이 밝아지는지. 기기 점검 화면에 "확장 모드에서 수동 값 먹음" 줄을 하나 더해 두면 좋다.
- 고칠 방법(안 먹으면): `BoundState.usingExtension` 이 true 일 때 TermCard 의 ISO, 셔터, WB 칸을 막대 대신 안내로 바꾼다. "사진 모드에서는 삼성 처리가 이 값을 정해요. 프로 모드에서 직접 해 볼 수 있어요." 와 [프로로 해 보기] 단추(누르면 `setMode(PRO)`, 카드를 닫으면 원래 모드로). `TryControls` 에 `canManual: Boolean` 을 더해 넘긴다.

### B6 [P1] 폰을 돌리면 프로 패널 탭이 ISO 로 돌아감 (확인함)
- 위치: `ui/ProPanel.kt:70` `var tab by remember { mutableStateOf(ProTab.ISO) }`. 부르는 자리가 세로 열린 화면, 세로 틀, 가로 돌린 칸 셋이라(`CameraScreen.kt` 의 `proPanel()` 호출) 돌릴 때마다 새로 만들어진다.
- 고칠 방법: 탭 상태를 CameraScreen 으로 올려 `rememberSaveable` 로 들고 `ProPanel(tab, onTab, ...)` 로 넘긴다. 같은 이유로 `tipArea` 안 AnimatedVisibility 도 돌릴 때 새로 들어온다(깜박임). 안내 카드 상태는 이미 위에 있으니 괜찮다.

### B7 [P1] 카메라나 마이크 권한을 두 번 거부하면 막힘 (확인함)
- 위치: `ui/CameraScreen.kt:134-152`, `ui/OnboardingScreen.kt:54-61, 93-96`, `ui/CameraScreen.kt:441-443`
- 문제: 두 번 거부하면 `ask.launch` 가 창 없이 바로 false 를 돌려준다. "카메라 허용하기"를 눌러도 아무 일이 없다. 설정 앱에서 켜고 돌아와도 `granted` 를 다시 읽지 않아 그대로 막혀 있다.
- 고칠 방법: 결과가 false 이고 `!activity.shouldShowRequestPermissionRationale(CAMERA)` 이면 단추를 "설정에서 허용하기"로 바꿔 `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`(package uri)를 연다. ON_RESUME 에서 `checkSelfPermission` 으로 `granted` 를 다시 읽는다. 마이크도 같은 방식(알림 대신 짧은 카드에 [설정 열기]).

### B8 [P2] 색 입혀 덮어쓰다 실패하면 원본이 지워질 수 있음 (확인함)
- 위치: `camera/PostProcess.kt:291`(`openOutputStream(target, "wt")`), `camera/CameraController.kt:576`
- 문제: 원본 자리에 바로 `"wt"`(비우고 쓰기)로 쓴다. `compress` 가 저장 공간 부족 같은 이유로 중간에 실패하면 원본은 이미 비었다. 그런데 알림은 "색을 입히지 못했어요. 원래 사진은 저장했어요"라고 한다. `keepOriginal` 일 때는 `insert` 로 만든 빈 항목이 갤러리에 남는다.
- 고칠 방법: 늘 새 항목에 `IS_PENDING=1` 로 먼저 쓰고, 다 쓰면 `IS_PENDING=0`. 덮어쓰기 모드면 그 뒤에 원본을 `delete` 한다. 실패하면 새 항목만 지운다. 이름은 원본 `DISPLAY_NAME` 을 그대로 쓴다.
  ```kotlin
  val values = ContentValues().apply { /* 이름, MIME, 경로 */ put(MediaStore.MediaColumns.IS_PENDING, 1) }
  val target = cr.insert(EXTERNAL_CONTENT_URI, values) ?: return null
  try {
      cr.openOutputStream(target, "w")!!.use { out.compress(JPEG, 95, it) || error("압축 실패") }
      // EXIF 옮기기
      cr.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
      if (!keepOriginal) cr.delete(uri, null, null)
  } catch (e: Exception) { cr.delete(target, null, null); throw e }
  ```
  `compress` 의 반환값(false)도 지금은 보지 않는다. 같이 본다.

### B9 [P2] 확장 모드에서 수동 ISO 를 정하면 셔터를 10ms 로 박음 (확인함)
- 위치: `camera/CameraController.kt:445, 453`
- 문제: 확장 모드에서는 `_info.exposureNs`, `iso` 가 null 일 수 있어 `10_000_000L`, `100` 으로 채운다. 어두운 곳이면 화면이 갑자기 깜깜해진다. B5 와 같이 처리한다(확장 모드에서는 수동 막대를 막기).

### B10 [P2] 모든 묶기 방법이 실패해도 화면에 알림이 없음 (확인함)
- 위치: `camera/CameraController.kt:280-342`
- 문제: plans 를 다 돌아도 실패하면 `prov.unbindAll()` 만 하고 끝난다. `camera` 는 null, 미리보기는 검은 화면, 셔터를 누르면 "카메라가 아직 준비 중이에요"가 뜬다. 다른 앱이 카메라를 잡고 있을 때 흔하다.
- 고칠 방법: `BoundState` 에 `error: String?` 을 두고 마지막 예외를 담는다. 화면은 미리보기 자리에 "카메라를 열지 못했어요. 다른 카메라 앱을 닫고 다시 열어 주세요"와 [다시 열기]를 띄운다. `catch (_: Exception)` 에 `Log.w` 도 남긴다(지금은 원인을 알 길이 없다).

### B11 [P2] 같은 알림을 이어서 띄우면 시간이 다시 시작되지 않음, 사라질 때 빈 알약 (확인함)
- 위치: `ui/CameraScreen.kt:296-301`(`LaunchedEffect(toast)`), 알림 그리는 곳 `:760-770`
- 문제: "저장했어요"를 2초 안에 두 번 띄우면 키가 같아 타이머가 다시 돌지 않고 두 번째가 일찍 사라진다. 사라지는 애니메이션 동안 `toast` 가 이미 null 이라 `Txt(toast ?: "")` 가 빈 알약이 된다.
- 고칠 방법: `data class Toast(val text: String, val at: Long = System.nanoTime())` 로 바꾸고, 그릴 때는 마지막 글을 기억해 둔다(`var lastToast by remember { mutableStateOf("") }; if (toast != null) lastToast = toast.text`).

### B12 [P2] 저장 중 표시(busy)가 두 장째에서 틀어짐 (확인함)
- 위치: `camera/CameraController.kt:567, 575`
- 문제: `_busy` 를 true/false 로만 둔다. 빨리 두 장 찍으면 첫 장이 끝날 때 false 가 되어 두 번째 처리 중인데 셔터 테두리가 돌아온다.
- 고칠 방법: `private val pending = AtomicInteger()` 로 세고 `_busy.value = pending.get() > 0`. 찍기 시작부터 저장 끝까지를 센다(U2 와 같이).

### B13 [P2] 카메라를 열자마자 '맞춤' 진동이 한 번 울림 (확인함)
- 위치: `ui/CameraScreen.kt:293-294`
- 근거: `good = pick.warning == null && stats != null`. 첫 stats 가 들어오는 순간 false 에서 true 가 되어 `shutterFx.good()` 이 울린다. 안내가 하나도 없을 때도 '맞춤'이 되어, 진동이 '구도가 맞았다'는 뜻을 잃는다.
- 고칠 방법: 처음 true 는 건너뛴다(`var armed by remember { mutableStateOf(false) }`). 그리고 직전에 경고가 있었다가 사라진 때만 울린다(`prevWarning != null && warning == null`).

### B14 [P2] 음성 인식기가 멈춘 뒤 다시 듣기 시작할 수 있음 (폰 확인)
- 위치: `voice/Voice.kt:246-252`
- 문제: 기기 안 인식기에서 `ERROR_CLIENT` 가 오면 기본 인식기로 다시 시작한다. 그런데 `ERROR_CLIENT` 는 사용자가 마이크를 다시 눌러 `stopListening()` 했을 때나 짧게 말했을 때도 온다. 그러면 사용자는 멈췄는데 다시 듣는 상태가 된다.
- 고칠 방법: `stop()` 을 부른 뒤에는 넘기지 않는다(`private var stopping = false`). 넘기는 오류는 `LANGUAGE_NOT_SUPPORTED`, `LANGUAGE_UNAVAILABLE` 둘로 줄인다.

### B15 [P2] "더 밝게"가 듣기 시작할 때의 밝기에서 계산함 (확인함)
- 위치: `ui/CameraScreen.kt:424`(`controller.setExposureEv(ev + 0.7f * c.dir)`), `:444-446`
- 문제: `voice.start { runVoice(it) }` 가 그때 구성의 `ev` 를 잡는다. 듣는 사이 밝기를 바꿨으면 그 전 값에서 더한다.
- 고칠 방법: 그 자리에서 읽는다. `val evNow = controller.exposureIndex.value * (controller.exposure.value?.step ?: 0f)`.

### B16 [P2] 뒤로 가기 흐름 (확인함)
- 위치: `MainActivity.kt:67-74`, `ui/OnboardingScreen.kt`
- 문제: 설정 → 용어 모음 → 뒤로 가면 설정이 아니라 카메라로 간다. 온보딩 2, 3쪽에서 뒤로 가면 앞쪽이 아니라 앱이 닫힌다. `route` 가 `remember` 라 글자 크기를 바꾸면(매니페스트 `configChanges` 에 `fontScale` 없음) 카메라로 돌아간다.
- 고칠 방법: `GLOSSARY` 에 어디서 왔는지(`glossaryFrom`)를 들고 다닌다. 온보딩에 `BackHandler(enabled = page > 0) { page -= 1 }`. `route` 는 `rememberSaveable`.

### B17 [P2] 온보딩 '건너뛰기'가 권한을 허용하면 건너뛰지 않음, 다시 보기에서 단추 글자 (확인함)
- 위치: `ui/OnboardingScreen.kt:54-58, 73-75, 125-129`
- 문제: 건너뛰기 → 권한 창 → 허용하면 콜백이 `page = 1` 로만 가서 장면 고르기에 남는다. 설정에서 '처음 안내 다시'로 들어오면 이미 허용했는데도 첫 단추가 "카메라 허용하기"다.
- 고칠 방법: `skipAfterGrant` 플래그. 첫 단추 글자는 `if (hasCamera()) "다음" else "카메라 허용하기"`.

### B18 [P3] 0.6배보다 넓은 기기에서 `lensFor` 가 예외 (확인함)
- 위치: `device/DeviceProfile.kt:33` `lenses.last { ... }`, 부르는 곳 `CameraScreen.kt` readouts
- 문제: 배율이 0.59 아래면 맞는 렌즈가 없어 `NoSuchElementException` 으로 죽는다. S25 Ultra 는 0.6 이 최소라 괜찮지만, 기기 점검 화면이 다른 기기를 전제로 한다.
- 고칠 방법: `lenses.lastOrNull { zoom + 0.01f >= it.zoom } ?: lenses.first()`. (이 브랜치에 고쳐 둠, 6절)

### B19 [P3] 시트 모양을 키 없이 remember (확인함)
- 위치: `ui/Components.kt:218` → `remember(side) { ... }`

### B20 [P3] 색감을 바꿔도 1:1 비율이 그대로 남음 (확인함)
- 위치: `ui/CameraScreen.kt:342-351`(`pickLook`)
- 문제: 정사각 필름을 고르면 비율을 1:1 로 바꾸는데, 다른 색감으로 바꾸거나 원래 색으로 돌려도 1:1 이 남는다. 왜 사진이 정사각인지 모른다.
- 고칠 방법: 색감 때문에 바꾼 경우만 기억(`ratioBeforeLook`)했다가, 1:1 이 아닌 색감이나 원래 색으로 바꾸면 돌린다. 바꿀 때 알림 "정사각 비율로 바꿨어요"도 띄운다.

### B21 [P3] 음성 "정사각형 SNS" 는 비율만 바뀌고 색감은 안 고름 (확인함)
- 위치: `voice/VoiceParser.kt:56-62`. 비율을 색감보다 먼저 먹어서, 별명에 '정사각형'이 든 `y2011` 은 말로 고를 수 없다.
- 고칠 방법: `y2011` 의 aliases 에 '정사각' 없는 말("2011년 SNS", "인스타 필터")을 더한다(`tools/make_looks.py`).

### B22 [P2] 음성: 한 글자 숫자 + "초"가 다른 말 안에서 타이머로 걸림 (확인함, 파이썬으로 같은 규칙을 돌려 봄)
- 위치: `voice/VoiceParser.kt:250-260` (`secWords` 의 "이", "오", "삼" 같은 한 글자 + "초")
- 예: "이 초점 맞춰" → `norm` 으로 "이초점맞춰" → 타이머 2초. "오 초밥 맛있겠다" → 타이머 5초. '초점'은 카메라 앱에서 흔한 말이다.
- 고칠 방법: `Regex("(삼|세|오|다섯|십|열|이|두)초(?!점|록|광|밥)")` 처럼 뒤 글자를 막거나, 한 글자 숫자는 "초 뒤", "초 후", "초타이머" 가 이어질 때만 받는다.

### B28 [P3] 음성: 자주 할 말 몇 가지를 못 알아듣거나 엉뚱하게 받음 (확인함, 같은 방법)
- "프로필 사진" → 프로 모드로 바뀜 ("프로" 가 들어 있어서). → `eatAny("프로모드", "수동모드", "프로")` 의 "프로" 를 "프로로", "프로처럼", "프로 모드" 정도로 좁힌다.
- "흑백 영화" → 1930 시대 흑백(y1930)을 고름. '영화'라고 했으니 영화 묶음(누벨바그 흑백)이 맞다. → 별명으로 찾을 때 `wantFilm` 이면 FILM 묶음 별명을 먼저 본다.
- "밤 사진", "야경" → 아무것도 안 함. → 야간 모드 말에 "야경", "밤사진", "밤에" 를 더한다.
- "필름 느낌", "영화처럼", "노란 느낌" → 아무것도 안 함. → "필름" 만 말하면 필름 묶음 대표(예: 포트라), "영화" 만 말하면 영화 묶음 대표, "노란" 은 따뜻하게에 더한다.
- 작업 세션은 이 줄들을 그대로 `VoiceParserTest`(JUnit, `feat/coach-ux` 에 junit 이 이미 있음)로 만든다. 지금 잘 되는 말도 함께 넣어 회귀를 막는다:

| 말 | 지금 결과 | 바라는 결과 |
|---|---|---|
| 1970년대 따뜻하게 | 1970년대 색감 + 따뜻하게 | 그대로 |
| 웨스 앤더슨 | f_wes | 그대로 |
| 두배 줌하고 3초 뒤 찍어 | 2배, 타이머 3초, 찍기 | 그대로 |
| 타이머 10초 / 십 초 타이머 | 타이머 10초 | 그대로 |
| 정사각형으로 | 비율 1:1 | 그대로 |
| 이 초점 맞춰 | 타이머 2초 | 아무것도 안 함 |
| 오 초밥 맛있겠다 | 타이머 5초 | 아무것도 안 함 |
| 프로필 사진 | 프로 모드 | 아무것도 안 함 |
| 흑백 영화 | y1930 | 영화 묶음 흑백 |
| 야경 | 없음 | 야간 모드 |

### B23 [P1] 기본 '사진' 모드에서 '밝기' 고치기 단추가 아무 일도 안 할 수 있음 (폰 확인)
- 위치: `camera/CameraController.kt:345-353`(`readCapabilities` 가 노출 보정을 못 하면 `_exposure = null`), `:402-405`(`setExposureEv` 가 그때 그냥 return), tips.json `sky_clipped`, `highlights_clipped`, `backlit`, `too_dark` 의 `밝기 ±` 단추
- 문제: 사진 모드는 삼성 확장(AUTO)이다. 확장 세션은 노출 보정을 안 주는 기기가 많다(`isExposureCompensationSupported == false`). 그러면 가장 자주 뜨는 안내('하늘이 날아가요')의 단추를 눌러도 아무 변화가 없고 알림도 없다. 사용자는 앱이 고장 났다고 느낀다.
- 확인: 사진 모드에서 하늘을 보고 '밝기 -0.7'을 눌러 화면이 어두워지는지, 위 숫자 줄 밝기 값이 바뀌는지.
- 고칠 방법: `onTipAction` 에서 `TipAction.Exposure` 인데 `controller.exposure.value == null` 이면 대신 할 일을 고른다. 하늘, 밝은 곳은 HDR 모드로(`setMode(HDR)` + 알림 "이 모드에서는 밝기를 못 바꿔서 HDR 모드로 바꿨어요"), 어두운 곳은 야간 모드로. TipCard 는 그때 단추 이름도 바꿔 보여 준다(`actionLabelFor(tip, canExposure)`). 확장 모드에서 노출 보정이 되는지는 기기 점검 화면에 한 줄로 보여 준다.

### B24 [P2] 고치기 단추를 눌러도 무엇이 바뀌었는지 알림이 없음 (확인함)
- 위치: `ui/CameraScreen.kt` `onTipAction`
- 문제: 배율, 모드는 화면에서 바로 보이지만 밝기는 숫자 줄 한 칸만 바뀐다. 안내가 2초(`minShowMs`) 동안 그대로 떠 있어서 눌렸는지 모른다.
- 고칠 방법: 누르면 알림 "밝기를 -0.7로 낮췄어요", "2배로 바꿨어요", "야간 모드로 바꿨어요". 그리고 `coach.snooze(tip.id)` 처럼 그 안내를 바로 내린다(같은 안내가 다시 필요하면 3번 연속 조건으로 다시 뜬다).

### B25 [P3] 타이머가 도는 중에 앱을 내리면 뒤에서 찍으려 함 (확인함)
- 위치: `ui/CameraScreen.kt` `shoot()` 의 `timerJob = scope.launch { ... takeNow() }`
- 문제: `rememberCoroutineScope` 는 화면이 안 보여도 살아 있다. 10초 타이머 중 홈으로 나가면 카메라는 닫혔는데 `takePhoto` 를 불러 "저장하지 못했어요"가 남거나, 돌아왔을 때 갑자기 찍힌다. 음성 "찍어"(700ms 뒤 `shoot`)도 같다.
- 고칠 방법: ON_STOP 에서 `timerJob?.cancel(); countdown = 0`. 지금 `DisposableEffect` 가 `timerJob` 선언보다 위에 있으니, 관찰자를 `timerJob` 선언 아래로 옮기거나 `timerJob` 선언을 위로 올린다.

### B26 [P3] RAW 를 켜도 삼성 처리 모드에서는 말없이 JPEG 만 (확인함)
- 위치: `camera/CameraController.kt:281-287`(확장 셀렉터가 RAW_JPEG 를 안 주면 JPEG), 설정 문구는 "삼성 처리 모드에서는 안 될 수 있어요"
- 고칠 방법: `cfg.raw && bound.format != OUTPUT_FORMAT_RAW_JPEG` 이면 모드를 바꿀 때 한 번 알림 "이 모드에서는 RAW를 같이 못 남겨요. 프로 모드에서 돼요". Ultra HDR 도 같은 방식.

### B27 [P2] 가로로 들고 찍으면 질감(새는 빛, 긁힘, 종이 결, 알갱이 크기)이 미리보기와 다르게 저장됨 (확인함)
- 위치: `camera/LookShader.kt` 셰이더의 `unit = size.y / 1000.0`, `q = xy / size`(새는 빛 `exp(-q.x * 6.0)`), 긁힘 `u.x` 세로줄, `camera/PostProcess.kt:252-264`(EXIF 방향대로 먼저 바로 세운 뒤 셰이더)
- 문제: 미리보기는 늘 세로 화면(높이가 긴 쪽)에 셰이더를 건다. 가로로 들고 찍은 사진은 바로 세우면 가로가 길어서 `size.y` 가 짧은 쪽이 된다.
  - 크기: 미리보기는 긴 쪽 = 1000 단위, 저장은 짧은 쪽 = 1000 단위라 알갱이, 먼지, 흐림이 약 1.33배 작게 저장된다.
  - 자리: 새는 빛은 미리보기에서 세로 화면 왼쪽(가로로 든 사람 눈에는 위나 아래)에서 들어오는데, 저장 사진에서는 가로 사진의 왼쪽에서 들어온다. 긁힘도 미리보기에서는 사람 눈에 가로줄, 저장에서는 세로줄이 된다.
  - 지시서 4-1 "숫자로 그리고 미리보기와 저장이 같다"가 가로에서 깨진다(지시서 10-20 확인 항목과 이어짐).
- 고칠 방법: 저장할 때 셰이더를 '미리보기와 같은 방향'에서 건다. `PostProcess.apply` 에 `holdDeg` 를 넘기고, EXIF 로 바로 세운 사진을 `holdDeg` 만큼 더 돌려 세로 화면 방향으로 만든 뒤 셰이더를 걸고, 다시 되돌린다(P4 처럼 RenderNode 안에서 `canvas.rotate` 로 하면 사본이 늘지 않는다). 영화 비율 자르기는 되돌린 뒤에. 또는 셰이더에 `uniform float rot` 를 더해 `u`, `q` 를 돌리는 방법도 있다(미리보기는 0, 저장은 holdDeg).

## 3. 최적화 (P)

### P1 [P1] 화면 맨 위에서 빠른 값을 읽어 CameraScreen 전체가 1초에 50번 넘게 다시 그려짐 (확인함)
- 위치: `ui/CameraScreen.kt:186-201`(`info`, `stats`, `m` 의 `collectAsState`). `Motion` 은 중력 이벤트마다(약 50Hz) 새 copy 를 내보내고(`Motion.kt:70`), `CameraController.captureCallback` 은 프레임마다(30Hz) 새 `CaptureInfo` 를 만든다(`:189`).
- 근거: 880줄 함수 본문, 그 안의 람다, `ProValues(...)`(일반 class 라 매번 다른 객체), `stops = ...filter{}`(매번 새 List), `Brush.verticalGradient(...)` 이 매번 다시 실행된다. 강한 건너뛰기 모드에서도 새 인스턴스라 `ZoomBar`, `ProPanel` 이 건너뛰지 못한다. 발열, 배터리, 셔터 반응에 바로 걸린다.
- 고칠 방법 (따로 커밋):
  1. 내보내는 쪽에서 줄인다. `Motion` 은 `tilt` 를 0.1도, `fromFlat`, `elev` 를 0.5도로 반올림하고 값이 바뀔 때만 내보낸다. `captureCallback` 은 `iso`, `exposureNs`, `focus` 가 바뀔 때만 새로 만든다(`if (new != _info.value)` 는 data class 라 이미 같으면 StateFlow 가 거른다. 다만 초점 디옵터가 매 프레임 조금씩 흔들리니 0.05 단위로 반올림).
  2. 읽는 쪽을 내린다. `landscape`, `quarter` 는 `holdDeg` 만 쓰니 `remember { motion.state.map { it.holdDeg }.distinctUntilChanged() }.collectAsState(0)`. `Guides` 에는 `motion.state` 자체(또는 `() -> MotionState`)를 넘겨 Canvas 안에서 읽는다. `Readouts` 에는 `controller.info` 를 넘겨 그 안에서 collect.
  3. 코치 루프는 `Inputs(controller.stats.value, controller.info.value, motion.state.value, ...)` 를 그 자리에서 읽고 `rememberUpdatedState` 를 뺀다.
  4. `val stops = remember(zoomRange) { ... }`, gradient Brush 는 `remember`. `ProValues` 는 `@Immutable data class`.

### P2 [P2] 확장 모드 밝기 재기가 메인 스레드에서 전체 해상도 비트맵을 뜸 (확인함)
- 위치: `camera/CameraController.kt:373-385`(`sampler`, 350ms 마다 `previewView?.bitmap`)
- 문제: 기본 '사진' 모드가 확장(AUTO)이라 분석이 안 붙는 기기에서는 이 길이 기본이 된다. `PreviewView.getBitmap()` 은 TextureView 전체 크기(약 1440x1920, 11MB)를 메인 스레드에서 복사한다. 그 뒤 `statsFromBitmap` 은 72x96 으로 줄여서만 쓴다.
- 고칠 방법: TextureView 에서 작게 바로 뜬다. `(previewView.getChildAt(0) as? TextureView)?.getBitmap(72, 96)` (COMPATIBLE 모드라 자식이 TextureView). 비트맵 하나를 만들어 두고 `getBitmap(reuse)` 로 다시 쓰면 할당도 없다. `statsFromBitmap` 의 `createScaledBitmap` 은 크기가 같으면 건너뛴다.

### P3 [P2] 색감 썸네일 41장마다 셰이더 컴파일과 렌더러를 새로 만듦 (확인함)
- 위치: `ui/CameraScreen.kt:575-588`, `camera/LookShader.kt:254-293`(`render()` 마다 `ImageReader`, `HardwareRenderer`, `RuntimeShader(SRC)` 새로)
- 문제: 160px 썸네일 41장에 셰이더 컴파일 41번. 폰을 돌리면(`quarter` 가 키) 처음부터 다시 하고 `thumbs.clear()` 때문에 견본이 잠깐 사라진다. 시트를 여는 순간 `previewView?.bitmap` 을 메인 스레드에서 뜬다(P2 와 같음).
- 고칠 방법: `LookShader.renderMany(src, looks): Sequence<Pair<String, Bitmap>>` 를 만들어 셰이더 하나, `ImageReader`(maxImages 2) 하나, `HardwareRenderer` 하나를 다시 쓰고 `setParams` 만 바꾼다. 썸네일은 돌리지 말고 원본 하나만 만들어 두고, 그릴 때 `graphicsLayer { rotationZ }` 로 돌린다(그러면 `quarter` 를 키에서 뺄 수 있다). `clear()` 대신 덮어쓴다.

### P4 [P3] 저장 색 입히기에서 큰 비트맵이 세 장까지 동시에 (확인함)
- 위치: `camera/PostProcess.kt:250-278`
- 문제: 디코드(ARGB 12MP 약 48MB) → 돌린 사본(48MB) → 셰이더 결과 사본(48MB)이 겹친다. 연사하면 메모리 부족 위험. `LookShader.render` 의 `hw`(하드웨어 비트맵)도 `recycle()` 하지 않는다.
- 고칠 방법: 돌리기를 셰이더 그리기에 합친다. `canvas.rotate()` + `translate` 로 `drawBitmap` 하고 RenderNode 크기를 돌린 크기로 잡으면 사본 한 장이 준다. `hw.recycle()` 추가.

### P5 [P3] 저장 사진이 몰래 1/4 크기로 줄 수 있음 (폰 확인)
- 위치: `camera/PostProcess.kt:203, 245`(`MAX_BYTES = 90MB`)
- 문제: `HIGHEST_AVAILABLE_STRATEGY` 로 50MP(8160x6120)가 나오면 ARGB 로 약 200MB 라서 `inSampleSize=2` 가 되어 색감 사진만 12.5MP 로 줄어 저장된다. 원본과 크기가 다른데 아무 알림이 없다.
- 확인: S25 Ultra 에서 색감 있는 사진의 해상도. 줄어든다면 지시서에 "색감 사진은 최대 약 2200만 화소"처럼 적고, 기기 점검 화면에 찍는 해상도를 보여 준다.

### P6 [P3] 섞은 화면의 흐림 영역이 최대 4개 (폰 확인)
- 위치: `ui/CameraScreen.kt:668, 692`, `ui/Glass.kt:197-203`(blur 24dp, noise 0.08)
- 고칠 방법: 위아래 띠는 16dp, noise 0. 발열 비교는 폰에서.

### P7 [P3] `FrameAnalyzer` 의 안쪽 고리에서 회전 계산을 매 점마다 (확인함)
- 위치: `camera/FrameAnalyzer.kt:85-106`
- 문제: 큰 문제는 아니지만 6Hz x 약 2만 점마다 `when(rot)` 과 나눗셈 둘. 주석은 "1080p 기준 약 13만 점"인데 ImageAnalysis 기본 크기는 640x480 이라 실제로는 약 2만 점이다.
- 고칠 방법: 화면 좌표 경계(1/3, 0.3~0.7, 0.15/0.85)를 센서 좌표로 미리 바꿔 두고 정수 비교만. 주석 고침. B2 를 고칠 때 같이.

### P8 [P2] 릴리스 빌드가 줄이기(R8) 없이 나감 (확인함)
- 위치: `app/build.gradle.kts:37` `isMinifyEnabled = false`, `proguard-rules.pro` 는 주석 한 줄
- 문제: Compose, CameraX, Haze 를 줄이지 않고 넣어서 APK 가 크고(Releases 의 v0.2.24 APK 가 21.2MB, v0.2.16 이 21.0MB. GitHub API 로 확인), 시작과 첫 그리기가 느리다. Compose 는 R8 이 있어야 제 속도가 난다. 이런 구성은 R8 을 켜면 보통 절반 아래로 준다(추정, 켜고 나서 잰다).
- 고칠 방법: `release { isMinifyEnabled = true; isShrinkResources = true }`. org.json, CameraX, Compose 는 자체 규칙이 있어 따로 넣을 것이 거의 없다. `feat/` 브랜치에서 서명 APK 를 받아 폰에서 모든 화면(색감 셰이더, 음성, 기기 점검)을 한 번씩 연다. 깨지면 `-keep` 을 그때 더한다. 크기 전후를 지시서 7절에 적는다.

### P9 [P3] 첫 실행이 느릴 수 있음: Baseline Profile 없음 (확인함)
- 문제: Compose 앱은 처음 몇 번 JIT 로 돌아 카메라 화면 첫 열기가 버벅인다.
- 고칠 방법: `implementation("androidx.profileinstaller:profileinstaller:1.4.1")` 만 넣어도 라이브러리(Compose, CameraX)가 들고 오는 프로필이 설치된다. 앱 전용 프로필은 나중에.

## 4. 윤문 (W)

이 절의 '지금 글'과 '바꿀 글'은 그대로 복사해서 쓴다. json 문장은 json 에서, 코드에 박힌 문장은 코드에서 고친다.

### W1 [P1] 온보딩이 용어 모음 자리를 틀리게 알려 줌 (확인함)
- 위치: `ui/OnboardingScreen.kt:118`
- 지금: "본 용어는 모아 둬요. 왼쪽 아래 단추예요."
- 근거: 용어 모음은 위 아이콘 줄 맨 오른쪽 책 아이콘이다(`CameraScreen.kt:502`). 왼쪽 아래는 색감 단추다.
- 바꿀 글: "본 용어는 모아 둬요. 오른쪽 위 책 단추예요." (이 브랜치에 고쳐 둠, 6절)

### W2 [P2] 수평 안내의 "가운데 선이 초록"이 그림과 다름 (확인함)
- 위치: tips.json `tilted`, `obj_tilted`, terms.json `horizon.when`, 그림 `ui/CameraParts.kt:343-349`
- 근거: 가운데 짧은 선은 늘 흰색이고 색이 바뀌는 것은 양옆 긴 선이다.
- 고칠 방법: 그림을 고치는 쪽을 권한다(가운데 선도 `color` 로). 문구를 고친다면: tilted "수평이 기울었어요. 양옆 선이 가운데 선과 한 줄이 되어 초록으로 바뀔 때까지 폰을 살짝 돌려 보세요."

### W3 [P2] '꽉'이 두 뜻 (확인함)
- 위치: `data/Settings.kt`(`Ratio.FULL` 이름 "꽉"), terms.json `aspect.oneLine` "9:16은 세로 꽉"
- 바꿀 글: 비율 이름 "꽉" → "전체". aspect.oneLine 은 "3:4는 폰 기본, 1:1은 정사각형, 9:16은 세로로 긴 화면, 전체는 폰 화면 그대로, 2.39:1은 영화관 화면이에요."
- 음성 별명 "꽉채워", "화면꽉" 은 그대로 둔다.

### W4 [P2] "주는지", "안 줘요" 같은 말 (확인함)
- `ui/DeviceCheckScreen.kt:48` "이 폰의 카메라가 이 앱에 주는 것이에요. 안 되는 것은 기본 처리로 대신 찍어요." → "이 폰 카메라에서 이 앱이 쓸 수 있는 기능이에요. 안 되는 것은 기본 처리로 대신 찍어요."
- `ui/DeviceCheckScreen.kt:67` "안 줘요, 기본 처리로 찍어요" → "안 돼요. 기본 처리로 찍어요"
- `ui/SettingsScreen.kt:192` "이 폰이 야간, 인물, HDR 처리와 RAW, 켈빈을 주는지 봐요." → "이 폰에서 야간, 인물, HDR 처리와 RAW, 켈빈을 쓸 수 있는지 봐요."
- `ui/ProPanel.kt:160` "켈빈 숫자로 정하는 건 이 폰이 아직 안 줘요. 위 프리셋으로 골라요." → "이 폰은 켈빈 숫자로 정할 수 없어요. 위에서 비슷한 빛을 골라요."
- `ui/CameraScreen.kt:268` "이 폰이 " + label + " 처리를 주지 않아서 기본 처리로 찍어요" → "이 폰에서는 " + label + " 처리를 쓸 수 없어서 기본 처리로 찍어요"

### W5 [P2] 음성 인식 실패 알림의 조사 (확인함)
- 위치: `ui/CameraScreen.kt:411` `"\"" + candidates.first() + "\" 는 아직 못 알아들어요"`
- 문제: "는" 앞 빈칸, 받침 있는 말에도 늘 "는".
- 바꿀 글: `"아직 모르는 말이에요: \"" + candidates.first() + "\""` (이 브랜치에 고쳐 둠, 6절)

### W6 [P2] 해요체가 아니거나 끊긴 글 (확인함)
- `ui/SettingsScreen.kt:107` "…맞춰졌을 때도 가볍게 한 번." → "찍을 때 손에 톡 하고 울려요. 구도가 맞았을 때도 가볍게 한 번 울려요."
- `ui/CameraScreen.kt:492, 496` 알림 "플래시 끔", "타이머 끔" → 켜고 끔을 문장으로: "플래시를 껐어요", "플래시 자동이에요", "플래시를 켰어요" / "타이머를 껐어요", "타이머 3초예요". (`Flash.label` 을 그대로 쓰지 말고 `when` 으로)
- `ui/ProPanel.kt:174` "ISO, 셔터를 직접 정해 두면 밝기는 안 먹어요." → "ISO나 셔터를 직접 정하면 밝기 막대는 바뀌지 않아요."
- `ui/TermCard.kt:141` "셔터는 지금 값에 붙잡아 둬요. 카드를 닫으면 자동으로 돌아가요." → "셔터는 지금 값으로 고정해요. 카드를 닫으면 다시 자동이 돼요." (`:160` ISO 쪽도 같게)

### W7 [P2] 음성이 '인터넷을 쓰지 않는다'는 말이 기본 인식기에서는 맞지 않을 수 있음 (확인함)
- 위치: `ui/SettingsScreen.kt:186` "폰의 음성 인식을 빌려 써요. 이 앱은 인터넷을 쓰지 않아요.", `voice/Voice.kt` 의 기본 인식기로 넘기기
- 문제: 기기 안 인식기에 한국어가 없으면 폰 기본 인식기(삼성, 구글)로 넘긴다. 그쪽은 소리를 서버로 보낼 수 있다. 앱 자체는 인터넷 권한이 없으니 앞 문장은 맞지만, 읽는 사람은 "내 목소리가 밖으로 안 나간다"로 받아들인다.
- 바꿀 글: "기기 안 음성 인식을 먼저 써요. 한국어 팩이 없으면 폰의 기본 음성 인식(삼성, 구글)을 빌리는데, 그쪽은 인터넷을 쓸 수 있어요. 이 앱은 인터넷을 쓰지 않아요."
- 더 하면 좋은 것: 기본 인식기로 넘어갈 때 처음 한 번 알림 "기기 안 한국어 음성 팩이 없어서 폰 기본 음성 인식으로 들어요".

### W8 [P2] 색온도 카드의 '빛의 K'와 '카메라에 넣는 K'가 반대로 읽힘 (확인함)
- 위치: terms.json `kelvin`, `ui/TermCard.kt:179` "푸르게 (낮은 K)", "노랗게 (높은 K)"
- 바꿀 글: kelvin.oneLine 끝에 "카메라에 넣는 숫자는 '지금 빛이 이 색이다'라는 뜻이라서, 낮게 넣으면 노란빛을 지우려고 사진이 파래져요."를 더한다.

### W9 [P2] `angle` 용어 카드가 음식 이야기만 함 (확인함)
- 위치: terms.json `angle` (인물, 전신, 오브제 안내에서도 열림)
- 바꿀 글: plain "어느 높이에서 찍을지", oneLine "카메라를 어디서 대상에 겨누는지예요. 위에서 내려다보면 작고 귀엽게, 눈높이면 자연스럽게, 아래에서 올려다보면 크고 길게 보여요.", when "음식은 바로 위나 45도, 사람은 눈높이, 전신은 허리 높이에서 살짝 위로."

### W10 [P2] '새 용어' 표시가 이름에 붙어 하나로 읽힘 (확인함)
- 위치: `ui/CameraParts.kt:434` `term.name + " 새 용어"` → 화면 "노출 보정 새 용어"
- 고칠 방법: "새" 를 Primary 바탕 작은 알약으로 따로 그린다. 글로 두려면 "새 용어: 노출 보정".

### W11 [P2] 색감 단추가 연도만 보여 겹침 (확인함)
- 위치: `ui/CameraScreen.kt:866` `look.year.toString()`
- 근거: 1998(y1998, s_superia), 2004(s_pro400h, s_eterna), 2014(s_cchrome, f_wes), 2022(라이카 둘)가 겹친다.
- 고칠 방법: looks.json 에 `short`("포트라", "슈퍼리아", "웨스 앤더슨")를 더하고(`tools/make_looks.py`) `look.short.ifBlank { look.year.toString() }`.

### W12 [P3] 사실과 다른 문구 (확인함)
- `ui/CameraParts.kt:695` "갤럭시 기본 카메라의 처리를 그대로 써요." → "갤럭시 기본 카메라의 처리를 빌려 써요." (지시서 8절: 여러 장 합성을 다 못 씀)
- `ui/CameraParts.kt:696` "1839년 은판부터" (목록 첫 항목은 1550 옵스큐라) → "옛 은판 사진부터 영화 색까지"
- `ui/SettingsScreen.kt:194` "장면 고르기부터 다시 시작해요." (실제로는 첫 소개 화면부터) → "첫 소개부터 다시 보고, 카메라 말풍선도 다시 떠요."
- `ui/LooksSheet.kt:81` "그 해, 그 영화의 색과…" (필름 묶음이 빠짐) → "그 시대, 그 필름, 그 영화의 색과 질감(알갱이, 먼지, 종이 결)을 흉내 내요. 보이는 그대로 저장돼요."
- `data/Looks.kt:10` 묶음 이름 "필름" 에 라이카 M9, 모노크롬 같은 디지털 색이 들어 있음 → "필름과 카메라"
- `ui/LooksSheet.kt:240-241` "따뜻하게 35" (단위 없음) → "따뜻하게 35%"

### W13 [P3] 띄어쓰기와 작은 다듬기 (확인함)
- `ui/SettingsScreen.kt:161` "RAW 도 저장" → "RAW도 저장"
- `ui/SettingsScreen.kt:168` "색감 입힐 때 원본도" → "색감을 입힐 때 원본도 저장"
- tips.json `dark_noisy` "폰을 어디에 기대 보세요" → "폰을 어딘가에 기대 보세요"
- tips.json `idle_food` "창가 자연광이 가장 맛있어 보여요." → "창가 자연광에서 찍으면 음식이 가장 맛있어 보여요."
- tips.json `fb_too_up` "조금만 내려 주세요" → "렌즈를 조금만 아래로 숙여 주세요"
- tips.json `idle_landscape3`, terms.json `golden_hour.plain` "해 뜬 뒤, 해 지기 전 한 시간" → "해 뜬 뒤 한 시간, 해 지기 전 한 시간"
- tips.json 고치기 단추 이름을 "~로"로 맞춤: "인물 모드" → "인물 모드로", "야간으로" → "야간 모드로", "HDR로" → "HDR 모드로"

### W14 [P3] 코드에 박힌 안내 문장 (CLAUDE.md "문장은 json 에서" 와 어긋남) (확인함)
- 위치: CameraHints 네 문장(`ui/CameraParts.kt:692-697`), 온보딩 장면 설명(`ui/OnboardingScreen.kt:170-177`), 설정 설명(`ui/SettingsScreen.kt:106-110`), 알림 문장들
- 고칠 방법: 최소한 CameraHints 와 온보딩 장면 설명은 `assets/coach/ui.json`(새 파일)으로 옮긴다. 알림은 그대로 둬도 된다.

### W15 [P3] 모드 설명(`CaptureMode.desc`)을 화면 어디서도 안 씀 (확인함)
- 위치: `camera/Modes.kt:10-15`. `ui/` 에서 `.desc` 를 쓰는 곳이 없다.
- 고칠 방법: 모드를 바꿀 때 알림 `next.label + ": " + next.desc`. 길면 모드 줄 위 한 줄 자막으로 2초.

### W16 [P3] 주석 다듬기 (확인함)
- `data/Prefs.kt:45-46` 주석 두 개가 붙어 있고 위 것("셔터 소리 크기")은 아래 `labelStyle` 이 아니라 `soundLevel` 설명이다. `:103-104` 도 같다("색감 세기"가 `lookTexture` 위에 있음). 각 속성 바로 위로 옮긴다.
- `camera/FrameAnalyzer.kt:28` "1080p 기준 한 번에 약 13만 점" → "분석 판 기본 640x480 에서 약 2만 점" (P7).

### W17 [P3] main `67f1271` 에 새로 들어온 문장 다듬기 (확인함)
- tips.json `framing.LEFT[1]` "주인공은 왼쪽에 두고 오른쪽으로 배경을 넓게 담아요." → "주인공을 왼쪽에 두고 오른쪽에 배경을 넓게 담아요." (RIGHT 와 조사, 짜임을 맞춤)
- terms.json 색감 비교 `when` "색감에서 원하는 느낌을 고른 뒤 전후 비교를 눌러 원본과 비교해 보세요." → "색감에서 원하는 느낌을 고른 뒤 '전후 비교'를 눌러 원본과 나란히 보세요." ('비교' 두 번)
- terms.json `distortion.lesson[0]` 은 틀린 답(가까이)을 골랐을 때 나오는데 맞았는지 틀렸는지 말이 없다. 앞에 "이쪽은 가까이서 찍었어요." 를 붙이면 `lesson[1]` 의 "맞아요." 와 짝이 맞는다.

## 5. 사용성 (U)

### U1 [P1] 모든 단추가 TalkBack 으로 쓸 수 없음 (확인함)
- 위치: `ui/Components.kt:57-77`(`press` 가 `detectTapGestures` 만), `ui/Icons.kt:108`(`contentDescription = null` 고정), `IconBtn`(`ui/CameraParts.kt:102`)에 설명 자리 없음
- 근거: 코드 전체에서 `semantics`, `Role.` 을 쓰는 곳이 0건. 아이콘만 있는 설정, 플래시, 타이머, 용어 모음, 마이크, 셔터는 초점도 잡히지 않는다. 장면, 모드 칩은 고른 상태를, 설정 토글은 켬과 끔을 알리지 않는다.
- 고칠 방법:
  ```kotlin
  @Composable
  fun Modifier.press(label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier {
      val src = remember { MutableInteractionSource() }
      val pressed by src.collectIsPressedAsState()
      val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f))
      return graphicsLayer { scaleX = s; scaleY = s }
          .clickable(src, indication = null, role = role, onClickLabel = label, onClick = onClick)
          .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
  }
  ```
  - `IconBtn` 에 `label: String`("설정", "플래시 자동", "타이머 3초", "용어 모음", "말로 바꾸기"), 셔터는 "찍기" 또는 "타이머 멈추기".
  - `FloatChoice`, `Chip` 은 `Modifier.selectable(on, role = Role.Tab)`, 설정 토글은 `toggleable(on, role = Role.Switch)`, 고르기 줄은 `selectable(role = Role.RadioButton)`.
  - `ValueSlider` 는 `semantics { progressBarRangeInfo = ...; setProgress { ... } }` (U6).
  - `clickable` 로 바꾸면 P1 의 매 프레임 modifier 재생성도 준다.

### U2 [P1] 야간, HDR 로 찍는 1~3초 동안 화면에 아무 표시가 없음 (확인함)
- 위치: `ui/CameraScreen.kt:372-384`(`takeNow`), `camera/CameraController.kt:558-567`
- 근거: `busy` 는 저장 뒤 색 입히기에서만 켜진다. 셔터를 누르고 저장될 때까지는 진동이나 소리뿐이고, '없음'을 고르면 그것도 없다. 모드 설명은 "찍는 동안 1~3초 멈춰 주세요"(`Modes.kt:11`)라고 하면서 화면은 알려 주지 않는다. 그래서 폰을 움직여 흔들리거나 셔터를 또 누른다.
- 고칠 방법: `capturing` 상태(B12 의 카운터)를 `takePhoto` 시작에서 올리고 `onImageSaved`/`onError` 에서 내린다. 그동안 미리보기에 짧은 검은빛(100ms), 확장 모드면 가운데에 "움직이지 말고 잠깐만요"를 띄우고 셔터 테두리를 도는 진행 표시로 바꾼다. 셔터 소리(`shutterFx.shot`)도 누를 때가 아니라 `OnImageSavedCallback.onCaptureStarted()`(CameraX 1.4+)에서 내면 실제 찍히는 순간과 맞는다. 확장 모드는 `onCaptureProcessProgressed(progress)` 로 진행률을 받아 셔터 테두리에 그릴 수 있다(기기가 주면).

### U3 [P1] 아래 시트와 온보딩이 넘쳐도 스크롤되지 않음 (확인함, 잘리는 정도는 폰 확인)
- 위치: `ui/Components.kt:219-229`(세로 시트에 `verticalScroll` 없음, 옆 시트에만 있음), `ui/OnboardingScreen.kt:79-122`
- 근거: 온보딩 2쪽은 장면 6개(각 약 93dp)와 제목, 설명이 약 676dp 인데, 411x891dp 화면에서 고정 높이를 빼면 약 667dp 가 남는다. 기본 글자 크기에서도 '오브제'가 걸리고, 글자를 키우면 확실히 잘린다. 직접 해 보기가 있는 용어 카드도 글자를 키우면 막대가 밀려 잘린다.
- 고칠 방법: 세로 시트에 `.heightIn(max = screenH * 0.85f).verticalScroll(rememberScrollState())`. 안에 LazyColumn 이 있는 색감 시트는 `scrollable = false` 인자로 뺀다. 온보딩 각 쪽 Column 에 `verticalScroll`.

### U4 [P2] 누르는 자리가 48dp 보다 작음 (확인함)
- InfoDot 24dp(`Components.kt:168`), 숫자 줄 약 34dp(`CameraParts.kt:154`), Chip 36dp(`Components.kt:155`), LinkButton 40dp(`:140`), 배율 칩 36dp(`CameraParts.kt:608`), 안내 카드 닫기 40dp(`:407`), 고치기 단추 36~40dp(`:405, :442`), ValueSlider 40dp(`TermCard.kt:208`), IconBtn 44dp(`CameraParts.kt:110`)
- 고칠 방법: 보이는 크기는 두고 누르는 영역만 넓힌다. `Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)` 를 `press` 앞에, 안쪽은 `wrapContentSize()`. 카메라는 한 손으로 쓰니 셔터 주변(배율 칩)이 특히 중요하다.

### U5 [P2] 상자 없는 글자의 그림자가 px 단위라 거의 안 보임 (확인함, 읽히는 정도는 폰 확인)
- 위치: `ui/Tokens.kt:152` `Shadow(alpha = 0.3f, offset = Offset(0f, 0.5f), blurRadius = 3f)` (px 라 S25U 에서 약 1dp), `ui/CameraParts.kt:94` halo alpha 0.12, 이름표와 프로 양끝 글이 `Ink.TextSoft`(#9AA1AD)
- 근거: 지시서 10절 13, 17번이 이것을 보라는 항목이다. 회색 글자에 흰 벽이면 대비 약 2:1.
- 고칠 방법: `floating()` 을 Density 를 받게 바꿔 `blurRadius = 4.dp.toPx()`, alpha 0.45. 카메라 위 글은 `TextSoft` 대신 `Ink.Text.copy(alpha = 0.85f)`, halo 0.2.

### U6 [P2] 막대가 세로 끌기까지 먹음 (확인함)
- 위치: `ui/TermCard.kt:209-214` `detectDragGestures`(방향 구분 없음)
- 문제: 색감 목록(LazyColumn)과 가로 옆 시트(verticalScroll) 안에 있어서, 막대 위에서 목록을 내리려 하면 값이 바뀐다.
- 고칠 방법: `detectHorizontalDragGestures` + 누른 자리로 바로 가는 `detectTapGestures`. TalkBack 용 `setProgress`.

### U7 [P2] 찍은 사진을 바로 볼 길이 없음 (확인함)
- 위치: `ui/CameraScreen.kt:381`(알림만). 코드에 `ACTION_VIEW` 0건, 셔터 옆 썸네일 없음.
- 근거: 지시서 10-7(미리보기 색과 저장 색이 같은지)을 보려면 갤러리 앱을 따로 열어야 한다. 카메라 앱의 기본 기대이기도 하다.
- 고칠 방법: `onSaved(uri)` 의 uri 를 상태로 들고, 마이크 쪽에 40dp 원형 썸네일(`contentResolver.loadThumbnail(uri, Size(160,160), null)` 을 IO 에서). 누르면 `Intent(ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(FLAG_GRANT_READ_URI_PERMISSION)`. 모양 규칙상 마이크를 썸네일 위나 아래로 붙이거나, 마이크를 위 아이콘 줄로 옮긴다(사용자에게 묻기).

### U8 [P2] 알림이 화면 한가운데 동그란 알약 (확인함)
- 위치: `ui/CameraScreen.kt:762-768`(`Alignment.Center`, `CircleShape`)
- 문제: 찍을 대상을 가린다. 두 줄 알림("이 폰에서는 야간 처리를…")은 동그란 모서리가 글자를 깎는다.
- 고칠 방법: 위 아이콘 줄 바로 아래(`TopCenter` + 위 칸 높이), 모양은 `SquircleShape(Radii.Chip)`.

### U9 [P2] 숨은 조작을 알려 주지 않음 (확인함)
- 배율 칩 줄을 옆으로 끌면 눈금자, 미리보기 핀치, 누르면 초점과 밝기, 숫자를 누르면 용어 카드. 첫 실행 말풍선(`CameraParts.kt:692-697`)에 없다. 숫자에는 누를 수 있다는 표시도 없다.
- 고칠 방법: 말풍선 2번에 "배율 숫자를 옆으로 끌면 0.1배씩 바뀌어요." 숫자 줄은 처음 세 번 켤 때만 옅은 밑줄. 모드를 바꿀 때 알림(W15).

### U10 [P2] 용어 모음의 안 본 용어가 너무 흐림 (확인함)
- 위치: `ui/GlossaryScreen.kt:57` `.dim(!got)`(alpha 0.4) 위에 `TextSoft` → 대비 약 2:1
- 고칠 방법: 줄 전체를 흐리게 하지 말고 제목 `Ink.TextSoft`, 설명 `Ink.TextFaint`, 점 `Ink.Line` 으로만 구분.

### U11 [P3] 일관성 (확인함)
- 뒤로 단추: 용어 모음은 `LinkButton("카메라로")`(`GlossaryScreen.kt:41`), 설정과 기기 점검은 `BackRow`. 용어 모음도 `BackRow`.
- 셔터 범위: 용어 카드 해 보기는 1/4000~1/4초(`TermCard.kt:149-150`), 프로 패널은 1/8000~1초(`ProPanel.kt:125-126`). 상수 하나로.
- 용어 모음 아이콘 배지(`CameraScreen.kt:502`, `learned.size`)가 처음에 "0" 으로 보이고 무엇을 세는지 모름. 0이면 숨긴다.

### U12 [P3] 디자인 규칙 어긋남 (확인함)
- 색: Tokens 밖 `Color.White`, `Color.Black` 직접 사용 22곳(셔터 바탕 `CameraParts.kt:522`, 시트 뒤 `Components.kt:202`, 위아래 띠 `CameraScreen.kt:669, 693`, 고른 칸 동그라미 `CameraParts.kt:238`, 고른 색감 줄 `LooksSheet.kt:139` 등) → `Ink.Scrim`, `Ink.BandTop`, `Ink.BandBottom`, `Ink.Shutter`, `Ink.SelectedHalo` 토큰.
- 간격: 4dp 단위가 아닌 값 6dp(16곳), 10dp(15곳), 14dp(4곳), 5, 9, 18, 22dp. 예 `CameraParts.kt:396, 416` 10dp, `Components.kt:155` 14dp → 8, 12, 16.
- 찾는 명령: `grep -rn "Color\.\(White\|Black\)" app/src/main/java/com/personal/photocoach/ui | grep -v Tokens.kt`, `grep -rnE "\b(5|6|9|10|14|18|22)\.dp" app/src/main/java/com/personal/photocoach/ui`

## 6. 이미 고친 것 (이 브랜치)

아래는 이 브랜치에 코드로 넣었다. 아직 Actions 컴파일 기록이 없으면 그렇게 적는다. 작업 세션은 cherry-pick 하거나 같은 내용을 다시 넣는다.

커밋 `efd7460` 부터 이 브랜치 끝까지. 컴파일은 커밋마다 Actions(workflow_dispatch, Duet-feedback)로 확인한다: run 17 `efd7460`, 18 `a4722a8`, 19 `b1d04f6` 통과(2026-12-20). 폰 확인은 아직 안 했다. 이 run 들이 빌드 번호를 썼으니 main 의 다음 APK 번호는 그만큼 뛴다(덮어 설치에는 문제없음).

| ID | 고친 것 | 파일 |
|---|---|---|
| B1 | 눕히면(바닥에서 25도 안) 든 방향과 기울기를 그대로 둔다. 방향은 지금 방향에서 55도 넘게 돌려야 바뀐다 | `sensors/Motion.kt` |
| P1 일부 | 기울기 0.1도, 바닥 각도와 렌즈 각도 0.5도로 반올림해서 내보낸다(같은 값이면 StateFlow 가 거름). 화면 쪽 읽기 내리기는 아직 | `sensors/Motion.kt` |
| B4 일부 | 센서를 ON_START 에 켜고 ON_STOP 에 끈다. ON_STOP 에서 음성 듣기도 멈춘다. 250ms 안내 루프는 `repeatOnLifecycle(STARTED)` 안에서. 알갱이 90ms 루프는 아직 | `ui/CameraScreen.kt`, `sensors/Motion.kt`(start 두 번 막기) |
| B3 | 용어 카드를 닫을 때 WB 해 보기도 자동(켈빈 null, WB AUTO)으로 돌린다. TermCard 문구 한 줄은 아직 | `ui/CameraScreen.kt` |
| B11 일부 | 알림이 사라지는 동안 마지막 글을 보여 준다(빈 알약 없음). 같은 글 두 번은 아직 | `ui/CameraScreen.kt` |
| B13 | '맞춤' 진동은 고쳐 볼 것이 한 번이라도 떴던 뒤에만 | `ui/CameraScreen.kt` |
| P2 | 확장 모드 밝기 재기를 TextureView 에서 72x96 으로 바로 뜬다. 안 되면 예전처럼 | `camera/CameraController.kt` |
| B18 | `lensFor` 가 `lastOrNull ?: lenses.first()` | `device/DeviceProfile.kt` |
| B19 | 시트 모양 `remember(side)` | `ui/Components.kt` |
| W1, W4, W5, W6, W12(일부), W13 | 문구. 플래시, 타이머 알림도 문장으로. 묶음 이름 '필름과 카메라'(탭 폭 확인 필요), 따뜻하게 %는 아직 | 여러 곳, `tips.json`, `terms.json` |
| B2 | 하늘 판단을 든 방향의 위 1/3 로. `FrameStats` 에 오른쪽, 아래, 왼쪽 1/3 을 더하고 `sky(holdDeg)` 로 고른다(FrameAnalyzer, statsFromBitmap 둘 다). 90 = 왼쪽, 270 = 오른쪽은 B1 의 holdDeg 정의대로이고 폰 확인 필요 | `camera/FrameAnalyzer.kt`, `coach/Coach.kt` |
| B8 | 색 입힌 JPEG 을 메모리에 다 만든 뒤 원본 자리에 쓴다. `compress` 실패나 쓰기 실패면 원본을 건드리지 않고(원본 남기기면 빈 새 항목을 지우고) 실패로 돌린다. IS_PENDING 방식은 아직 | `camera/PostProcess.kt` |
| B6 | 프로 패널 탭을 CameraScreen 이 `rememberSaveable` 로 들고 넘긴다(`ProPanel(tab, onTab)`, `ProTab` internal) | `ui/ProPanel.kt`, `ui/CameraScreen.kt` |
| B25 | ON_STOP 에서 타이머를 멈춘다. 음성 "찍어"의 700ms 뒤 찍기는 아직 | `ui/CameraScreen.kt` |
| U1 일부 | `press(label, onClick)` 를 더해 모든 누름 단추에 TalkBack 의미(단추, 누르기)를 붙였다. 글자 있는 단추는 안의 글자를 읽고, 아이콘 단추(설정, 플래시, 타이머, 비율, 용어 모음, 마이크, 셔터)는 이름을 준다. 장면, 모드 칩은 `selected`. 설정 토글의 켬과 끔, 막대 조절, 48dp 넓히기는 아직 | `ui/Components.kt`, `ui/CameraParts.kt`, `ui/CameraScreen.kt` |
| U3 일부, B16 일부 | 온보딩 각 쪽에 세로 스크롤, 2, 3쪽에서 뒤로 가면 앞쪽으로. 아래 시트 스크롤은 아직(색감 시트 안 LazyColumn 과 겹쳐 따로 봐야 함) | `ui/OnboardingScreen.kt` |
| B24, B23 일부 | 고치기 단추를 누르면 바꾼 것을 알림으로. 밝기를 못 바꾸는 모드면 "이 모드에서는 밝기를 바꿀 수 없어요" (HDR, 야간으로 대신 바꾸기는 아직) | `ui/CameraScreen.kt` |


## R. `feat/coach-ux` 검토 (작업 세션 변경을 읽고 남김)

기준: `feat/coach-ux` `7746b02` (Actions run 23 통과). 코드를 읽고 적은 것이고 폰 확인은 아니다.

### R1 [P3] 저장 중에 셔터를 누르면 아무 반응이 없음 (main 에서는 상태 줄이 떠서 낮춤)
- 위치: `ui/CameraScreen.kt` `takeNow()` 와 `shoot()` 의 `if (controller.busy.value) return`
- 문제: 색감 사진은 저장에 1~2초 걸린다. 그동안 셔터를 누르면 소리도 알림도 없이 무시된다. 사용자는 셔터가 고장 났다고 느끼거나 여러 번 누른다.
- 고칠 방법: 무시하지 말고 알림 한 줄 "앞 사진을 저장하고 있어요". 셔터 테두리가 이미 busy 색이면 그것과 짝이 맞는다.

### R2 [P3] 배율 안내 단추가 최소 배율과 딱 맞지 않으면 사라질 수 있음
- 위치: `ui/CameraScreen.kt` `available()` 의 `action.ratio in zoomRange`
- 문제: 기기가 최소 배율을 0.6 이 아니라 0.6000001 이나 0.61 로 주면 '0.6배로' 단추가 빠진다(칩 줄은 `±0.01` 여유를 둔다: `stops` 계산).
- 고칠 방법: `action.ratio >= zoomRange.start - 0.01f && action.ratio <= zoomRange.endInclusive + 0.01f`, 적용은 `coerceIn` 그대로.

### R3 [P2] 화면 맨 위 `info`, `stats` 구독은 그대로 (P1 남은 부분)
- 위치: `ui/CameraScreen.kt` `val info by controller.info.collectAsState()`, `val stats by ...`
- 근거: 센서는 `derivedStateOf { holdDeg }` 로 내렸지만, `info` 는 프레임마다(30Hz) 새 값이 와서 CameraScreen 전체가 여전히 다시 그려진다. `captureCallback` 에서 값이 바뀔 때만 내보내기(ISO, 셔터 그대로면 같은 객체), 초점 디옵터 반올림, `Readouts` 안에서 collect 하기가 남았다.

### R4 [P3] 문서 두 곳이 같은 일을 적음
- `docs/coach-ux.md`(작업 기록)와 이 문서의 6절(이미 고친 것)이 겹친다. 작업 세션이 이 문서의 항목을 고치면 항목 제목 끝에 `(feat/coach-ux 에서 고침)` 을 붙이거나, `coach-ux.md` 에 ID(B1, U1...)를 같이 적어 주면 다음 검토에서 다시 보지 않는다.

### R5 [P3] 색감을 누를 때마다 목록이 그 줄을 맨 위로 '툭' 옮김
- 위치: `ui/LooksSheet.kt` `LaunchedEffect(group, current?.id) { ... listState.scrollToItem(...) }`
- 문제: 고르는 색감이 바뀔 때마다 애니메이션 없이 그 줄을 맨 위로 뛴다. 여러 색감을 위아래로 비교하는 동안 손가락 아래 내용이 계속 바뀐다. 다른 묶음의 색감을 골라 둔 채 묶음을 바꾸면 맨 위(0)로 간다.
- 고칠 방법: 시트를 처음 열 때와 묶음을 바꿀 때만 `scrollToItem`, 고를 때는 펼친 조절 막대가 화면 밖으로 나갈 때만 `animateScrollToItem`. `listState.layoutInfo.visibleItemsInfo` 로 그 줄의 끝이 보이는지 본다.

### R6 [P3] 온보딩 쪽 표시가 2쪽에만 있음
- 위치: `ui/OnboardingScreen.kt` 위 줄. 첫 쪽은 앱 이름, 둘째 쪽만 "2 / 2".
- 고칠 방법: 첫 쪽에도 "1 / 2"(앱 이름 옆 오른쪽, 건너뛰기 왼쪽)를 두거나 둘째 쪽 표시도 뺀다. 두 쪽뿐이라 빼는 쪽을 권한다.

### R7 [P3] 첫 실행 말풍선(CameraHints)이 빠져 색감, 음성, 모드를 알려 주는 곳이 없어짐
- 위치: main `ui/CameraParts.kt` 에서 `CameraHints` 와 `CAMERA_HINT_COUNT` 가 지워졌다. 온보딩은 수평 연습과 장면 고르기만 남았다.
- 문제: 말풍선이 화면을 가리는 문제는 풀렸지만, 왼쪽 아래 팔레트가 '색감'이라는 것, 마이크로 "1970년대"처럼 말할 수 있다는 것, 배율 칩을 옆으로 끌 수 있다는 것(U9)을 알 길이 없다. 음성과 색감은 이 앱의 큰 차별점이다.
- 고칠 방법: 화면을 가리지 않는 한 줄 안내를 `StatusBar` 로 한 번씩만 보여 준다. 예: 세 번째 사진을 찍은 뒤 "왼쪽 아래 팔레트로 옛날 필름 색을 입힐 수 있어요" [열어 보기], 다섯 번째 뒤 "마이크를 누르고 \"두 배\"처럼 말해도 돼요". 본 안내는 Prefs 에 적어 다시 띄우지 않는다(main 에서 `showCameraHints` 는 지워졌으니 `seenHints: Set<String>` 처럼 새로).

### R8 [P3] 색감 사진 파일 이름이 원본, RAW 와 달라짐
- 위치: main `camera/PostProcess.kt` 새 항목 이름 `"PhotoCoach_" + System.currentTimeMillis() + "_" + label + ".jpg"`, 원본은 `CameraController.takePhoto` 의 `PhotoCoach_yyyyMMdd_HHmmss`
- 문제: 원본 남기기를 끈 기본 설정에서도 색감 사진은 이제 늘 새 항목이라 이름이 `PhotoCoach_1797...._y1970.jpg` 처럼 숫자가 된다. RAW 를 같이 남기면 DNG 는 `PhotoCoach_20261220_213000.dng` 라 짝이 깨진다(라이트룸 같은 앱은 이름으로 RAW, JPEG 을 묶는다). 갤러리에서 사진 이름만 봐서는 언제 찍었는지 모른다.
- 고칠 방법: `apply()` 에 원본 이름(`name`)을 넘겨 `name + "_" + label + ".jpg"`. 원본을 지우는 경우는 `name + ".jpg"` 그대로 써도 된다(원본을 지우기 전이라 MediaStore 가 " (1)" 을 붙일 수 있으니, 지운 뒤 `DISPLAY_NAME` 을 한 번 더 update).

### R9 [P3] 설정 토글이 TalkBack 에서 '단추'로 읽힘
- 위치: main `ui/SettingsScreen.kt` `ToggleRow` (`stateDescription = 켬/끔` + `press` 의 `Role.Button`)
- 고칠 방법: `Modifier.toggleable(value = on, role = Role.Switch, onValueChange = onChange)` 로 바꾸면 "켬, 스위치" 로 읽고 두 번 눌러 바꾸기도 맞게 안내한다. 누름 효과는 `indication = null` 로 지금처럼.

### `feat/photo-practice` `67f1271` 검토 (구도 추적, 색감 나란히 보기). 12-20 12:53 UTC 에 main 에 합쳐짐, 아래 R10~R13 은 main 에 그대로 있다

### R10 [P2] 찍거나, 배율을 만지거나, 폰을 돌리면 눌러 고른 주인공을 잃고 가운데의 다른 것을 다시 잡음 (12:58 UTC 고침: 처음 쓴 "적용을 누를 때" 는 틀렸다. 적용하면 추적을 멈추므로 그때는 괜찮다)
- 위치: `ui/FramingGuide.kt` `TrackSubject` 의 `LaunchedEffect(view, quarter, travel, session.revision, zoom, owner)`, `ui/CameraScreen.kt` 의 `if (guideVisible && !framing.applied && trackingView != null && bound.ready && !busy) TrackSubject(...)`, `coach/Framing.kt` `SpotTracker`
- 문제: 추적 상태(`SpotTracker`)가 이 효과 안에서 새로 만들어지고, 다시 시작할 때 `tap` 은 이미 지워져 있다(`session.tapped = null`). 그래서 효과가 다시 시작되면 사용자가 눌러 고른 주인공이 아니라 가운데 근처에서 대비가 가장 큰 곳을 새로 잡는다. 다시 시작되는 때:
  1. 한 장 찍을 때마다: 저장하는 동안 `!busy` 가 거짓이 되어 `TrackSubject` 가 빠졌다가 다시 들어온다. 구도 안내를 켜고 여러 장 찍는 흐름에서 매번 생긴다.
  2. 적용 전에 핀치, 배율 칩, 음성으로 배율을 바꿀 때(`zoom` 이 키).
  3. 폰을 가로, 세로로 돌릴 때(`quarter` 가 키. 추적은 그림 좌표라 돌리기와 상관없고 `upright` 는 읽을 때만 하면 된다).
- 고칠 방법:
  1. `SpotTracker` 와 마지막 탭 자리를 `GuideSession` 안으로 옮겨 composable 밖에서 살게 한다. `TrackSubject` 는 늘 그리고, busy 동안은 루프만 쉰다(`if (busy) { delay(300); continue }`).
  2. 키에서 `zoom`, `quarter` 를 뺀다. `quarter` 는 `rememberUpdatedState` 로 읽어 `upright(quarterNow)`.
  3. 배율이 바뀌면 `SpotTracker.rescale(old, new)` 로 지금 점을 가운데 기준으로 옮긴다: `p' = 0.5 + (p - 0.5) * new / old`. 그 자리에서 탭처럼 좁게(±2칸) 다시 찾아 무늬를 새로 뜬다.
  4. `GuideTest` 에 "탭한 점이 다시 시작 뒤에도 같은 점" 시험(합성 그림에 점 두 개, 하나를 탭)을 더한다.

### R11 [P2] 추적이 미리보기 전체 크기 비트맵을 0.3초마다 메인 스레드에서 뜸
- 위치: `ui/FramingGuide.kt` `val bitmap = runCatching { view.bitmap }.getOrNull()` (메인), 그 뒤 64x80 으로 줄임
- 문제: P2 와 같다(약 1440x1920, 11MB 복사가 메인에서). 밝기 재기 `sampler` 는 이미 `getBitmap(72, 96)` 으로 작게 뜨는데(efd7460), 추적만 전체 크기다. 확장 모드면 둘이 0.3초마다 따로 뜬다.
- 고칠 방법: `(view.getChildAt(0) as? TextureView)?.getBitmap(SpotTracker.W, SpotTracker.H)` 로 바로 작게 뜬다(`CameraController.sampler` 와 같은 방식). 가능하면 컨트롤러 한 곳에서 64x80 한 장을 떠서 둘이 나눠 쓴다.

### R12 [P3] 무늬를 한 번 뜨면 안 바꿔서 밝기가 변하면 잃음
- 위치: `coach/Framing.kt` `SpotTracker.update` 의 `anchor` (처음 한 번만), 오차 한도 `81 * 27`
- 문제: 자동 노출이 바뀌거나(구름, 역광 안내로 밝기 -0.7) 주인공이 조금 돌면 9x9 무늬의 절대 밝기 차이가 커져 "주인공을 다시 눌러 주세요"가 뜬다. 밝기 고치기 단추를 누른 직후 추적이 끊기는 셈이다.
- 고칠 방법: 비교할 때 두 무늬의 평균을 빼고 잰다(zero-mean SAD). 잘 맞은 화면(오차가 한도의 절반 아래)에서는 `anchor = 0.8 * anchor + 0.2 * 지금` 으로 조금씩 갱신한다.

### R13 [P3] 구도 문구를 `getValue` 로 꺼내서 json 을 잘못 고치면 앱이 죽음
- 위치: `ui/FramingGuide.kt` `copy.getValue(guide.name)`, `[0]`, `[1]`, `data/Content.kt` `root.getJSONObject("framing")`
- 지금 tips.json 은 네 키(CENTER, LEFT, RIGHT, STREET)에 두 줄씩 있어 괜찮다. CLAUDE.md 대로 문장을 json 에서 고치다 한 줄을 지우면 카메라 화면에서 죽는다.
- 고칠 방법: `Content.load` 에서 `LayoutGuide.entries` 마다 두 줄이 있는지 확인하고 없으면 기본 문장으로 채운다. `GuideTest` 나 tools 쪽에 json 검사 하나.

### R14 [P2] `feat/scene-ai` 인계(`64ae38e`)를 이어받을 세션에게: AI 구도 전에 할 것
- AI 피사체 인식은 지금 `TrackSubject` 자리에 붙는다. 그래서 R10(찍을 때마다 추적이 새로 시작)과 R11(전체 크기 비트맵을 메인에서)을 먼저 고친다. 안 그러면 모델이 찾은 주인공도 한 장 찍을 때마다 사라지고, 모델 입력(320x320)을 만들려고 큰 비트맵을 메인에서 또 뜨게 된다. 모델 입력은 `ImageAnalysis` 프레임(이미 분석 스레드, 640x480)에서 만드는 편이 메인을 건드리지 않는다. 확장 모드처럼 분석이 안 붙는 경우만 TextureView 작은 비트맵.
- 모델과 MediaPipe Tasks Vision 을 넣으면 APK 가 커진다(모델 약 4.6MB, 인계 문서 기준. 네이티브 라이브러리는 기기 ABI 마다). 지금 R8 이 꺼져 있고(P8) APK 가 21.6MB 다. 넣을 때 `ndk { abiFilters += "arm64-v8a" }`(S25 Ultra 기준 기기)와 R8 을 같이 켜서 크기를 지시서에 적는다.
- 병합 매니페스트에 INTERNET 이 끼지 않는지 빌드 산출물의 `AndroidManifest.xml` 을 확인한다(CLAUDE.md: 1단계는 INTERNET 권한 없음, 넣으려면 사용자에게 먼저 묻기).

## 7. 폰에서 확인할 것 (D1~D9)

지시서 10절은 main 에서 이미 22~32 를 썼다(작업 세션). 번호가 겹치지 않게 이 목록은 D 번호로 둔다. 10절에 옮길 때는 33 부터 이어 붙이고, 10절 22~32 와 같은 것(D2 는 10절 26, D8 은 10절 27 일부)은 뺀다.


D1. 음식 장면에서 폰을 식탁에 눕혀 1분: 아이콘이 돌지 않는지, 찍은 사진 방향이 맞는지 (B1)
D2. 가로로 들고 하늘을 찍을 때 '하늘이 날아가요'가 뜨는지 (B2)
D3. 사진 모드에서 용어 카드 ISO, 셔터, 색 막대가 화면에 먹는지. 안 먹으면 B5 대로 (B5)
D4. 홈으로 나간 뒤 5분 배터리 사용량에 '사진 코치'가 오르는지 (B4)
D5. 색감 있는 사진의 저장 해상도가 원본과 같은지 (P5)
D6. 기기 안 한국어 음성 팩을 지운 상태에서 음성 명령, 마이크 단추로 멈춘 뒤 다시 듣지 않는지 (B14)
D7. 글자 크기를 가장 크게 하고 온보딩 2쪽, 색온도 용어 카드가 잘리지 않는지 (U3)
D8. TalkBack 을 켜고 셔터, 설정, 장면 칩을 고를 수 있는지 (U1)
D9. 사진 모드에서 하늘을 보고 '밝기 -0.7' 을 눌러 화면이 어두워지는지, 안 되면 "이 모드에서는 밝기를 바꿀 수 없어요" 알림이 뜨는지 (B23)
