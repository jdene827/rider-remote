## 요약

`1.1.1` (versionCode 13) — 이슈 #25 의 두 가지 개선.

1. **홈 화면에 외부 블루투스 리모콘 필수 안내 (한/영)**
2. **매크로 편집 시 조준점이 그 매크로에 저장된 좌표 자리에서 열림**

Closes #25

## 1) 외부 블루투스 리모콘 필수 안내

| 항목 | 값 |
|---|---|
| 위치 | `HomeScreen` — 상태 칩(`접근성/오버레이/시각화`) 바로 아래, 권한 안내 카드 위 |
| 모양 | `RequiredRemoteBanner()` — `primary` 8% 배경 + 35% 테두리, `Icons.Filled.Warning`(primary), 제목·본문·힌트 3줄 |
| 한국어 (`values-ko/strings_home.xml`) | 제목 `외부 블루투스 리모콘 필요` · 본문 `이 앱은 외부 블루투스 리모콘/스위치 기기와 연결해야 작동합니다.` · 힌트 `블루투스 설정에서 리모콘을 페어링한 뒤, 아래 리모콘 기기 지정에서 그 기기를 골라 주세요.` |
| 영어 (`values/strings_home.xml`, 기본) | 제목 `External Bluetooth remote required` · 본문 `An external Bluetooth remote or switch device is required for this app to work.` · 힌트 `Pair the remote in Bluetooth settings first, then pick it under Target Remote Device below.` |
| 동작 | 닫기·조건부 숨김 없음(누를 수 없는 안내 전용). 권한·기기 카드처럼 동작을 가로막지 않음 |

> 저장소에는 `values-en` 이 없고 **`values/` 가 영어 기본**, `values-ko/` 가 한국어입니다(1.0.0 다국어 체계). 그래서 새 문구도 그 두 폴더에 넣었습니다.

## 2) 매크로 편집 시 저장된 좌표에 조준점 표시

- `ui/MacroEditDialog.kt`
  - 숫자 칸 초기값: `initialBinding.start/end` 중 **화면 안에 있는 실제 좌표**를 그대로 사용(스와이프는 시작·끝 모두). `(0, 0)`·화면 밖 값이면 마지막으로 찍은 좌표 → 화면 중앙 순서로 대체.
  - 좌표 구역에 `macro_aim_saved_hint`(`조준점은 저장된 좌표 (x, y)에서 열립니다`) · 스와이프는 `macro_aim_saved_hint_swipe`(`... (x1, y1) → (x2, y2) ...`) 표시.
- `MainActivity.startAimOverlay()`
  - 씨앗 좌표를 `MacroStore.draftStart/draftEnd` 에 덮어쓰던 방식을 없애고 **인텐트 extra**(`EXTRA_SEED_START_X/Y`, `EXTRA_SEED_END_X/Y`)로 직접 전달. "마지막 좌표" 카드가 편집만 해도 바뀌지 않습니다.
- `service/AimOverlayService.kt`
  - 조준점 시작 위치 우선순위: **① 인텐트 씨앗(편집 중인 매크로의 저장 좌표) → ② `draftStart/draftEnd`(마지막으로 찍은 좌표) → ③ `lastSavedBinding()`(마지막으로 저장한 매크로 좌표) → ④ 기본값(화면 중앙, `SHEET_HANDLE_Y`/`SHEET_TOP_Y`)**.
  - 쓸 수 있는 좌표 판정은 새 `ScreenPoint.isUsableOnScreen(width, height)` — `(0, 0)`·화면 밖은 "저장된 좌표 없음"으로 보고 다음 후보로 넘어갑니다.
  - 조준점이 이미 떠 있는데 다시 부르면 기존 창을 `clearViews()` 로 걷어 내고 새 좌표 자리로 다시 그립니다(예전에는 `views.isEmpty()` 조건 때문에 무시).
- `data/MacroStore.kt`
  - `lastSavedBindingId`(키 `last_saved_binding_id`)·`lastSavedBinding()` 추가. `upsert()` 와 중복 덮어쓰기 저장 경로에서 갱신.

## 문서
- `SPEC.md` 4·5·6장 갱신 + 12장(필수 안내·저장 좌표 조준점) 신설
- `README.md` 특징 5번·기능 10번·버전 이력 1.1.1 추가

## 검증 (실제 확인한 것)

- CI run **48926434220** (`pull_request`, `4dda78e`) **success** — 1분 27초
  https://github.com/jdene827/rider-remote/actions/runs/48926434220
- APK 보관: `downloads/rider-remote/remote-switch-1.1.1-debug.apk` · 14,137,496 bytes
  · SHA-256 `26e2968a3a30b1bd8573a724f5e644b1ec22bf86fa7ceb4843ddc416837aa2f4`
- APK 바이너리 매니페스트 직접 파싱: `package com.jdene.riderremote`, **versionCode 13**, versionName `1.1.1-debug`,
  compileSdk 36
- APK `resources.arsc` 에서 새 문구 확인: `이 앱은 외부 블루투스 리모콘/스위치 기기와 연결해야 작동합니다.`,
  `외부 블루투스 리모콘 필요`, `An external Bluetooth remote or switch device is required for this app to work.`,
  `External Bluetooth remote required`, `조준점은 저장된 좌표`(2건 = 단일·스와이프 문구)
- DEX 심볼 확인: `isUsableOnScreen`, `lastSavedBinding`, `EXTRA_SEED_START_X`, `home_required_remote`,
  `macro_aim_saved_hint`, `last_saved_binding_id`
- 서명: v2 블록 인증서 SHA-256 `0d550b2671f132d701992703c6d23a87d146b1bf224feded36cd42b357d83427`
  — **1.1.0 APK와 동일** (고정 디버그 키). 기존 설치 위에 덮어쓰기 설치됩니다. ZIP 무결성 정상.

## 남은 확인 (사용자 몰라)
- 실기기에서 ① 홈 상단 안내 카드가 한/영으로 보이는지 ② 기존 매크로 편집 → `조준점으로 위치 찍기` 시
  조준점이 저장 좌표 자리에서 열리는지 (좌표 구역 안내 문구와 같은 숫자인지) 확인.
- `main` 병합 여부는 지시가 없어 OPEN으로 둡니다.
