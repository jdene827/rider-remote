# 기능 명세 (SPEC)

이 문서는 `ai-coder.yml`이 Gemini에게 넘기는 기준 문서입니다. 이슈 본문과 함께 읽고, 아래 규칙을 벗어나지 않게 코드를 고칩니다.

## 0. 절대 규칙

- 이 앱은 **Google Play 에 출시하는 유틸리티 앱**입니다. 계정·결제·자체 서버는 넣지 않습니다.
- **광고는 홈 화면 최하단의 배너 한 곳만** 허용합니다(1.1.0 개정). 그 밖의 광고 형태와 위치는 금지합니다.
  - 허용: `HomeScreen` 의 홈 화면 맨 아래 배너(`ads/BannerAds.kt`, Google Mobile Ads).
  - 금지: 전면·보상형·네이티브·오버레이 광고, 앱 실행/복귀/매크로 저장 직후의 자동 노출,
    조준점 오버레이·실행 시각화·다른 앱 위 광고, **접근성 서비스와 오버레이 서비스 안에서의 광고 호출**,
    매크로 실행 흐름에서의 광고 호출, 광고 시청을 조건으로 한 기능 잠금/제한.
  - 광고 로딩 실패·네트워크 단절이어도 앱의 리모콘·매크로 기능과 화면 배치는 그대로 동작해야 합니다.
    (광고를 못 받으면 배너 영역 높이가 0이 되어 빈 자리도 남기지 않습니다)
  - 1.1.10부터 디버그 빌드는 Google 공개 테스트 배너 단위, 릴리즈 빌드는 AdMob 콘솔에서 만든 실제 배너 단위(`리모콘_하단배너`)를 씁니다.
- **새 권한**: 광고를 위한 `android.permission.INTERNET` 과 `ACCESS_NETWORK_STATE` 만 추가로 허용합니다
  (1.1.0). 기존의 `SYSTEM_ALERT_WINDOW`, 접근성 서비스, `BLUETOOTH_CONNECT`, `VIBRATE` 에 더해 이 둘만 씁니다.
  이 외의 새 권한은 추가하지 않습니다. 위치·연락처·저장소 권한 금지. 백업 파일은 SAF(문서 선택기)로만 다룹니다.
  - Firebase SDK 가 라이브러리 매니페스트로 병합하는 권한(`WAKE_LOCK` 등)은 그대로 둡니다
    (매니페스트에 직접 새 권한을 적지 않습니다).
- **외부 라이브러리**: `gradle/libs.versions.toml` 의 현재 항목(Compose BOM, core-ktx, activity-compose,
  lifecycle-runtime-ktx)과 광고 SDK `com.google.android.gms:play-services-ads` 만 사용합니다(1.1.0).
  DataStore·Room·Hilt·Retrofit·WorkManager·OkHttp 등 다른 라이브러리는 금지합니다.
  - 1.2.0 예외(제이든 님 승인): Firebase `firebase-analytics`·`firebase-crashlytics`(BoM 34.0.0)와
    Gradle 플러그인 `com.google.gms.google-services`·`com.google.firebase.crashlytics` 만 추가로 허용합니다.
    크래시·최소 사용 이벤트 수집 목적이며, 이 외의 Firebase 제품(Firestore·Auth·FCM·Remote Config 등)은 금지합니다.
- 손대는 범위: `app/src/**`, `app/build.gradle.kts`, `README.md`, `SPEC.md`.
  `.github/`, `gradle.properties`, 서명 파일, `gradle/**`(`libs.versions.toml` 포함)는 수정 금지.
- 새 파일은 `app/src/main/java/com/jdene/riderremote/` 아래에만 만듭니다.
- **UI 문구 언어**: `res/values/strings.xml`(영어 기본) + `res/values-ko/strings.xml`(한국어), 추가 화면별 파일 `strings_home.xml`·`strings_macro.xml`·`strings_dialogs.xml`·`strings_toast.xml`·`strings_diag.xml`·`strings_overlay.xml`·`strings_data.xml`(각각 `values-ko` 짝). 모든 사용자 노출 문구는 `stringResource`/`getString`, enum 라벨은 `ui/Labels.kt`의 헬퍼(`presetLabel`, `actionLabel`, `pressLabel`, `triggerLabel`, `keyFilterLabel`, `keyFilterSummary`, `visualSummary`, `groupDisplayName`) 사용.
- minSdk 26, targetSdk/compileSdk 36, Kotlin 2.0.21, Compose(Material3). JDK 17.

## 1. 데이터 모델 (`data/MacroModels.kt`, `data/MacroGroup.kt`, `data/MacroStore.kt`)

- `TriggerButton`은 **enum이 아니라 data class**: `data class TriggerButton(val keyCode: Int, val label: String)`.
  - 기본 프리셋 `TriggerButton.presets`: 재생/일시정지(85), 다음(87), 이전(88), 볼륨 업(24), 볼륨 다운(25).
  - `TriggerButton.of(keyCode: Int)`: 프리셋이면 그 프리셋, 아니면 `KeyEvent.keyCodeToString(keyCode)`(예: `KEYCODE_BUTTON_1`)를 라벨로 한 새 인스턴스.
  - `fromKeyCode(keyCode): TriggerButton?`, `labelFor(keyCode): String`, `keyCodeName(keyCode): String`, `fromLegacyName(name): TriggerButton?`(예전 저장값 `MEDIA_PLAY`·`MEDIA_NEXT`·`MEDIA_PREVIOUS`·`VOLUME_UP`·`VOLUME_DOWN` 변환) 제공.
- `PressType`: 한 번(`SINGLE`), 두 번(`DOUBLE`), 세 번(`TRIPLE`), 길게(`LONG`).
- `ActionType`: `TAP("탭")`, `SWIPE("스와이프")`, `AUTO_TEXT("화면 버튼 자동")`, `LAUNCH_APP("앱 켜기")`, `BACK("뒤로가기")`.
- `MacroGroup` (`data/MacroGroup.kt`, 1.1.2): `data class MacroGroup(val id: String, val name: String = "", val enabled: Boolean = true)`.
  - 기본 그룹 상수 `MacroGroup.DEFAULT_ID = "default"`, 초기 `name = ""`(화면에서는 `R.string.group_name_default`(`미지정`/`Unassigned`)로 표시, 이름 변경 가능, 삭제 불가).
  - `toJson()` / `fromJson()` 은 `org.json` 사용.
