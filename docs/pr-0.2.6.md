Closes #15

> **PR #14(0.2.5 · `fix/remote-key-detection`)의 변경분을 포함합니다.** 이 브랜치는 `origin/fix/remote-key-detection` 최신 커밋 `e81ab36`에서 시작했고, PR #14가 아직 `main`에 병합되지 않아 아래 diff에 0.2.5 변경이 함께 들어 있습니다. 0.2.5 관련 부분은 PR #14와 같습니다.

## 무엇을

실기기 제보 두 건을 고치고 **0.2.6**으로 올립니다.

> `"정보올리기 내리가이상하고 시각화가 안없어져 / 시각화는 0.5초만 나오게 해줘"`

## 1. 시각화 — 0.5초만, 반드시 사라지게 (`service/ExecutionVisual.kt`)

### 원인
- 제거가 `ValueAnimator.onAnimationEnd` **한 곳에만** 매달려 있었습니다. 시스템 애니메이터 배율이 0인 기기, 메인 루퍼가 막힌 순간, 취소로 끝 콜백이 오지 않은 경우에는 그 콜백이 오지 않아 투명 창이 남습니다.
- `clear()`가 `currentView` 참조를 먼저 지운 뒤 `removeView`를 시도해서, 제거가 한 번 실패하면 다시 지울 참조가 사라졌습니다(고아 오버레이).
- `removeView`는 제거를 다음 프레임으로 미루므로 화면 전체 크기의 반투명 창은 마지막 그림이 남아 보일 수 있습니다.
- 애니메이션 길이도 450ms로 요청(0.5초)과 달랐습니다.

### 변경
- `ValueAnimator` 제거 → 메인 `Handler`로 진행도를 직접 계산(`DURATION_MS = 500`, 16ms 프레임).
- 표시와 동시에 `postDelayed(remove, 500)` **안전 타이머**. 애니메이션 상태와 무관하게 0.5초 뒤 제거.
- 제거는 `removeViewImmediate`(실패 시 `removeView`). 띄운 창을 `active` 목록으로 추적해 실패해도 다음 기회에 다시 지웁니다.
- 새 시각화가 오면 이전 창과 예약 콜백(`frame`·`stop`)을 모두 먼저 정리.
- 추가·제거는 전부 메인 스레드(`onMain`). 접근성 서비스 `onDestroy`에서 `dismissAll()`.

## 2. 정보올리기·정보내리기 — 세로 중앙선 스와이프로 (`data/DeliveryPresets.kt`, `ui/MacroEditDialog.kt`, `data/MacroStore.kt`, `service/GestureRunner.kt`)

### 원인
- `applyPreset`이 `coordsTouched == true`이면 `alignToDirection`으로 **Y만 서로 바꾸고 X는 그대로** 뒀습니다 → 예전 X(1275 / 720)가 남아 대각선.
- 조준점에서 시작점만 다시 찍으면 끝점 X가 그대로 남아 역시 대각선.
- 기본값이 86% ↔ 36%로, 요청한 세로 중앙선(84% ↔ 38%)과 달랐습니다.
- 저장된 대각선 좌표를 정리하는 경로가 없었습니다.

### 변경
- 프리셋 기본 좌표: `centerX`, `y 84% ↔ 38%`(정보올리기 아래→위, 정보내리기 위→아래).
- 프리셋을 고르면 **X까지** 다시 맞춤(`isVerticalSheetSwipe`). 조준점으로 한 점만 찍으면 다른 점의 X도 같은 세로선으로.
- 편집 화면: 대각선이면 빨간 경고 + `프리셋 기본 좌표로 되돌리기`를 **채움 버튼**으로 올리고 목표 좌표를 숫자로 표시. 조준점 기본 위치도 84%/38%로 통일(`AimOverlayService`).
- 홈 카드: 프리셋 스와이프가 대각선이면 `대각선으로 잡혀 있음 — 편집에서 '프리셋 기본 좌표로 되돌리기'…` 안내.
- `MacroStore.migrateSwipePresetDefaults`(저장 키 `swipe_default_version` = 3): 0.2.0 기본값(72%↔30%)과 **0.2.5까지 대각선으로 꼬인 프리셋 스와이프**를 앱을 열 때 한 번 정리. 직접 맞춘 세로 스와이프는 건드리지 않습니다.
- `DeliveryPreset.resolveSwipePoints`: 실행 시점에도 대각선·반대 방향이면 화면 수직 중앙선 좌표로 보정.
- `GestureRunner`: 좌표를 **한 번만** 계산해 시각화와 `dispatchGesture`에 같은 값을 넘깁니다(시각화 선과 실제 경로 불일치 방지).

## 3. 버전·문서

- `versionCode = 8`, `versionName = "0.2.6"`. `app/debug.keystore`·고정 서명 설정은 **손대지 않았습니다** → 0.2.5 위에 덮어쓰기 업데이트 가능.
- `README.md` 0.2.6 절, `SPEC.md` §1-1(시각화)·§6(편집 동작)·§6-1(프리셋 표·헬퍼).

## 확인

- `./gradlew :app:assembleDebug` — GitHub Actions CI.
- 시각화가 0.5초만 보이고 사라지는지, 정보올리기 좌표가 `(720, 2621) → (720, 1186)`처럼 X가 같은지(1440×3120 기준).

병합은 제이든 님 확인 후에 합니다.
