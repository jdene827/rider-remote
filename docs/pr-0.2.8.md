## 요약
0.2.8 — 실행 시각화가 **실제로 눌린 지점과 정확히 겹치도록** 고쳤습니다. Closes #19

0.2.7 실기기 제보: **"그리고 시각화 터치위치랑 안맞아. 시각화의 글씨가 터치위치인것같아"**

> 이 PR은 **PR #18(0.2.7)의 변경을 포함**합니다. 베이스 브랜치가 `origin/feat/visual-customization`(`7b80040`, PR #18의 head)이고, PR은 `main`을 향합니다. 즉 0.2.6 → 0.2.7 → 0.2.8이 한 번에 들어오는 구성입니다. PR #18은 병합하지 않고 대기 상태로 두었습니다.

## 원인
- 오버레이 창(`TYPE_APPLICATION_OVERLAY`)은 `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`만 주면 **기기에 따라 화면 `(0,0)`이 아니라 상태바·컷아웃 높이만큼 아래**에서 시작합니다. `layoutInDisplayCutoutMode`를 지정하지 않으면 기본값이 컷아웃을 피해 창을 내립니다.
- 시각화는 뷰 좌표(창 원점 기준)로 그리고, `dispatchGesture`는 **화면 전체 좌표**로 움직입니다. 두 좌표계가 창 원점만큼(≈컷아웃/상태바 높이) 어긋나 원이 실제 터치 지점보다 아래에 그려졌고, 원 위 34dp에 그리는 라벨 글씨가 진짜 터치 지점을 덮었습니다.

## 1. 화면 원점 보정 (`service/ExecutionVisual.kt`)
- `VisualView.onDraw`에서 매 프레임 `getLocationOnScreen(screenOrigin)`으로 창의 **실제 화면 원점**을 읽고 `canvas.save(); canvas.translate(-originX, -originY)` 후 그립니다. 상태바·컷아웃 높이가 얼마든 시각화 좌표 = `dispatchGesture` 화면 좌표.
- 창 파라미터에 `layoutInDisplayCutoutMode` 추가 — Android 11(R)+ `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, Android 9(P)~10 `SHORT_EDGES`. 기존 `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`는 그대로.
- `TAP` 리플·중심점·라벨, `SWIPE` 선·화살촉·도착점·진행 점이 **모두** 같은 보정 좌표로 그려집니다.
- 상단 알약 배지(`LAUNCH_APP`·`BACK`)는 창 기준이 아니라 **화면 기준 위쪽 가운데**(`originY + 54dp`, `originX + width/2`)로 그려, 보정 후에도 화면 밖으로 나가지 않습니다. 라벨 알약의 좌우 클램프도 화면 폭 기준(`originX + dp(2)` ~ `originX + width - dp(2)`).

## 2. 조준점·화면 크기 점검 (`AimOverlayService`, `DisplayGeometry`)
- `AimOverlayService`는 이미 `getLocationOnScreen` 차이(`offsetX/offsetY`)를 좌표에 더해 보정하고 있어 **같은 증상이 없었습니다**(저장 좌표는 화면 좌표로 정확).
- 다만 ① 드래그를 끝내는 순간(`ACTION_UP`) 창의 실제 화면 위치를 **다시 읽어** 좌표를 계산하도록 바꿨습니다(창이 상태바·컷아웃 경계를 넘나들며 보정값이 달라지는 기기 대응).
- ② 조준점 원의 중심을 뷰 정중앙으로 옮겼습니다(기존에는 원 중심이 뷰 중심보다 4px 아래 → **보이는 원 중심 = 저장 좌표**). 원 위 이름·아래 좌표 자리는 그대로.
- `DisplayGeometry`는 `maximumWindowMetrics.bounds`(R+) / `getRealSize`(이전)로 화면 전체 크기를 쓰고 있어 오프셋 문제가 없어 **변경하지 않았습니다**.

## 3. 버전·서명
- `versionCode = 10`, `versionName = "0.2.8"`(debug 빌드는 `0.2.8-debug`)
- `app/debug.keystore` 고정 서명 유지 → 0.2.6·0.2.7 위에 덮어쓰기 업데이트 가능
- `jdene827/baro` 접근·수정 없음, 새 권한·외부 라이브러리 없음

## 확인 방법
1. CI `success` → `rider-debug-apk` 아티팩트
2. 홈 → `시각화 모양 → 꾸미기 → 화면에서 테스트`: 화면 중앙에 뜬 리플 원의 **중심**이 실제로 눌린 자리와 겹치는지(0.2.7에서는 원이 아래로 밀려 있었음)
3. 배달앱에서 매크로 실행 → 리플 원 중심·스와이프 선이 실제로 눌린·민 경로와 정확히 겹치는지, 상단 배지가 화면 위쪽 가운데에 뜨는지
4. 화면 맨 위(상태바·펀치홀 근처)와 맨 아래(홈 인디케이터 근처)에서도 어긋나지 않는지
5. 조준점 띄우기 → 원을 끌어다 놓고 저장 → 저장된 좌표가 원 중심과 같은지
