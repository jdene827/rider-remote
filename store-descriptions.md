# Remote Switch — 스토어 설명글 (Play Store 등록용)

---

## 🇰🇷 한국어 (ko-KR)

### 간단한 설명 (최대 80자)
블루투스 리모콘 전용 스위치 도구 · 버튼 하나로 화면 자동 터치·스와이프

### 자세한 설명 (최대 4,000자)
[필수 안내]
본 앱은 단독 터치 앱이 아닙니다. 블루투스 리모콘, 블루투스 키보드, 무선 스위치 등 외부 입력 장치를 스마트폰과 페어링한 후 사용해야 매크로가 동작합니다.

---

스마트폰 화면을 직접 손으로 터치하기 어려운 순간, 블루투스 리모콘 버튼 하나로 원하는 화면 위치를 즉시 터치·스와이프하세요!

스마트폰을 거치해 두고 멀리서 조작하거나, 운전·라이딩·작업 중 자주 쓰는 버튼을 화면을 보지 않고 직관적으로 누를 수 있습니다.

---

[주요 기능]

✔ 버튼 자동 인식 및 실시간 진단
• 리모콘의 아무 버튼이나 누르면 키코드를 자동으로 인식하여 매크로 버튼으로 즉시 등록합니다.
• 누른 버튼의 동작 상태(통과/차단/미등록)를 실시간 진단 카드로 명확하게 보여줍니다.

✔ 정밀 화면 제스처 설정
• 탭(클릭), 스와이프(밀기), 뒤로가기, 앱 실행 등 다양한 동작을 지원합니다.
• 화면 어디든 원하는 좌표를 정밀하게 지정할 수 있습니다.

✔ 누르는 방식별 다양한 매크로 지원
• 버튼 하나에 한 번 누르기, 두 번 누르기, 길게 누르기(0.4초)마다 각각 다른 매크로를 지정할 수 있습니다.

✔ 앱별 자동 활성화 (그룹 관리)
• 배달, 내비게이션, 지도 등 특정 앱이 화면에 떴을 때만 자동으로 매크로가 켜지도록 앱별 그룹을 설정할 수 있습니다.

✔ 배터리 최적화 예외 바로가기
• 안드로이드 시스템이 접근성 서비스를 절전 상태로 잠재우지 않도록, 홈 화면에서 터치 한 번으로 배터리 '제한 없음' 설정으로 이동합니다.

✔ 보이스 터치 (VOICE) — 말로 화면 조작
• 버튼에 VOICE 동작을 붙여 두면, 그 버튼을 누르고 말한 글자를 현재 화면에서 찾아 누릅니다.
• "밀어서 수락" 항목은 오른쪽으로 밀어 줍니다. 같은 항목이 여러 개면 하나/둘/셋 중 말해 고릅니다.
• 내장 명령: 위로·아래로·왼쪽·오른쪽(방향 스와이프), 뒤로(뒤로가기). 단어를 직접 정해 원하는 좌표를 탭·스와이프하는 커스텀 명령도 만들 수 있습니다.
• 상시 듣기(계속 듣기)를 켜면 버튼을 누르지 않아도 계속 듣고, 상단에 '듣는 중' 표시가 뜹니다. 주의 안내에 동의해야 켜지며, 끄거나 VOICE 버튼으로 취소하면 즉시 멈춥니다.
• 보이스 터치 테스트 화면에서 외부 앱을 건드리지 않고 인식·매칭을 미리 확인할 수 있습니다.

✔ 앱 화면에서의 오작동 방지
• Remote Switch 앱 화면이 앞에 있을 때는 매크로 터치를 실행하지 않아, 앱을 쓰는 중 실수로 터치되는 일을 줄입니다.

---

[접근성 서비스(AccessibilityService API) 사용 안내]
Remote Switch는 ① 사용자가 페어링한 블루투스 리모콘·외부 스위치 버튼을 눌렀을 때, 사용자가 미리 지정한 화면 좌표로 탭·스와이프하거나 현재 열린 앱 및 창에서 사용자가 직접 등록한 글자 버튼을 찾아 탭·스와이프하기 위해, ② 버튼에 VOICE 동작을 붙인 보이스 터치(음성 명령)에서 사용자가 VOICE 버튼으로 말하거나 설정에서 직접 켠 상시 듣기로 말한 최종 인식 결과에 따라 화면의 글자 버튼 누르기·"밀어서" 항목 오른쪽 밀기·내장 방향 스와이프(위로/아래로/왼쪽/오른쪽)·뒤로가기·저장한 좌표의 탭/스와이프를 실행하기 위해 접근성 서비스 API를 사용합니다.

