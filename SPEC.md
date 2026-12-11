# 기능 명세 (SPEC)

이 문서는 `ai-coder.yml`이 Gemini에게 넘기는 기준 문서입니다. 이슈 본문과 함께 읽고, 아래 규칙을 벗어나지 않게 코드를 고칩니다.

## 0. 절대 규칙

- 이 앱은 **개인용 APK**입니다. 플레이스토어 정책·광고·결제·계정·서버 통신을 넣지 않습니다.
- **새 권한을 추가하지 않습니다.** 현재 매니페스트의 `SYSTEM_ALERT_WINDOW`, 접근성 서비스, `BLUETOOTH_CONNECT`, `VIBRATE`만 사용합니다. 인터넷 권한 금지.
- **외부 라이브러리를 추가하지 않습니다.** `gradle/libs.versions.toml`의 현재 항목(Compose BOM, core-ktx, activity-compose, lifecycle-runtime-ktx)만 사용합니다. DataStore·Room·Hilt·Retrofit·WorkManager 금지.
- 손대는 범위: `app/src/**`, `app/build.gradle.kts`, `README.md`, `SPEC.md`. `.github/`, `gradle.properties`, 서명 파일, `gradle/**`는 수정 금지.
- 새 파일은 `app/src/main/java/com/jdene/riderremote/` 아래에만 만듭니다.
- UI 문구는 **한국어**. 새 문자열은 `res/values/strings.xml`이 아니라 화면 코드에 직접 넣어도 되지만, 일관되게 한국어로 씁니다.
- minSdk 26, targetSdk/compileSdk 36, Kotlin 2.0.21, Compose(Material3). JDK 17.

## 1. 데이터 모델 (`data/MacroModels.kt`, `data/MacroStore.kt`)

- `TriggerButton`은 **enum이 아니라 data class**: `data class TriggerButton(val keyCode: Int, val label: String)`.
  - 기본 프리셋 `TriggerButton.presets`: 재생/일시정지(85), 다음(87), 이전(88), 볼륨 업(24), 볼륨 다운(25).
  - `TriggerButton.of(keyCode: Int)`: 프리셋이면 그 프리셋, 아니면 `KeyEvent.keyCodeToString(keyCode)`(예: `KEYCODE_BUTTON_1`)를 라벨로 한 새 인스턴스.
  - `fromKeyCode(keyCode): TriggerButton?`, `labelFor(keyCode): String`, `keyCodeName(keyCode): String`, `fromLegacyName(name): TriggerButton?`(예전 저장값 `MEDIA_PLAY`·`MEDIA_NEXT`·`MEDIA_PREVIOUS`·`VOLUME_UP`·`VOLUME_DOWN` 변환) 제공.
- `PressType`: 한 번(`SINGLE`), 두 번(`DOUBLE`), 세 번(`TRIPLE`, 0.2.7), 길게(`LONG`).
- `ActionType`: `TAP("탭")`, `SWIPE("스와이프")`, `AUTO_TEXT("화면 버튼 자동")`, `LAUNCH_APP("앱 켜기")`, `BACK("뒤로가기")`.
- `MacroBinding` 필드: `button: TriggerButton`, `pressType`, `targetPackage`/`targetLabel`(null이면 모든 앱), `actionType`, `start`/`end` 좌표, `durationMs`, `enabled`, 그리고 아래 네 개를 추가.
  - `keywords: List<String> = emptyList()` — AUTO_TEXT에서 찾을 글자. 쉼표로 여러 개(`"수락,배차수락"`).
  - `fallbackToCoordinate: Boolean = true` — 글자를 못 찾았을 때 저장 좌표를 탭할지.
  - `launchPackage: String? = null`, `launchLabel: String? = null` — LAUNCH_APP에서 실행할 앱. 둘 다 기본값이 있어 0.2.1 저장본과 호환됩니다.
  - `launchDisplayName`(계산 프로퍼티): 라벨 → 패키지 → `"앱 미지정"` 순서로 보여 줄 이름을 만든다.
