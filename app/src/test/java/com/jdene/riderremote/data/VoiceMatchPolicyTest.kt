package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 보이스 터치(VOICE) 1차 — 음성 문장 ↔ 화면 노드 매칭, 중복 선택(하나/둘/셋),
 * "밀어서/슬라이드" 판정의 순수 규칙 단위 테스트.
 */
class VoiceMatchPolicyTest {

    private fun rect(l: Int, t: Int, r: Int, b: Int) = VoiceMatchPolicy.IntRect(l, t, r, b)

    private fun node(
        text: String,
        bounds: VoiceMatchPolicy.IntRect = rect(100, 100, 300, 160),
        clickableLike: Boolean = false,
        isButtonClass: Boolean = false,
        bottomRatio: Float = 0.5f
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = bounds,
        clickableLike = clickableLike,
        isButtonClass = isButtonClass,
        bottomRatio = bottomRatio,
        packageName = "test"
    )

    // ---- normalize / 안내 문구 ----

    @Test
    fun normalize_removesSpacesAndPunctuation() {
        assertEquals("수락", VoiceMatchPolicy.normalize(" 수 락! "))
        assertEquals("slideaccept", VoiceMatchPolicy.normalize("Slide, Accept."))
        assertEquals("", VoiceMatchPolicy.normalize("  !!  "))
    }

    @Test
    fun instructional_headers_are_detected() {
        assertTrue(VoiceMatchPolicy.isInstructional("배달을 수락하세요"))
        assertTrue(VoiceMatchPolicy.isInstructional("배달을 수락해주세요."))
        assertFalse(VoiceMatchPolicy.isInstructional("수락"))
        assertFalse(VoiceMatchPolicy.isInstructional("밀어서 수락"))
    }

    // ---- 밀어서/슬라이드 판정 ----

    @Test
    fun parseSlideCommand_prefixWithSpace() {
        val p = VoiceMatchPolicy.parseSlideCommand("밀어서 수락")
        assertTrue(p.forceSwipe)
        assertEquals("수락", p.query)

        val s = VoiceMatchPolicy.parseSlideCommand("슬라이드 수락")
        assertTrue(s.forceSwipe)
        assertEquals("수락", s.query)
    }

    @Test
    fun parseSlideCommand_plainCommandIsNotSlide() {
        val p = VoiceMatchPolicy.parseSlideCommand("수락")
        assertFalse(p.forceSwipe)
        assertEquals("수락", p.query)
    }

    @Test
    fun parseSlideCommand_aloneOrGlued() {
        val alone = VoiceMatchPolicy.parseSlideCommand("밀어서")
        assertTrue(alone.forceSwipe)
        assertEquals("", alone.query)

        val glued = VoiceMatchPolicy.parseSlideCommand("밀어수락")
        assertTrue(glued.forceSwipe)
        assertEquals("수락", glued.query)

        val gluedSlide = VoiceMatchPolicy.parseSlideCommand("슬라이드수락")
        assertTrue(gluedSlide.forceSwipe)
        assertEquals("수락", gluedSlide.query)

        assertFalse(VoiceMatchPolicy.hasSlideIntent("수락"))
        assertTrue(VoiceMatchPolicy.hasSlideIntent("밀어서 수락"))
        assertTrue(VoiceMatchPolicy.hasSlideIntent("밀어수락"))
    }

    @Test
    fun slideKeyword_inNodeText() {
        assertTrue(VoiceMatchPolicy.hasSlideKeyword("밀어서 수락"))
        assertTrue(VoiceMatchPolicy.hasSlideKeyword("슬라이드하여 수락"))
        assertTrue(VoiceMatchPolicy.hasSlideKeyword("밀기"))
        assertFalse(VoiceMatchPolicy.hasSlideKeyword("수락"))
        assertFalse(VoiceMatchPolicy.hasSlideKeyword(""))
    }

    @Test
    fun horizontalSliderArea_wideAndShortOnly() {
        // 화면 1080x2400 기준: 가로 45% 이상 + 높이 30% 이하
        assertTrue(VoiceMatchPolicy.isHorizontalSliderArea(rect(60, 2000, 1020, 2120), 1080f, 2400f))
        assertFalse(VoiceMatchPolicy.isHorizontalSliderArea(rect(80, 520, 520, 640), 1080f, 2400f))
        assertFalse(VoiceMatchPolicy.isHorizontalSliderArea(rect(0, 0, 1080, 1200), 1080f, 2400f))
        assertFalse(VoiceMatchPolicy.isHorizontalSliderArea(rect(0, 0, 0, 0), 1080f, 2400f))
    }

