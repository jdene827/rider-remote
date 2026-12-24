---
title: "Remote Switch 접근성 API 소명 문구"
kind: play-store-declaration
updated_at: 2026-12-24 (1.2.14)
status: "최종 (실제 동작 범위와 일치)"
---

# Remote Switch 접근성 API 소명 문구

Google Play Console의 «접근성 API 사용 선언»(AccessibilityService declaration)과 앱 내 명시적 동의 화면에 넣는 최종 문구입니다.
1.2.8에서 실제 동작과 어긋나던 옛 문구("배달 앱 버튼", "패키지명만 읽음")를 바로잡고, 옛 이름 `배달 리모콘` 표기를 없앴습니다.
1.2.9에서는 창 전환 시 현재 앱의 패키지명만 확인해 앱별 버튼 구성을 불러오는 동작을 문구에 사실대로 적고, "백그라운드 자동 판단 없음" 같은 어긋난 표현을 바로잡았습니다.
1.2.14에서는 보이스 터치(음성 명령) 실행 계기를 추가하고, 상시 듣기가 켜져 있는 동안에는 인식만 반복된다는 점에 맞게 "자동 반복 없음" 표현을 정정했습니다. v18에서는 내장 스와이프 4종을 빼고 매크로별 음성 명령어·전역 명령(뒤로·홈으로·최근 앱·알림창·버튼 이름)·숨은 이름 별칭·화면 글자·음성 커스텀 명령만 남겨 문구를 실제 동작과 맞췄습니다.

## 최종 문구 (한국어)

Remote Switch(블루투스 리모콘 스위치)는 접근성 서비스를 다음 두 경우에만 사용합니다. ① 사용자가 리모콘·외부 스위치의 버튼을 눌렀을 때 현재 열린 앱 및 창에서 사용자가 직접 등록한 글자 버튼을 찾아 탭·스와이프하기, ② 버튼에 VOICE 동작을 붙인 보이스 터치(음성 명령)에서 사용자가 VOICE 버튼으로 말하거나 설정에서 직접 켠 상시 듣기로 말한 **최종 인식 결과**에 따라 화면의 글자 버튼 누르기·"밀어서" 항목 오른쪽 밀기·숨은 이름 별칭으로 지정한 버튼 누르기·매크로별 음성 명령어로 매크로 실행·전역 명령(뒤로·홈으로·최근 앱·알림창·버튼 이름)·음성 커스텀 명령(사용자가 저장한 좌표의 탭/스와이프)을 실행하기. 이를 위해 창 전환 시에는 현재 앱의 패키지명만 확인해 그 앱에 지정된 버튼 구성을 불러오고, 등록한 글자나 말한 글자를 찾기 위한 화면의 버튼·메뉴 글자(접근성 노드의 text·contentDescription 등)는 기기 안에서만 읽습니다. 읽은 내용과 음성 인식 문장은 저장하지 않고, 광고·통계·오류 분석을 포함해 외부로 전송하지 않으며, 화면을 캡처·녹화하지 않습니다. 비밀번호·메시지 등 다른 화면 내용은 수집하지 않습니다. 접근성 서비스는 사용자가 설정에서 직접 켠 경우에만 동작합니다. 화면 조작(탭·스와이프·뒤로가기)은 리모콘 버튼을 눌렀을 때 또는 말한 최종 인식 결과가 있을 때만 실행되며, 화면 조작을 스스로 반복하거나 임의로 실행하지 않습니다. 상시 듣기를 켠 동안에는 인식만 반복되며, 사용자가 끄거나 VOICE 버튼으로 취소하면 즉시 멈춥니다. 언제든 설정에서 끌 수 있습니다.

## Final statement (English)

Remote Switch uses the Accessibility Service only in two cases: (1) when the user presses a button on a paired Bluetooth remote or external switch, to look in the currently open app and windows for a button with text the user has registered themselves and tap or swipe it; and (2) through Voice Touch voice commands — when the user speaks after pressing a VOICE button or while user-consented Always listen is on — to act on the **final speech recognition result** to tap an on-screen text button, slide a "slide to accept" item to the right, tap a button assigned a hidden-name alias, run a macro with its own voice command phrase, run a global command (back, home, recent apps, notifications, button names), or tap/swipe at coordinates the user saved with a voice custom command. To do this, when the window changes it checks only the current app's package name to load the button layout assigned to that app, and it reads on-screen button and menu text (such as accessibility node text and contentDescription) on the device only, in order to find the registered or spoken text. What it reads and the recognized speech are not stored and are not transmitted anywhere, including for ads, analytics or crash reporting, and the screen is not captured or recorded. It does not collect other screen content such as passwords or messages. The Accessibility Service runs only after the user enables it in system settings. Screen actions (tap, swipe, back) run only when the user presses a remote button or a final speech recognition result arrives; the app does not repeat screen actions on its own or act autonomously. While Always listen is on, only recognition repeats, and it stops immediately when the user turns it off or cancels with the VOICE button. The user can turn it off at any time.

