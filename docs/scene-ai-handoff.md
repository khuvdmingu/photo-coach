# 사진 코치 AI 구도 안내 인계

> 2026-12-21: 이어서 만들었다. 결과는 [scene-guide.md](scene-guide.md).

2026-12-20 작업 중단 시점. 사용자가 개발을 중단하고 다음 세션에 인계하도록 요청했다. 이 커밋에는 인계 문서만 들어 있다.

## 다음 세션에서 이어갈 요청

> 영상처럼 AI로 피사체 인식하고 도로 윤곽이나 소실점도 자동으로 잡아서 최적의 구도를 추천해주는 기능까지 추가해줘. 메인 apk에 반영하고 작업 기록도 남겨줘.

참고 영상은 [사용자 공유 링크](https://www.instagram.com/share/FgKxzr9jQ)에서 열린 [woogietravel의 홍콩 케네디 타운 릴스](https://www.instagram.com/reel/DhJzQKeyfkK/)다. 차량을 표시하고 거리의 선을 그려 어디로 휴대폰을 옮길지 안내한다. 정렬되면 추천 배율을 누르고 촬영 후 구도와 색감을 확인하는 흐름이다. 이전 구현과 영상 비교는 [photo-practice.md](photo-practice.md)에 있다.

## 현재 상태

- 저장소는 khuvdmingu/photo-coach다. 시작점은 main의 `67136db`, 마지막 서명 APK는 [v0.2.26](https://github.com/khuvdmingu/photo-coach/releases/tag/v0.2.26) 빌드 커밋 `67f1271`이다. 이번 인계에서 앱 코드, 의존성, APK와 main은 변경하지 않았다. AI 기능은 아직 구현하지 않았다.
- Windows 기본 체크아웃은 `C:\Users\TOOT\Desktop\work\photo-coach`의 main이다. 별도 작업 트리 `C:\Users\TOOT\Documents\Codex\2026-12-20\c-users-toot-desktop-work-photo\work\coach`에 `feat/scene-ai`가 이미 체크아웃되어 있다. 같은 PC에서는 git worktree list와 status를 확인하고 이 경로에서 이어간다. 다른 환경에서는 원격 feat/scene-ai를 가져온다. 새 세션 시작 시 origin/main의 추가 변경을 확인한다.
- 저장소의 CLAUDE.md와 docs/지시서.md를 먼저 읽는다. 기준 기기는 갤럭시 S25 Ultra다. APK와 컴파일 검증은 GitHub Actions만 사용한다. PC에 Android SDK나 JDK를 설치하지 않는다. 서명 비밀값과 인증값은 출력하지 않는다. 현재 앱은 INTERNET 권한이 없으며 기기 안에서 처리하는 방향을 유지한다.
- 기존 v0.2.26의 구도 버튼, 원과 초록 점, 추천 배율, 수동 선택, 촬영 기록은 작동 경로가 이미 있다. 실기기 검증은 남아 있다. 기존 자동 선택은 명암 패턴과 화면 위치로 결정하고 소실점 모드는 중앙 고정 대각선을 그린다. 사물 종류와 실제 도로선은 인식하지 않는다.

## 조사한 모델과 주의점

[Google Object Detector 문서](https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector)의 EfficientDet-Lite0 int8을 후보로 조사했다. [공식 모델 파일](https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite)은 4,602,795바이트다. SHA-256은 `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb`다. 모델에 포함된 labels.txt에는 person, car, bus 등과 빈 클래스 자리인 ???가 있다. 이 모델로 택시 여부나 도로 픽셀을 직접 구별할 수는 없다.

- 같은 PC에서 참고할 임시 파일은 위 작업 트리의 **상위 폴더**에 있는 subjects.tflite, probe.py, lite/다. Git에는 넣지 않았다. 내장 Python 3.12와 임시 ai-edge-litert 2.5.0로 앱의 예시 JPEG 세 장을 입력해 추론 호출과 텐서 형식을 확인했다. Android 연동, 인식 결과 해석, 정확도나 속도 검증은 하지 않았다.
- 이 파일의 입력은 uint8 [1,320,320,3]이고 출력은 float32 [1,19206,90]과 [1,19206,4] 두 개다. 이미 정리된 감지 박스 4종 출력으로 가정하면 안 된다. Android에서는 메타데이터를 지원하는 MediaPipe Tasks Vision ObjectDetector 사용을 우선 검토하고 의존성, 라이선스, APK 병합 권한을 확인한다. 직접 LiteRT를 쓰려면 모델 규격에 맞는 박스 복원과 중복 제거가 필요하다. 의존성과 모델은 아직 확정하지 않았다.

## 이어갈 구현과 확인 순서

1. app/src/main/java/com/personal/photocoach 아래 ui/FramingGuide.kt의 GuideSession, TrackSubject, FrameMarks, GuideBar, ShotCard와 coach/Framing.kt의 SpotTracker, Aim, guideZoom, ui/CameraScreen.kt를 확인한다. 탭 우선 선택과 기존 추적을 보조 수단으로 유지한다.
2. 구도 안내가 켜져 있을 때만 저해상도 프레임을 백그라운드에서 한 장씩 처리한다. 사람과 차량 등 후보의 신뢰도, 크기, 위치, 직전 프레임을 고려해 주인공을 정하고 한글 이름과 작은 테두리로 표시한다. 회전, 크롭, 여백을 역변환해 미리보기와 맞춘다. 화면 이탈 시 추론을 멈추고 자원을 해제한다.
3. 도로 윤곽 및 소실점은 별도 분석이 필요하다. 하단 영역의 경계선 검출과 좌우 선분 교점의 일치도, 여러 프레임 안정성을 검토한다. 신뢰도가 낮을 때는 검출선을 숨기고 일반 구도나 직접 선택을 제공한다. 곡선, 실내, 흰 벽, 반사, 차가 길을 가리는 경우도 고려한다.
4. 피사체 크기와 잘림, 여백, 추정 소실점과의 관계로 가운데, 좌우 3분할, 거리 구도와 배율을 평가한다. 화면에는 가장 적합한 한 가지와 짧은 이유, 이동 방향을 제안한다. 확대는 사용자 선택으로 적용한다. Duo 토큰을 따르고 안내 문구는 app/src/main/assets/coach/tips.json에서 관리한다.
5. 기존 GuideTest.kt에 회전, 박스 위치, 피사체 선택, 도로 교점과 오검출 억제, 확대 시 잘림 방지 테스트를 더한다. 실제 거리 사진과 실기기 성능도 검증하고 확인하지 못한 부분은 구분한다.
6. 기능 브랜치 Actions 성공 후 main 병합, 서명 릴리스와 태그 확인, APK 패키지와 권한, 서명 인증서, 실제 모델 포함 여부 검증, docs 작업 기록과 지시서 기기 확인 목록 갱신까지 진행한다. tools/ci.py는 이 저장소의 Actions 읽기용이다. 문서만 바꾸면 APK 빌드는 실행되지 않는다.
