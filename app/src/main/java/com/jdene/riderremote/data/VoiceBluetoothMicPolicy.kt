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
 *  - **1.2.18 (`#41382`)**: 라우팅 전에 `am.mode = AudioManager.MODE_IN_COMMUNICATION` 으로 전환하고(이전 값 저장),
 *    원복 때 저장한 이전 모드로 되돌립니다. `MODE_NORMAL` 인 채로는 `SpeechRecognizer` 가 HFP 마이크로
 *    넘어가지 않는 기기(Galaxy S24 Ultra One UI 등)가 있습니다.
 *
 * AudioManager 상수는 JVM 단위 테스트를 위해 정수 값으로 다룹니다
 * (`AudioDeviceInfo.TYPE_BLUETOOTH_SCO = 7`, `AudioDeviceInfo.TYPE_BLE_HEADSET = 26`).
 */
object VoiceBluetoothMicPolicy {

    /** `AudioDeviceInfo.TYPE_BLUETOOTH_SCO` */ const val TYPE_BLUETOOTH_SCO = 7

    /** `AudioDeviceInfo.TYPE_BLE_HEADSET` (API 31+) */ const val TYPE_BLE_HEADSET = 26

    /** `AudioDeviceInfo.TYPE_BLUETOOTH_A2DP` — 출력 전용(미지원) 블루투스 장치. 진단 로그에만 표기합니다. 1.2.18 */
    const val TYPE_BLUETOOTH_A2DP = 8

    /** `AudioManager.MODE_NORMAL` */ const val AUDIO_MODE_NORMAL = 0

    /** `AudioManager.MODE_IN_COMMUNICATION` — `SpeechRecognizer` 가 헤드셋 마이크(HFP)로 듣게 하는 통화 모드 */
    const val AUDIO_MODE_IN_COMMUNICATION = 3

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

    // ------------------------------------------------------------------ 1.2.18: 라우팅 진단 로그

    /**
     * `applyBluetoothMicRouting()` 이 실제로 본 값을 그대로 모은 기록.
     * 실기기에서 헤드셋 마이크가 왜 안 잡히는지(권한·통화 모드·장치 목록·통화 장치) 한 줄로 확인하기 위한 것입니다.
     */
    data class RoutingDiagnostics(
        val apiLevel: Int,
        val useBluetoothMic: Boolean,
        val bluetoothConnectGranted: Boolean,
        val routingMode: RoutingMode,
        val outcome: RouteOutcome,
        /** `availableCommunicationDevices` 가 돌려준 장치 타입 전체 (예: [2, 7, 26, 8]) */
        val candidateTypes: List<Int> = emptyList(),
        /** 선택한 블루투스 마이크 타입(없으면 null) */
        val selectedType: Int? = null,
        /** `am.mode` 전환 전 값(예: MODE_NORMAL=0) */
        val audioModeBefore: Int? = null,
        /** `am.mode` 전환 후 값(예: MODE_IN_COMMUNICATION=3) */
        val audioModeAfter: Int? = null,
        /** `setCommunicationDevice()` 반환값(API 31+). 시도하지 않았으면 null */
        val setCommunicationDeviceResult: Boolean? = null,
        /** 라우팅 뒤 `am.communicationDevice` 의 타입·id (없으면 null) */
        val communicationDeviceType: Int? = null,
        val communicationDeviceId: Int? = null,
        /** 헤드셋 제품명 등 짧은 이름 */
        val deviceName: String? = null
    )

    /** `AudioManager.mode` 정수를 이름으로 — 진단 로그용 */
    fun audioModeName(mode: Int?): String = when (mode) {
        null -> "?"
        0 -> "NORMAL"
        1 -> "RINGTONE"
        2 -> "IN_CALL"
        3 -> "IN_COMMUNICATION"
        4 -> "IN_CALL_SCREENING"
        else -> "MODE($mode)"
    }

