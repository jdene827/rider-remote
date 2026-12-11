Closes #13

## 무엇이 문제였나

0.2.4는 `RiderAccessibilityService.isFromRemote(event)`에서 `event.device?.isExternal == true`를 요구했습니다. 갤럭시 One UI에서는 블루투스 리모콘의 미디어·볼륨 키가 `device == null`, `isVirtual == true`, `isExternal == false`, 이름 없는 장치로 `onKeyEvent`에 들어오는 일이 흔합니다. 그때 코드는 `false`를 반환해 키를 소비하지 않으므로, 기기를 "모든 리모콘"으로 골라도 매크로가 안 먹고 리모콘 본연의 기능(재생/일시정지·볼륨)만 동작했습니다.

## 0.2.5 변경 사항

### 1. 키 인식 범위 (`data/RemoteKeyFilter.kt` 신규, `MacroStore.keyFilterMode`)

| 모드 | 받는 키 |
|---|---|
| `INCLUDE_VIRTUAL` — **가상·미디어 포함 (기본)** | 외부 기기 + `device == null` / `isVirtual` / 외부 확인 안 됨. 이름이 `gpio`, `qpnp`, `pmic`, `sec_key`, `s2mps`, `touchkey`, `keypad`, `kpd`, `hall` 인 폰 내장 하드웨어 키만 차단 |
| `EXTERNAL_ONLY` — 외부 기기만 | 0.2.4까지의 엄격한 `isExternal` 기준 |
| `ALL_DEVICES` — 폰 본체 버튼까지 전부 | 모든 키 (신호 경로 점검용) |

- 저장 키 `key_filter_mode`, 값이 없거나 모르는 값이면 기본(가상·미디어 포함) → **0.2.4에서 올려도 설정 없이 바로 고쳐집니다.**
- 리모콘 이름을 고른 경우 `deviceName.contains(wanted, ignoreCase = true)`로 유연 매칭(0.2.4는 완전 일치). 기기 정보가 아예 없는 키는 이름을 확인할 수 없으므로 통과시키고 그 사실을 진단 줄에 남깁니다.
- 폰 본체 버튼은 지금처럼 `false`를 반환해 원래 기능이 그대로 동작합니다.
- 홈 설정 타일 **리모콘 키 인식 범위 → 변경** → `ui/KeyFilterDialog.kt`에서 세 모드를 고릅니다.

### 2. 최근 키 입력 진단 (`data/KeyDiagnostics.kt` 신규)

- `onKeyEvent`의 `ACTION_DOWN`(누름 시작)마다 매크로 실행 여부와 무관하게 `LastKeyReport(keyName, deviceName, external, virtualDevice, passed, verdict, atMillis)`를 기록합니다.
- 홈 설정 카드 아래 **최근 키 입력 (리모콘 진단)** 카드:
  - `MEDIA_PLAY · AVRCP · 외부 확인 안 됨 · 20:14:03`
  - `통과 — 기기 정보 없는 키 · 가상·미디어로 수신 · 매크로 있음` / `실행 — 한 번 · 수락` / `차단 — 폰 본체 버튼 · gpio-keys` / `차단 — 이 버튼에 맞는 매크로가 없습니다 · 화면 앞 앱: 배민커넥트` / `차단 — '리모콘 매크로 사용'이 꺼져 있습니다`
  - 기록이 없으면 `아직 받은 키가 없습니다 … 이 줄이 그대로면 접근성 서비스가 리모콘 키를 받지 못하는 상태입니다.`
- 매크로가 실제로 실행되면 `KeyDiagnostics.updateVerdict("실행 — 한 번 · 수락")`로 같은 줄의 문구만 바뀝니다.
- 학습 모드(버튼 자동 인식) 중에도 기록을 남기고, 편집 화면의 인식 결과 문구를 "외부 기기로 확인되지 않은 키입니다. 인식 범위가 '가상·미디어 포함'이면 그대로 동작합니다."로 바꿨습니다.

### 3. 버전·서명

- `versionCode = 7`, `versionName = "0.2.5"`.
- `app/debug.keystore`와 `signingConfigs.getByName("debug")` 고정 설정은 **손대지 않았습니다** → 0.2.4 위에 덮어쓰기 업데이트 가능.

### 4. 문서

`README.md` 0.2.5 절(인식 범위 표·진단 카드), 프로젝트 구조, `SPEC.md` §2(키 처리)·§2-1(진단)·§5(홈 화면).

## 확인 포인트

1. 홈 진단 카드에 키 이름이 뜨는지 (뜨면 접근성 서비스까지는 키가 들어오는 것)
2. `통과`가 뜨는데 매크로가 안 되면 그다음 줄이 `매크로 없음`(대상 앱 불일치 포함)인지
3. 폰 볼륨 버튼은 여전히 원래대로 볼륨이 조절되는지
