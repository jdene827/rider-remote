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

    fun clear() {
        _last.value = null
    }
}