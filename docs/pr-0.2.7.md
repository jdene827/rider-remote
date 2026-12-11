## 요약
0.2.7 — 매크로 실행 시각화의 **표시 시간 · 색상 · 투명도**를 홈에서 직접 꾸미고, 빠져 있던 **`도착`·`픽업완료` 프리셋**을 추가했습니다. Closes #17

## 1. 시각화 꾸미기 (시간 · 색 · 투명도)
- `data/VisualStyle.kt`(신규): `VisualStyle(durationMs, colorArgb, alphaPercent)` + 범위 클램프(200~1500ms, 20~100%) + 팔레트 7색(민트 `#2AC1BC`, 하늘 `#38BDF8`, 연두 `#4ADE80`, 노랑 `#FACC15`, 주황 `#FB923C`, 빨강 `#F43F5E`, 흰색 `#F8FAFC`) + `summary`(`0.5초 · 투명도 85%`).
- `data/MacroStore.kt`: `visual_duration_ms`(기본 500) · `visual_color_argb`(기본 `0xFF2AC1BC`) · `visual_alpha_percent`(기본 85) 저장. 읽기·쓰기 모두 범위 클램프, `visualStyle` / `saveVisualStyle(style)` 제공.
- `service/ExecutionVisual.kt`: 고정 `DURATION_MS = 500`·고정 민트/알파를 설정값으로 교체.
  - 탭 리플·중심점, 스와이프 선·화살촉·도착점·진행 점, 앱 켜기/뒤로가기 배지 테두리까지 **모두** 같은 색.
  - 투명도는 그려지는 모든 요소의 알파에 곱함(배지 배경 포함).
  - `Handler` 진행도 계산과 **안전 제거 타이머를 설정한 `durationMs`와 동일하게** 맞춰, 설정 시간 뒤 정확히 사라집니다.
  - `testTap(context, x, y, label, style)` — 저장 전 값으로도 1회 표시(오버레이 권한 필요, 홈 스위치와 무관).
- `ui/VisualStyleDialog.kt`(신규)
  - 표시 시간 슬라이더 `0.2초 ~ 1.5초`(0.1초 단위, 현재 값 표시)
  - 색상 칩 7개(선택 시 굵은 테두리 + 점 표시, 읽어 주기 이름 포함)
  - 투명도 슬라이더 `20% ~ 100%`(5% 단위, `%` 표시)
  - 다이얼로그 안 미리보기(배지 + 리플을 고른 색·투명도로)와 `화면에서 테스트`(화면 중앙 1회, 권한 없으면 안내 + `권한 켜기`)
- `ui/HomeScreen.kt`: `매크로 실행 시각화` 스위치 바로 아래 **시각화 모양** 줄 — 색 점 + 요약 + `꾸미기` 버튼. 시각화가 꺼져 있어도 눌러서 미리 맞출 수 있습니다.
- `MainActivity.kt`: 시각화 모양 상태·다이얼로그 연결, 저장 Toast, 테스트는 화면 전체 크기(`DisplayGeometry`)의 중앙에 표시.

## 2. `도착` · `픽업완료` · `오른쪽밀기` 프리셋
- `ARRIVE("도착", AUTO_TEXT, keywords = 도착, 매장도착, 매장 도착, 픽업도착, 도착완료, 도착 완료)`
- `PICKUP("픽업완료", AUTO_TEXT, keywords = 픽업완료, 픽업 완료, 픽업, 음식수령, 수령완료)`
- `SLIDE_RIGHT("오른쪽밀기", SWIPE, RIGHT, y 88%, x 18% → 86%, 350ms)` — 쿠팡이츠 픽업완료 슬라이드 버튼
  - `SwipeDirection`에 `RIGHT` 추가, `DeliveryPreset`에 `swipeFromX`/`swipeToX`/`swipeDurationMs` 필드 추가
  - **`isVerticalSheetSwipe`는 이제 `UP`/`DOWN`만** — 가로 스와이프를 대각선으로 오인해 세로 좌표로 덮어쓰지 않습니다. `isHorizontalSlideSwipe`·`looksOffHorizontalSwipe`를 따로 두어 `resolveSwipePoints`가 세로/가로를 각각 보정합니다.
  - `MacroEditDialog`: 프리셋을 고르면 `swipeDurationMs`(350ms)로 채우고, 가로 프리셋은 같은 높이 기본 좌표로 맞춥니다. 조준점으로 한 점만 찍으면 반대 축을 맞춰 주고, 대각선 경고는 세로 프리셋에만, 가로 어긋남 경고는 오른쪽밀기에만 뜹니다. `alignToDirection`에 `RIGHT` 분기 추가.
