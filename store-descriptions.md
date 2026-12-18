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

✔ 앱 화면에서의 오작동 방지
• Remote Switch 앱 화면이 앞에 있을 때는 매크로 터치를 실행하지 않아, 앱을 쓰는 중 실수로 터치되는 일을 줄입니다.

---

[접근성 서비스(AccessibilityService API) 사용 안내]
Remote Switch는 사용자가 페어링한 블루투스 리모콘·외부 스위치 버튼을 눌렀을 때, 사용자가 미리 지정한 화면 좌표로 탭·스와이프하거나 현재 열린 앱 및 창에서 사용자가 직접 등록한 글자 버튼을 찾아 탭·스와이프하기 위해 접근성 서비스 API를 사용합니다.

• 접근성 권한은 사용자의 명시적 동의와 시스템 설정을 통해서만 활성화됩니다.
• 접근성 서비스는 현재 앱의 패키지명과 사용자가 등록한 글자 버튼을 찾기 위한 화면 글자(버튼·메뉴 이름 등)만 기기 안에서 읽으며, 읽은 내용을 저장·전송하지 않고 화면을 캡처·녹화하지 않습니다. 비밀번호·메시지 등 다른 화면 내용은 수집하지 않습니다.
• 창 전환 시에는 현재 앱의 패키지명만 확인해 지정된 버튼 구성을 불러오며, 터치 매크로는 사용자가 리모콘 버튼을 눌렀을 때만 실행되고 자동 반복·자율 클릭은 없습니다. 언제든지 시스템 설정에서 끌 수 있습니다.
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

✔ Safe Screen Behavior
• Macro gestures are not run while the Remote Switch screen is open, to reduce accidental taps while you use the app.

---

[Accessibility Service API Disclosure]
Remote Switch uses the AccessibilityService API to perform taps and swipes at coordinates configured by the user, or to find a text button the user has registered in the currently open app and windows and tap or swipe it, when a paired Bluetooth remote or external switch button is pressed.

• The Accessibility Service is activated only with explicit user consent in system settings.
• It reads only the current app's package name and on-screen text (such as button and menu labels) needed to find the text button the user registered, on the device only. What it reads is not stored or transmitted, and the screen is not captured or recorded. It does not collect other screen content such as passwords or messages.
• When the window changes it checks only the current app's package name to load the assigned button layout; touch macros run only when the user presses a remote button, with no automatic repetition or autonomous clicking. You can disable this service at any time in system settings.
• Data processing for ads (Google AdMob) and crash reporting/analytics (Firebase Analytics/Crashlytics) is described in the privacy policy.
