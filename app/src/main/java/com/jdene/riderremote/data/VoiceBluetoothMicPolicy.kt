package com.jdene.riderremote.data

/**
 * 1.2.14 v19: 보이스 터치 `헤드셋 마이크 사용` ON/OFF 의 **순수 판정 규칙**.
 *
 * ON 이면 연결된 블루투스 헤드셋 마이크를 우선 사용하고, 없으면 폰 마이크로 조용히 대체합니다.
 *
 *  - Android 12+(API 31+): `AudioManager.availableCommunicationDevices` 에서 `TYPE_BLUETOOTH_SCO` 또는
 *    `TYPE_BLE_HEADSET` 을 찾아 `setCommunicationDevice(device)` 로 통화 장치를 고릅니다.
 *    이 경로는 `BLUETOOTH_CONNECT` 런타임 권한이 필요합니다.
 *  - Android 11 이하(API < 31): `startBluetoothSco()` + `isBluetoothScoOn = true` (블루투스 권한은 설치 시 부여).
 *  - OFF·중지·정리 때는 반드시 `clearCommunicationDevice()` 또는 `stopBluetoothSco()` + `isBluetoothScoOn = false`
 *    로 원복해 통화 모드(HFP)가 굳지 않게 합니다.
 *
 * AudioManager 상수는 JVM 단위 테스트를 위해 정수 값으로 다룹니다
 * (`AudioDeviceInfo.TYPE_BLUETOOTH_SCO = 7`, `AudioDeviceInfo.TYPE_BLE_HEADSET = 26`).
 */
object VoiceBluetoothMicPolicy {

    /** `AudioDeviceInfo.TYPE_BLUETOOTH_SCO` */ const val TYPE_BLUETOOTH_SCO = 7

    /** `AudioDeviceInfo.TYPE_BLE_HEADSET` (API 31+) */ const val TYPE_BLE_HEADSET = 26

    /** `Build.VERSION_CODES.S` (Android 12) */
    const val API_S = 31

    /** `AudioManager` 통화 장치로 선택할 수 있는 블루투스 마이크 종류 — SCO 먼저, 그다음 BLE */
    val BLUETOOTH_MIC_TYPES: List<Int> = listOf(TYPE_BLUETOOTH_SCO, TYPE_BLE_HEADSET)

    /** 최근 기록에 남길 짧은 진단 줄의 동작 이름 */
    const val LOG_ACTION = "헤드셋 마이크"

    enum class RoutingMode {
        /** 헤드셋 마이크 라우팅 안 함(OFF 또는 권한 없음) — 폰 마이크 그대로 */
        NONE,
        /** API 31+: `setCommunicationDevice` 로 통화 장치 지정 */
        COMMUNICATION_DEVICE,
        /** API < 31: `startBluetoothSco()` + `isBluetoothScoOn = true` */
        LEGACY_SCO
    }

    enum class RouteOutcome {
        /** SCO 헤드셋 마이크로 라우팅됨 */
        ROUTED_SCO,
        /** BLE 헤드셋 마이크로 라우팅됨 */
        ROUTED_BLE,
        /** 설정 OFF — 폰 마이크 */
        OFF,
        /** BLUETOOTH_CONNECT 권한 없음 — 폰 마이크로 대체 */
        NO_PERMISSION,
        /** 연결된 블루투스 헤드셋 없음 — 폰 마이크로 대체 */
        NO_DEVICE,
        /** 라우팅 실패(예외·false 반환) — 폰 마이크로 대체 */
        FAILED
    }

    /** `AudioDeviceInfo` 중 판정에 필요한 값만 옮긴 것 */
    data class Device(val type: Int, val id: Int)

    /** `AudioDeviceInfo.TYPE_*` 가 블루투스 마이크 장치인지 */
    fun isBluetoothMicType(type: Int): Boolean = type in BLUETOOTH_MIC_TYPES

    /** 이 API 레벨에서 `BLUETOOTH_CONNECT` 런타임 권한이 필요한지 (API 31+) */
    fun requiresConnectPermission(apiLevel: Int): Boolean = apiLevel >= API_S

    /** 권한이 충분한지 — API 31+ 에서만 BLUETOOTH_CONNECT 허용 여부를 봅니다. */
    fun isPermissionSatisfied(apiLevel: Int, bluetoothConnectGranted: Boolean): Boolean =
        if (requiresConnectPermission(apiLevel)) bluetoothConnectGranted else true

    /** 지금 설정·권한·API 레벨에서 어떤 방식으로 라우팅할지 */
    fun routingMode(
        useBluetoothMic: Boolean,
        apiLevel: Int,
        bluetoothConnectGranted: Boolean
    ): RoutingMode = when {
        !useBluetoothMic -> RoutingMode.NONE
        !isPermissionSatisfied(apiLevel, bluetoothConnectGranted) -> RoutingMode.NONE
        apiLevel >= API_S -> RoutingMode.COMMUNICATION_DEVICE
        else -> RoutingMode.LEGACY_SCO
    }

    /** 통화 장치 후보 중 블루투스 마이크를 고릅니다. SCO(일반 헤드셋)를 BLE 보다 먼저 고르고, 없으면 null. */
    fun selectDevice(devices: List<Device>): Device? {
        for (type in BLUETOOTH_MIC_TYPES) {
            devices.firstOrNull { it.type == type }?.let { return it }
        }
        return null
    }

    /** 고른 장치 종류에 맞는 결과 */
    fun routedOutcome(deviceType: Int): RouteOutcome =
        if (deviceType == TYPE_BLE_HEADSET) RouteOutcome.ROUTED_BLE else RouteOutcome.ROUTED_SCO

    /** 라우팅에 성공했는지(헤드셋 마이크로 들었는지) */
    fun isRouted(outcome: RouteOutcome): Boolean =
        outcome == RouteOutcome.ROUTED_SCO || outcome == RouteOutcome.ROUTED_BLE

    /** 최근 기록에 남길 짧은 한 줄 — 성공이면 헤드셋 사용, 실패면 폰 마이크로 대체 안내 */
    fun logNote(outcome: RouteOutcome, deviceName: String? = null): String {
        val name = deviceName?.trim().orEmpty().takeIf { it.isNotEmpty() }
        return when (outcome) {
            RouteOutcome.ROUTED_SCO ->
                if (name != null) "헤드셋 마이크 사용 중($name · 통화 모드)" else "헤드셋 마이크 사용 중(통화 모드)"
            RouteOutcome.ROUTED_BLE ->
                if (name != null) "헤드셋 마이크 사용 중($name · BLE)" else "헤드셋 마이크 사용 중(BLE)"
            RouteOutcome.OFF -> "헤드셋 마이크 OFF · 폰 마이크 사용"
            RouteOutcome.NO_PERMISSION -> "블루투스 권한 없음 · 폰 마이크로 대체"
            RouteOutcome.NO_DEVICE -> "블루투스 헤드셋 없음 · 폰 마이크로 대체"
            RouteOutcome.FAILED -> "헤드셋 라우팅 실패 · 폰 마이크로 대체"
        }
    }
}
