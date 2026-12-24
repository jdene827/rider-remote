package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v9 순수 단위 테스트 —
 *  ① 실제 활성 창 패키지 기반 자사 앱 판별(`isOwnAppPackage`),
 *  ② 플로팅 버튼 길게 누르기·드래그·톡 탭 규칙,
 *  ③ 스와이프 진단 문구(사유·좌표·화면 크기).
 *  (1.2.14 v18: 기본 내장 스와이프 4종·좌표 오버라이드 테스트 제거)
 */
class VoiceV9PolicyTest {

    // ---- ① 자사 앱(Remote Switch) 판별 ----

    @Test
    fun v9_isOwnAppPackage_externalActiveAppWinsOverStaleForegroundFlag() {
        // 1.2.14까지의 버그: OwnAppState.isForeground 가 true 로 굳어 있어도
        // 실제 활성 창이 다른 앱(런처·크롬·배민 등)이면 외부 앱 → 실행 허용(false)
        assertFalse(
            VoiceMatchPolicy.isOwnAppPackage(
                activePkg = "com.sec.android.app.launcher",
                ownPkg = "com.jdene.riderremote.test",
                fallbackForeground = true
            )
        )
        assertFalse(
            VoiceMatchPolicy.isOwnAppPackage(
                activePkg = "com.android.chrome",
                ownPkg = "com.jdene.riderremote.test",
                fallbackForeground = true
            )
        )
        assertFalse(
            VoiceMatchPolicy.isOwnAppPackage(
                activePkg = "com.baemin.rider",
                ownPkg = "com.jdene.riderremote.test",
                fallbackForeground = true
            )
        )
    }

    @Test
    fun v9_isOwnAppPackage_ownActivePackageBlocksEvenWithFalseFallback() {
        assertTrue(
            VoiceMatchPolicy.isOwnAppPackage(
                activePkg = "com.jdene.riderremote.test",
                ownPkg = "com.jdene.riderremote.test",
                fallbackForeground = false
            )
        )
        // 양 끝 공백은 무시합니다.
        assertTrue(
            VoiceMatchPolicy.isOwnAppPackage(
                activePkg = "  com.jdene.riderremote.test  ",
                ownPkg = "com.jdene.riderremote.test",
                fallbackForeground = false
            )
        )
    }

    @Test
    fun v9_isOwnAppPackage_nullOrBlankActivePackageFallsBackToForegroundFlag() {
        // 활성 창 패키지를 못 읽는 순간(null/빈값)에만 기존 메모리 플래그를 폴백으로 씁니다.
        assertTrue(VoiceMatchPolicy.isOwnAppPackage(null, "com.jdene.riderremote.test", true))
        assertFalse(VoiceMatchPolicy.isOwnAppPackage(null, "com.jdene.riderremote.test", false))
        assertTrue(VoiceMatchPolicy.isOwnAppPackage("", "com.jdene.riderremote.test", true))
        assertFalse(VoiceMatchPolicy.isOwnAppPackage("   ", "com.jdene.riderremote.test", false))
    }

    @Test
    fun v9_isOwnAppPackage_missingOwnPackageNeverMatches() {
        // 우리 패키지명을 모르면 외부 앱으로 취급해 실행을 막지 않습니다.
        assertFalse(VoiceMatchPolicy.isOwnAppPackage("com.jdene.riderremote.test", null, true))
        assertFalse(VoiceMatchPolicy.isOwnAppPackage("com.jdene.riderremote.test", "", true))
    }

    // ---- ③ 플로팅 버튼 길게 누르기 규칙 ----

    @Test
    fun v9_floatingButton_tapDragLongPressRules() {
        // 톡 탭(움직임 없음, 길게 누르기 아님) → 토글
        assertEquals(
            VoiceFloatingPolicy.ReleaseAction.TOGGLE,
            VoiceFloatingPolicy.releaseAction(dragging = false, longPressFired = false)
        )
        // 드래그 → 위치 저장
        assertEquals(
            VoiceFloatingPolicy.ReleaseAction.SAVE_POSITION,
            VoiceFloatingPolicy.releaseAction(dragging = true, longPressFired = false)
        )
        // 길게 누르기 발동 → 앱 열기 (손을 떼도 토글 절대 금지)
        assertEquals(
            VoiceFloatingPolicy.ReleaseAction.OPEN_APP,
            VoiceFloatingPolicy.releaseAction(dragging = false, longPressFired = true)
        )
        assertEquals(
            VoiceFloatingPolicy.ReleaseAction.OPEN_APP,
            VoiceFloatingPolicy.releaseAction(dragging = true, longPressFired = true)
        )

        // touchSlop 이내면 드래그 아님, 넘으면 드래그(→ 길게 누르기 타이머 취소)
        assertFalse(VoiceFloatingPolicy.movedBeyondSlop(10f, -12f, touchSlop = 24))
        assertTrue(VoiceFloatingPolicy.movedBeyondSlop(25f, 0f, touchSlop = 24))
        assertTrue(VoiceFloatingPolicy.movedBeyondSlop(0f, -30f, touchSlop = 24))
        assertTrue(VoiceFloatingPolicy.shouldCancelLongPress(dragging = true, longPressFired = false))
        assertFalse(VoiceFloatingPolicy.shouldCancelLongPress(dragging = false, longPressFired = false))

        // 길게 누르기 타이머 발동 조건 — 누르고 있고, 드래그 중이 아니고, 아직 발동 전일 때만
        assertTrue(VoiceFloatingPolicy.canFireLongPress(pressed = true, dragging = false, longPressFired = false))
        assertFalse(VoiceFloatingPolicy.canFireLongPress(pressed = false, dragging = false, longPressFired = false))
        assertFalse(VoiceFloatingPolicy.canFireLongPress(pressed = true, dragging = true, longPressFired = false))
        assertFalse(VoiceFloatingPolicy.canFireLongPress(pressed = true, dragging = false, longPressFired = true))
        assertEquals(500L, VoiceFloatingPolicy.LONG_PRESS_MS)
        assertEquals(30L, VoiceFloatingPolicy.LONG_PRESS_VIBRATE_MS)
    }

    // ---- ④ 스와이프 진단 문구 ----

    @Test
    fun v9_swipeDebugNote_containsReasonCoordinatesAndScreenSize() {
        assertEquals(
            "swipe:same_point 500,1440→500,1440 · screen 1440x3120",
            VoiceMatchPolicy.swipeDebugNote("same_point", 500f, 1440f, 500f, 1440f, 1440f, 3120f)
        )
        assertEquals(
            "swipe:points_null · screen 0x0",
            VoiceMatchPolicy.swipeDebugNote("points_null", null, null, null, null, 0f, 0f)
        )
        assertEquals(
            "swipe 504,2246→504,874 · screen 1440x3120",
            VoiceMatchPolicy.swipeDebugText(504.4f, 2246.2f, 504.4f, 873.6f, 1440f, 3120f)
        )
    }
}
