package com.jdene.riderremote.data

import android.os.Build
import android.view.KeyEvent

/**
 * 리모콘 키를 어디까지 받을지 정하는 범위 (0.2.5).
 *
 * 0.2.4까지는 `event.device.isExternal == true`인 키만 받았습니다. 그런데 갤럭시 One UI에서는
 * 블루투스 리모콘의 미디어·볼륨 키가 `device == null`, `isVirtual == true`, `isExternal == false`로
 * onKeyEvent에 들어오는 일이 흔해서, 기기를 "모든 리모콘"으로 지정해도 매크로가 안 먹었습니다.
 * 그래서 기본값을 [INCLUDE_VIRTUAL]로 두고, 필요하면 예전처럼 엄격하게 되돌릴 수 있게 했습니다.
 */
enum class KeyFilterMode(
    val storageValue: String,
    val label: String,
    val summary: String
) {
    EXTERNAL_ONLY(
        storageValue = "EXTERNAL_ONLY",
        label = "외부 기기만",
        summary = "0.2.4까지의 방식입니다. 안드로이드가 '외부 입력 장치'로 확인한 키만 받습니다."
    ),
    INCLUDE_VIRTUAL(
        storageValue = "INCLUDE_VIRTUAL",
        label = "가상·미디어 포함 (기본)",
        summary = "외부 장치로 확인되지 않아도, 기기 정보가 없거나 가상·미디어 키로 들어오는 리모콘 신호를 받습니다. 폰 본체 버튼은 그대로 통과시킵니다."
    ),
    ALL_DEVICES(
        storageValue = "ALL_DEVICES",
        label = "폰 본체 버튼까지 전부",
        summary = "모든 키를 받습니다. 리모콘 신호가 어느 기기로 들어오는지 확인할 때만 쓰세요."
    );

    companion object {
        /** 저장된 문자열을 읽습니다. 값이 없거나 모르는 값이면 기본(가상·미디어 포함)입니다. */
        fun fromStorage(raw: String?): KeyFilterMode =
            KeyFilterMode.entries.firstOrNull { it.storageValue == raw } ?: INCLUDE_VIRTUAL
    }
}

/** 키 하나를 받을지 결정한 결과. 홈 화면 '최근 키 입력' 진단 줄에 그대로 보여 줍니다. */
data class RemoteKeyDecision(val passed: Boolean, val reason: String)

/**
 * [KeyEvent]가 리모콘에서 온 키인지 판단합니다.
 *
 * 판단 순서
 *  1. 외부 입력 장치로 확인되면 이름만 확인하고 통과시킵니다.
 *  2. [KeyFilterMode.ALL_DEVICES]면 폰 본체 버튼까지 통과시킵니다.
 *  3. [KeyFilterMode.EXTERNAL_ONLY]면 외부 장치가 아닌 키는 막습니다(0.2.4 동작).
 *  4. [KeyFilterMode.INCLUDE_VIRTUAL]이면 폰 내장 하드웨어 키 이름(gpio-keys 등)만 막고,
 *     기기 정보가 없거나 가상·미디어로 들어온 키는 받습니다(0.2.5 기본).
 *
 * 리모콘 이름([MacroStore.remoteDeviceName])을 골라 두었다면 이름이 겹칠 때만 통과시킵니다
 * (대소문자 무시, 이름 일부만 겹쳐도 통과). 기기 정보가 아예 없는 키는 이름을 확인할 수 없어
 * 통과시키되, 진단 줄에 그 사실을 남깁니다.
 */
object RemoteKeyFilter {

    /** 폰 본체(내장 하드웨어) 키 이름에 들어가는 조각들 — 갤럭시·픽셀 계열에서 흔한 이름 */
    private val BUILT_IN_NAME_HINTS = listOf(
        "gpio", "qpnp", "pmic", "sec_key", "s2mps", "touchkey", "keypad", "kpd", "hall"
    )

    /** 안드로이드가 '외부 입력 장치'로 확인한 키인지 (0.2.4까지의 기준) */
    fun isExternal(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            device.isExternal
        } else {
            device.id != 0
        }
    }

    /** 폰 본체 버튼으로 보이는 기기 이름인지 */
    fun looksBuiltIn(deviceName: String?): Boolean {
        val lower = deviceName?.lowercase() ?: return false
        return BUILT_IN_NAME_HINTS.any { lower.contains(it) }
    }

    /** 사용자가 고른 리모콘 이름과 기기 이름이 겹치는지 (대소문자 무시) */
    fun nameMatches(deviceName: String, wanted: String): Boolean =
        deviceName.contains(wanted.trim(), ignoreCase = true)

    fun decide(event: KeyEvent, mode: KeyFilterMode, wantedDeviceName: String): RemoteKeyDecision {
        val device = event.device
        val deviceName = device?.name?.takeIf { it.isNotBlank() }
        val wanted = wantedDeviceName.trim()

        // 1) 외부 입력 장치로 확인된 키
        if (isExternal(event)) {
            if (wanted.isNotEmpty() && deviceName != null && !nameMatches(deviceName, wanted)) {
                return RemoteKeyDecision(false, "지정한 '$wanted'와 다른 기기 · $deviceName")
            }
            return RemoteKeyDecision(true, "외부 기기 · ${deviceName ?: "이름 없음"}")
        }

        // 2) 모든 키 허용 모드
        if (mode == KeyFilterMode.ALL_DEVICES) {
            if (wanted.isNotEmpty() && deviceName != null && !nameMatches(deviceName, wanted)) {
                return RemoteKeyDecision(false, "지정한 '$wanted'와 다른 기기 · $deviceName")
            }
            return RemoteKeyDecision(
                true,
                if (deviceName == null) "모든 키 허용 · 기기 정보 없음" else "모든 키 허용 · $deviceName"
            )
        }

        // 3) 0.2.4 방식: 외부 장치가 아니면 막습니다.
        if (mode == KeyFilterMode.EXTERNAL_ONLY) {
            return RemoteKeyDecision(
                false,
                if (deviceName == null) "외부 기기 아님(기기 정보 없음) · '외부 기기만' 모드" else "외부 기기 아님 · $deviceName"
            )
        }

        // 4) 0.2.5 기본: 폰 본체 버튼만 막고 가상·미디어·이름 없는 키는 받습니다.
        if (deviceName != null && looksBuiltIn(deviceName)) {
            return RemoteKeyDecision(false, "폰 본체 버튼 · $deviceName")
        }
        if (wanted.isNotEmpty() && deviceName != null && !nameMatches(deviceName, wanted)) {
            return RemoteKeyDecision(false, "지정한 '$wanted'와 다른 기기 · $deviceName")
        }
        return when {
            device == null -> RemoteKeyDecision(true, "기기 정보 없는 키 · 가상·미디어로 수신")
            device.isVirtual -> RemoteKeyDecision(true, "가상 기기 · ${deviceName ?: "이름 없음"}")
            else -> RemoteKeyDecision(true, "외부 확인 안 됨 · ${deviceName ?: "이름 없음"}")
        }
    }
}