- `MacroBinding` 필드: `button: TriggerButton`, `pressType`, `targetPackage`/`targetLabel`(null이면 모든 앱), `actionType`, `start`/`end` 좌표, `durationMs`, `enabled`, 그리고 아래 다섯 개를 추가.
  - `keywords: List<String> = emptyList()` — AUTO_TEXT에서 찾을 글자. 쉼표로 여러 개.
  - `fallbackToCoordinate: Boolean = true` — 글자를 못 찾았을 때 저장 좌표를 탭할지.
  - `launchPackage: String? = null`, `launchLabel: String? = null` — LAUNCH_APP에서 실행할 앱. 둘 다 기본값이 있어 이전 저장본과 호환됩니다.
  - `groupId: String = MacroGroup.DEFAULT_ID` (1.1.2) — 속한 그룹 id. 비어 있거나 `"null"`이면 기본 그룹으로 읽습니다.
  - `launchDisplayName`(계산 프로퍼티): 라벨 → 패키지 → `"앱 미지정"` 순서로 보여 줄 이름을 만든다.
- JSON 저장 키: `keyCode`(Int), `buttonLabel`(String), `keywords`(JSONArray), `fallbackToCoordinate`(Boolean), `launchPackage`, `launchLabel`(없으면 `null`), `groupId`(String, 없으면 `"default"`). **예전 JSON(`"button": "MEDIA_PLAY"`만 있음)과 이전 버전 JSON(`launch*`·`groupId` 키 없음)도 그대로 읽혀야 합니다.**
- 매크로가 같은지 판정할 때는 `button.keyCode`로 비교합니다.

- `MacroStore`: `showExecutionVisual: Boolean`(기본 `true`, 키 `show_execution_visual`), `enabled`, `remoteDeviceName`, 매크로 JSON…
- `MacroStore` 그룹(1.1.2):
  - `groups()` / `saveGroups(groups)` (키 `macro_groups`), 기본 그룹은 항상 맨 앞에 포함.
  - `addGroup(name)`, `renameGroup(id, name)`, `deleteGroup(id)`(기본 그룹 삭제 불가, 삭제 시 속한 매크로는 기본 그룹으로 이동).
  - `setGroupEnabled(id, enabled)`, `isGroupEnabled(groupId)`(목록에 없으면 기본 그룹 상태 → `true`).
  - `collapsedGroupIds()` / `setGroupCollapsed(id, collapsed)` (키 `collapsed_groups`).
  - **실행 차단**: `hasBindingFor`, `hasPressBinding`, `find` 는 `it.enabled && isGroupEnabled(it.groupId)` 를 함께 확인해 꺼진 그룹의 매크로를 후보에서 제외합니다.
- `MacroStore` 시각화 모양: `visualDurationMs`(기본 500, 범위 200~1500, 키 `visual_duration_ms`), `visualColorArgb`(기본 `0xFF2AC1BC` 민트, 키 `visual_color_argb`), `visualAlphaPercent`(기본 85, 범위 20~100, 키 `visual_alpha_percent`). 읽고 쓸 때 항상 범위로 클램프합니다. `visualStyle: VisualStyle`로 세 값을 한 번에 읽고, `saveVisualStyle(style)`로 한 번에 저장합니다.

## 1-1. 매크로 실행 시각화 (`service/ExecutionVisual.kt`, `data/VisualStyle.kt`)

- 옵션: `MacroStore.showExecutionVisual` 기본 `true`. 홈 화면 **매크로 실행 시각화** 스위치로 켜고 끕니다(오버레이 권한이 없으면 꺼진 것처럼 보입니다).
- `Settings.canDrawOverlays(context)`가 false거나 옵션이 꺼져 있으면 아무것도 띄우지 않고 바로 끝냅니다.
- 모양: `VisualStyle(durationMs, colorArgb, alphaPercent)`가 표시 시간·색·투명도를 들고 있습니다. 기본 500ms · `#2AC1BC` · 85%이고, `clampedDurationMs`(200~1500), `clampedAlphaPercent`(20~100), `alphaScale`(0.2~1.0), `summary`, 색상 팔레트 `VisualStyle.palette` 제공.
- 홈 화면 **시각화 모양** 줄에 현재 요약과 `꾸미기` 버튼이 있고(`ui/VisualStyleDialog.kt`), 시각화가 꺼져 있어도 모양은 미리 맞출 수 있습니다. 다이얼로그: 표시 시간 슬라이더(0.2~1.5초)·색상 칩 7개·투명도 슬라이더(20~100%)·미리보기·`화면에서 테스트`.
- `ExecutionVisual.testTap(context, x, y, label, style)`은 다이얼로그의 `화면에서 테스트`용입니다.
- 표시 창: `TYPE_APPLICATION_OVERLAY`, `MATCH_PARENT`, `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, `PixelFormat.TRANSLUCENT`. `layoutInDisplayCutoutMode` = `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`(Android 11+) / `SHORT_EDGES`(Android 9+). 실제 화면 제스처 전달을 가로채지 않습니다.
- **화면 원점 보정** — 오버레이 창의 `(0,0)`은 기기에 따라 화면 `(0,0)`보다 아래일 수 있습니다. `VisualView.onDraw`가 매 프레임 `view.getLocationOnScreen(loc)`으로 실제 화면 원점을 읽고 `canvas.translate(-loc[0], -loc[1])`로 되돌린 뒤 그립니다.
- 표시 시간은 설정값입니다. `ValueAnimator`를 쓰지 않고 메인 `Handler`로 직접 계산하며 그리며, `postDelayed(remove, durationMs)` 안전 타이머로 반드시 제거합니다.
- 제거는 `removeViewImmediate`. 새 시각화가 오면 이전 창과 콜백을 모두 먼저 정리합니다.
- 모든 추가·제거는 메인 스레드에서만 하고(`onMain`), 서비스 `onDestroy`에서는 `ExecutionVisual.dismissAll()`로 남은 창을 지웁니다.
- 모양: `TAP`/`AUTO_TEXT`는 리플 + 라벨, `SWIPE`는 시작→끝 선·화살촉·점, `LAUNCH_APP`/`BACK`은 상단 중앙 알약 배지.
- 창을 못 붙이는 기기·상태에서도 예외를 밖으로 던지지 않습니다(`runCatching`).

## 1-2. 소리·진동 없음

- 소리를 내는 코드를 두지 않습니다: `ToneGenerator`, `SoundPool`, `MediaPlayer`, `RingtoneManager`, `AudioManager.playSoundEffect` 사용 금지.
- `Vibrator`/`VibrationEffect` 사용 금지(진동 피드백 없음).
- 앱 테마 `Theme.RiderRemote`에 `android:soundEffectsEnabled=false`. 오버레이 뷰도 `isSoundEffectsEnabled = false`.

## 1-3. 디자인 기준

- `ui/theme/Theme.kt`의 `RiderPalette`: 배경 `#090D16`, 카드 `#131B2E`, 올라온 면 `#1E293B`, 테두리 `#334155`, 포인트 시안 `#00F0FF` · 블루 `#0A84FF` · 스카이 `#38BDF8`. 라이트 모드는 같은 색 계열의 밝은 값(`#F4F7FC`, `#FFFFFF`, 진한 시안 `#007A87` 등).
- 홈 헤더: `Remote Switch` / `블루투스 리모콘 스위치` + `v<versionName>` 알약, 그 아래 `접근성/오버레이/시각화` 상태 칩.
- 매크로 카드: 대상 앱 색 배지, 트리거 알약, 동작 제목, 구분선 아래 아이콘 액션.

