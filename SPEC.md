# 기능 명세 (SPEC)

이 문서는 `ai-coder.yml`이 Gemini에게 넘기는 기준 문서입니다. 이슈 본문과 함께 읽고, 아래 규칙을 벗어나지 않게 코드를 고칩니다.

## 0. 절대 규칙

- 이 앱은 **개인용 APK**입니다. 플레이스토어 정책·광고·결제·계정·서버 통신을 넣지 않습니다.
- **새 권한을 추가하지 않습니다.** 현재 매니페스트의 `SYSTEM_ALERT_WINDOW`, 접근성 서비스, `BLUETOOTH_CONNECT`, `VIBRATE`만 사용합니다. 인터넷 권한 금지.
- **외부 라이브러리를 추가하지 않습니다.** `gradle/libs.versions.toml`의 현재 항목(Compose BOM, core-ktx, activity-compose, lifecycle-runtime-ktx)만 사용합니다. DataStore·Room·Hilt·Retrofit·WorkManager 금지.
- 손대는 범위: `app/src/**`, `app/build.gradle.kts`, `README.md`, `SPEC.md`. `.github/`, `gradle.properties`, 서명 파일, `gradle/**`는 수정 금지.
- UI 문구는 **한국어**. 새 문자열은 `res/values/strings.xml`이 아니라 화면 코드에 직접 넣어도 되지만, 일관되게 한국어로 씁니다.
- minSdk 26, targetSdk/compileSdk 36, Kotlin 2.0.21, Compose(Material3). JDK 17.

## 1. 데이터 모델 (`data/MacroModels.kt`, `data/MacroStore.kt`)

- `TriggerButton`: 재생/일시정지(85), 다음(87), 이전(88), 볼륨 업(24), 볼륨 다운(25).
- `PressType`: 한 번, 두 번, 길게.
- `ActionType`: 탭, 스와이프.
- `MacroBinding`: 버튼 + 누름방식 + 대상 앱(패키지, null이면 모든 앱) + 좌표(시작/끝) + 길이 + 사용 여부.
- 저장은 `MacroStore`(SharedPreferences + `org.json`). 새 저장 라이브러리 금지.

## 2. 리모콘 키 처리 (`service/RiderAccessibilityService.kt`)

- `onKeyEvent`에서 `event.device`가 **외부 장치**일 때만 처리합니다(`Build.VERSION_CODES.Q` 이상은 `device.isExternal`, 그 아래는 `device.id != 0`).
- 외부 장치가 아니면 **반드시 `false`를 반환**해 폰 본체 볼륨·전원·빅스비 버튼이 평소대로 동작하게 합니다.
- `store.remoteDeviceName`이 비어 있지 않으면 그 이름의 기기만 처리합니다.
- 같은 버튼 판정:
  - 280ms 안에 두 번 → `DOUBLE`
  - 550ms 이상 누르고 있으면 → `LONG` (한 번 더 눌렀을 때 SINGLE이 겹치지 않아야 함)
  - 그 외 → `SINGLE`
- 실행할 매크로 선택: `store.find(button, pressType, foregroundPackage)` — 앱을 지정한 매크로가 우선, 없으면 "모든 앱" 매크로.
- 포그라운드 앱: `rootInActiveWindow?.packageName`. null이면 "모든 앱" 매크로만 사용.

## 3. 좌표 실행 (`service/GestureRunner.kt`)

- `dispatchGesture`로 탭(60ms) 또는 스와이프(설정 길이, 최소 120ms).
- 좌표는 화면 픽셀 기준. 회전이 바뀌면 좌표가 어긋날 수 있다는 점을 UI에 안내.

## 4. 조준점 오버레이 (`service/AimOverlayService.kt`)

- `TYPE_APPLICATION_OVERLAY` 창 2개(시작·끝) + "저장하고 닫기" 칩.
- 각 원은 72dp, 끌어다 놓으면 위치가 바뀌고 손을 떼는 순간 `MacroStore.draftStart`/`draftEnd`에 저장.
- 오버레이가 떠 있는 동안 배달앱은 그대로 조작 가능해야 합니다(포커스 없는 창).
- 닫으면 저장된 좌표가 홈 화면에 표시됩니다.

## 5. 홈 화면 (`MainActivity.kt`, `ui/HomeScreen.kt`)

- 접근성/오버레이 권한 상태를 켜짐·꺼짐으로 보여 주고, 각 설정 화면으로 이동하는 버튼.
- 리모콘 매크로 전체 On/Off 스위치.
- 조준점 띄우기 버튼(오버레이 권한 없으면 권한 화면으로).
- 마지막 좌표 표시 + 좌표로 매크로 추가.
- 매크로 목록(버튼·누름방식·동작·대상 앱·좌표)과 삭제.
- 앱이 다시 앞으로 올 때(onResume) 권한·목록을 새로 읽습니다.

## 6. 다음 단계(이슈로 요청할 기능)

- **M1 매크로 편집 화면**: 버튼/누름방식/대상 앱/동작 종류를 고르고 저장. 같은 조합이 이미 있으면 덮어쓸지 묻기.
- **M2 대상 앱 고르기**: 설치된 앱 목록(`PackageManager`)에서 배민커넥트·쿠팡이츠를 골라 패키지 이름 저장. 앱 이름은 `applicationInfo.loadLabel`로 표시.
- **M3 리모콘 기기 선택**: 연결된 입력 장치 목록(`InputManager.inputDeviceIds` + `getInputDevice`)에서 외부 장치 이름을 보여 주고 선택. '모든 리모콘' 옵션 포함.
- **M4 매크로 시험 실행**: 각 매크로 옆에 "지금 실행" 버튼(접근성 서비스가 켜져 있을 때만) + 실행 결과 토스트.
- **M5 스와이프 시간 조절**: 120~800ms 슬라이더.

## 7. 완료 기준

- `./gradlew :app:assembleDebug` 성공(GitHub Actions에서 확인).
- 앱 실행 → 권한 3개 안내 → 조준점 띄우기 → 좌표 저장 → 매크로 추가까지 크래시 없이 동작.
- 폰 본체 볼륨 버튼은 매크로가 아니라 볼륨 조절로 동작(외부 장치 필터).