- JSON 저장 키: `keyCode`(Int), `buttonLabel`(String), `keywords`(JSONArray), `fallbackToCoordinate`(Boolean), `launchPackage`, `launchLabel`(없으면 `null`). **예전 JSON(`"button": "MEDIA_PLAY"`만 있음)과 0.2.1 JSON(`launch*` 키 없음)도 그대로 읽혀야 합니다.**
- 매크로가 같은지 판정할 때는 `button.keyCode`로 비교합니다(라벨 문자열 비교 금지).

- `MacroStore`: `showExecutionVisual: Boolean`(기본 `true`, 키 `show_execution_visual`), `enabled`, `remoteDeviceName`, 매크로 JSON… (기존과 같음)
- `MacroStore` 시각화 모양(0.2.7): `visualDurationMs`(기본 500, 범위 200~1500, 키 `visual_duration_ms`), `visualColorArgb`(기본 `0xFF2AC1BC` 민트, 키 `visual_color_argb`), `visualAlphaPercent`(기본 85, 범위 20~100, 키 `visual_alpha_percent`). 읽고 쓸 때 항상 범위로 클램프합니다. `visualStyle: VisualStyle`로 세 값을 한 번에 읽고, `saveVisualStyle(style)`로 한 번에 저장합니다.

## 1-1. 매크로 실행 시각화 (`service/ExecutionVisual.kt`, `data/VisualStyle.kt`, 0.2.4 · 0.2.6 재작성 · 0.2.7 커스텀 · 0.2.8 원점 보정)

