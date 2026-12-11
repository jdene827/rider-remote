package com.jdene.riderremote.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 조준점 오버레이에서 어느 좌표를 찍을지 */
enum class AimSlot { START, END, BOTH }

/** 조준점 오버레이가 "저장하고 닫기"를 눌렀을 때 남기는 결과 */
data class AimCapture(
    val slot: AimSlot,
    val start: ScreenPoint?,
    val end: ScreenPoint?
)

/**
 * 조준점 오버레이 서비스와 매크로 편집 화면 사이의 다리.
 *
 * 배달앱 화면을 보면서 조준점을 옮기려면 편집 화면을 떠나야 하는데, 돌아왔을 때
 * 편집 화면이 열려 있지 않을 수도 있습니다. 그래서 찍은 좌표를 두 군데에 남깁니다.
 *  - [MacroStore.draftStart] / [MacroStore.draftEnd] : 앱을 다시 열어도 남는 값
 *  - [AimBus] : 편집 화면이 열려 있으면 바로 그 칸에 채워 넣는 값
 */
object AimBus {

    /** 편집 화면이 아직 받아 가지 않은 조준점 결과 */
    var pending: AimCapture? by mutableStateOf<AimCapture?>(null)
        private set

    fun publish(capture: AimCapture) {
        pending = capture
    }

    /** 편집 화면이 값을 받아 간 뒤 비웁니다. */
    fun consume() {
        pending = null
    }
}
