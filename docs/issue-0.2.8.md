# [0.2.8] 시각화 터치 위치 오차 보정 — 오버레이 창 원점을 실제 화면 좌표에 맞춤

## 요청
> "그리고 시각화 터치위치랑 안맞아. 시각화의 글씨가 터치위치인것같아"

0.2.7 실기기 테스트에서 실행 시각화가 실제로 눌린 지점보다 **상태바 높이만큼 아래**에 그려졌습니다. 시각화 원이 아래로 밀려 있으니, 그 원 위쪽에 함께 그리는 라벨 글씨가 실제 터치 지점과 겹쳐 "글씨가 터치 위치인 것처럼" 보였습니다.

## 원인
- `service/ExecutionVisual.kt`는 `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS` 만 주고 창을 `gravity = TOP|START, x=0, y=0`에 붙입니다.
- 그런데 `TYPE_APPLICATION_OVERLAY` 창은 기기(컷아웃·상태바 인셋)에 따라 **화면 (0,0)이 아니라 그 아래에서 시작**할 수 있습니다. `layoutInDisplayCutoutMode`를 지정하지 않으면 기본값(`DEFAULT`)이 컷아웃을 피해 창을 내립니다.
- 시각화는 뷰 좌표(창 원점 기준)로 그리고, `dispatchGesture`는 **화면 전체 좌표**로 움직입니다. 그래서 두 좌표계가 창 원점만큼(≈상태바/컷아웃 높이) 어긋납니다.
- `service/AimOverlayService.kt`는 `view.getLocationOnScreen(loc)` 차이(`offsetX/offsetY`)를 좌표에 더해 이미 보정하고 있어 같은 증상이 없습니다. 저장 좌표는 화면 좌표로 맞게 나옵니다.

## 할 일

### 1. 시각화 좌표계를 화면 좌표에 정확히 맞춤 (`service/ExecutionVisual.kt`)
- 창 파라미터: 기존 `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS` 유지 + **`layoutInDisplayCutoutMode` 지정**
  - Android 9(P)+ → `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`
  - Android 11(R)+ → `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`
- **핵심**: `onDraw`에서 매 프레임 `getLocationOnScreen(origin)`으로 오버레이 뷰의 실제 화면 원점을 읽고, `canvas.translate(-originX, -originY)`로 그 차이를 되돌려 그립니다. 상태바·컷아웃 높이가 얼마든 `dispatchGesture`의 화면 좌표와 1px도 어긋나지 않습니다.
- `TAP` 리플·중심점·라벨, `SWIPE` 선·화살촉·도착점·진행 점 모두 같은 보정 좌표로 통일.
- 상단 중앙 배지(`LAUNCH_APP`·`BACK`)는 "창 기준 위쪽 가운데"가 아니라 **"화면 기준 위쪽 가운데"**(`originY + 54dp`)로 그려, 보정 후에도 화면 밖으로 밀리지 않게 함. 라벨 알약의 좌우 클램프도 화면 폭 기준으로 계산.

### 2. 조준점(`AimOverlayService`)·`DisplayGeometry` 점검
- `AimOverlayService`: `getLocationOnScreen` 보정이 이미 있음 → 유지. 다만 **드래그를 끝내는 순간(ACTION_UP)에 창의 실제 화면 위치를 다시 읽어** 좌표를 계산하도록 바꿔, 창이 상태바·컷아웃 경계를 넘어가며 보정값이 달라지는 기기에서도 정확하게 함.
- 조준점 원의 중심을 뷰 정중앙에 오도록 수정(기존에는 원 중심이 뷰 중심보다 4px 아래라 저장 좌표와 원 중심이 미세하게 어긋났음).
- `DisplayGeometry`: `maximumWindowMetrics.bounds`(R+) / `getRealSize`(이전)로 **화면 전체** 크기를 쓰고 있어 오프셋 문제 없음(변경하지 않음).

### 3. 버전
- `versionCode = 10`, `versionName = "0.2.8"`, `app/debug.keystore` 고정 서명 유지, `jdene827/baro`는 건드리지 않음.
- 이 브랜치는 `origin/feat/visual-customization`(`7b80040`, **PR #18 = 0.2.7**) 위에 올라갑니다. PR 설명에 0.2.7 포함분임을 명시하고 병합은 하지 않고 대기.

## 확인
- CI `success` + `rider-debug-apk` 아티팩트
- APK 내부 `versionName 0.2.8-debug` / `versionCode 10` / v2 서명 인증서가 커밋된 `app/debug.keystore`와 일치
- 실기기: 화면 중앙·상단·하단에서 시각화 원 중심이 실제 눌린 지점과 겹치는지, 스와이프 선이 실제로 민 경로와 같은지
