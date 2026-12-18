package com.jdene.riderremote.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 접근성 서비스가 수신한 마지막 키 기록.
 */
data class LastKeyReport(
    val keyName: String,
    val deviceName: String?,
    val external: Boolean,
    val virtualDevice: Boolean,
    val passed: Boolean,
    val verdict: String,
    val atMillis: Long
)

object KeyDiagnostics {

    private val _last = MutableStateFlow<LastKeyReport?>(null)
    val last: StateFlow<LastKeyReport?> = _last.asStateFlow()

    fun publish(report: LastKeyReport) {
        _last.value = report
    }

    fun updateVerdict(verdict: String) {
        val current = _last.value ?: return
        _last.value = current.copy(verdict = verdict, passed = true)
    }

    /**
     * 1.2.8: 제스처 완료/취소 콜백이 늦게 도착해도 그 사이 새 키 입력 기록이 떴다면
     * 예전 기록을 덮어쓰지 않도록, 지정한 기록(`atMillis`)이 아직 최신일 때만 갱신합니다.
     */
    fun updateVerdictIf(atMillis: Long, verdict: String) {
        val current = _last.value ?: return
        if (current.atMillis != atMillis) return
        _last.value = current.copy(verdict = verdict, passed = true)
    }

    fun clear() {
        _last.value = null
    }
}