- 옵션: `MacroStore.showExecutionVisual` 기본 `true`. 홈 화면 **매크로 실행 시각화** 스위치로 켜고 끕니다(오버레이 권한이 없으면 꺼진 것처럼 보입니다).
- `Settings.canDrawOverlays(context)`가 false거나 옵션이 꺼져 있으면 아무것도 띄우지 않고 바로 끝냅니다.
- 모양(0.2.7): `data/VisualStyle.kt`의 `VisualStyle(durationMs, colorArgb, alphaPercent)`가 표시 시간·색·투명도를 들고 있습니다. 기본 500ms · `#2AC1BC` · 85%이고, `clampedDurationMs`(200~1500), `clampedAlphaPercent`(20~100), `alphaScale`(0.2~1.0), `summary`(`0.5초 · 투명도 85%`), 색상 팔레트 `VisualStyle.palette`(민트 `#2AC1BC`, 하늘 `#38BDF8`, 연두 `#4ADE80`, 노랑 `#FACC15`, 주황 `#FB923C`, 빨강 `#F43F5E`, 흰색 `#F8FAFC`)를 제공합니다.
- 홈 화면 **시각화 모양** 줄에 현재 요약과 `꾸미기` 버튼이 있고(`ui/VisualStyleDialog.kt`), 시각화가 꺼져 있어도 모양은 미리 맞출 수 있습니다. 다이얼로그: 표시 시간 슬라이더(0.2~1.5초, 0.1초 단위)·색상 칩 7개·투명도 슬라이더(20~100%, 5% 단위)·미리보기·`화면에서 테스트`.
- `ExecutionVisual.testTap(context, x, y, label, style)`은 다이얼로그의 `화면에서 테스트`용으로, 저장 전 값이어도 되고 홈 스위치가 꺼져 있어도 한 번 띄웁니다(오버레이 권한은 필요).
- 표시 창: `TYPE_APPLICATION_OVERLAY`, `MATCH_PARENT`, `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, `PixelFormat.TRANSLUCENT`. 0.2.8부터 `layoutInDisplayCutoutMode` = `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`(Android 11+) / `SHORT_EDGES`(Android 9+). 실제 배달앱 터치·제스처 전달을 가로채지 않습니다.
- **화면 원점 보정(0.2.8)** — 오버레이 창의 `(0,0)`은 기기(상태바 인셋·컷아웃)에 따라 화면 `(0,0)`보다 아래일 수 있습니다. `VisualView.onDraw`가 매 프레임 `view.getLocationOnScreen(loc)`으로 실제 화면 원점을 읽고 `canvas.translate(-loc[0], -loc[1])`로 되돌린 뒤 그립니다. 시각화에 넘기는 좌표는 `dispatchGesture`와 같은 **화면 전체 좌표** 하나뿐이라, 그리는 좌표와 실제 터치 지점이 1px도 어긋나지 않습니다. 상단 배지는 `originY + 54dp`(화면 기준), 라벨 알약 좌우 클램프도 화면 폭 기준입니다.
- **표시 시간은 설정값(기본 0.5초, 0.2~1.5초)입니다.** `ValueAnimator`를 쓰지 않고 메인 `Handler`로 `durationMs`까지의 진행도를 직접 계산하며 그리고, 표시와 동시에 `postDelayed(remove, durationMs)` 안전 타이머를 걸어 애니메이션·시스템 애니메이터 배율과 무관하게 반드시 제거합니다.
- 제거는 `removeViewImmediate`. 제거가 실패하면 `active` 목록에 남아 다음에 다시 시도합니다. 새 시각화가 오면 이전 창과 콜백(`frame`·`stop`)을 모두 먼저 정리합니다.
- 모든 추가·제거는 메인 스레드에서만 하고(`onMain`), 접근성 서비스 `onDestroy`에서는 `ExecutionVisual.dismissAll()`로 남은 창을 지웁니다.
- 모양: `TAP`/`AUTO_TEXT`는 누른 좌표에 리플 + 라벨(프리셋 이름 우선, 없으면 동작 이름), `SWIPE`는 시작→끝 선·화살촉·경로를 따라가는 점, `LAUNCH_APP`/`BACK`은 상단 중앙 알약 배지.
- `AUTO_TEXT`는 `TextButtonClicker.click(service, keywords, onFound)`의 `onFound` 콜백으로 실제 클릭한 노드의 화면 중심을 받아 그 자리에 그립니다.
- 창을 못 붙이는 기기·상태에서도 예외를 밖으로 던지지 않습니다(`runCatching`). 매크로 실행 결과에는 영향을 주지 않습니다.

## 1-2. 소리·진동 없음 (0.2.4)

- 소리를 내는 코드를 두지 않습니다: `ToneGenerator`, `SoundPool`, `MediaPlayer`, `RingtoneManager`, `AudioManager.playSoundEffect` 사용 금지.
- `Vibrator`/`VibrationEffect` 사용 금지(진동 피드백 없음).
- 앱 테마 `Theme.RiderRemote`에 `android:soundEffectsEnabled=false`. 오버레이에서 만드는 `View`·`TextView`도 `isSoundEffectsEnabled = false`로 두어 시스템 클릭음이 나지 않게 합니다.
- 새 소리·진동 기능을 추가하지 않습니다.

## 1-3. 디자인 기준 (0.2.4)

- `ui/theme/Theme.kt`의 `RiderPalette`: 다크 배경 `#11161E`, 카드 `#1A222E`, 테두리 `#273244`, 포인트 민트 `#2AC1BC` · 시안 `#38BDF8`. 라이트 모드는 같은 색 계열의 밝은 값.
- 홈 헤더: `배달 리모콘` + `v<versionName>` 알약, 그 아래 `접근성/오버레이/시각화` 상태 칩. 권한이 모두 켜져 있으면 상태 카드를 한 줄로 접고, 꺼진 권한이 있을 때만 경고 배너를 띄웁니다.
- 매크로 카드: 대상 앱 색 배지(배민 `#2AC1BC`, 쿠팡 `#E5322B`, 전체 `#6366F1`), 트리거 알약, 동작 제목, 구분선 아래 아이콘 액션. 데이터·동작은 0.2.3과 같습니다.

## 1-4. 디버그 서명 고정 (0.2.4)

- `app/debug.keystore`(JKS · alias `androiddebugkey` · storepass/keypass `android` · RSA 2048 · 10000일)를 **저장소에 커밋해 둡니다.** 절대 교체·삭제하지 않습니다.
- `app/build.gradle.kts`의 `signingConfigs.getByName("debug")`가 이 파일을 가리킵니다. 이 설정을 바꾸지 않습니다.
- 이유: CI 러너가 매번 새 `~/.android/debug.keystore`를 만들면 인증서가 달라져 폰에서 업데이트 설치가 거부됩니다. 고정 키로 서명해야 다음 버전부터 덮어쓰기 업데이트가 됩니다.
- 0.2.3까지의 APK는 매번 다른 키로 서명되었으므로, 0.2.4는 한 번만 지우고 새로 설치해야 합니다.

## 2. 리모콘 키 처리 (`service/RiderAccessibilityService.kt`)