- 칩 순서: `수락 · 거절 · 배차받기 · 도착 · 픽업완료 · 배달완료 · 정보올리기 · 정보내리기 · 오른쪽밀기 · 이전배달확인 · 뒤로가기` (편집 화면 칩은 `DeliveryPreset.entries`를 그대로 그리므로 자동 반영)
- README · SPEC 프리셋 표와 프로젝트 구조 갱신.

## 3. `세 번` 누르기 (`PressType.TRIPLE`)
- `PressType`: `SINGLE`(한 번) · `DOUBLE`(두 번) · `TRIPLE`(세 번) · `LONG`(길게). 편집 화면 칩은 `PressType.entries` 기반이라 자동 노출.
- `resolveTask`: `tapCount >= 3` → `TRIPLE`, `2` → `DOUBLE`, 그 외 `SINGLE`.
- **반응 속도**: 그 버튼에 `TRIPLE` 매크로가 없으면(`MacroStore.hasTripleBinding`) 두 번째 탭의 UP에서 280ms를 더 기다리지 않고 바로 `DOUBLE`을 실행합니다. `TRIPLE` 매크로가 있는 버튼만 세 번째 탭까지 기다립니다.

## 4. 길게 누르기(누르고 있기)가 안 되던 문제 수정
- `LONG_PRESS_MS` **550 → 420ms**. 리모콘이 자체 타임아웃(300~500ms)으로 UP을 끊으면 0.55초를 못 채워 `SINGLE`로 빠지고, `LONG` 매크로만 있으면 아무 일도 일어나지 않았습니다.
- **원인 2**: 리모콘이 누르는 동안 `ACTION_DOWN`을 반복(`repeatCount = 0`으로 보내는 기기도 있음)하면 기존 코드가 매 DOWN마다 길게 누르기 타이머를 취소·재예약해, 누르고 있어도 `LONG`이 영영 실행되지 않았습니다. `isDown` 가드로 누르고 있는 동안에는 처음 예약한 타이머를 유지합니다.
- `ACTION_UP`/`resetPress`에서 `isDown`도 함께 정리하고, 중복 UP은 조용히 무시합니다.
- **진단**: 길게 매크로만 있는 버튼을 짧게 누르면 진단 카드에 `차단 — 길게(0.4초 이상) 눌러야 실행됩니다`. 그 밖의 경우 `차단 — {한 번|두 번|세 번} 매크로가 없습니다`와 이 버튼에 매크로가 있는 누름 방식을 함께 보여 줍니다.

## 5. 버전·서명
- `versionCode = 9`, `versionName = "0.2.7"`
- `app/debug.keystore` 고정 서명 유지 → 0.2.6 위에 덮어쓰기 업데이트 가능
- `jdene827/baro` 접근·수정 없음, 새 권한·외부 라이브러리 없음

## 확인 방법
1. CI `success` → `rider-debug-apk` 아티팩트
2. 홈 → `꾸미기` → 표시 시간 1.0초·주황·투명도 60% 저장 → `화면에서 테스트`로 확인
3. 매크로 편집 → 프리셋 칩에 `도착`·`픽업완료`·`오른쪽밀기`가 보이고, 고르면 찾는 글자/좌표가 채워지는지
4. 쿠팡이츠 하단 슬라이드 버튼에서 `오른쪽밀기`가 가로로 밀리는지(시각화 선이 같은 높이 가로선인지)
5. 누름 방식을 `길게`로 저장 → 리모콘을 0.4초 이상 누르고 있을 때 실행되는지 / 짧게 눌렀을 때 진단 카드에 안내가 뜨는지
6. `세 번` 매크로 저장 → 세 번 눌렀을 때만 실행되는지