    // ---- 점수 / 순위 ----

    @Test
    fun rankMatches_exactBeatsContains() {
        val nodes = listOf(
            node("배달 수락 버튼", rect(100, 300, 400, 400), clickableLike = true, isButtonClass = true),
            node("수락", rect(100, 900, 400, 1000), clickableLike = true, isButtonClass = true)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(2, matches.size)
        assertEquals(VoiceMatchPolicy.Tier.EXACT, matches[0].tier)
        assertEquals("수락", matches[0].node.text)
        assertEquals(VoiceMatchPolicy.Tier.CONTAINS_SHORT, matches[1].tier)
    }

    @Test
    fun rankMatches_instructionalHeaderIsExcludedFromContains() {
        val nodes = listOf(
            node("배달을 수락하세요", rect(100, 200, 900, 300)),
            node("수락", rect(100, 1500, 400, 1600), clickableLike = true, isButtonClass = true)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(1, matches.size)
        assertEquals("수락", matches[0].node.text)
    }

    @Test
    fun rankMatches_spokenSentenceContainingShortButton() {
        val nodes = listOf(node("수락", rect(100, 1500, 400, 1600), clickableLike = true, isButtonClass = true))
        val matches = VoiceMatchPolicy.rankMatches("네 수락할게", nodes)
        assertEquals(1, matches.size)
        assertEquals("수락", matches[0].node.text)
        assertEquals(VoiceMatchPolicy.Tier.CONTAINS_SHORT, matches[0].tier)
    }

    @Test
    fun rankMatches_blankOrSingleCharRules() {
        val nodes = listOf(node("수", rect(100, 100, 200, 200)), node("수락", rect(300, 100, 500, 200)))
        // 1글자는 정확 일치만
        val single = VoiceMatchPolicy.rankMatches("수", nodes)
        assertEquals(1, single.size)
        assertEquals(VoiceMatchPolicy.Tier.EXACT, single[0].tier)
        assertTrue(VoiceMatchPolicy.rankMatches("  ", nodes).isEmpty())
    }

    // ---- 중복 선택 (하나/둘/셋) ----

    @Test
    fun duplicateChoices_twoDistinctExactMatches() {
        val nodes = listOf(
            node("수락", rect(80, 520, 520, 640), clickableLike = true, isButtonClass = true, bottomRatio = 0.24f),
            node("수락", rect(560, 900, 1000, 1020), clickableLike = true, isButtonClass = true, bottomRatio = 0.40f)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(2, dups.size)
        // 같은 등급(정확 일치) 안에서는 아래쪽 항목이 점수가 높아 먼저 옵니다.
        assertEquals(setOf(0, 1), dups.map { it.index }.toSet())
    }

    @Test
    fun duplicateChoices_sameRegionTextAndDescriptionCollapsed() {
        val nodes = listOf(
            node("수락", rect(80, 520, 520, 640), clickableLike = true, isButtonClass = true),
            node("수락", rect(82, 521, 519, 641), clickableLike = true, isButtonClass = true)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())
    }

    @Test
    fun duplicateChoices_singleExactWithExtraContainmentIsNotDuplicate() {
        val nodes = listOf(
            node("수락", rect(80, 520, 520, 640), clickableLike = true, isButtonClass = true),
            node("배달 수락하기", rect(560, 900, 1000, 1020), clickableLike = true, isButtonClass = true)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())
    }

    @Test
    fun duplicateChoices_cappedAtThree() {
        val nodes = (0 until 4).map { i ->
            node("확인", rect(100 + i * 250, 300, 300 + i * 250, 400), clickableLike = true, isButtonClass = true)
        }
        val matches = VoiceMatchPolicy.rankMatches("확인", nodes)
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(3, dups.size)
    }

    @Test
    fun choiceLabels_areHanaDulSet() {
        assertEquals(listOf("하나", "둘", "셋"), VoiceMatchPolicy.CHOICE_LABELS)
    }

    @Test
    fun parseChoiceIndex_koreanOrdinals() {
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("하나"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("둘"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("셋"))
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("첫번째"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("두번째"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("세번째"))
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("첫째"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("둘째"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("셋째"))
    }

    @Test
    fun parseChoiceIndex_insideSentence() {
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("두번째 걸로"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("셋 할게"))
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("하나!"))
    }

    @Test
    fun parseChoiceIndex_rejectsConfusableIlBeonAndLeeBeon() {
        // "일번 / 이번" 은 도로 소음에서 구분이 어려워 일부러 받지 않습니다.
        assertNull(VoiceMatchPolicy.parseChoiceIndex("일번"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("이번"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("번"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex(""))
    }

    // ---- 후보 해석 (resolve) ----

    private val sampleNodes = listOf(
        node("수락", rect(80, 520, 520, 640), clickableLike = true, isButtonClass = true, bottomRatio = 0.24f),
        node("수락", rect(560, 900, 1000, 1020), clickableLike = true, isButtonClass = true, bottomRatio = 0.40f),
        node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true, bottomRatio = 0.40f),
        node("밀어서 수락", rect(60, 2000, 1020, 2120), clickableLike = true, isButtonClass = true, bottomRatio = 0.86f)
    )

    @Test
    fun resolve_duplicateWhenTwoVisibleMatches() {
        val r = VoiceMatchPolicy.resolve(listOf("수락"), sampleNodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate)
        val dup = r as VoiceMatchPolicy.Resolution.Duplicate
        assertEquals(2, dup.choices.size)
        assertFalse(dup.forceSwipe)
    }

    @Test
    fun resolve_slideCommandMatchesSlideItem() {
        val r = VoiceMatchPolicy.resolve(listOf("밀어서 수락"), sampleNodes)
        // "수락" 이 두 개(정확 일치)이고 "밀어서 수락" 은 포함 일치라서 정확 일치 2개가 우선한다.
        // 슬라이드 동작을 확정하려면 화면에 "밀어서 수락" 처럼 슬라이드 문구가 든 항목이 정확 일치해야 한다.
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate || r is VoiceMatchPolicy.Resolution.Match)

        val slideOnly = listOf(
            node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true),
            node("밀어서 수락", rect(60, 2000, 1020, 2120), clickableLike = true, isButtonClass = true, bottomRatio = 0.86f)
        )
        val sr = VoiceMatchPolicy.resolve(listOf("밀어서 수락"), slideOnly)
        assertTrue(sr is VoiceMatchPolicy.Resolution.Match)
        val m = sr as VoiceMatchPolicy.Resolution.Match
        assertTrue(m.forceSwipe)
        assertEquals("밀어서 수락", m.match.node.text)
    }

    @Test
    fun resolve_bareSlideCommandFindsSlideText() {
        val slideOnly = listOf(
            node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true),
            node("밀어서 수락", rect(60, 2000, 1020, 2120), clickableLike = true, isButtonClass = true)
        )
        val r = VoiceMatchPolicy.resolve(listOf("밀어서"), slideOnly)
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        val m = r as VoiceMatchPolicy.Resolution.Match
        assertTrue(m.forceSwipe)
    }

    @Test
    fun resolve_usesLaterCandidateWhenFirstDoesNotMatch() {
        val nodes = listOf(node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true))
        val r = VoiceMatchPolicy.resolve(listOf("뭐라고", "거절"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        assertEquals("거절", (r as VoiceMatchPolicy.Resolution.Match).match.node.text)
    }

    @Test
    fun resolve_noMatchWhenNothingFits() {
        val nodes = listOf(node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true))
        val r = VoiceMatchPolicy.resolve(listOf("안녕", "도착"), nodes)
        assertEquals(VoiceMatchPolicy.Resolution.NoMatch, r)
        assertEquals(VoiceMatchPolicy.Resolution.NoMatch, VoiceMatchPolicy.resolve(emptyList(), nodes))
    }

    @Test
    fun resolve_singleMatchNotDuplicate() {
        val nodes = listOf(node("거절", rect(80, 900, 520, 1020), clickableLike = true, isButtonClass = true))
        val r = VoiceMatchPolicy.resolve(listOf("거절"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        assertNotNull((r as VoiceMatchPolicy.Resolution.Match).match)
    }
}