- 어떤 키를 받을지는 `data/RemoteKeyFilter.kt`의 `RemoteKeyFilter.decide(event, mode, wantedDeviceName)`가 정합니다. 판단 순서:
  1. `Build.VERSION_CODES.Q` 이상에서 `device.isExternal == true`(그 아래는 `device.id != 0`)면 외부 기기 → 이름만 확인하고 통과.
  2. `KeyFilterMode.ALL_DEVICES`면 모든 키 통과(점검용).
  3. `KeyFilterMode.EXTERNAL_ONLY`면 외부 장치가 아닌 키는 막음(0.2.4 동작).
  4. `KeyFilterMode.INCLUDE_VIRTUAL`(기본)이면 `device.name`이 내장 하드웨어 키 이름(`gpio`, `qpnp`, `pmic`, `sec_key`, `s2mps`, `touchkey`, `keypad`, `kpd`, `hall`)에 걸릴 때만 막고, `device == null`·`isVirtual`·외부 확인 안 됨 키는 통과.
- 막은 키는 **반드시 `false`를 반환**해 폰 본체 볼륨·전원·빅스비 버튼이 평소대로 동작하게 합니다.
- `store.remoteDeviceName`이 비어 있지 않으면 `deviceName.contains(wanted, ignoreCase = true)`로만 통과시킵니다. 기기 정보가 아예 없는 키는 이름 확인이 불가능해 통과시키되 진단 사유에 남깁니다.
- `MacroStore.keyFilterMode` (키 `key_filter_mode`, 기본 `INCLUDE_VIRTUAL`, 모르는 값이면 기본). 홈 화면 설정 타일 **리모콘 키 인식 범위 → 변경**이 `ui/KeyFilterDialog.kt`로 세 모드를 고르게 합니다.
- **학습 모드(버튼 자동 인식)**: `data/KeyLearn.kt`의 `object KeyLearn`.
  - `LearnedKey(keyCode: Int, deviceName: String?, isExternal: Boolean)`.
  - `KeyLearn.start()`, `KeyLearn.stop()`, `KeyLearn.isActive`, `KeyLearn.lastKey: StateFlow<LearnedKey?>`.
  - 학습 중이면 `onKeyEvent`는 매크로를 실행하지 않고 들어온 키를 `KeyLearn.publish(...)`로 UI에 넘기고 `true`를 반환합니다. 기기 구분 없이 모든 키를 넘깁니다(폰 버튼인지 리모콘인지 사용자가 눈으로 확인).
- **목록에 없는 keyCode도 동작**: `TriggerButton.fromKeyCode(keyCode)`가 null이라고 `false`를 반환하지 않습니다. `TriggerButton.of(keyCode)`로 만들어 처리합니다.
- 단, 그 keyCode에 켜진 매크로(`store.hasBindingFor(keyCode)`)가 하나도 없으면 이벤트를 소비하지 않고 `false`를 반환합니다.
- 같은 버튼 판정:
  - 280ms 안에 두 번 → `DOUBLE`, 세 번 → `TRIPLE` (0.2.7)
  - 420ms 이상 누르고 있으면 → `LONG` (0.2.7: 550ms → 420ms. 리모콘이 UP을 300~500ms에 끊는 기기에서 0.5초를 못 채워 SINGLE로 빠지던 문제)
  - `ACTION_DOWN`은 `isDown`으로 중복을 걸러, 리모콘이 누르는 동안 `repeatCount = 0`으로 DOWN을 반복해도 길게 누르기 타이머를 다시 걸지 않습니다(0.2.7).
  - `LONG` 매크로만 있는 버튼을 짧게 누르면 진단 카드에 `차단 — 길게(0.4초 이상) 눌러야 실행됩니다`를 남깁니다.
  - 두 번째 탭에서 `TRIPLE` 매크로가 없으면(`MacroStore.hasTripleBinding`) 280ms를 더 기다리지 않고 바로 `DOUBLE`을 실행합니다.
  - 그 외 → `SINGLE`
- 실행할 매크로 선택: `store.find(keyCode, pressType, foregroundPackage)` — 앱을 지정한 매크로가 우선, 없으면 "모든 앱" 매크로.
- 포그라운드 앱: `rootInActiveWindow?.packageName`. null이면 "모든 앱" 매크로만 사용.

