# Remote Switch (블루투스 리모콘 스위치) 개인정보처리방침

- 상태: 1.2.10 반영 (시행일 2026-12-18, 공개 URL `https://jdene827g.github.io/rider-remote/privacy.html`과 같은 내용)
- 원본: `docs/privacy-policy.html` (한국어·영어)

## [KO]

1. **수집하거나 전송되는 정보**: 앱은 계정 가입 없이 쓰며 이름·연락처·위치를 수집하지 않습니다. 다만 앱에 포함된 Google 광고·오류 분석·통계 SDK를 통해 아래 정보가 Google로 전송될 수 있습니다.
   - 광고(Google AdMob, play-services-ads 23.6.0): 광고 ID, IP 주소, 기기·앱 정보, 광고 상호작용 정보
   - 오류 분석·통계(Firebase Analytics, Firebase Crashlytics): 앱 인스턴스 ID, 충돌 로그, 진단 정보, 기기·앱 정보(기기 모델·OS 버전·앱 버전 등), 앱 사용 이벤트
   - 이 정보는 광고 게재, 오류 진단·분석, 앱 사용 통계 목적으로 쓰입니다. 매크로 설정·등록 글자·좌표 등 사용자가 만든 데이터는 개발자 서버로 전송되지 않습니다.
2. **접근성 서비스**: 사용자가 리모콘·외부 스위치의 버튼을 눌렀을 때, 현재 열린 앱 및 창에서 사용자가 직접 등록한 글자 버튼을 찾아 탭·스와이프하는 동작을 실행하는 데만 씁니다. 창 전환 시에는 현재 앱의 패키지명만 확인해 그 앱에 지정된 버튼 구성을 불러오고, 등록한 글자를 찾기 위한 화면의 버튼·메뉴 글자(접근성 노드의 text·contentDescription 등)는 기기 안에서만 읽습니다. 읽은 내용은 저장하지 않고 광고·통계·오류 분석을 포함해 외부로 전송하지 않으며, 화면을 캡처·녹화하지 않고 비밀번호·메시지 등 다른 화면 내용은 수집하지 않습니다. 접근성 서비스는 설정에서 직접 켠 경우에만 동작합니다. 터치 매크로는 사용자가 리모콘 버튼을 눌렀을 때만 실행되고 자동 반복·자율 클릭은 없으며, 언제든 설정에서 끌 수 있습니다.
3. **광고**: 홈 화면 상단 배너와 뒤로가기 종료 확인 창의 배너, 설정 작업(백업·그룹 추가·키 등록)이 끝난 뒤 가끔(최소 5분 간격) 보여 주는 전면 광고, 그리고 사용자가 직접 ‘광고 보고 열기’를 눌렀을 때만 보여 주는 보상형 광고에서 Google AdMob을 사용합니다. Google의 개인정보 처리는 https://policies.google.com/technologies/partner-sites 를 따릅니다. 기기 설정에서 광고 ID를 재설정하거나 맞춤 광고를 끌 수 있습니다.
4. **오류 분석 및 통계(Firebase)**: Firebase Analytics·Crashlytics를 사용하며 1항의 정보가 Google로 전송됩니다. 자세한 내용은 https://firebase.google.com/support/privacy , https://policies.google.com/privacy 를 따릅니다.
5. **보관·삭제**: 매크로·화면 설정·등록 글자·좌표·접근성 동의 여부는 기기 안에만 저장하며 개발자 서버에는 저장하지 않습니다. `android:allowBackup="false"`로 기기 백업에도 포함되지 않으며 앱을 삭제하면 함께 삭제됩니다. Google로 전송된 정보는 Google의 보관·삭제 정책을 따릅니다.
6. **아동**: 만 13세 미만을 대상으로 하지 않습니다.
7. **문의**: jdene827@gmail.com  시행일: 2026-12-18

## [EN]

1. **Information collected or transmitted**: The app needs no account and does not collect your name, contact details or location. However, the Google advertising, crash-reporting and analytics SDKs included in the app may send the following information to Google.
   - Ads (Google AdMob, play-services-ads 23.6.0): advertising ID, IP address, device and app information, and ad interaction data.
   - Crash reporting and analytics (Firebase Analytics, Firebase Crashlytics): app instance ID, crash logs, diagnostic information, device and app information (device model, OS version, app version, etc.), and app usage events.
   - This information is used to serve ads, diagnose and analyze errors, and measure app usage. Data you create in the app, such as macro settings, registered text and coordinates, is not sent to the developer's servers.
2. **Accessibility Service**: Used only when you press a button on a paired Bluetooth remote or external switch, to look in the currently open app and windows for a button with text you have registered yourself and tap or swipe it. When the window changes it checks only the current app's package name to load the button layout assigned to that app, and it reads on-screen button and menu text (such as accessibility node text and contentDescription) on the device only to find the text you registered. What it reads is not stored and not transmitted anywhere, including for ads, analytics or crash reporting; the screen is not captured or recorded, and other screen content such as passwords or messages is not collected. The service runs only after you turn it on in settings. Touch macros run only when you press a remote button, with no automatic repetition or autonomous clicking. You can turn it off at any time.
3. **Ads**: Google AdMob is used in the banner at the top of the home screen, the banner in the exit confirmation dialog, an interstitial shown occasionally (at least 5 minutes apart) after a settings action (backup, adding a group, registering a key), and a rewarded ad shown only when you choose “Watch ad”. Google's handling of data is described at https://policies.google.com/technologies/partner-sites . You can reset your advertising ID or turn off ad personalization in device settings.
4. **Crash reporting and analytics (Firebase)**: Uses Firebase Analytics and Crashlytics; the information in section 1 is sent to Google. See https://firebase.google.com/support/privacy and https://policies.google.com/privacy .
5. **Retention and deletion**: Macros, screen settings, registered text, coordinates and accessibility consent are stored on the device only and not on any developer server. They are excluded from device backup (`android:allowBackup="false"`) and removed when you uninstall the app. Information sent to Google is retained and deleted according to Google's policies.
6. **Children**: Not directed to children under 13.
7. **Contact**: jdene827@gmail.com  Effective date: 2026-12-18

## 스토어 제출 체크 메모 (Play Console Data safety · 1.2.8 기준)

- **수집하는 데이터 유형**: `앱 정보 및 성능`(충돌 로그, 진단), `앱 활동`(기타 작업), `기기 또는 기타 ID`(광고 ID·앱 인스턴스 ID)
- **목적**: 광고 또는 마케팅(AdMob), 분석(Firebase Analytics/Crashlytics), 앱 기능(없음 — 접근성 읽기 데이터는 기기 밖으로 나가지 않음)
- **공유 여부**: Google AdMob·Firebase SDK를 통한 처리이므로 제3자 공유/처리자 항목을 Data safety 양식에서 실제 SDK 처리에 맞게 표시
- **전송 중 암호화**: 예(HTTPS)
- **데이터 삭제 요청**: 계정이 없어 앱 내 삭제는 앱 삭제로 가능. Data safety의 '데이터 삭제 요청' 안내에는 앱 삭제 시 기기 내 데이터가 삭제된다고 기재
- **접근성 서비스**: 화면 글자·패키지명은 기기 안에서만 사용하고 수집·저장·전송하지 않음(방침 2항·접근성 소명 문구와 일치)
- 이 체크 메모는 Play Console에서 사용자가 직접 입력할 항목이며, 1.2.8 작업에서는 Play Console을 수정하지 않았습니다.
