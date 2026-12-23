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

    /**
     * 1.2.14 v7: 상시 듣기 루프가 **지금 실제로 돌고 있는지** (런타임 상태).
     *
     * 저장값 `MacroStore.voiceAlwaysListen` 과 다를 수 있습니다 — 상시 듣기 중 `VOICE` 버튼으로
     * 일시 취소(일시 정지)되면 저장값은 유지되지만 이 값은 `false` 가 되어, 플로팅 버튼·설정 화면이
     * "듣는 중"이 아닌 대기 상태임을 정확하게 보여 줍니다.
     */
    var alwaysActive: Boolean by mutableStateOf(false)
        private set

    fun notifyChanged() {
        revision += 1
    }

    /** 1.2.14 v7: 런타임 상시 듣기 상태를 갱신합니다. 값이 바뀐 경우에만 revision 을 올립니다. */
    fun updateAlwaysActive(active: Boolean) {
        if (alwaysActive == active) return
        alwaysActive = active
        revision += 1
    }
}
