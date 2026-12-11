## 제보

`0.2.4`에서 리모콘 기기를 **"모든 리모콘 (외부 기기 전체)"** 로 지정했는데도 매크로가 동작하지 않고, 리모콘의 기본 기능(재생/일시정지·볼륨)만 그대로 동작합니다.

## 원인 추정

`RiderAccessibilityService.isFromRemote(event)`가 `event.device?.isExternal == true`를 엄격하게 요구합니다.

```kotlin
private fun isFromRemote(event: KeyEvent): Boolean {
    val device = event.device ?: return false      // ← device == null 이면 즉시 차단
    if (!isExternalDevice(event)) return false     // ← isExternal == false / isVirtual 이면 차단
    ...
}
```

안드로이드·갤럭시 One UI에서 블루투스 리모콘(특히 AVRCP 미디어 키·볼륨 키)은 `onKeyEvent`에 다음 중 하나로 들어오는 일이 흔합니다.

- `event.device == null`
- `device.isVirtual == true`
- `device.isExternal == false`
- 이름이 비어 있는 장치

이 경우 0.2.4 코드는 `false`를 반환해 키를 소비하지 않고, 그래서 리모콘 본연의 기능이 실행됩니다.

## 요청 (0.2.5)

1. **키 필터 모드** — `MacroStore`에 `keyFilterMode`(`EXTERNAL_ONLY` / `INCLUDE_VIRTUAL` / `ALL_DEVICES`)를 두고 기본값은 **가상·미디어 포함**. 폰 내장 하드웨어 키 이름(`gpio-keys`, `qpnp_pon`, `pmic`, `sec_key`, `s2mps` 등)만 걸러 냅니다. 홈 화면에서 모드를 바꿀 수 있어야 합니다.
2. **리모콘 이름 매칭 완화** — 지정한 이름이 있으면 `deviceName.contains(wanted, ignoreCase = true)`로 유연하게 비교.
3. **최근 키 입력 진단** — `onKeyEvent`가 불릴 때마다(매크로 실행 여부 무관, `ACTION_DOWN`) 키 이름·기기 이름·외부 여부·통과/차단 사유를 남기고, 홈 화면에 `최근 키 입력: ...` 한 줄로 보여 줍니다. 리모콘을 눌렀을 때 앱이 키를 받았는지, 왜 넘어갔는지 바로 알 수 있게.
4. **고정 서명 유지** — `app/debug.keystore`와 `signingConfigs` 고정 설정을 그대로 두어 0.2.4 위에 덮어쓰기 업데이트가 되게.
5. `versionCode = 7`, `versionName = "0.2.5"`.

## 확인 방법

진단 줄에서 `통과`가 보이는데도 매크로가 안 동작하면 그다음 단계(`매크로 없음`·`사용 중지`)가 표시됩니다. 카드가 `아직 받은 키가 없습니다` 그대로면 접근성 서비스가 키를 아예 받지 못하는 상태이므로 서비스를 다시 켜야 합니다.