## 1-4. 디버그 서명 고정

- `app/debug.keystore`를 **저장소에 커밋해 둡니다.** 절대 교체·삭제하지 않습니다.
- `app/build.gradle.kts`의 `signingConfigs.getByName("debug")` 설정 고정.

## 2. 리모콘 키 처리 (`service/RiderAccessibilityService.kt`)

- 어떤 키를 받을지는 `data/RemoteKeyFilter.kt`의 `RemoteKeyFilter.decide(event, mode, wantedDeviceName)`가 정합니다.
- `MacroStore.keyFilterMode` (기본 `INCLUDE_VIRTUAL`). 홈 화면 설정 타일 **리모콘 키 인식 범위 → 변경**이 `ui/KeyFilterDialog.kt`로 세 모드(가상·미디어 포함, 외부 기기만, 폰 본체 버튼까지 전부)를 고르게 합니다.
- 막은 키는 **반드시 `false`를 반환**해 폰 본체 버튼이 평소대로 동작하게 합니다.
- **학습 모드(버튼 자동 인식)**: `data/KeyLearn.kt`의 `object KeyLearn`.
- 목록에 없는 keyCode도 `TriggerButton.of(keyCode)`로 처리합니다. 단 해당 keyCode에 켜진 매크로가 없으면 이벤트를 소비하지 않고 `false`를 반환합니다.
- 같은 버튼 판정:
  - 280ms 안에 두 번 → `DOUBLE`, 세 번 → `TRIPLE`
  - 420ms 이상 누르고 있으면 → `LONG`
  - `ACTION_DOWN`은 `isDown`으로 중복을 걸러 길게 누르기 타이머를 다시 걸지 않습니다.
  - 두 번째 탭에서 `TRIPLE` 매크로가 없으면 바로 `DOUBLE`을 실행합니다.

## 2-1. 최근 키 입력 진단 (`data/KeyDiagnostics.kt`)

- `LastKeyReport(keyName, deviceName, external, virtualDevice, passed, verdict, atMillis)`.
- `onKeyEvent`에서 `ACTION_DOWN` + `repeatCount == 0`마다 기록. `object KeyDiagnostics`가 `StateFlow<LastKeyReport?>`로 넘기고 `MainActivity`가 `HomeScreen`의 **최근 키 입력 (리모콘 진단)** 카드에 보여 줍니다.

## 3. 동작 실행 (`service/GestureRunner.kt`, `service/TextButtonClicker.kt`, `service/AppLauncher.kt`)

- `TAP`: `dispatchGesture`로 60ms 탭.
- `SWIPE`: `dispatchGesture`로 스와이프.
- `AUTO_TEXT`: `TextButtonClicker.click(service, keywords)` → 성공하면 끝. 실패하고 `fallbackToCoordinate`가 true면 좌표 탭.
- `LAUNCH_APP`: `AppLauncher.launch(context, launchPackage, launchLabel)`. `packageManager.getLaunchIntentForPackage` + `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_RESET_TASK_IF_NEEDED`. `queries`에 내비/지도 앱 패키지 + LAUNCHER 선언.
- `BACK`: `service.performGlobalAction(GLOBAL_ACTION_BACK)`.

## 4. 조준점 오버레이 (`service/AimOverlayService.kt`)

- `TYPE_APPLICATION_OVERLAY` 창 + 안내 칩 + 버튼 줄.
- `EXTRA_SLOT`(`AimSlot.START`/`END`/`BOTH`)로 범위 정함. 88dp 원, 드래그 후 손을 떼는 순간 좌표를 다시 읽어 저장.
- 저장하면 `MacroStore.draftStart`/`draftEnd`에 남기고 `AimBus`로 전달.
- **조준점의 시작 위치(1.1.1)** — 아래 순서로 실제 저장된 자리에 미리 놓입니다.
  1. 인텐트로 받은 씨앗 좌표 `EXTRA_SEED_START_X/Y`·`EXTRA_SEED_END_X/Y`
     (매크로 편집 화면이 그 매크로에 **저장된 좌표**를 실어 보냅니다)
  2. `MacroStore.draftStart`/`draftEnd` (마지막으로 조준점으로 찍어 둔 좌표)
  3. `MacroStore.lastSavedBinding()`의 좌표 (마지막으로 저장한 매크로)
  4. 위가 모두 없을 때만 기본값 `(화면 중앙, 높이 SHEET_HANDLE_Y)` / `(화면 중앙, SHEET_TOP_Y)`
- 쓸 수 있는 좌표 판정은 `ScreenPoint.isUsableOnScreen(width, height)` — `(0, 0)` 이나 화면 밖 값은
  "저장된 좌표 없음"으로 보고 다음 후보로 넘어갑니다.
- 이미 조준점이 떠 있는 상태에서 다시 부르면, 그 자리에 그대로 두지 않고 기존 창을 걷어 낸 뒤
  새 씨앗 좌표 자리로 다시 그립니다.
