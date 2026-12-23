package com.jdene.riderremote.data

/**
 * 1.2.14 검토 수정: 리모콘 키 누름(한 번/두 번/세 번/길게)의 순수 판정 규칙.
 *
 * Android API 를 쓰지 않아 JVM 단위 테스트로 검증합니다.
 * 실제 타이머·매크로 조회는 `RiderAccessibilityService` 가 맡고, 여기서는 "길게 누르기 타이머를
 * 걸지 / 실행 순간 건너뛸지 / UP 에서 무엇으로 처리할지"만 결정합니다.
 */
object KeyPressPolicy {

    /**
     * DOWN 이벤트에서 이 키의 길게 누르기(Long) 타이머를 걸어야 하는지.
     *
     * - 길게 누르기 매크로가 없으면 걸지 않습니다(1.2.9 규칙 유지).
     * - SINGLE 동작이 VOICE 인 키는 길게 누르기 매크로가 함께 있어도 타이머 자체를 걸지 않습니다.
     *   첫 누름이 420ms 를 넘으면 LONG 이 먼저 실행되고 UP 에서 `longPressFired` 로 지워져
     *   VOICE(한 번 누르기)가 아예 실행되지 않던 문제를 막습니다.
     */
    fun shouldScheduleLongPress(hasLongBinding: Boolean, singleActionIsVoice: Boolean): Boolean =
        hasLongBinding && !singleActionIsVoice

    /**
     * 이미 걸려 있는 길게 누르기 타이머가 실행되는 순간 건너뛸지.
     * SINGLE 이 VOICE 이고 이미 듣는 중이면 같은 버튼에서 VOICE 가 두 번 실행되지 않게 건너뜁니다.
     */
    fun shouldSkipLongPressAtFire(singleActionIsVoice: Boolean, voiceListening: Boolean): Boolean =
        singleActionIsVoice && voiceListening

    /** UP 이벤트에서 이번 누름을 어떻게 처리할지 */
    enum class UpAction { CONSUMED_BY_LONG, DOUBLE, SINGLE, WAIT_RESOLVE }

    /**
     * UP 이벤트 처리 결과.
     * `longPressFired` 가 참이면 이미 LONG 이 실행됐으므로 UP 에서는 아무것도 실행하지 않습니다.
     */
    fun upAction(
        tapCount: Int,
        hasTripleBinding: Boolean,
        waitForMultiTap: Boolean,
        longPressFired: Boolean
    ): UpAction = when {
        longPressFired -> UpAction.CONSUMED_BY_LONG
        tapCount >= 2 && !hasTripleBinding -> UpAction.DOUBLE
        !waitForMultiTap -> UpAction.SINGLE
        else -> UpAction.WAIT_RESOLVE
    }
}