## 2-1. 최근 키 입력 진단 (`data/KeyDiagnostics.kt`, 0.2.5)

- `LastKeyReport(keyName, deviceName, external, virtualDevice, passed, verdict, atMillis)`. `keyName`은 `KeyEvent.keyCodeToString(keyCode)`에서 `KEYCODE_`를 뗀 이름.
- `onKeyEvent`에서 `ACTION_DOWN` + `repeatCount == 0`(누름 시작)마다 매크로 실행 여부와 무관하게 한 건 기록합니다. `verdict`는 통과/차단 사유 전문(예: `차단 — 폰 본체 버튼 · gpio-keys`, `차단 — 이 버튼에 맞는 매크로가 없습니다 · 화면 앞 앱: 배민커넥트`).
- 매크로가 실제로 실행되면 `KeyDiagnostics.updateVerdict("실행 — 한 번 · 수락")`으로 같은 기록의 문구만 바꿉니다.
- `object KeyDiagnostics`가 `StateFlow<LastKeyReport?>`로 넘기고, `MainActivity`가 `collectAsState()`로 받아 `HomeScreen`의 **최근 키 입력 (리모콘 진단)** 카드에 보여 줍니다(지우기 버튼 포함).
- 학습 모드(`KeyLearn`) 중에도 같은 기록을 남깁니다(verdict `자동 인식 중`).

## 3. 동작 실행 (`service/GestureRunner.kt`, `service/TextButtonClicker.kt`, `service/AppLauncher.kt`)

- `TAP`: `dispatchGesture`로 60ms 탭.
- `SWIPE`: `dispatchGesture`로 설정 길이(최소 120ms) 스와이프.
- `AUTO_TEXT`: `TextButtonClicker.click(service, keywords)` → 성공하면 끝. 실패하고 `fallbackToCoordinate`가 true면 `start` 좌표를 탭. false면 실패 반환.
- `LAUNCH_APP`: 제스처가 아니라 `AppLauncher.launch(context, launchPackage, launchLabel)`. `packageManager.getLaunchIntentForPackage(packageName)`에 `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_RESET_TASK_IF_NEEDED`를 붙여 `startActivity`.
  - `launchPackage`가 비었거나, 런처 인텐트가 null(미설치·실행 화면 없음)이거나, `startActivity`가 예외를 던지면 **크래시 없이** `Toast`로 안내하고 `false` 반환. 리모콘 키 처리 경로라 예외를 밖으로 던지지 않는다.
  - 리모콘 키·`지금 실행` 시험 버튼 모두 `RiderAccessibilityService` → `GestureRunner.run` → `AppLauncher` 한 길로 실행된다.
  - `AndroidManifest.xml`의 `<queries>`에 `LAUNCHER` 인텐트 + 실행 앱 5개 패키지를 직접 적어 둡니다. Android 11+ 앱 조회 제한 때문에 `getLaunchIntentForPackage`가 null이 되지 않게 하려는 것이고, `QUERY_ALL_PACKAGES`나 새 권한은 추가하지 않습니다.
- `BACK`: 제스처가 아니라 `service.performGlobalAction(GLOBAL_ACTION_BACK)`. 좌표를 쓰지 않고 어느 앱에서든 그 앱의 '뒤로'와 같게 동작합니다.
- 좌표는 화면 픽셀 기준. 회전이 바뀌면 좌표가 어긋날 수 있다는 점을 UI에 안내.

## 4. 조준점 오버레이 (`service/AimOverlayService.kt`)