- **조준점 옆 `✓ 저장` 칩(1.2.0)** — 각 조준점 마커 바로 옆(오른쪽 아래 모서리 근처)에 알약 모양의 `✓ 저장` 칩을 붙여, 드래그한 손가락에서 바로 저장할 수 있습니다. 마커와 함께 움직이며, 위쪽 안내판 저장 버튼과 동일한 동작(`saveAndClose()`)을 수행합니다.
- **좌표 기준(1.1.1 수정)** — 저장 좌표는 `getLocationOnScreen`이 읽는 **화면 전체 절대 픽셀**입니다.
  `TYPE_APPLICATION_OVERLAY` 창은 `FLAG_LAYOUT_IN_SCREEN` 없이 붙이면 창의 y 원점이 상태바 아래에서
  시작해, `params.y`에 저장 좌표를 넣으면 상태바 높이만큼 아래에 그려집니다(실기기 S24 울트라 QHD+:
  `403` → `532`, 차이 129px). 그래서 조준점 창은 `FLAG_LAYOUT_IN_SCREEN` +
  `layoutInDisplayCutoutMode`(API 30+ `ALWAYS`, 28~29 `SHORT_EDGES`)로 화면 위쪽 끝까지 펼치고,
  창을 붙인 뒤 `getLocationOnScreen`으로 실제 화면 원점 차이를 재서 그 차이만큼 `params`를 한 번 더
  옮깁니다. 두 방식이 모두 적용되어도 결과는 같고(차이가 0이면 옮기지 않음), 조준점 중심·좌표 라벨이
  저장 좌표와 일치하며, 그 자리에서 다시 저장하면 같은 좌표가 그대로 남습니다.
  안내 칩·저장 버튼 창은 좌표와 무관하므로 상태바 아래에 그대로 둡니다.

## 5. 화면 구조 · 설정 탭 (`MainActivity.kt`, `ui/HomeScreen.kt`)

- 1.2.0: 하단 탭 두 개 — `보드`(기본, `ui/BoardScreen.kt`) / `설정`(`HomeScreen`). `MainActivity` 가
  `Column { Box(weight 1f) { 보드 또는 설정 }, NavigationBar { 보드 / 설정 }, HomeBannerAd() }` 로 놓고
  선택 탭은 `rememberSaveable` 로 기억합니다. 다이얼로그들은 탭 위에 뜨고 콜백은 그대로입니다.
- 설정 탭(`HomeScreen`): 접근성/오버레이 권한 상태, 리모콘 매크로 스위치, 리모콘 키 인식 범위, 최근 키 입력 진단, 조준점 띄우기, 마지막 좌표 표시, 그룹별 매크로 목록(접기/펼치기·그룹 ON/OFF·그룹 관리).
- **필수 안내(1.1.1)**: 상태 칩 바로 아래에 `home_required_remote_title`·`home_required_remote_message`·
  `home_required_remote_hint` 로 된 카드형 배너를 둡니다(한/영). 이 앱은 외부 블루투스 리모콘/스위치가
  있어야 동작한다는 사실을 첫 화면에서 알리는 것이 목적이라, 닫기 버튼이나 조건부 숨김을 두지 않습니다.
  동작을 가로막지 않도록 누를 수 없는 안내 전용입니다.

## 5-1. 커스텀 리모콘 보드 (1.2.0, `ui/BoardScreen.kt`)

- 상단: `리모콘 보드` 제목 + `키 등록` 버튼(`ui/KeyRegisterDialog.kt`), 그 아래 그룹 선택 칩 줄(`LazyRow`,
  기본 그룹 `미지정` 포함). 선택 그룹은 `rememberSaveable` 로 기억하고, 삭제된 그룹이면 기본 그룹으로 돌아갑니다.
- 본문: `LazyVerticalGrid(3열)`, 타일 높이 100dp. 저장 순서 그대로 놓고, 마지막에 `+` 타일(새 매크로).
  - 타일 내용: 대상 앱 색 점(`RiderPalette.accentFor`), 리모콘 키 이름(`triggerLabel`), 동작 이름
    (`presetLabel` 우선, 없으면 `actionLabel`), 누름 방식 배지(`pressLabel`, `SINGLE` 이 아닐 때),
    대상 앱 요약(`targetSummaryText`), 꺼진 매크로·그룹은 알파 0.4 + `꺼짐` 배지(`board_off_badge`).
  - 탭 = 편집, 길게 누르기 = 메뉴(`편집`·`복사`·`테스트`·`앞으로 이동`·`뒤로 이동`·`삭제`).
  - 순서 바꾸기: 길게 누른 뒤 끌면 `MacroStore` 의 기존 순서 이동 API(`onMoveMacro(groupId, from, to)`)로
    저장합니다. 3열이므로 세로 한 칸 = 3칸 이동, 가로로 타일 폭의 절반 이상 끌면 ±1칸입니다.
- **리모콘 키 등록(1.2.0)**: `data/RegisteredKey.kt`(`keyCode`·`label`·`deviceName`·`isExternal`·`registeredAt`,
  `displayLabel`)를 `MacroStore` 의 `registered_keys`(JSON 배열)에 저장합니다. `registeredKeys()`·
  `addRegisteredKey()`(같은 keyCode 면 갱신, 중복 없음)·`renameRegisteredKey()`·`removeRegisteredKey()`.
  `KeyLearn` 으로 감지한 키를 등록하고, `기본 5키 추가` 로 `TriggerButton.presets` 를 한 번에 넣을 수 있습니다.
  매크로 JSON·백업 형식은 바뀌지 않습니다.

## 6. 매크로 편집 화면 (`ui/MacroEditDialog.kt`, `ui/edit/MacroEditorAdvanced.kt`)

- 1.2.0: `AlertDialog` 대신 **큰 화면 `Dialog`**(`usePlatformDefaultWidth = false`, 폭 94%·높이 90%)를 씁니다.
  제목 줄(제목 + `×` 닫기) → **본문만 스크롤** → 하단 고정 줄(`취소`·`저장`) 순서라 저장 버튼을 찾아 스크롤하지 않습니다.