• 접근성 권한은 사용자의 명시적 동의와 시스템 설정을 통해서만 활성화됩니다.
• 접근성 서비스는 현재 앱의 패키지명과 사용자가 등록한 글자·말한 동작을 찾기 위한 화면 글자(버튼·메뉴 이름 등)만 기기 안에서 읽으며, 읽은 내용을 저장·전송하지 않고 화면을 캡처·녹화하지 않습니다. 비밀번호·메시지 등 다른 화면 내용은 수집하지 않습니다.
• 창 전환 시에는 현재 앱의 패키지명만 확인해 지정된 버튼 구성을 불러오며, 화면 글자는 버튼을 눌렀을 때 또는 보이스 터치의 음성 인식 결과가 들어왔을 때만 읽습니다. 화면 조작(탭·스와이프·뒤로가기)은 버튼을 눌렀을 때 또는 말한 최종 인식 결과가 있을 때만 실행되고, 화면 조작을 스스로 반복하거나 임의로 실행하지 않습니다. 상시 듣기를 켠 동안에는 인식만 반복되며, 언제든지 설정에서 끌 수 있습니다.
• 보이스 터치는 VOICE 버튼을 누른 뒤 정해진 시간(기본 6초) 또는 사용자가 직접 켠 상시 듣기 동안만 마이크(RECORD_AUDIO)를 씁니다. 음성 인식은 기기 기본 음성 인식(SpeechRecognizer) 엔진이 처리하며 앱은 녹음·음성·인식 문장을 저장하거나 외부로 전송하지 않습니다. 다만 기기의 기본 음성 인식 엔진이 서버로 음성을 보낼 수 있고 그 처리는 엔진 제공자의 방침을 따릅니다.
• 광고(Google AdMob)와 오류 분석·통계(Firebase Analytics·Crashlytics)를 위한 정보 처리는 개인정보처리방침을 따릅니다.

---

## 🇺🇸 영어 (en-US)

### Short Description (Max 80 chars)
Bluetooth remote macro tool · Tap, swipe, and control screen with remote buttons

### Full Description (Max 4,000 chars)
[IMPORTANT NOTICE]
This is NOT a standalone touch app. An external Bluetooth remote, Bluetooth keyboard, or wireless switch device MUST be paired with your smartphone for macros to function.

---

Control your smartphone effortlessly without touching the screen directly! Remote Switch lets you trigger custom taps, swipes, and shortcuts with a single click of a paired Bluetooth remote.

Perfect for navigation, media control, hands-free work, or controlling your mounted device from a distance.

---

[Key Features]

✔ Automatic Button Detection & Diagnostics
• Simply press any button on your remote to automatically detect keycodes and assign macros.
• Real-time diagnostic cards show trigger status (Passed, Blocked, Unassigned) instantly.

✔ Precision Screen Gestures
• Supports Tap (Click), Swipe, System Back, and App Launch actions.
• Accurately target any screen coordinate with custom visual styles.

✔ Multiple Press Types
• Assign different actions to Single Tap, Double Tap, and Long Press (0.4s) on the same remote button.

✔ App-Specific Profiles & Groups
• Automatically enable specific macros only when designated apps (maps, navigation, etc.) are in the foreground.

✔ One-Tap Battery Optimization Shortcut
• Quickly access system settings to set battery to "Unrestricted" and keep your remote service responsive.

✔ Voice Touch (VOICE) — control the screen by voice
• Assign the VOICE action to a remote button, press it and say what you want — the app finds that text on the current screen and taps it.
• "Slide to accept" items are swiped to the right. When several items share the same text, say one / two / three to choose.
• Built-in commands: up, down, left, right (direction swipes) and back. You can also create custom commands: a phrase you choose that taps or swipes saved coordinates.
• Always listen keeps listening without pressing a button and shows a "listening" indicator at the top. It turns on only after you accept the caution notice, and stops immediately when you turn it off or cancel with the VOICE button.
• A Voice Touch test screen lets you check recognition and matching without touching other apps.

✔ Safe Screen Behavior
• Macro gestures are not run while the Remote Switch screen is open, to reduce accidental taps while you use the app.

---

[Accessibility Service API Disclosure]
Remote Switch uses the AccessibilityService API (1) to perform taps and swipes at coordinates configured by the user, or to find a text button the user has registered in the currently open app and windows and tap or swipe it, when a paired Bluetooth remote or external switch button is pressed; and (2) for Voice Touch voice commands — when you speak after pressing a VOICE button or while user-enabled Always listen is on — to act on the final speech recognition result to tap an on-screen text button, slide a "slide to accept" item to the right, perform a built-in direction swipe (up/down/left/right), go back, or tap/swipe at saved coordinates.

• The Accessibility Service is activated only with explicit user consent in system settings.
• It reads only the current app's package name and on-screen text (such as button and menu labels) needed to find the text button you registered or the action you spoke, on the device only. What it reads is not stored or transmitted, and the screen is not captured or recorded. It does not collect other screen content such as passwords or messages.
• When the window changes it checks only the current app's package name to load the assigned button layout. Screen text is read only when you press a button or a Voice Touch speech recognition result arrives. Screen actions (tap, swipe, back) run only when you press a remote button or when a final speech recognition result arrives; the app does not repeat screen actions on its own or act autonomously. While Always listen is on, only recognition repeats until you turn it off in settings.
• Voice Touch uses the microphone (RECORD_AUDIO) only for the set time (default 6 seconds) after you press a VOICE button or while you have turned on Always listen yourself. Recognition is handled by the device's default SpeechRecognizer engine; the app does not store or transmit recordings, voice or recognized text. The device's default speech recognition engine may send voice to its servers, subject to that engine provider's policy.
• Data processing for ads (Google AdMob) and crash reporting/analytics (Firebase Analytics/Crashlytics) is described in the privacy policy.