- `TYPE_APPLICATION_OVERLAY` 창(시작·끝) + 안내 칩 + 버튼 줄(저장/저장 안 함).
- `EXTRA_SLOT`(`AimSlot.START`/`END`/`BOTH`)로 이번에 찍을 범위를 정합니다. `START`면 시작 원만, `END`면 끝 원만 띄웁니다.
- 각 원은 88dp, 끌어다 놓으면 위치가 바뀌고 손을 떼는 순간 그 좌표를 원 안에 숫자로 보여 줍니다. 0.2.8부터 원의 중심이 뷰 정중앙이라 **보이는 원 중심 = 저장되는 좌표**입니다.
- 저장하면 `MacroStore.draftStart`/`draftEnd`에 남기고, `AimBus`로 열려 있는 편집 화면에 바로 넘깁니다. `MacroStore.recordAimCapture(slot)`로 저장 번호를 올려 두고, 앱이 다시 만들어졌으면 `MainActivity.replayAimCaptureIfNeeded()`가 돌아올 때 한 번 더 채워 줍니다.
- 좌표는 화면 전체 크기(`DisplayGeometry.sizeOf`, `maximumWindowMetrics`) 기준입니다. 창 좌표와 화면 좌표가 어긋나는 기기는 붙인 뒤 `getLocationOnScreen`으로 차이를 보정하고, 0.2.8부터는 **드래그를 끝내는 순간(ACTION_UP) 다시 읽어** 저장합니다.
- 오버레이가 떠 있는 동안 배달앱은 그대로 조작 가능해야 합니다(포커스 없는 창, 안내 칩은 터치 통과).
- 닫으면 저장된 좌표가 홈 화면에 표시됩니다.

## 5. 홈 화면 (`MainActivity.kt`, `ui/HomeScreen.kt`)

- 접근성/오버레이 권한 상태를 켜짐·꺼짐으로 보여 주고, 각 설정 화면으로 이동하는 버튼.
- 리모콘 매크로 전체 On/Off 스위치. 기기 지정과 함께 **리모콘 키 인식 범위** 타일(0.2.5, `KeyFilterDialog`)을 둡니다.
- 설정 카드 아래 **최근 키 입력 (리모콘 진단)** 카드(0.2.5). 기록이 없으면 `아직 받은 키가 없습니다` 안내.
- 조준점 띄우기 버튼(오버레이 권한 없으면 권한 화면으로).
- 마지막 좌표 표시 + 좌표로 매크로 추가.
- 매크로 목록(버튼·누름방식·동작·대상 앱·좌표)과 삭제. `AUTO_TEXT` 매크로는 좌표 대신 `찾는 글자: 수락, 배차수락`처럼, `LAUNCH_APP` 매크로는 제목에 `앱 켜기 → 배민커넥트`처럼 실행할 앱 이름을 보여 줍니다(`상세: 실행할 앱: 배민커넥트 (com.woowahan.bros)`).
- 앱이 다시 앞으로 올 때(onResume) 권한·목록을 새로 읽습니다.

## 6. 매크로 편집 화면 (`ui/MacroEditDialog.kt`)

- 버튼/누름방식/대상 앱/동작 종류를 고르고 저장. 같은 조합(`button.keyCode` + 누름방식 + 대상 앱)이 이미 있으면 덮어쓸지 묻기.
- **리모콘 버튼 영역에 "버튼 눌러서 자동 인식" 버튼**: 누르면 학습 모드 시작(`KeyLearn.start()`), 배지 `"리모콘 버튼을 한 번 눌러주세요..."` 표시. 키가 들어오면 그 keyCode로 버튼을 자동 선택하고 학습을 끝냅니다.
- **인식 결과 표시**: `인식됨: <버튼 이름> (KEYCODE_...)`, `기기: <deviceName> · 외부 리모콘` 또는 `기기: <deviceName> · 폰 내장 버튼`. 외부 기기가 아니면 "폰 본체 버튼은 리모콘으로 쓰이지 않습니다" 안내.
- 다이얼로그가 닫히거나 저장될 때 `KeyLearn.stop()`.
- **동작 종류에 `화면 버튼 자동`(AUTO_TEXT)** 선택지: 찾을 글자 칩 `수락`·`거절`·`모두 수락`·`모두 거절` + 직접 입력(쉼표 구분 여러 개). AUTO_TEXT일 때만 `못 찾으면 저장된 좌표를 누르기` 체크박스(기본 켜짐).
- **동작 종류에 `앱 켜기`(LAUNCH_APP)** 선택지: 좌표 구역을 숨기고 **실행할 앱** 선택을 보여 줍니다.
  - 빠른 칩 `LaunchApps.quick`: `배민커넥트`(`com.woowahan.bros`), `쿠팡이츠`(`com.coupang.mobile.eats.courier`), `티맵`(`com.skt.tmap.ku`), `카카오내비`(`com.locnall.KimGiSa`), `네이버 지도`(`com.nhn.android.nmap`).
  - `앱 직접 고르기` / `앱 고르기` 버튼은 기존 `AppPickerDialog`를 그대로 씁니다(그 목록의 `모든 앱`은 무시).
  - `대상 앱`(어느 앱에서 눌렀을 때 동작할지)은 `앱 켜기`에서도 그대로입니다.
  - 저장 시 `launchPackage`가 비었으면 저장을 막고 `실행할 앱을 먼저 골라 주세요.` 안내를 보여 줍니다.
