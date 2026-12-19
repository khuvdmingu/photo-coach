# 사진 코치 (임시 이름)

사진 용어를 모르는 사람을 위한 갤럭시 카메라 앱. 카메라를 대면 지금 고쳐 볼 것을 하나씩 알려 주고, 단추 하나로 고치고, 모르는 용어는 (i)로 풀어 준다.

**먼저 읽을 것: [docs/지시서.md](docs/지시서.md)** (기능, 단계, 화면, 디자인, 구조, 폰에서 확인할 것)

## 지킬 것

- 기준 기기는 갤럭시 S25 Ultra (`device/DeviceProfile.kt`).
- 빌드는 GitHub Actions 로만 한다. 이 PC 에 JDK, Android SDK 를 깔지 않는다. 컴파일 확인도 푸시해서 Actions 기록으로 한다.
- 1단계는 INTERNET 권한이 없다. 넣어야 하면(4단계 AI 리뷰) 쓰는 사람에게 먼저 묻는다.
- 디자인은 Duo 토큰(`ui/Tokens.kt`)에서만 색을 정한다. 간격 4dp 단위, 해요체, 왼쪽 정렬, 가운뎃점(·) 없이. 아이콘은 `ui/Icons.kt`(Material Symbols)에서, 뜻이 헷갈리면 글자를 같이. 카메라 위 패널은 Haze 유리(`ui/Glass.kt`).
- 안내 문장과 용어, 색감은 코드가 아니라 `app/src/main/assets/coach/tips.json`, `terms.json`, `looks.json`(만드는 스크립트 `tools/make_looks.py`) 에서 고친다. 코드는 '언제'(`coach/Coach.kt` 의 Signals)만 정한다.
- 큰 기능은 `feat/<이름>` 브랜치에서 컴파일을 통과시킨 뒤 main 에 합친다.
- 서명 키와 시크릿 값을 출력하지 않는다.
- 이 PC 의 Git Bash 에서 `.bat`, `.jar` 파일을 복사하면 명령이 멈춘다. PowerShell 로 한다.

## 지금 상태

- 2026-12-19 1단계 첫 판 컴파일 통과, main 에 합침. 서명된 APK v0.1.5 가 Releases 에 있다. 폰 확인(지시서 9절) 대기.
- 2026-12-20 v0.2(삼성 처리 모드, 프로, 색감 30가지, 음성 명령, 화면 모양 셋, 기기 점검) main 에 합침. 서명된 APK v0.2.8 이 Releases 에 있다. 폰 확인(지시서 10절) 대기. 버전 이름은 0.2.(빌드 번호).
- 2026-12-20 v0.2 고침(폰 첫 확인 뒤): 단추 상자 빼고 미니멀(삼성 기본 카메라 참고), 단추 글자 설정 셋, 가로면 가운데 칸과 시트도 돌림(돌린 화면은 흐림 없이 진한 바탕), 무음과 소리 크기, 오브제 장면, 색감 썸네일, 질감 일곱 가지, 후지와 라이카 '필름' 묶음(색감 41). 서명된 APK v0.2.16 이 Releases 에 있다. 폰 확인(지시서 10절 13~21) 대기.
- 저장소 khuvdmingu/photo-coach(비공개). 기본 브랜치는 아직 feat/stage1 (main 으로 바꾸는 건 사용자 몫).

## 빌드 기록 읽기

`gh` 가 없어서 `python tools/ci.py runs | show | errors` 로 읽는다. 이 PC 의 khuvdmingu git 로그인을 쓰고 값은 출력하지 않는다(12-19 사용자 허락, 이 저장소 빌드 기록 읽기에만).
