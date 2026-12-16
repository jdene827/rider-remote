package com.jdene.riderremote.data

/**
 * 1.1.12: 자사 앱 포그라운드 상태를 정확히 추적하기 위한 싱글톤 객체.
 * 접근성 서비스의 lastForegroundPackage 오인식 문제를 해결하기 위해
 * MainActivity의 onResume/onPause에서 직접 상태를 갱신합니다.
 */
object OwnAppState {
    @Volatile
    var isForeground: Boolean = false
}