- 본문 순서(위에서 아래로 한 번만 읽으면 되게):
  1. **빠른 설정** — `DeliveryPreset` 8종 칩(선택 시 설명 문구).
  2. **리모콘 키** — 등록된 키(`RegisteredKey.displayLabel`)가 먼저, 아직 등록하지 않은 프리셋이 뒤에 오고,
     오른쪽 `+ 키 등록`(`onRegisterKeys`)으로 `KeyRegisterDialog` 를 엽니다. `버튼 자동 인식`(`KeyLearn`)으로
     감지한 키는 매크로 버튼으로 쓰이고 동시에 `onLearnKey` 로 등록 목록에도 남습니다.
  3. **누름 방식** — 한 번/두 번/세 번/길게.
  4. **동작** — `ActionType` 5종 칩(1.2.0에 고급에서 앞으로 나옴). 고른 동작의 세부(스와이프 시간·찾는 글자·
     앱 켜기 대상·뒤로가기 안내)만 바로 아래에 보입니다.
  5. **대상 앱** — 요약 카드 + `변경`(`AppPickerDialog` 다중 선택).
  6. **좌표** — 저장된 좌표 안내·현재 좌표 요약·조준점 버튼(`조준점으로`, `시작점만`, `끝점만`).
  7. **고급 설정**(접이식, 기본 접힘) — 그룹 선택(+그룹 앱을 대상 앱으로 넣기), 좌표 숫자 입력(X/Y ±10 미세 조정),
     `프리셋 기본 좌표로 되돌리기`, `최근 찍은 좌표 불러오기`.
- 저장 시 `MacroBinding` 조립, 중복 판정(같은 그룹 + 같은 keyCode + 같은 누름 방식 + 같은 대상 앱 집합),
  덮어쓰기 확인, `KeyLearn.stop()`, `AimBus` 수신, 프리셋 좌표 규칙(`coordsTouched`·`applyPoints`·`alignToDirection`)은
  1.1.x와 동일합니다.
- 작은 부품(`SectionTitle`·`PointEditor`·`CoordinateField`·`NudgeButton`)은 `ui/edit/MacroEditorAdvanced.kt` 로 분리했습니다.
- 프리셋을 골라도 사용자가 맞춘 좌표는 유지(단 스와이프 프리셋은 수직 중앙선/가로선 기본값으로 맞춤). `프리셋 기본 좌표로 되돌리기` 버튼 제공.
- **저장된 좌표에서 시작(1.1.1)**: 기존 매크로를 편집할 때 숫자 칸은 그 매크로의 저장 좌표
  (`startX/Y`, 스와이프는 `endX/Y` 포함)로 채워지고, `조준점으로 위치 찍기`·`시작점만 찍기`·`끝점만 찍기`도
  그 좌표를 씨앗으로 넘겨 조준점이 저장된 자리에서 열립니다. 좌표가 `(0, 0)` 이거나 화면 밖인
  예전 저장본, 그리고 좌표가 없는 새 매크로에서만 기본값(마지막 좌표 → 화면 중앙)을 씁니다.
  좌표 구역에는 `macro_aim_saved_hint`/`macro_aim_saved_hint_swipe` 로 어느 좌표에서 열리는지 적어 둡니다.

## 6-1. 유틸리티 프리셋 8종 (`data/DeliveryPresets.kt`)

- `DeliveryPreset` enum: `label`, `actionType`, `keywords`, `swipeDirection`, `swipeFromY`/`swipeToY`, `swipeFromX`/`swipeToX`.

| 프리셋 | enum | 동작·찾는 글자 |
|---|---|---|
| 확인 | `CONFIRM` | AUTO_TEXT `확인, 확인하기, 동의, OK, Confirm` |
| 취소 | `CANCEL` | AUTO_TEXT `취소, 취소하기, Cancel, Dismiss` |
| 선택 | `SELECT` | AUTO_TEXT `선택, 선택하기, Select, Choose` |
| 위로 밀기 | `SWIPE_UP` | SWIPE UP (세로 중앙선, y 0.84 → 0.38) |
| 아래로 밀기 | `SWIPE_DOWN` | SWIPE DOWN (y 0.38 → 0.84) |
| 오른쪽 밀기 | `SWIPE_RIGHT` | SWIPE RIGHT (y 0.88 고정, x 0.18 → 0.86, 350ms) |
| 뒤로가기 | `BACK` | BACK (`GLOBAL_ACTION_BACK`) |
| 앱 열기 | `LAUNCH` | LAUNCH_APP |

- 예전 저장 이름 매핑(`ACCEPT→CONFIRM`, `REJECT→CANCEL`, `TAKE_ORDER→SELECT`, `INFO_UP→SWIPE_UP`, `INFO_DOWN→SWIPE_DOWN`, `SLIDE_RIGHT→SWIPE_RIGHT`) 지원.

## 7. 텍스트 버튼 자동 클릭 (`service/TextButtonClicker.kt`)

- 노드 트리 BFS 순회, 키워드 포함 일치 판정, 부모 탐색 클릭 또는 좌표 탭.

## 9. 완료 기준

- `./gradlew :app:assembleDebug` 성공.
- 앱 실행 → 권한 안내 → 조준점 → 좌표 저장 → 매크로 추가 동작.
- 폰 본체 볼륨 버튼은 볼륨 조절로 정상 동작.
- 이전 버전에서 저장한 매크로가 새 버전에서 그대로 읽히고 실행됨.

## 10. 홈 화면 배너 광고 (1.1.0, `ads/BannerAds.kt`)

- 위치(1.2.0): `MainActivity` 의 탭 바(`NavigationBar`) **바로 위**, 앱 전체에서 한 곳. 보드·설정 두 탭 모두에서 보입니다.
  (시스템 내비게이션 바에 가리지 않게 탭 바 아래가 아니라 위에 둡니다. `HomeScreen` 의 `Scaffold(bottomBar)` 에는
  더 이상 배너를 넣지 않습니다 — 배너는 앱 전체에서 하나입니다.)
  스크롤되는 본문과 분리된 독립 레이아웃이라 매크로 카드·버튼·조준점 좌표 계산에 영향을 주지 않습니다.
- `AndroidView` 로 `AdView` 하나만 부릅니다. `AdSize.BANNER`(320x50dp), 단위 ID 는
  `AdUnits.BANNER`(디버그 빌드 = Google 공개 테스트 배너 `ca-app-pub-3940256099942544/6300978111`, 릴리즈 빌드 = 실제 배너 `ca-app-pub-1638720085697677/9984682989`).
