# 배달 리모콘 (Rider Remote)

제이든 님 전용 안드로이드 앱입니다. **블루투스 리모콘 버튼 하나로 배민커넥트·쿠팡이츠 화면을 탭·스와이프**합니다.
플레이스토어 배포용이 아니라 **폰에 APK로 직접 설치해 쓰는 개인용 앱**입니다.

## 왜 따로 만드나

지금 쓰는 키매퍼는 ① 리모콘과 폰 본체 버튼이 섞여서 폰 볼륨까지 매크로가 먹고, ② 배달앱 화면은 캡처가 막혀 좌표를 감으로 찍어야 하고, ③ 앱별로 다른 동작을 만들기가 번거롭습니다. 이 앱은 그 세 가지를 처음부터 해결하는 구조입니다.

1. **리모콘 전용 필터링** — 외부 입력 장치(`InputDevice.isExternal == true`)의 키만 가로채고, 폰 본체 볼륨·측면 버튼은 손대지 않고 그대로 통과시킵니다.
2. **화면 위 조준점** — 캡처 대신 반투명 원을 배달앱 화면 위에 띄워 끌어다 놓는 방식으로 좌표를 저장합니다.
3. **앱별 자동 분기 + 한글 UI** — 화면 앞에 있는 앱(배민커넥트/쿠팡이츠/전체)에 따라 같은 버튼도 다른 매크로를 실행합니다.

## 폰에 설치하기

1. GitHub **Actions → `CI (빌드 · AI Coder)` → Android Build** 실행 결과의 `rider-debug-apk` 아티팩트를 내려받습니다.
2. 폰에서 APK를 열어 설치합니다(출처를 알 수 없는 앱 설치 허용 필요).
3. 앱을 열고 **① 접근성 서비스 → ② 화면 위 오버레이 → ③ 리모콘 매크로 사용** 순서로 켭니다.

## 사용 순서

1. 리모콘을 폰에 블루투스로 연결합니다.
2. 배민커넥트(또는 쿠팡이츠)를 엽니다.
3. 앱에서 **조준점 띄우기** → 파란 원(시작)을 누를 버튼 위로, 주황 원(끝)을 스와이프 도착점으로 끌어다 놓습니다. 탭이면 두 원을 같은 자리에 둡니다.
4. **저장하고 닫기** → 앱으로 돌아와 **매크로 추가** 또는 **이 좌표로 빠른 추가**.
5. 배달앱 화면에서 리모콘의 **재생/일시정지** 버튼을 누르면 저장한 좌표가 탭(또는 스와이프)됩니다.

## 새 기능 (0.2.0)

### 1. 리모콘 버튼 자동 인식
매크로 편집 화면에서 **버튼 눌러서 자동 인식**을 누르고 리모콘 버튼을 한 번 누르면, 키코드·기기 이름·외부 기기 여부가 자동으로 잡힙니다. 목록에 없는 키(`KEYCODE_BUTTON_1` 등)도 그대로 매크로에 저장됩니다.
접근성 서비스가 꺼져 있어 앱 화면에 포커스가 있을 때도 `dispatchKeyEvent`로 같은 방식으로 인식합니다.

### 2. 화면의 '수락'·'거절' 버튼 자동 찾아 누르기
동작 종류에서 **화면 버튼 자동**을 고르면, 접근성 노드 트리에서 `text`·`contentDescription`에 키워드가 들어간 버튼을 찾아 누릅니다. 못 찾으면 저장된 좌표를 탭합니다(옵션).
키워드는 쉼표로 여러 개 넣을 수 있습니다(예: `수락,배차수락`).

### 3. 배달 동작 프리셋 6가지
매크로 편집 화면 맨 위 칩으로 한 번에 채웁니다.

| 프리셋 | 동작 |
|---|---|
| 수락 | 화면 글자 찾기 `수락, 모두수락, 모두 수락, 배차수락` + 좌표 폴백 |
| 거절 | 화면 글자 찾기 `거절, 모두거절, 모두 거절` + 좌표 폴백 |
| 배차받기 | 화면 글자 찾기 `배차받기, 배차 받기, 배차` + 좌표 폴백 |
| 정보올리기 | 위로 스와이프 |
| 정보내리기 | 아래로 스와이프 |
| 이전배달확인 | 화면 글자 찾기 `이전배달, 이전 배달, 배달내역, 완료` + 좌표 폴백 |

### 4. 배민커넥트 / 쿠팡이츠 각자 적용
매크로 편집의 **배민커넥트**·**쿠팡이츠** 칩으로 대상 앱을 바로 고릅니다(패키지 `com.woowahan.bros`, `com.coupang.mobile.eats.courier`).
같은 리모콘 키라도 화면 앞에 있는 앱의 매크로만 실행되고, 그 앱에 맞는 매크로가 없으면 리모콘 키를 가로채지 않고 그대로 통과시킵니다.

