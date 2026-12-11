# [0.2.7] 시각화 시간·색·투명도 커스텀 + `도착`·`픽업완료` 프리셋

## 요청
> "시각화 시간조절하게해주고 색이나 투명도 커스텀되면 좋을듯?"
> "그리고 도착 버튼을 안넣었네" · "픽업 완료 프리셋도 빠짐"

0.2.6까지 실행 시각화는 **0.5초 · 민트색**으로 코드에 박혀 있었고, 배달 동작 프리셋에는 `도착`·`픽업완료`가 없었습니다.

## 할 일

### 1. 시각화 모양 설정 저장 (`data/MacroStore.kt`, `data/VisualStyle.kt`)
- `visualDurationMs: Int` — 기본 `500`, 범위 `200..1500` (키 `visual_duration_ms`)
- `visualColorArgb: Int` — 기본 `0xFF2AC1BC` 민트 (키 `visual_color_argb`)
- `visualAlphaPercent: Int` — 기본 `85`, 범위 `20..100` (키 `visual_alpha_percent`)
- `visualStyle` / `saveVisualStyle(style)`로 세 값을 한 번에 읽고 저장. 범위를 벗어난 값은 항상 클램프.

### 2. 시각화 렌더링 반영 (`service/ExecutionVisual.kt`)
- 고정 `DURATION_MS = 500L`·고정 민트/알파 대신 설정값을 사용.
- 탭 리플·중심점, 스와이프 선/화살촉/점, 상단 배지(앱 켜기·뒤로가기) **모두**에 색과 투명도 적용.
- `Handler` 진행도 계산과 안전 제거 타이머를 설정한 `durationMs`에 맞춤.
- 다이얼로그의 `화면에서 테스트`용 `ExecutionVisual.testTap(context, x, y, label, style)` 추가(저장 전 값, 홈 스위치가 꺼져 있어도 1회 표시).

### 3. 홈 화면 & 꾸미기 다이얼로그 (`ui/HomeScreen.kt`, `ui/VisualStyleDialog.kt` 신규)
- 홈 시각화 스위치 아래 `시각화 모양` 줄: 색 점 + 현재 요약(`0.5초 · 투명도 85%`) + `꾸미기` 버튼(시각화가 꺼져 있어도 누를 수 있음).
- `VisualStyleDialog`
  - 표시 시간 슬라이더 `0.2초 ~ 1.5초` (0.1초 단위, 현재 값 표시)
  - 색상 칩 7개: 민트 `#2AC1BC` · 하늘 `#38BDF8` · 연두 `#4ADE80` · 노랑 `#FACC15` · 주황 `#FB923C` · 빨강 `#F43F5E` · 흰색 `#F8FAFC` (선택 테두리 강조)
  - 투명도 슬라이더 `20% ~ 100%` (5% 단위, 현재 값 `%` 표시)
  - 다이얼로그 안 미리보기 + `화면에서 테스트`(오버레이 권한 없으면 권한 안내·켜기 버튼)

### 4. `도착`·`픽업완료` 프리셋 추가 (`data/DeliveryPresets.kt`)
- `ARRIVE("도착", ActionType.AUTO_TEXT, keywords = listOf("도착", "매장도착", "매장 도착", "픽업도착", "도착완료", "도착 완료"))`
- `PICKUP("픽업완료", ActionType.AUTO_TEXT, keywords = listOf("픽업완료", "픽업 완료", "픽업", "음식수령", "수령완료"))`
- 칩 순서: `수락 · 거절 · 배차받기 · 도착 · 픽업완료 · 배달완료 · 정보올리기 · 정보내리기 · 이전배달확인 · 뒤로가기`
- README·SPEC 프리셋 표에 반영.

### 5. 버전
- `versionCode = 9`, `versionName = "0.2.7"`, `app/debug.keystore` 고정 서명 유지, `jdene827/baro`는 건드리지 않음.

## 확인
- CI `success` + `rider-debug-apk` 아티팩트
- APK 내부 `versionName 0.2.7-debug` / `versionCode 9` / 서명 인증서가 커밋된 `app/debug.keystore`와 일치