- `저장`은 `start`/`end`, `keywords`, `fallbackToCoordinate`, `launchPackage`/`launchLabel`(LAUNCH_APP일 때만)을 `MacroBinding`에 담아 넘깁니다.
- **좌표 영역(모든 동작 공통)**: 조준점으로 찍기 버튼, X/Y 숫자 입력(`CoordinateField`), ±10 미세 조정(`NudgeButton`). 스와이프는 시작점·끝점을 따로 찍거나(`시작점만`/`끝점만`) 한 번에 둘 다 찍습니다(`조준점 두 개로 시작·끝 한 번에 찍기`).
- **프리셋이 좌표를 덮어쓰지 않음**: 사용자가 좌표를 손댔거나(`coordsTouched`) 기존 매크로를 편집 중이면, 프리셋을 골라도 좌표는 유지하고 방향만 맞춥니다(`alignToDirection`). 단 **정보올리기·정보내리기(세로 시트 스와이프)** 는 예외로, 0.2.6부터 프리셋을 고르면 화면 수직 중앙선(X = 화면 폭/2, 높이 84% ↔ 38%)으로 X·Y를 다시 맞춥니다. `프리셋 기본 좌표로 되돌리기` 버튼(채움 버튼, 목표 좌표 표시)으로도 언제든 되돌릴 수 있습니다.
- **대각선 경고**: 스와이프 좌표의 X가 2% 이상 다르면 편집 화면에 빨간 안내를 띄우고, 홈 매크로 카드에는 `대각선으로 잡혀 있음` 문구를 보여 줍니다.
- **조준점 부분 찍기**: 세로 시트 스와이프 프리셋에서 시작점만(또는 끝점만) 찍으면 다른 점의 X도 같은 세로선으로 맞춥니다.
- 편집 상태는 `rememberSaveable`로 저장해, 배달앱에 갔다 와 앱이 다시 만들어져도 입력값이 남습니다. `MainActivity`도 편집 중이던 매크로 id를 `onSaveInstanceState`에 남겨 다이얼로그를 되살립니다.

## 6-1. 배달 동작 프리셋 (`data/DeliveryPresets.kt`)

- `DeliveryPreset` enum: `label`, `actionType`, `keywords`, `swipeDirection`, `swipeFromY`/`swipeToY`(스와이프 기본 좌표, 화면 비율). 편집 화면 맨 위 칩이 이 목록을 그대로 그립니다.
- 목록(enum 선언 순서 = 칩 순서):

| 프리셋 | enum | 동작·찾는 글자 |
|---|---|---|
| 수락 | `ACCEPT` | AUTO_TEXT `수락, 모두수락, 모두 수락, 배차수락` |
| 거절 | `REJECT` | AUTO_TEXT `거절, 모두거절, 모두 거절` |
| 배차받기 | `TAKE_ORDER` | AUTO_TEXT `배차받기, 배차 받기, 배차` |
| 도착 (0.2.7) | `ARRIVE` | AUTO_TEXT `도착, 매장도착, 매장 도착, 픽업도착, 도착완료, 도착 완료` |
| 픽업완료 (0.2.7) | `PICKUP` | AUTO_TEXT `픽업완료, 픽업 완료, 픽업, 음식수령, 수령완료` |
| 배달완료 (0.2.4) | `COMPLETE` | AUTO_TEXT `배달완료, 배달 완료, 전달완료, 전달 완료, 완료` |
| 정보올리기 (0.2.6) | `INFO_UP` | SWIPE 위로(세로 중앙선, y 84% → 38%) |
| 정보내리기 (0.2.6) | `INFO_DOWN` | SWIPE 아래로(세로 중앙선, y 38% → 84%) |
| 오른쪽밀기 (0.2.7) | `SLIDE_RIGHT` | SWIPE 오른쪽(같은 높이 y 88%, x 18% → 86%, 350ms) |
| 이전배달확인 | `PREV_DELIVERY` | AUTO_TEXT `이전배달, 이전 배달, 배달내역, 이전내역, 내역, 배달기록, 히스토리, history` |
| 뒤로가기 | `BACK` | BACK(`GLOBAL_ACTION_BACK`) |

