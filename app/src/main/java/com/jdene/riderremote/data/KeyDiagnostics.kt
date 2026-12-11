package com.jdene.riderremote.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 접근성 서비스가 실제로 받은 마지막 키 한 건 (0.2.5 진단).
 *
 * 리모콘을 눌렀는데 매크로가 안 먹을 때, 앱이 키를 받았는지 / 어느 기기로 들어왔는지 /
 * 어느 단계에서 걸러졌는지를 홈 화면 한 줄로 바로 보여 주려고 만든 기록입니다.
 */
data class LastKeyReport(
    /** KEYCODE_ 를 뗀 키 이름 (예: MEDIA_PLAY, VOLUME_UP, BUTTON_1) */
    val keyName: String,
    /** 이벤트에 실려 온 기기 이름 (없으면 null) */
    val deviceName: String?,
    /** 안드로이드가 외부 입력 장치로 확인했는지 */
    val external: Boolean,
    /** 가상 입력 장치로 들어왔는지 */
    val virtualDevice: Boolean,
    /** 통과했는지 (매크로로 이어질 수 있었는지) */
    val passed: Boolean,
    /** 통과/차단 사유 또는 실행 결과 한 줄 */
    val verdict: String,
    val atMillis: Long
)

/** 접근성 서비스 → 홈 화면으로 마지막 키 기록을 넘기는 통로 */
object KeyDiagnostics {

    private val _last = MutableStateFlow<LastKeyReport?>(null)
    val last: StateFlow<LastKeyReport?> = _last.asStateFlow()

    fun publish(report: LastKeyReport) {
        _last.value = report
    }

    /** 매크로가 실제로 실행된 뒤, 같은 기록의 결과 문구만 바꿉니다. */
    fun updateVerdict(verdict: String) {
        val current = _last.value ?: return
        _last.value = current.copy(verdict = verdict, passed = true)
    }

    fun clear() {
        _last.value = null
    }
}
