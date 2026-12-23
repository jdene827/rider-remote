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
}