## 권한 3개와 이유

| 권한 | 쓰는 곳 | 없으면 |
|---|---|---|
| 접근성(AccessibilityService) | 리모콘 키 감지(`onKeyEvent`) + 탭·스와이프 실행(`dispatchGesture`) | 매크로가 동작하지 않음 |
| 다른 앱 위에 표시(SYSTEM_ALERT_WINDOW) | 조준점 오버레이 | 좌표를 찍을 수 없음 |
| 블루투스 연결(BLUETOOTH_CONNECT) | 리모콘 기기 이름 확인 | 리모콘 이름으로 구분할 수 없음 |

앱은 인터넷 권한을 쓰지 않습니다. 좌표·매크로 설정은 폰 안(`SharedPreferences`)에만 저장됩니다.

## 프로젝트 구조

```
app/src/main/java/com/jdene/riderremote/
├── MainActivity.kt                 화면 + 권한 상태 확인
├── data/MacroModels.kt             버튼·누름방식·좌표·매크로 모델
├── data/MacroStore.kt              매크로 저장/조회(SharedPreferences + JSON)
├── service/RiderAccessibilityService.kt   외부 리모콘 키만 골라 매크로 실행
├── service/GestureRunner.kt        탭·스와이프 실행
├── service/AimOverlayService.kt    화면 위 조준점(시작/끝) 드래그
├── ui/
│   ├── HomeScreen.kt               한글 홈 화면
│   ├── MacroEditDialog.kt          매크로 편집·추가 다이얼로그
│   ├── AppPickerDialog.kt          대상 배달앱 선택 다이얼로그
│   └── RemoteDeviceDialog.kt       외부 리모콘 기기 선택 다이얼로그
└── ui/theme/Theme.kt

docs/ci.yml      GitHub Actions 워크플로 원본 (.github/workflows/ci.yml 로 복사해 둡니다)
scripts/ci.sh    이벤트에 따라 AI 코딩 또는 빌드를 고르는 실행 스크립트
scripts/ai_coder.py / publish.sh   Gemini 호출·파일 작성 / 브랜치·PR 생성
```

## 빌드

- **Android Studio**: 이 폴더를 열고 `Run` (JDK 17, AGP 8.9.2 / Gradle 8.11.1).
- **GitHub Actions**: `main`에 push하거나 Actions 탭에서 `Android 빌드`를 수동 실행하면 Debug APK가 아티팩트로 올라옵니다.

## AI 코드 작성 파이프라인

워크플로 원본은 `docs/ci.yml` 한 파일(35줄)입니다. Pickle의 GitHub 연결에 Workflows 권한이 없어 워크플로 파일은 직접 푸시할 수 없습니다. **1회만** 아래 순서로 붙여넣어 주세요.

**최조 1회 설정**

1. `docs/ci.yml` 내용을 `.github/workflows/ci.yml`로 붙여넣고 커밋 → https://github.com/jdene827/rider-remote/new/main?filename=.github/workflows/ci.yml
   (복사할 원문: https://github.com/jdene827/rider-remote/blob/main/docs/ci.yml)
2. **Settings → Secrets and variables → Actions → New repository secret** → `GEMINI_API_KEY`
3. **Settings → Actions → General → Workflow permissions** → **Read and write permissions** + **Allow GitHub Actions to create and approve pull requests** 체크

**사용법**

- 이슈에 `ai-code` 라벨을 달면 `scripts/ci.sh` → `scripts/ai_coder.py`가 Gemini를 불러 코드를 고치고, `scripts/publish.sh`가 `ai/issue-N` 브랜치에 올려 PR을 만듭니다. PR에서 다시 빌드가 돌아 Debug APK가 올라옵니다.
- 이슈에 `/ai`로 시작하는 코멘트를 달면 같은 작업을 다시 실행합니다.
- Actions 탭 → `Run workflow` → `issue_number`를 넣고 `build_only`를 끄면 수동 AI 실행, 기본값(`build_only` 켜기)은 빌드만 합니다.

## 남은 일(다음 단계)

- [x] M1 매크로 편집 화면 (버튼·누름방식·동작·좌표·중복 방지 덮어쓰기)
- [x] M2 대상 앱 고르기 (설치된 앱 목록 + 배민커넥트·쿠팡이츠 우선 표시)
- [x] M3 리모콘 기기 선택 (연결된 외부 입력 장치 목록 표시 및 선택)
- [x] M4 매크로 시험 실행 (지금 실행 버튼 + 실행 결과 토스트)
- [x] M5 스와이프 시간 조절 (120~800ms 슬라이더)
