package com.jdene.riderremote.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 1.2.14: 보이스 터치 스위치 상태가 바뀌었음을 화면(설정)에 알리는 작은 버스.
 *
 * 설정 화면 밖(플로팅 ON/OFF 버튼, 다른 앱에서 보내는 [VoiceToggleReceiver] 토글)에서
 * 스위치가 바뀌었을 때 설정 화면이 다시 읽어 표시가 어긋나지 않게 합니다.
 */
object VoiceStateBus {

    /** 바뀔 때마다 1씩 증가합니다. */
    var revision: Int by mutableStateOf(0)
        private set

    fun notifyChanged() {
        revision += 1
    }
}