- 광고를 받으면 50dp, `onAdFailedToLoad` 면 0dp 로 접혀 빈 자리가 남지 않습니다.
- `onRelease` 에서 `adListener = null` 후 `destroy()`. 컴포지션을 벗어나면 다시 부르지 않습니다.
- `RiderRemoteApp.onCreate` 에서 `MobileAds.initialize(this)` 를 `runCatching` 으로 감싸 부릅니다.
  광고 SDK 초기화 실패가 앱 시작을 막지 않습니다.
- 매니페스트: `com.google.android.gms.ads.APPLICATION_ID` meta-data 필수(1.1.10부터 실제 앱 ID `ca-app-pub-1638720085697677~1875751960`).
- 접근성 서비스(`RiderAccessibilityService`)·조준점 오버레이(`AimOverlayService`)·실행 시각화
  (`ExecutionVisual`) 코드에는 광고 관련 import/호출을 두지 않습니다.

## 11. 매크로 설정 백업/복원 (1.1.0, 1.1.2 개정, `data/MacroBackup.kt`)

- 내보내기: `ActivityResultContracts.CreateDocument("application/json")` → 파일 이름 기본값
  `remote-switch-settings-yyyyMMdd-HHmm.json`. 쓰기는 백그라운드 스레드에서 하고, 성공하면 토스트.
- 불러오기: `ActivityResultContracts.OpenDocument()` 로 고른 파일을 읽어 **먼저 검사**한 뒤,
  "기존 매크로 N개를 바꿉니다" 확인 다이얼로그를 거쳐 저장합니다(덮어쓰기 전 확인 필수).
- 파일 형식: `format`(`remote-switch-settings`), `formatVersion`(2), `versionName`/`versionCode`,
  `exportedAt`(UTC ISO), `macroCount`, `groups`(각 항목은 `MacroGroup.toJson()`),
  `macros`(각 항목은 `MacroBinding.toJson()`, `groupId` 포함),
  `settings`(`enabled`, `remoteDeviceName`, `keyFilterMode`, `showExecutionVisual`, `visualStyle`).
- 읽을 때: `formatVersion` 이 `FORMAT_VERSION`(2)보다 크면 거부하며, `formatVersion == 1`(1.1.0·1.1.1 백업)도
  그대로 읽힙니다. `groups` 배열이 없거나 비어 있으면 기본 그룹 하나로 채우고, 매크로의 `groupId` 가
  읽은 그룹 목록에 없으면 기본 그룹으로 맞춥니다. `macros`/`bindings` 배열 또는 배열만 있는 파일 허용.
  `keyCode` 가 없거나 0 이하인 항목, 파싱이 깨진 항목은 건너뛰고 개수를 사용자에게 알립니다.
  `id` 가 비어 있으면 새 UUID 를 붙입니다.
- 적용: 매크로 목록은 통째로 교체(`saveBindings`). 설정은 `enabled`·`keyFilterMode`·
  `showExecutionVisual`·`visualStyle` 만 적용하고, **`remoteDeviceName` 은 이 폰 값을 그대로 둡니다**
  (다른 폰의 리모콘 이름을 덮어쓰기하면 키를 하나도 못 받는 상태가 될 수 있음). 그룹 목록(`groups`)은
  함께 저장하고, 매크로의 `groupId` 가 그 목록에 없으면 기본 그룹으로 맞춥니다.
- 적용·내보내기 성공 시 `MacroStore.lastBackupAtMillis` 를 남기고 홈 화면에 "마지막 백업"으로 보여 줍니다.
- UI: 홈 화면 매크로 목록 아래 **매크로 백업** 카드 — `설정 내보내기` / `설정 불러오기` 버튼,
  파일 형식 안내(패키지명 등 기기 정보가 JSON 에 들어간다는 점 포함). 흐름: `MainActivity` 의
  런처·핸들러, 다이얼로그는 `ui/BackupImportDialog.kt`.

## 12. 필수 안내 문구와 저장 좌표 조준점 (1.1.1)

- **외부 블루투스 리모콘 필수 안내**: 홈 화면 상단(상태 칩 바로 아래)에 안내 카드를 둡니다.
  - 한국어(`res/values-ko/`): "이 앱은 외부 블루투스 리모콘/스위치 기기와 연결해야 작동합니다."
  - 영어(`res/values/`, 기본): "An external Bluetooth remote or switch device is required for this app to work."
  - 문구는 `strings_home.xml` 의 `home_required_remote_title`·`home_required_remote_message`·`home_required_remote_hint`
    세 개로 나누어 두고, 모든 값은 `stringResource` 로만 읽습니다. 조건부 숨김·닫기 버튼은 두지 않습니다.
- **매크로 편집 시 조준점 위치**: 조준점은 그 매크로에 저장된 좌표에서 열립니다(4장·6장 참고).
  새 매크로이거나 저장된 좌표가 `(0, 0)`·화면 밖이면 마지막으로 찍은 좌표 → 화면 중앙 순서로 대체합니다.
- **조준점 Y좌표 상태바 오차 수정**: 조준점 창을 화면 전체 기준으로 펼쳐 저장 좌표와 픽셀 단위로 맞춥니다
  (4장 "좌표 기준" 참고). 저장 좌표를 넘겨 열었을 때 조준점 중심·좌표 라벨이 그 좌표와 같고, 다시 열어도
  같은 픽셀에 놓입니다.
- `MacroStore.lastSavedBindingId`(키 `last_saved_binding_id`)로 마지막으로 저장한 매크로를 기억하고,
  `MacroStore.lastSavedBinding()` 으로 그 매크로를 읽습니다. 이 값이 비어 있거나 지워진 매크로를
  가리키면 목록의 마지막 항목을, 그것도 없으면 `null` 을 돌려줍니다.

## 13. 매크로 그룹 — 접기/펼치기 · 그룹 ON/OFF (1.1.2)

- 모델: `data/MacroGroup.kt` 의 `MacroGroup(id, name = "", enabled = true)`. 기본 그룹 `id = "default"` 는
  항상 존재하고 삭제할 수 없으며, `name` 이 비어 있으면 `R.string.group_name_default`(`미지정` / `Unassigned`)로
  표시합니다. `MacroBinding.groupId` 가 비어 있거나 `"null"` 이면 기본 그룹으로 읽습니다(1.0·1.1.0·1.1.1 저장본 호환).
