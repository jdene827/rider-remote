---
title: "Remote Switch 접근성 API 소명 문구"
kind: play-store-declaration
updated_at: 2026-12-18 (1.2.9)
status: "최종 (실제 동작 범위와 일치)"
---

# Remote Switch 접근성 API 소명 문구

Google Play Console의 «접근성 API 사용 선언»(AccessibilityService declaration)과 앱 내 명시적 동의 화면에 넣는 최종 문구입니다.
1.2.8에서 실제 동작과 어긋나던 옛 문구("배달 앱 버튼", "패키지명만 읽음")를 바로잡고, 옛 이름 `배달 리모콘` 표기를 없앴습니다.
1.2.9에서는 창 전환 시 현재 앱의 패키지명만 확인해 앱별 버튼 구성을 불러오는 동작을 문구에 사실대로 적고, "백그라운드 자동 판단 없음" 같은 어긋난 표현을 바로잡았습니다.

## 최종 문구 (한국어)

Remote Switch(블루투스 리모콘 스위치)는 접근성 서비스를 사용자가 리모콘·외부 스위치의 버튼을 눌렀을 때, 현재 열린 앱 및 창에서 사용자가 직접 등록한 글자 버튼을 찾아 탭·스와이프하는 터치 동작을 실행하는 용도로만 사용합니다. 이를 위해 창 전환 시에는 현재 앱의 패키지명만 확인해 지정된 버튼 구성을 불러오고, 등록한 글자를 찾기 위한 화면의 버튼·메뉴 글자(접근성 노드의 text·contentDescription 등)를 기기 안에서만 읽습니다. 읽은 내용은 저장하지 않고, 광고·통계·오류 분석을 포함해 외부로 전송하지 않으며, 화면을 캡처·녹화하지 않습니다. 비밀번호·메시지 등 다른 화면 내용은 수집하지 않습니다. 접근성 서비스는 사용자가 설정에서 직접 켠 경우에만 동작합니다. 터치 매크로는 사용자가 리모콘 버튼을 눌렀을 때만 실행되고 자동 반복·자율 클릭은 없습니다. 언제든 설정에서 끌 수 있습니다.

## Final statement (English)

Remote Switch uses the Accessibility Service only to perform touch actions when the user presses a button on a paired Bluetooth remote or external switch: it looks in the currently open app and windows for a button with text the user has registered themselves, then taps or swipes it. To do this, when the window changes it checks only the current app's package name to load the button layout assigned to that app, and it reads on-screen button and menu text (such as accessibility node text and contentDescription) on the device only, in order to find the registered text. What it reads is not stored and is not transmitted anywhere, including for ads, analytics or crash reporting, and the screen is not captured or recorded. It does not collect other screen content such as passwords or messages. The Accessibility Service runs only after the user enables it in system settings. Touch macros run only when the user presses a remote button, with no automatic repetition or autonomous clicking. The user can turn it off at any time.

## 코드 대조 (1.2.9)

- **실행 계기**: `RiderAccessibilityService.onKeyEvent`가 리모콘·외부 스위치 키 입력을 받을 때만 `fire()` → `GestureRunner.run()`이 실행됩니다. 화면을 주기적으로 읽거나 터치 동작을 자동으로 반복·자율 실행하는 코드는 없습니다.
- **창 전환 시 패키지명 확인**: `RiderAccessibilityService.onAccessibilityEvent`가 `TYPE_WINDOW_STATE_CHANGED`에서 `event.packageName`만 읽어 `lastForegroundPackage`를 갱신하고 앱별 그룹 자동 ON/OFF(`store.applyForegroundPackage`)와 앱별 버튼 구성을 불러옵니다. 이때 화면 글자는 읽지 않습니다. 창이 바뀌면 남아 있던 눌림 상태와 예약된 대기 타이머도 함께 정리합니다.
- **읽는 범위**: `TextButtonClicker`가 현재 열린 앱과 `service.windows`의 접근성 노드에서 `text`, `contentDescription`, `hintText`, `paneTitle`, `stateDescription`을 읽어 사용자가 등록한 글자를 찾습니다. 이 읽기는 사용자가 리모콘 버튼을 눌러 실행한 매크로 안에서만 일어납니다. 대상 앱을 특정 앱으로 제한하지 않으며(범용 리모콘 스위치), 화면 내용을 저장하거나 외부로 보내지 않습니다.
- **숨은 노드·일반 텍스트 오클릭 방지**: `isVisibleToUser`인 노드만 글자를 맞춰 봅니다. 글자를 누를 때는 버튼 모양 노드만 허용하며(`isButtonLike`, 조상 탐색 3단계 + 글자 노드가 클릭 가능한 조상보다 지나치게 작으면 제외), `node.extras`는 읽지 않습니다.
- **화면 캡처 없음**: `MediaProjection`·`takeScreenshot`·`Bitmap` 사용처가 없습니다.
- **권한 플래그**: `accessibility_service_config.xml`은 `flagRequestFilterKeyEvents`(리모콘 키 수신)와 `flagRetrieveInteractiveWindows`(`service.windows`의 현재 창 탐색)만 씁니다. 쓰지 않던 `flagReportViewIds`는 1.2.8에서 제거했습니다.
- **앱 전체의 외부 전송**: 광고(Google AdMob)와 오류 분석·통계(Firebase Analytics·Crashlytics)에 한해 Google로 진단·기기 정보가 전송되며, 이 내용은 `docs/privacy-policy.html`과 `privacy-policy.md`에 적었습니다. 접근성 서비스가 읽은 화면 글자는 여기에 포함되지 않습니다.
- **기기 내 저장**: 매크로·설정 데이터는 기기 안에만 저장하며 `android:allowBackup="false"`로 백업에서도 제외합니다.