    /** `AudioDeviceInfo.TYPE_*` 정수를 이름으로 — 진단 로그용 (미지원 타입 포함) */
    fun deviceTypeName(type: Int?): String = when (type) {
        null -> "?"
        0 -> "UNKNOWN"
        1 -> "BUILTIN_EARPIECE"
        2 -> "BUILTIN_SPEAKER"
        3 -> "WIRED_HEADSET"
        4 -> "WIRED_HEADPHONES"
        5 -> "LINE_ANALOG"
        6 -> "LINE_DIGITAL"
        TYPE_BLUETOOTH_SCO -> "BLUETOOTH_SCO"
        TYPE_BLUETOOTH_A2DP -> "BLUETOOTH_A2DP(출력전용·미지원)"
        15 -> "BUILTIN_MIC"
        22 -> "USB_HEADSET"
        TYPE_BLE_HEADSET -> "BLE_HEADSET"
        27 -> "BLE_SPEAKER(미지원)"
        else -> "TYPE($type)"
    }

    /** 출력 전용이라 마이크 라우팅 대상이 아닌 블루투스 타입인지 */
    fun isUnsupportedBluetoothType(type: Int): Boolean =
        type == TYPE_BLUETOOTH_A2DP || type == 27

    /**
     * 1.2.18: 라우팅 결과를 한 줄로 — 시도한 장치 목록 타입·`am.mode` 전환·통화 장치·
     * `BLUETOOTH_CONNECT` 권한·성공/실패를 모두 담습니다.
     *
     * 예: `✓ SCO 라우팅 성공 · BT_CONNECT=허용 · mode NORMAL→IN_COMMUNICATION ·
     *      후보[BUILTIN_SPEAKER, BLUETOOTH_SCO] · 선택 BLUETOOTH_SCO · setCommunicationDevice=true ·
     *      통화장치 BLUETOOTH_SCO`
     */
    fun diagnosticNote(diag: RoutingDiagnostics): String {
        val ok = isRouted(diag.outcome)
        val head = (if (ok) "✓ " else "✗ ") + outcomeLabel(diag.outcome)
        val permission = if (requiresConnectPermission(diag.apiLevel)) {
            if (diag.bluetoothConnectGranted) "BT_CONNECT=허용" else "BT_CONNECT=거부"
        } else {
            "BT_CONNECT=불필요(API${diag.apiLevel})"
        }
        val mode = "mode ${audioModeName(diag.audioModeBefore)}→${audioModeName(diag.audioModeAfter)}"
        val types = if (diag.candidateTypes.isEmpty()) {
            "후보[]"
        } else {
            "후보[" + diag.candidateTypes.joinToString(", ") { deviceTypeName(it) } + "]"
        }
        val parts = ArrayList<String>()
        parts.add(head)
        parts.add(permission)
        parts.add(mode)
        parts.add(types)
        diag.selectedType?.let { parts.add("선택 ${deviceTypeName(it)}") }
        diag.setCommunicationDeviceResult?.let { parts.add("setCommunicationDevice=$it") }
        val comm = diag.communicationDeviceType
        if (comm != null) {
            parts.add("통화장치 ${deviceTypeName(comm)}")
        } else if (diag.routingMode == RoutingMode.COMMUNICATION_DEVICE) {
            parts.add("통화장치 없음")
        }
        diag.deviceName?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add("이름 '$it'") }
        return parts.joinToString(" · ")
    }

    /** 결과 이름 — 진단 한 줄 머리말용 */
    fun outcomeLabel(outcome: RouteOutcome): String = when (outcome) {
        RouteOutcome.ROUTED_SCO -> "SCO 라우팅 성공"
        RouteOutcome.ROUTED_BLE -> "BLE 라우팅 성공"
        RouteOutcome.OFF -> "OFF"
        RouteOutcome.NO_PERMISSION -> "권한 없음"
        RouteOutcome.NO_DEVICE -> "블루투스 마이크 없음"
        RouteOutcome.FAILED -> "라우팅 실패"
    }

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
