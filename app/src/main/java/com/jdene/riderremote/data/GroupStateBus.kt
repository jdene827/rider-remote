package com.jdene.riderremote.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 1.1.3: 접근성 서비스에서 포그라운드 앱 변화로 그룹 ON/OFF 상태가 바뀌었을 때
 * 홈 화면이 바로 다시 읽도록 알리는 리비전 버스.
 */
object GroupStateBus {

    private val _revisions = MutableStateFlow(0L)
    val revisions: StateFlow<Long> = _revisions.asStateFlow()

    fun publish() {
        _revisions.value += 1L
    }
}