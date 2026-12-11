package com.jdene.riderremote.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 자동 인식 모드로 감지한 리모콘 키 정보 */
data class LearnedKey(
    val keyCode: Int,
    val deviceName: String?,
    val isExternal: Boolean
)

/** 접근성 서비스·액티비티에서 감지한 키를 편집 다이얼로그로 전달하는 통로 */
object KeyLearn {

    private val _lastKey = MutableStateFlow<LearnedKey?>(null)
    val lastKey: StateFlow<LearnedKey?> = _lastKey.asStateFlow()

    @Volatile
    var isActive: Boolean = false
        private set

    fun start() {
        _lastKey.value = null
        isActive = true
    }

    fun stop() {
        isActive = false
    }

    fun publish(key: LearnedKey) {
        if (isActive) {
            _lastKey.value = key
        }
    }
}
