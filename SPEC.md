# 기능 명세 (SPEC)

이 문서는 `ai-coder.yml`이 Gemini에게 넘기는 기준 문서입니다. 이슈 본문과 함께 읽고, 아래 규칙을 벗어나지 않게 코드를 고칩니다.

## 0. 절대 규칙

- 이 앱은 **Google Play 에 출시하는 유틸리티 앱**입니다. 계정·결제·자체 서버는 넣지 않습니다.
- **광고는 홈 화면 최하단의 배너 한 곳만** 허용합니다(1.1.0 개정). 그 밖의 광고 형태와 위치는 금지합니다.
  - 허용: 앱 맨 아래 하단 배너(`ads/BannerAds.kt`, Google Mobile Ads).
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
- **UI 문구 언어**: `res/values/strings.xml`(영어 기본) + `res/values-ko/strings.xml`(한국어), 추가 화면별 파일 `strings_home.xml`·`strings_macro.xml`·`strings_dialogs.xml`·`strings_toast.xml`·`strings_diag.xml`·`strings_overlay.xml`·`strings_data.xml`·`strings_board.xml`(각각 `values-ko` 짝). 모든 사용자 노출 문구는 `stringResource`/`getString`, enum 라벨은 `ui/Labels.kt`의 헬퍼(`presetLabel`, `actionLabel`, `pressLabel`, `triggerLabel`, `keyFilterLabel`, `keyFilterSummary`, `visualSummary`, `groupDisplayName`) 사용.
- minSdk 26, targetSdk/compileSdk 36, Kotlin 2.0.21, Compose(Material3). JDK 17.

## 5. 홈 화면 (`MainActivity.kt`, `ui/HomeScreen.kt`, `ui/BoardScreen.kt`)

- 하단 탭 구조 (`보드` / `설정`): `MainActivity.kt`에서 `rememberSaveable` 상태로 관리하며 앱 재시작 시 유지.
  - **보드 탭 (`ui/BoardScreen.kt`)**: 커스텀 리모콘 보드. 상단 제목 + `키 등록` 버튼(→ `KeyRegisterDialog`), 그룹 선택 칩 줄(`LazyRow`), 3열 큰 타일 그리드(`LazyVerticalGrid`), 순서 변경 및 타일 롱프레스 메뉴(편집·복사·테스트·삭제·이동), 하단 안내 문구.
  - **설정 탭 (`ui/HomeScreen.kt`)**: 기존 홈 대시보드 (접근성/오버레이 권한 상태, 배터리 최적화, 리모콘 매크로 스위치, 시각화 꾸미기, 기기 지정, 키 인식 범위, 최근 키 진단, 조준점, 마지막 좌표, 그룹별 매크로 카드 목록, 백업).
- **광고 배너 (`ads/BannerAds.kt`)**: 앱 맨 아래 탭 바 아래에 단 한 곳에만 고정되어 있으며 두 탭 모두에서 동일하게 노출됩니다 (SPEC 0항 규칙 유지).

## 5-1. 커스텀 리모콘 보드 및 키 등록 (1.2.0)
- `BoardScreen`은 저장된 순서대로 3열 타일을 그리며, 타일 롱프레스로 순서 변경 및 메뉴 조작이 가능합니다.
- `RegisteredKey` (`data/RegisteredKey.kt`)를 통해 리모콘 버튼을 한 번 등록해 두고 재사용할 수 있으며 `MacroStore`를 통해 안전하게 영속화됩니다.