- AUTO_TEXT 프리셋을 고르면 `keywordsText`가 그 키워드로 채워지고 `fallbackToCoordinate`가 켜집니다.
- **키워드가 겹치지 않게 유지합니다.** `완료`는 0.2.4에서 `이전배달확인`에서 빼 `배달완료`만 씁니다(배달완료를 누를 때 이전 내역이 열리지 않도록).
- 저장된 매크로의 `preset` 이름을 읽어 홈 카드에 `프리셋: 배달완료`처럼 보여 줍니다(`DeliveryPreset.labelOf`).
- `DeliveryPreset.isVerticalSheetSwipe`(스와이프 + UP/DOWN인 프리셋), `isHorizontalSlideSwipe`(스와이프 + RIGHT인 프리셋, 0.2.7), `looksOffVerticalSwipe(binding, width)`(X가 다르거나 방향이 반대), `looksOffHorizontalSwipe(binding, height)`(0.2.7: Y가 다르거나 오른쪽→왼쪽), `resolveSwipePoints(binding, width, height)`(실행에 쓸 좌표 — 어긋나 있으면 프리셋 기본값)를 제공합니다. **`SwipeDirection.RIGHT`는 `isVerticalSheetSwipe`가 아니므로 대각선 보정이 가로 스와이프를 덮어쓰지 않습니다.**
- `MacroStore` 마이그레이션 `migrateSwipePresetDefaults`(저장 키 `swipe_default_version`, 현재 3): 0.2.0 기본값(72% ↔ 30%)과 0.2.5까지 대각선으로 꼬인 프리셋 스와이프를 한 번만 정리합니다. 사용자가 직접 맞춘 세로 스와이프는 건드리지 않습니다.
- `GestureRunner`는 스와이프 좌표를 한 번만 계산해 시각화와 `dispatchGesture`에 같은 값을 넘깁니다.

## 7. 텍스트 버튼 자동 클릭 (`service/TextButtonClicker.kt`)

- `fun click(service: AccessibilityService, keywords: List<String>): Boolean`.
- 찾는 곳: `service.rootInActiveWindow` + `service.windows`의 각 루트(중복 제거). 노드 트리를 BFS로 훑습니다(방문 노드 3000개 상한).
- 일치 판정: 노드의 `text` 또는 `contentDescription`에 키워드가 **포함**되면 일치(대소문자 무시, 앞뒤 공백 제거).
- 클릭: 일치 노드에서 위로 최대 6단계 올라가며 `isClickable && isEnabled`인 노드를 찾아 `performAction(ACTION_CLICK)`. 없으면 일치 노드의 `getBoundsInScreen` 중심을 `dispatchGesture` 60ms 탭으로 누릅니다. 크기가 0인 노드는 건너뜁니다.
- 접근성 설정(`res/xml/accessibility_service_config.xml`)의 `canRetrieveWindowContent="true"`, `accessibilityFlags`의 `flagRetrieveInteractiveWindows`는 이미 켜져 있습니다. 이 값은 끄지 않습니다.
- 배달앱이 텍스트를 노출하지 않으면 못 찾습니다 → 이때만 폴백 좌표를 씁니다.

## 8. 다음 단계(이슈로 요청할 기능)

- **M6 리모콘 버튼 자동 인식**: 위 2·6번.
- **M7 화면 '수락'/'거절' 자동 인식 클릭**: 위 7번.

## 9. 완료 기준

- `./gradlew :app:assembleDebug` 성공(GitHub Actions에서 확인).
- 앱 실행 → 권한 3개 안내 → 조준점 띄우기 → 좌표 저장 → 매크로 추가까지 크래시 없이 동작.
- 폰 본체 볼륨 버튼은 매크로가 아니라 볼륨 조절로 동작(외부 장치 필터).
- 이전 버전에서 저장한 매크로(JSON `"button": "MEDIA_PLAY"`)가 새 버전에서 그대로 읽히고 실행됨.