- 저장: `MacroStore` 의 `macro_groups`(JSON 배열), 접힘 상태는 `collapsed_groups`(문자열 집합).
  `addGroup`·`renameGroup`·`deleteGroup`(삭제 시 그 그룹 매크로는 기본 그룹으로 이동)·`setGroupEnabled`·
  `isGroupEnabled`·`collapsedGroupIds`·`setGroupCollapsed` 를 둡니다.
- 홈 화면(`ui/HomeScreen.kt`): 매크로 목록은 그룹별 묶음이고, 그룹 헤더(`GroupHeader`)에 이름·
  개수(`home_group_count`)·접기/펼치기 화살표(`home_group_expand`·`home_group_collapse`)·그룹 ON/OFF
  `Switch`(`home_group_toggle`)를 놓습니다. 접힌 그룹은 매크로 카드를 그리지 않습니다. 목록 제목 줄의
  `home_group_manage`(`그룹 관리`) 버튼으로 `ui/MacroGroupDialog.kt`(추가·이름 변경·삭제 확인)를 엽니다.
- 편집: `ui/MacroEditDialog.kt` 의 `그룹` 구역에서 `FilterChip` 으로 그룹을 고르고, 저장 시
  `MacroBinding.groupId` 에 들어갑니다.
- 실행 차단: 접근성 서비스가 쓰는 `MacroStore.find`·`hasBindingFor`·`hasPressBinding` 이 그룹이 꺼진
  매크로를 후보에서 제외합니다(`isGroupEnabled`). 그룹을 끄면 매크로를 지우지 않고 그 그룹만 실행에서 빠집니다.
- 백업: 11장 참고 — `formatVersion` 2, `groups` 배열 추가, 1(1.1.0·1.1.1) 파일도 그대로 복원.
- 버전은 `1.1.2` (versionCode 14)입니다.

## 14. 다중 대상 앱 · 그룹별 앱 자동 ON/OFF · 복사 · 편집 화면 단순화 (1.1.3)

- **대상 앱 다중 선택** — `MacroBinding` 에 `extraTargetPackages: List<String>`·`extraTargetLabels: List<String>`
  추가(첫 앱은 기존 `targetPackage`/`targetLabel`, 두 목록은 같은 길이·순서). `allTargetPackages`(첫 앱 + extra,
  공백·`"null"`·중복 제거), `isAllApps`, `matchesForeground(foregroundPackage)` 헬퍼를 두고,
  `MacroStore.find`·`hasBindingFor`·`hasPressBinding` 이 모두 `matchesForeground` 로 앱을 판정합니다.
  표시용 요약은 `ui/Labels.kt` 의 `targetSummaryText(binding)`(앱 0 → `common_all_apps`, 1 → 라벨,
  2 이상 → `macro_target_summary_more`).
- **앱 선택 창 다중 모드** — `ui/AppPickerDialog.kt`: `preselectedPackages`, `multiSelect`, `onSelectApps`
  (그리고 기존 호출 호환용 `onSelectApp`). 다중 모드에서 확인 버튼은 `app_picker_confirm`(선택 개수).
- **그룹 앱 자동 ON/OFF** — `MacroGroup` 에 `packageNames`, `packageLabels`, `autoToggleByApp` 추가.
  `MacroStore.setGroupApps`·`setGroupAutoToggle`·`applyForegroundPackage(packageName): Boolean`.
  `applyForegroundPackage` 는 `autoToggleByApp && packageNames.isNotEmpty()` 인 그룹만
  `enabled = (packageName in packageNames)` 로 계산하고, 실제로 달라진 그룹이 있을 때만 한 번 저장합니다.
  `service/RiderAccessibilityService.onAccessibilityEvent` 가 `TYPE_WINDOW_STATE_CHANGED` 마다 이를 호출하고,
  상태가 바뀌면 `data/GroupStateBus.publish()` 로 화면에 알립니다(지정 앱이 없는 그룹은 수동 ON/OFF 유지).
- **매크로 복사** — 홈 화면 `MacroCard` 를 `combinedClickable(onClick = 편집, onLongClick = 복사)` 로.
  복사본은 같은 그룹·설정에 새 `id`(UUID)로 만들어지고, 바로 편집 창이 열려 리모콘 키를 바꿀 수 있습니다.
- **'빠른 추가' 제거** — 마지막 좌표 카드는 좌표만 표시하고, `MainActivity.quickAddMacro()` 를 없앴습니다.
- **편집 화면 단순화** — 첫 화면에는 동작 프리셋·리모콘 키(자동 인식)·누름 방식·대상 앱·좌표와 조준점
  버튼만 두고, 그룹·동작 종류·스와이프 시간·찾는 글자·실행 앱·좌표 직접 입력은 `세부 설정`
  (`macro_section_details`·`macro_details_expand`·`macro_details_collapse`) 접이식으로 옮겼습니다.
  기본값과 다른 값을 가진 매크로를 편집할 때는 펼친 상태로 열립니다. 함수 시그니처는 그대로입니다.
- **백업** — `formatVersion` 3. 그룹의 `packageNames`·`packageLabels`·`autoToggleByApp` 과 매크로의
  `extraTargetPackages`·`extraTargetLabels` 를 저장하고, 1·2(1.1.0~1.1.2) 파일은 필드가 없으면 기본값으로 복원합니다.
- 새 문자열은 `res/values/strings_v113.xml`·`res/values-ko/strings_v113.xml` 에 모아 두었습니다.
- 버전은 `1.1.3` (versionCode 15)입니다.

## 15. 카드 메뉴(복사·편집·삭제) · 손잡이 드래그 순서 이동 · 복사 안전화 (1.1.4)

- **카드 롱프레스 메뉴** — `ui/HomeScreen.kt` 의 `MacroCard` 를 `Box { Card + DropdownMenu }` 로 감싸고
  `combinedClickable(onClick = 편집, onLongClick = { showMenu = true })` 로 바꿨습니다. 메뉴 항목은
  `home_macro_menu_copy`(복사) · `common_edit`(편집) · `common_delete`(삭제) 이고, 각 항목은 메뉴를 닫은 뒤
  콜백(`onDuplicate`·`onEdit`·`onDelete`)을 부릅니다. 1.1.3의 "길게 누르면 곧바로 복사"는 없앴습니다.
