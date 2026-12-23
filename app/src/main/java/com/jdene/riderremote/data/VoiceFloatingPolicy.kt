package com.jdene.riderremote.data

import kotlin.math.abs

/**
 * 1.2.14 v9: 플로팅 ON/OFF 버튼의 **톡 탭 · 드래그 · 길게 누르기** 규칙(순수 정책, JVM 단위 테스트 대상).
 *
 * - **톡 탭**(움직임 없이 짧게): 기존 그대로 보이스 터치 ON/OFF 토글
 * - **드래그**(touchSlop 초과 이동): 버튼 이동 + 위치 저장
 * - **길게 누르기**(500ms, 움직임이 touchSlop 이내): 짧은 진동(30ms) + Remote Switch 앱 화면으로 진입
 *
 * 길게 누르기가 발동하면 손을 뗄 때 **절대 톡 탭(토글)이 실행되지 않도록** [ReleaseAction]으로 막습니다.
 * 드래그가 시작되면 길게 누르기 타이머를 즉시 취소합니다.
 */
object VoiceFloatingPolicy {

    /** 길게 누르기 판정 시간 */
    const val LONG_PRESS_MS = 500L

    /** 길게 누르기 진동 길이 */
    const val LONG_PRESS_VIBRATE_MS = 30L

    enum class ReleaseAction { TOGGLE, SAVE_POSITION, OPEN_APP }

    /** 손가락 이동이 touchSlop을 넘었는지(넘으면 드래그로 보고 길게 누르기를 취소). */
    fun movedBeyondSlop(dx: Float, dy: Float, touchSlop: Int): Boolean =
        abs(dx) > touchSlop || abs(dy) > touchSlop

    /** 길게 누르기 타이머가 발동해도 되는 상태인지 — 드래그 중·이미 발동·손을 뗀 상태면 불가. */
    fun canFireLongPress(pressed: Boolean, dragging: Boolean, longPressFired: Boolean): Boolean =
        pressed && !dragging && !longPressFired

    /** 길게 누르기 타이머를 지금 취소해야 하는지(드래그 시작·이미 발동). */
    fun shouldCancelLongPress(dragging: Boolean, longPressFired: Boolean): Boolean =
        dragging || longPressFired

    /**
     * 손을 들었을 때 `ACTION_UP`에서 할 일.
     * 길게 누르기가 발동했으면 앱은 이미 열렸으므로 토글·위치 저장을 하지 않습니다.
     */
    fun releaseAction(dragging: Boolean, longPressFired: Boolean): ReleaseAction = when {
        longPressFired -> ReleaseAction.OPEN_APP
        dragging -> ReleaseAction.SAVE_POSITION
        else -> ReleaseAction.TOGGLE
    }

    // ------------------------------------------------------------------ 1.2.14 v10: 상태 표시·숨쉬기

    /** 1.2.14 v10: 플로팅 아이콘·보이스 탭의 표시 상태 (`듣는 중` / `대기` / `OFF`) */
    enum class RingState { LISTENING, PAUSED, OFF }

    /** 1.2.14 v10: 실행 완료 초록 번쩍이 유지되는 시간 */
    const val FLASH_DONE_MS = 300L

    /** 1.2.14 v10: 숨쉬기(Breathing) 펄스 왕복 한 번(커졌다 작아지기)의 기준 시간 */
    const val BREATH_DURATION_MS = 1300L

    /**
     * 1.2.14 v10: 지금 표시해야 할 상태를 판정합니다.
     *
     * - `OFF`: 보이스 터치 스위치가 꺼져 있음 → 어두운 정지 링
     * - `LISTENING`: 지금 듣고 있거나(`VoiceTouchController.isListening`) 상시 듣기 루프가 돌고 있음
     *   → 링/테두리가 부드럽게 커졌다 작아지는 숨쉬기(Breathing) 펄스
     * - `PAUSED`(대기): 켜져 있지만 지금은 듣지 않음(일시 정지 포함) → 회색 정지 링
     */
    fun ringState(
        voiceEnabled: Boolean,
        listening: Boolean,
        alwaysListen: Boolean,
        alwaysActive: Boolean
    ): RingState = when {
        !voiceEnabled -> RingState.OFF
        listening || (alwaysListen && alwaysActive) -> RingState.LISTENING
        else -> RingState.PAUSED
    }

    /** 1.2.14 v10: 지금 숨쉬기 애니메이션을 돌려야 하는지 — 듣는 중이고 화면이 켜져 있을 때만. */
    fun shouldBreathe(state: RingState, screenInteractive: Boolean): Boolean =
        state == RingState.LISTENING && screenInteractive
}
