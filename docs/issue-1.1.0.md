## 배경

노션 기획안 [Remote Switch 기능 개선 및 광고 수익화 기획안 v0.1](https://app.notion.com/p/Remote-Switch-v0-1-433bbecea93781459abbc4511f703678) 2단계 핵심 과제 2건입니다. `main`(1.0.0 / versionCode 11) 기준으로 구현합니다.

## 1. 광고 수익화 — 홈 화면 하단 배너

- [x] `SPEC.md` 0항 개정 — 홈 화면 최하단 배너 광고 + 인터넷 권한 허용, 오버레이/접근성 서비스 내 광고 호출 금지 명시
- [x] `AndroidManifest.xml` — `INTERNET`(+`ACCESS_NETWORK_STATE`) 권한, AdMob 앱 ID meta-data(테스트 앱 ID `ca-app-pub-3940256099942544~3347511713`)
- [x] `app/build.gradle.kts` — `com.google.android.gms:play-services-ads:23.6.0`
- [x] `HomeScreen` 최하단 배너(`ads/BannerAds.kt`, 테스트 배너 단위 `ca-app-pub-3940256099942544/6300978111`), 스크롤 본문과 분리된 `Scaffold(bottomBar)` 영역
- [x] 광고 로딩 실패·네트워크 없음 → 배너 높이 0으로 접힘, 앱 기능 영향 없음
- [x] 접근성 서비스·조준점 오버레이·실행 시각화에는 광고 호출 없음

## 2. 매크로 설정 백업 / 복원 (P1)

- [x] `data/MacroBackup.kt` — JSON 형식(format/formatVersion/versionName/exportedAt/macros/settings)
- [x] 내보내기 `ACTION_CREATE_DOCUMENT`(`remote-switch-settings-yyyyMMdd-HHmm.json`)
- [x] 불러오기 `ACTION_OPEN_DOCUMENT` → 검사 → **기존 매크로 덮어쓰기 확인 다이얼로그** → 적용 후 즉시 UI 반영
- [x] 깨진 항목 건너뛰기(개수 안내), `remoteDeviceName`은 이 폰 값 유지
- [x] 홈 화면 **매크로 백업** 카드: `설정 내보내기` / `설정 불러오기` / 마지막 백업 시각

## 버전

- `versionName 1.1.0` / `versionCode 12`

## 완료 기준

- CI(`:app:assembleDebug`) 성공
- `remote-switch-1.1.0-debug.apk` 아티팩트 생성
- 실기기: 리모콘 키 감지·매크로 실행·조준점이 1.0.0과 동일, 광고는 홈 하단에서만 표시