- **복사 안전화** — `MainActivity.duplicateMacro()` 는 `store.duplicateAfter(binding)` 만 부르고
  `refreshState()` + 토스트로 끝납니다. **롱프레스 제스처 콜백 안에서 다이얼로그를 열지 않습니다**
  (1.1.3에서 복사 중 앱이 종료되던 원인). `MacroStore.duplicateAfter()` 는 원본 **바로 뒤**에
  `binding.copy(id = UUID.randomUUID().toString())` 를 넣어 저장하고, 원본을 찾지 못하면 맨 뒤에 넣으며,
  예외가 나면 `null` 을 돌려줍니다. 호출부는 `runCatching` 으로 감싸 실패 시 `toast_macro_copy_failed` 만 보여 줍니다.
- **손잡이 드래그 순서 이동** — 카드 오른쪽에 34×48dp 손잡이(막대 3개, `DragHandleBars`)를 두고
  `pointerInput { detectDragGestures(...) }` 로 `change.consume()` 하며 `dragOffsetY` 를 쌓습니다.
  카드에는 `.onSizeChanged { cardHeightPx }` · `.graphicsLayer { translationY }` · `.zIndex` 를 적용하고,
  드래그가 끝나면 `steps = (dragOffsetY / 카드높이).roundToInt()`, `target = (indexInGroup + steps).coerceIn(0, groupSize-1)`
  로 목표 위치를 계산해 `onMove(from, to)` → `HomeScreen.onMoveMacro(groupId, from, to)` →
  `MainActivity.handleMoveMacro()` → `MacroStore.moveWithinGroup()` 으로 저장합니다.
  손잡이는 클릭 핸들러가 없어 롱프레스 메뉴와 겹치지 않습니다.
- **저장소** — `MacroStore.moveWithinGroup(groupId, fromIndex, toIndex): Boolean` 은 그룹 판정을 홈 화면과 같게
  정규화(비었거나 없는 그룹 id → `MacroGroup.DEFAULT_ID`)하고, 그 그룹 항목들만 새 순서로 채우며 다른 그룹 항목의
  위치는 그대로 둡니다. 스키마(JSON order 필드)는 바꾸지 않고 배열 순서 = 표시 순서이며, 실행 시에는 **대상 앱을 지정한 매크로가 '모든 앱' 매크로보다 먼저**, 같은 종류끼리는 배열 순서대로 실행됩니다.
- **정렬 제거** — 홈 화면의 `groupBindings` 는 `sortedBy { it.targetLabel }` 를 하지 않고 저장 순서대로 표시합니다.
- **편집 창 상태 분리** — `MainActivity` 에서 `key(editing?.id ?: "new") { MacroEditDialog(...) }` 로 감싸,
  다른 매크로(복사본)를 열 때 `rememberSaveable` 값이 되살아나지 않게 했습니다.
- **실패 처리** — `handleSaveMacro`·`deleteMacro` 도 `runCatching` 으로 감싸 실패 시
  `toast_macro_save_failed`·`toast_macro_delete_failed` 만 보여 주고 앱을 종료시키지 않습니다.
- 새 문자열은 `res/values/strings_v114.xml`·`res/values-ko/strings_v114.xml`(`home_macro_menu_copy`,
  `home_macro_drag_handle`, `home_macro_drag_hint`, `home_macro_hint_long_press`, `toast_macro_copy_failed`,
  `toast_macro_save_failed`, `toast_macro_delete_failed`).
- 버전은 `1.1.4` (versionCode 16)입니다.

## 16. 1.1.5 — 스와이프 편집 크래시·좌표 존중·조준점 전달·앱 판정 안정화

- **스와이프 편집 크래시 수정**: 문자열 리소스의 리터럴 `%` 를 `%%` 로 이스케이프하고, `ui/Labels.kt` 에 `safeString` 헬퍼를 두어 포맷 예외로 편집창이 닫히지 않게 했습니다.
- **스와이프 좌표 존중**: `DeliveryPresets.resolveSwipePoints` 가 저장된 좌표가 화면 안에 있으면 프리셋 기본 좌표로 덮어쓰지 않고 그대로 사용합니다(`(0, 0)` 이거나 화면 밖일 때만 프리셋 기본값 폴백).
- **조준점 전달 안정화**: `MacroStore.appliedAimSeq` 로 이미 적용한 조준점 결과를 기억해 앱 프로세스 재시작 뒤에도 이어받고, 편집창이 닫혀 있을 때 찍은 조준점은 다른 편집창을 덮어쓰지 않고 비웁니다.
- **앱 판정 안정화**: `RiderAccessibilityService` 가 `TYPE_WINDOW_STATE_CHANGED` 에서 마지막 화면 패키지(`lastForegroundPackage`)를 기억해 `foregroundPackage()` 에서 우선 참조함으로써 화면 전환 직후 `rootInActiveWindow` 누락으로 매크로가 안 먹던 문제를 해결했습니다.
- 버전은 `1.1.5` (versionCode 17)입니다.

## 17. 1.1.11 — Remote Switch 전면 실행 시 매크로 터치 차단 (AdMob 무효 클릭 방지)

- **자체 앱 전면 차단**: `RiderAccessibilityService.isOwnAppForeground()` 로 Remote Switch 앱이 화면 전면에 떠 있는지 확인합니다.
- `onKeyEvent`(단, `KeyLearn.isActive` 키 학습 모드는 정상 동작 유지), `RiderAccessibilityService.fire()`, `GestureRunner.run()` 의 3중 안전장치로, Remote Switch 화면이 전면에 있을 때는 모든 매크로 제스처 실행을 차단해 홈 화면 하단 AdMob 배너 광고가 접근성 제스처로 오클릭되는(무효 클릭) 상황을 방지합니다.
- 진단 카드 문구: `diag_verdict_blocked_own_app` (한/영) 으로 차단 사유를 표시합니다.
- 버전은 `1.1.11` (versionCode 23)입니다.
- 1.2.0: 바로 벤토 다크/라이트 색감, 그룹 기본 이름 `미지정`, 조준점 옆 `✓ 저장` 칩 추가, versionCode 25.