## 코드 대조 (1.2.14)

- **실행 계기**: `RiderAccessibilityService.onKeyEvent`(물리 키) → `fire()` → `GestureRunner.run()` 또는 `fireVoice()`(VOICE) → `VoiceTouchController.start()`. 설정에서 켠 상시 듣기는 `VoiceTouchController.startAlways()`가 인식 세션을 반복 예약합니다(`scheduleNextAlwaysSession`, 정상 종료 600ms·오류 backoff 후 재시작, `VoiceAlwaysPolicy`).
- **창 전환 시 패키지명 확인**: `RiderAccessibilityService.onAccessibilityEvent`가 `TYPE_WINDOW_STATE_CHANGED`에서 `event.packageName`만 읽어 `lastForegroundPackage`를 갱신하고 앱별 그룹 자동 ON/OFF(`store.applyForegroundPackage`)와 앱별 버튼 구성을 불러옵니다. 이때 화면 글자는 읽지 않습니다.
- **읽는 범위**: 현재 열린 앱과 `service.windows`의 접근성 노드에서 `text`, `contentDescription`, `hintText`, `paneTitle`, `stateDescription`을 읽어 사용자가 등록한 글자·말한 글자를 찾습니다. 이 읽기는 리모콘 버튼을 눌러 실행한 매크로 안에서 하거나(`TextButtonClicker`), `VoiceActionEngine.scanScreen`처럼 음성 인식기가 후보/최종 결과를 전달했을 때만 실행됩니다. 말소리가 없으면 화면을 읽지 않습니다. 화면 내용을 저장하거나 외부로 보내지 않습니다.
- **최종 결과 전용**: `VoiceMatchPolicy.requiresFinalResult`가 `Custom`·`MacroVoice`·`HiddenAlias`·`Builtin`·`ScreenButton`과 일반 화면 글자 매칭(`Resolution.Match`·`Duplicate`) 모두 `true` — `VoiceActionEngine.handleNormal`·`VoiceTestEngine.handleHeard` 모두 `isFinal == false`면 실행하지 않습니다.
- **숨은 노드·일반 텍스트 오클릭 방지**: `isVisibleToUser`인 노드만 글자를 맞춰 봅니다. 글자를 누를 때는 버튼 모양 노드만 허용하며(`isButtonLike`, 조상 탐색 3단계 + 글자 노드가 클릭 가능한 조상보다 지나치게 작으면 제외), `node.extras`는 읽지 않습니다.
- **화면 캡처 없음**: `MediaProjection`·`takeScreenshot`·`Bitmap` 사용처가 없습니다.
- **권한 플래그**: `accessibility_service_config.xml`은 `flagRequestFilterKeyEvents`(리모콘 키 수신)와 `flagRetrieveInteractiveWindows`(`service.windows`의 현재 창 탐색)만 씁니다. 쓰지 않던 `flagReportViewIds`는 1.2.8에서 제거했습니다.
- **자동 반복 없음(정정)**: 터치·뒤로가기 실행 함수(`execute`/`executeClick`/`executeCustom`/`executeBuiltin`/`executeSlide`/`executeVoiceMacro`)는 모두 인식 결과 매칭 시에만 호출되며 주기 실행·자율 클릭 코드가 없습니다. 반복되는 것은 상시 듣기의 *인식 세션*뿐이며, 사용자가 끄거나 VOICE 버튼으로 취소하면 즉시 멈춥니다.
- **음성·마이크**: `VoiceTouchController`가 `SpeechRecognizer`를 메인 루퍼에서 생성·호출, `EXTRA_PREFER_OFFLINE=false`. 듣는 동안만 `VoiceMicForegroundService`(`foregroundServiceType="microphone"`)가 상시 알림(제목 "보이스 터치 · 듣는 중")을 띄웁니다. 인식 결과는 `VoiceTelemetry`(메모리, 최대 20건)에만 남습니다.
- **앱 전체의 외부 전송**: 광고(Google AdMob)와 오류 분석·통계(Firebase Analytics·Crashlytics)에 한해 Google로 진단·기기 정보가 전송되며, 이 내용은 `docs/privacy-policy.html`과 `privacy-policy.md`에 적었습니다. 접근성으로 읽은 화면 글자와 음성 인식 문장은 여기에 포함되지 않습니다.
- **기기 내 저장**: 매크로·설정 데이터·보이스 터치 호출 단어/좌표는 기기 안에만 저장하며 `android:allowBackup="false"`로 백업에서도 제외합니다.
