package com.jdene.riderremote.data

import com.jdene.riderremote.service.AutoTextSwipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v19 순수 단위 테스트 — 리모콘 `글자 찾기` 매크로의 `글자 찾은 뒤 동작: 자동(밀어서면 밀기)` (`#39715`)
 *
 *  ① 글자 자신·부모·같은 행 형제 글자에 `밀어서`·`슬라이드`·`밀기` 가 있으면 오른쪽 드래그 대상
 *  ② 그런 문구가 없으면 기존처럼 탭
 *  ③ 같은 행(가로 줄) 형제 판정
 *  ④ 소스 가드 — 모델(하위 호환 기본 false)·편집 UI·실행 경로·문자열 연결
 */
class AutoTextSlidePolicyTest {

    @Test
    fun slideCueReusesVoiceSlideKeywords() {
        val cues = listOf(
            "밀어서 수락",
            "밀어서 결제하기",
            "슬라이드",
            "슬라이드로 주문",
            "밀기",
            "결제 밀기",
            "밀어주세요"
        )
        for (text in cues) {
            assertTrue("밀기 문구로 봐야 합니다: $text", AutoTextSlidePolicy.isSlideCue(text))
            assertEquals(VoiceMatchPolicy.hasSlideKeyword(text), AutoTextSlidePolicy.isSlideCue(text))
        }
        for (text in listOf("수락", "거절", "도착", "홈으로", "알림창", "", "   ")) {
            assertFalse("밀기 문구가 아닙니다: $text", AutoTextSlidePolicy.isSlideCue(text))
        }
    }

