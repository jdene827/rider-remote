package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v9 순수 단위 테스트 —
 *  ① 실제 활성 창 패키지 기반 자사 앱 판별(`isOwnAppPackage`),
 *  ② 기본 내장 스와이프 4종의 사용자 좌표 오버라이드 우선 적용/기본값 보존,
 *  ③ 플로팅 버튼 길게 누르기·드래그·톡 탭 규칙,
 *  ④ 스와이프 진단 문구(사유·좌표·화면 크기).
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

    // ---- ② 내장 스와이프 좌표 오버라이드 ----

    @Test
    fun v9_builtinSwipe_defaultPointsUnchangedWithoutOverride() {
        val (upStart, upEnd) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, 1000f, 2000f
        )!!
        assertEquals(500f, upStart.x, 0.01f)
        assertEquals(1440f, upStart.y, 0.01f) // 72%
        assertEquals(500f, upEnd.x, 0.01f)
        assertEquals(560f, upEnd.y, 0.01f) // 28%

        val (leftStart, leftEnd) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, 1000f, 2000f
        )!!
        assertEquals(720f, leftStart.x, 0.01f)
        assertEquals(1000f, leftStart.y, 0.01f)
        assertEquals(280f, leftEnd.x, 0.01f)
        assertEquals(1000f, leftEnd.y, 0.01f)
    }

    @Test
    fun v9_builtinSwipe_overrideAppliedFirst_onlyForItsOwnAction() {
        val override = VoiceBuiltinSwipeOverride(
            action = VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            start = ScreenPoint(400f, 800f),
            end = ScreenPoint(600f, 200f)
        )
        val (s, e) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, 1000f, 2000f, override
        )!!
        assertEquals(400f, s.x, 0.01f)
        assertEquals(1600f, s.y, 0.01f)
        assertEquals(600f, e.x, 0.01f)
        assertEquals(400f, e.y, 0.01f)

        // 다른 방향에는 이 오버라이드가 적용되지 않아 기본값 그대로입니다.
        val (ds, de) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN, 1000f, 2000f, override
        )!!
        assertEquals(500f, ds.x, 0.01f)
        assertEquals(560f, ds.y, 0.01f)
        assertEquals(500f, de.x, 0.01f)
        assertEquals(1440f, de.y, 0.01f)
    }

    @Test
    fun v9_builtinSwipe_degenerateOverrideFallsBackToDefault() {
        // 시작·끝이 같은 오버라이드(잘못된 저장값)는 무시하고 기본 좌표를 씁니다.
        val broken = VoiceBuiltinSwipeOverride(
            action = VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT,
            start = ScreenPoint(500f, 500f),
            end = ScreenPoint(500f, 500f)
        )
        val (s, e) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, 1000f, 2000f, broken
        )!!
        assertEquals(280f, s.x, 0.01f)
        assertEquals(720f, e.x, 0.01f)
    }

    @Test
    fun v9_builtinSwipe_defaultsOverridableActionsAreFourSwipesOnly() {
        assertEquals(
            listOf(
                VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
                VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
                VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
                VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT
            ),
            VoiceBuiltinSwipeOverride.OVERRIDABLE_ACTIONS
        )
        assertFalse(VoiceBuiltinSwipeOverride.isOverridable(VoiceMatchPolicy.VoiceBuiltin.BACK))
        assertFalse(VoiceBuiltinSwipeOverride.isOverridable(VoiceMatchPolicy.VoiceBuiltin.HOME))
        assertFalse(VoiceBuiltinSwipeOverride.isOverridable(VoiceMatchPolicy.VoiceBuiltin.RECENTS))
        assertFalse(VoiceBuiltinSwipeOverride.isOverridable(VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS))
        assertNull(VoiceBuiltinSwipeOverride.defaultDraft(VoiceMatchPolicy.VoiceBuiltin.BACK))

        // 기본 초안은 실제 기본 좌표(72%↔28%)와 같은 천분율 값입니다.
        val draft = VoiceBuiltinSwipeOverride.defaultDraft(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP)
        assertNotNull(draft)
        assertEquals(500f, draft!!.start.x, 0.01f)
        assertEquals(720f, draft.start.y, 0.01f)
        assertEquals(500f, draft.end.x, 0.01f)
        assertEquals(280f, draft.end.y, 0.01f)
    }

    @Test
    fun v9_builtinSwipeOverride_upsertRemoveAndLookup() {
        val up = VoiceBuiltinSwipeOverride(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, ScreenPoint(300f, 900f), ScreenPoint(300f, 100f)
        )
        val left = VoiceBuiltinSwipeOverride(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, ScreenPoint(900f, 300f), ScreenPoint(100f, 300f)
        )
        val upNew = up.copy(start = ScreenPoint(350f, 850f))

        var list = emptyList<VoiceBuiltinSwipeOverride>()
        list = list.upsertOverride(up).upsertOverride(left)
        assertEquals(2, list.size)
        assertEquals(300f, list.overrideFor(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP)!!.start.x, 0.01f)

        // 같은 동작을 다시 저장하면 기존 것을 덮어씁니다(중복 없음).
        list = list.upsertOverride(upNew)
        assertEquals(2, list.size)
        assertEquals(350f, list.overrideFor(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP)!!.start.x, 0.01f)

        // 복원: 그 동작만 지워지고 나머지는 남습니다.
        list = list.removeOverride(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP)
        assertNull(list.overrideFor(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP))
        assertNotNull(list.overrideFor(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT))
        assertEquals(1, list.size)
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