    @Test
    fun shouldSwipeRightWhenOwnOrNeighborHasSlideCue() {
        // 1) 찾은 글자 자체에 문구가 있는 경우 (예: "밀어서 수락" 슬라이더)
        assertTrue(
            AutoTextSlidePolicy.shouldSwipeRight(
                ownTexts = listOf("밀어서 수락"),
                parentTexts = emptyList(),
                siblingTexts = emptyList()
            )
        )
        // 2) 부모 노드의 contentDescription·안내 글자에 있는 경우
        assertTrue(
            AutoTextSlidePolicy.shouldSwipeRight(
                ownTexts = listOf("수락"),
                parentTexts = listOf("배달 완료하려면 슬라이드하세요"),
                siblingTexts = emptyList()
            )
        )
        // 3) 같은 행 형제(왼쪽 안내 글자 등)에 있는 경우
        assertTrue(
            AutoTextSlidePolicy.shouldSwipeRight(
                ownTexts = listOf("수락"),
                parentTexts = emptyList(),
                siblingTexts = listOf("밀어서 수락")
            )
        )

        // 4) 어디에도 밀기 문구가 없으면 탭(스와이프 아님)
        assertFalse(
            AutoTextSlidePolicy.shouldSwipeRight(
                ownTexts = listOf("수락"),
                parentTexts = listOf("신규 배차", "배달"),
                siblingTexts = listOf("거절", "5분")
            )
        )
        assertFalse(AutoTextSlidePolicy.shouldSwipeRight(emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun sameRowUsesVerticalOverlap() {
        // 같은 높이의 같은 행
        assertTrue(AutoTextSlidePolicy.isSameRow(540f, 60f, 545f, 60f))
        // 살짝 어긋나도 절반 이상 겹치면 같은 행
        assertTrue(AutoTextSlidePolicy.isSameRow(540f, 80f, 570f, 80f))
        // 다른 줄 (겹침 없음)
        assertFalse(AutoTextSlidePolicy.isSameRow(540f, 60f, 700f, 60f))
        // 높이가 다른 큰 컨테이너와 작은 글자 — 작은 쪽 높이의 절반 이상 겹치면 같은 행
        assertTrue(AutoTextSlidePolicy.isSameRow(540f, 40f, 560f, 300f))
        // 높이가 0 이하인 비정상 영역은 같은 행으로 보지 않음
        assertFalse(AutoTextSlidePolicy.isSameRow(540f, 0f, 540f, 60f))
        assertFalse(AutoTextSlidePolicy.isSameRow(540f, 60f, 540f, -1f))
    }

    @Test
    fun sourceGuards_modelUiRunnerAndStrings() {
        val models = readSource("app/src/main/java/com/jdene/riderremote/data/MacroModels.kt")
        val dialog = readSource("app/src/main/java/com/jdene/riderremote/ui/MacroEditDialog.kt")
        val runner = readSource("app/src/main/java/com/jdene/riderremote/service/GestureRunner.kt")
        val clicker = readSource("app/src/main/java/com/jdene/riderremote/service/TextButtonClicker.kt")
        val koXml = readSource("app/src/main/res/values-ko/strings_v1214_v19.xml")
        val enXml = readSource("app/src/main/res/values/strings_v1214_v19.xml")

        // 모델: 새 필드 기본값 false (하위 호환), JSON 저장·복원
        assertTrue(models.contains("val autoTextSwipeAuto: Boolean = false"))
        assertTrue(models.contains("put(\"autoTextSwipeAuto\", autoTextSwipeAuto)"))
        assertTrue(models.contains("autoTextSwipeAuto = json.optBoolean(\"autoTextSwipeAuto\", false)"))
        // 기존 방향 필드는 그대로 유지
        assertTrue(models.contains("val autoTextSwipeDirection: SwipeDirection? = null"))

        // 편집 UI: 자동 칩 + 설명 + 저장
        assertTrue(dialog.contains("AUTO_TEXT_SWIPE_AUTO"))
        assertTrue(dialog.contains("R.string.macro_text_action_auto"))
        assertTrue(dialog.contains("R.string.macro_text_action_auto_desc"))
        assertTrue(dialog.contains("autoTextSwipeAuto = if (actionType == ActionType.AUTO_TEXT) autoTextAuto else false"))

        // 실행: 방향 스와이프 → 자동 → 탭 순서로 분기하고, 자동일 때만 autoAction 호출
        val autoBranch = runner.substringAfter("if (binding.actionType == ActionType.AUTO_TEXT) {", "")
            .substringBefore("if (binding.actionType == ActionType.SWIPE) {")
        assertTrue(autoBranch.contains("if (swipeDirection != null)"))
        assertTrue(autoBranch.contains("if (binding.autoTextSwipeAuto)"))
        assertTrue(autoBranch.contains("TextButtonClicker.autoAction("))
        assertTrue(autoBranch.indexOf("if (binding.autoTextSwipeAuto)") < autoBranch.indexOf("TextButtonClicker.clickWithResult("))
        assertTrue(autoBranch.contains("R.string.diag_autotext_auto_swiped"))

        // 글자 찾기: 자동 판정 — 오른쪽 드래그(약 420ms) 후 탭 폴백
        val autoFn = clicker.substringAfter("fun autoAction(", "")
            .substringBefore("private fun hasSlideCueAround(")
        assertTrue(autoFn.contains("findMatchNode(service, keywords)"))
        assertTrue(autoFn.contains("hasSlideCueAround(node, bounds)"))
        assertTrue(autoFn.contains("AutoTextSwipe.path(bounds, SwipeDirection.RIGHT, screenWidth, screenHeight)"))
        assertTrue(autoFn.contains("AutoTextSwipe.durationMs(SwipeDirection.RIGHT)"))
        assertTrue(autoFn.contains("clickWithResult(service, keywords, onTap)"))
        val cueFn = clicker.substringAfter("private fun hasSlideCueAround(", "")
            .substringBefore("private fun collectTextsBounded(")
        assertTrue(cueFn.contains("AutoTextSlidePolicy.MAX_PARENT_LEVELS"))
        assertTrue(cueFn.contains("AutoTextSlidePolicy.isSameRow("))
        assertTrue(cueFn.contains("AutoTextSlidePolicy.shouldSwipeRight("))
        // 오른쪽 밀기 시간은 약 420ms (AutoTextSwipe.RIGHT_DURATION_MS)
        assertEquals(420L, AutoTextSwipe.RIGHT_DURATION_MS)

        // 문자열 ko/en
        assertTrue(koXml.contains("<string name=\"macro_text_action_auto\">자동(밀어서면 밀기)</string>"))
        assertTrue(koXml.contains("<string name=\"diag_autotext_auto_swiped\">"))
        assertTrue(enXml.contains("Auto (swipe if it says slide)"))
        assertTrue(enXml.contains("<string name=\"diag_autotext_auto_swiped\">"))
    }

    private fun readSource(relative: String): String {
        val file = locateSource(relative)
        assertNotNull("소스를 찾을 수 없습니다: $relative", file)
        return file!!.readText()
    }

    /** Gradle 단위 테스트 작업 디렉터리(모듈 `app/` 또는 저장소 루트)에서 소스 파일을 찾습니다. */
    private fun locateSource(relative: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var hops = 0
        while (dir != null && hops < 8) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct
            val underApp = File(dir, "app/$relative")
            if (underApp.isFile) return underApp
            dir = dir.parentFile
            hops++
        }
        return null
    }
}
