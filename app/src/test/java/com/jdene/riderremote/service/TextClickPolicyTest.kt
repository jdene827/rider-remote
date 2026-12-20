package com.jdene.riderremote.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.11 팝업 인식 개선 · 1.2.12 일반 창/큰 바텀시트 짧은 문구 인식 개선의 핵심 판정 로직 단위 테스트.
 * 안드로이드 API 없이 [TextClickPolicy]의 순수 규칙만 검증합니다.
 */
class TextClickPolicyTest {

    private val screen = TextClickPolicy.Screen(1080f, 2400f)

    private fun rect(l: Int, t: Int, r: Int, b: Int) = TextClickPolicy.IntRect(l, t, r, b)

    private fun ancestor(
        className: String? = "android.widget.FrameLayout",
        clickable: Boolean = false,
        enabled: Boolean = true,
        bounds: TextClickPolicy.IntRect? = null
    ) = TextClickPolicy.Ancestor(className, clickable, enabled, bounds)

    private fun node(
        texts: List<String>,
        bounds: TextClickPolicy.IntRect? = rect(100, 100, 300, 160),
        visible: Boolean = true,
        ownPackage: Boolean = false,
        className: String? = "android.widget.TextView",
        clickable: Boolean = false,
        enabled: Boolean = true,
        ancestors: List<TextClickPolicy.Ancestor> = emptyList(),
        inPopupWindow: Boolean = false
    ) = TextClickPolicy.Node(
        visible = visible,
        ownPackage = ownPackage,
        texts = texts,
        className = className,
        clickable = clickable,
        enabled = enabled,
        bounds = bounds,
        ancestors = ancestors,
        inPopupWindow = inPopupWindow
    )

    // ---- normalize / 1차 글자 일치 ----

    @Test
    fun normalize_removesWhitespaceAndLowercases() {
        assertEquals("신규배달", TextClickPolicy.normalize(" 신규 배달 "))
        assertEquals("accept", TextClickPolicy.normalize(" Ac Cept\n"))
    }

    @Test
    fun primaryTextMatch_twoOrMoreCharsContains_singleCharExact() {
        assertTrue(TextClickPolicy.matchesPrimaryText(listOf("신규 배달"), listOf("신규")))
        assertTrue(TextClickPolicy.matchesPrimaryText(listOf("수락하기"), listOf("수락")))
        assertFalse(TextClickPolicy.matchesPrimaryText(listOf("수락하기"), listOf("수")))
        assertTrue(TextClickPolicy.matchesPrimaryText(listOf("수락"), listOf("수락")))
    }

    // ---- 1차 isButtonLike: 통과/탈락 ----

    @Test
    fun primary_buttonLike_clickableSelfOrButtonClassPasses() {
        assertTrue(TextClickPolicy.isButtonLike(node(listOf("수락"), clickable = true)))
        assertTrue(
            TextClickPolicy.isButtonLike(
                node(listOf("수락"), className = "android.widget.Button")
            )
        )
        assertTrue(
            TextClickPolicy.isButtonLike(
                node(
                    listOf("수락"),
                    className = "android.view.View",
                    ancestors = listOf(ancestor(className = "android.widget.Button", bounds = rect(0, 0, 1080, 1920)))
                )
            )
        )
    }

    @Test
    fun primary_buttonLike_largeEnoughLabelInClickableContainerPasses() {
        // 글자 200x100, 컨테이너 400x200 → 높이 50%·면적 25% (기준 32%·8% 이상)
        val target = node(
            listOf("수락"),
            bounds = rect(100, 100, 300, 200),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(50, 50, 450, 250)))
        )
        assertTrue(TextClickPolicy.isButtonLike(target))
    }

    @Test
    fun primary_buttonLike_tinyLabelInLargeListRowRejected() {
        // 글자 200x40, 큰 리스트 행 1080x600 → 높이 6.7%·면적 1.2% → 1차 탈락
        val target = node(
            listOf("신규"),
            bounds = rect(100, 100, 300, 140),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 100, 1080, 700)))
        )
        assertFalse(TextClickPolicy.isButtonLike(target))
    }

    @Test
    fun primary_buttonLike_onlyLooksUpToThreeAncestorSteps() {
        val ancestors = listOf(
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = true, bounds = rect(0, 0, 400, 200))
        )
        assertFalse(TextClickPolicy.isButtonLike(node(listOf("수락"), ancestors = ancestors)))
    }

    @Test
    fun primary_buttonLike_noClickableAncestorRejected() {
        assertFalse(
            TextClickPolicy.isButtonLike(
                node(listOf("수락"), ancestors = listOf(ancestor(clickable = false)))
            )
        )
    }

    // ---- selectTarget: 1차 우선, 1차 0건일 때만 2차 ----

    @Test
    fun selectTarget_primaryFound_neverUsesFallbackEvenIfFallbackCandidateComesFirst() {
        val fallbackCandidate = node(
            texts = listOf("수락"),
            bounds = rect(100, 100, 200, 140),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 0, 1080, 600)))
        )
        val primaryButton = node(listOf("수락"), clickable = true)
        val selection = TextClickPolicy.selectTarget(listOf(fallbackCandidate, primaryButton), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.PRIMARY, selection.verdict)
        assertEquals(1, selection.nodeIndex)
        assertNull(selection.fallback)
    }

    @Test
    fun selectTarget_primaryRejected_usesFallbackWithClickableCardContainer() {
        val cardLabel = node(
            texts = listOf("수락"),
            bounds = rect(100, 100, 200, 140),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 0, 1080, 600)))
        )
        val selection = TextClickPolicy.selectTarget(listOf(cardLabel), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
        assertEquals(0, selection.nodeIndex)
        val fallback = selection.fallback
        assertNotNull(fallback)
        assertTrue(fallback!!.exact)
        assertEquals(0, fallback.clickableAncestorIndex)
    }

    @Test
    fun selectTarget_fallbackLooksUpToSixAncestorSteps() {
        val ancestors = listOf(
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = false),
            ancestor(clickable = true, enabled = true, bounds = rect(0, 0, 1080, 900))
        )
        val label = node(texts = listOf("수락"), bounds = rect(100, 100, 200, 140), ancestors = ancestors)
        assertFalse(TextClickPolicy.isButtonLike(label))
        val decision = TextClickPolicy.fallbackDecision(label, listOf("수락"), screen)
        assertNotNull(decision)
        assertEquals(5, decision!!.clickableAncestorIndex)
    }

    @Test
    fun selectTarget_popupContainsText_nonExactNeedsClickableAncestor() {
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            inPopupWindow = true
        )
        // 클릭 가능한 조상 없음 + 비정확 일치 → 2차 불가
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen).verdict
        )

        // 팝업 안 + 클릭 가능한 카드 컨테이너 → 2차 통과(비정확)
        val inCard = text.copy(
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        )
        val selection = TextClickPolicy.selectTarget(listOf(inCard), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
        assertEquals(0, selection.fallback!!.clickableAncestorIndex)
        assertFalse(selection.fallback!!.exact)
    }

    @Test
    fun selectTarget_nonPopupContainsText_passesWithClickableContainer() {
        // 1.2.12: 팝업이 아닌 일반 창·큰 바텀시트의 짧은 문구도 클릭 가능한 조상 컨테이너가 있으면 2차 통과
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = false
        )
        val selection = TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
        assertEquals(0, selection.fallback!!.clickableAncestorIndex)
        assertFalse(selection.fallback!!.exact)
    }

    @Test
    fun selectTarget_nonPopupContainsTextWithoutClickableAncestor_rejected() {
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            inPopupWindow = false
        )
        val selection = TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE, selection.verdict)
    }

    // ---- 1.2.12: 팝업·일반 창 공통 짧은 문구 폴백 ----

    @Test
    fun fallback_1_2_12_acceptPhraseWithClickableContainer_passesInPopupAndFullScreen() {
        // "배달을 수락하세요" → 공백 제거 8자, 키워드 "수락"(2자) + 10자 이내
        val bounds = rect(100, 500, 700, 580)
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))

        val popupText = node(
            texts = listOf("배달을 수락하세요"),
            bounds = bounds,
            ancestors = ancestors,
            inPopupWindow = true
        )
        assertFalse(TextClickPolicy.isButtonLike(popupText))
        val popupSelection = TextClickPolicy.selectTarget(listOf(popupText), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, popupSelection.verdict)
        assertEquals(0, popupSelection.fallback!!.clickableAncestorIndex)
        assertEquals("수락", popupSelection.fallback!!.keyword)

        val fullScreenText = popupText.copy(inPopupWindow = false)
        val fullScreenSelection = TextClickPolicy.selectTarget(listOf(fullScreenText), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, fullScreenSelection.verdict)
        assertEquals(0, fullScreenSelection.fallback!!.clickableAncestorIndex)
        assertEquals("수락", fullScreenSelection.fallback!!.keyword)
    }

    @Test
    fun fallback_1_2_12_pricePhraseWithClickableContainer_passes() {
        // "12,500원 수락하기" → 공백 제거 11자, 키워드 "수락"(2자) + 10자 이내
        val priceText = node(
            texts = listOf("12,500원 수락하기"),
            bounds = rect(300, 600, 800, 680),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(200, 500, 900, 800))),
            inPopupWindow = false
        )
        assertFalse(TextClickPolicy.isButtonLike(priceText))
        val selection = TextClickPolicy.selectTarget(listOf(priceText), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
        assertEquals(0, selection.fallback!!.clickableAncestorIndex)
        assertFalse(selection.fallback!!.exact)
        assertEquals("수락", selection.fallback!!.keyword)
    }

    @Test
    fun fallback_1_2_12_longNoticeSentence_rejected() {
        // "배달을 수락하시면 취소할 수 없습니다" → 공백 제거 16자 > 키워드 2자 + 10자 → 거부
        val sentenceBounds = rect(100, 500, 900, 580)
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        listOf(true, false).forEach { inPopup ->
            val sentence = node(
                texts = listOf("배달을 수락하시면 취소할 수 없습니다"),
                bounds = sentenceBounds,
                ancestors = ancestors,
                inPopupWindow = inPopup
            )
            assertNull(TextClickPolicy.fallbackDecision(sentence, listOf("수락"), screen))
            assertEquals(
                TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
                TextClickPolicy.selectTarget(listOf(sentence), listOf("수락"), screen).verdict
            )
        }
    }

    @Test
    fun fallback_1_2_12_containerLengthLimit_allowsKeywordPlusTenOnly() {
        // 키워드 "수락"(2자): +10자(12자) 통과, +11자(13자) 거부
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        val atLimit = node(
            texts = listOf("수락" + "가".repeat(10)),
            bounds = rect(100, 500, 900, 580),
            ancestors = ancestors
        )
        assertEquals(
            TextClickPolicy.Verdict.FALLBACK,
            TextClickPolicy.selectTarget(listOf(atLimit), listOf("수락"), screen).verdict
        )
        val overLimit = atLimit.copy(texts = listOf("수락" + "가".repeat(11)))
        assertNull(TextClickPolicy.fallbackDecision(overLimit, listOf("수락"), screen))
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(overLimit), listOf("수락"), screen).verdict
        )
    }

    // ---- 2차: 긴 문장 오클릭 차단 ----

    @Test
    fun fallback_longSentenceInPopup_blockedEvenWithClickableContainer() {
        val sentence = node(
            texts = listOf("신규 배달을 수락하시겠습니까?"),
            bounds = rect(100, 500, 900, 580),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = true
        )
        assertNull(TextClickPolicy.fallbackTextMatch(sentence.texts, listOf("신규"), true))
        assertNull(TextClickPolicy.fallbackDecision(sentence, listOf("신규"), screen))
        val selection = TextClickPolicy.selectTarget(listOf(sentence), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE, selection.verdict)
    }

    @Test
    fun fallback_longSentenceWithoutClickableAncestor_blocked() {
        val sentence = node(
            texts = listOf("신규 배달을 수락하시겠습니까?"),
            bounds = rect(100, 500, 900, 580),
            inPopupWindow = true
        )
        assertNull(TextClickPolicy.fallbackDecision(sentence, listOf("수락"), screen))
    }

    @Test
    fun fallback_popupContains_allowsOnlyKeywordPlusFourChars() {
        // "신규" (2자) + 4자 = 6자 이하만 포함 일치 허용
        assertEquals("신규", TextClickPolicy.fallbackTextMatch(listOf("신규배달도착"), listOf("신규"), true))
        assertNull(TextClickPolicy.fallbackTextMatch(listOf("신규배달도착완료"), listOf("신규"), true))
    }

    // ---- 2차: 정확 일치 직접 탭 + 큰 배경 차단 ----

    @Test
    fun fallback_exactShortTextWithoutClickableAncestor_tapsNodeCenter() {
        val label = node(texts = listOf("신규"), bounds = rect(300, 500, 500, 560))
        val decision = TextClickPolicy.fallbackDecision(label, listOf("신규"), screen)
        assertNotNull(decision)
        assertNull(decision!!.clickableAncestorIndex)
        assertTrue(decision.exact)
        assertEquals(400f, decision.anchorBounds.centerX)
        assertEquals(530f, decision.anchorBounds.centerY)
        val selection = TextClickPolicy.selectTarget(listOf(label), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
    }

    @Test
    fun fallback_exactMatchIgnoresWhitespaceAndCase() {
        val label = node(texts = listOf(" 신규 배달 "), bounds = rect(300, 500, 700, 560))
        val decision = TextClickPolicy.fallbackDecision(label, listOf("신규배달"), screen)
        assertNotNull(decision)
        assertTrue(decision!!.exact)
    }

    @Test
    fun fallback_hugeBackgroundNode_blockedForDirectTap() {
        // 화면 1080x2400 = 2,592,000. 노드 1080x1600 = 1,728,000 (66.7%) > 50%
        val huge = node(texts = listOf("신규"), bounds = rect(0, 400, 1080, 2000))
        assertNull(TextClickPolicy.fallbackDecision(huge, listOf("신규"), screen))
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(huge), listOf("신규"), screen).verdict
        )
    }

    @Test
    fun fallback_disabledClickableAncestor_notUsedForNonExact() {
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            ancestors = listOf(ancestor(clickable = true, enabled = false, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = true
        )
        assertNull(TextClickPolicy.fallbackDecision(text, listOf("신규"), screen))
    }

    // ---- 오클릭 방지 가드 ----

    @Test
    fun guards_invisibleNodeNeverSelected() {
        val invisible = node(texts = listOf("수락"), visible = false, clickable = true)
        assertEquals(
            TextClickPolicy.Verdict.TEXT_NOT_FOUND,
            TextClickPolicy.selectTarget(listOf(invisible), listOf("수락"), screen).verdict
        )
        assertNull(TextClickPolicy.fallbackDecision(invisible.copy(clickable = false), listOf("수락"), screen))
    }

    @Test
    fun guards_ownPackageNeverSelected() {
        val own = node(texts = listOf("수락"), ownPackage = true, clickable = true)
        assertEquals(
            TextClickPolicy.Verdict.TEXT_NOT_FOUND,
            TextClickPolicy.selectTarget(listOf(own), listOf("수락"), screen).verdict
        )
        assertNull(TextClickPolicy.fallbackDecision(own.copy(clickable = false), listOf("수락"), screen))
    }

    @Test
    fun guards_emptyKeywordsNotFound() {
        val button = node(texts = listOf("수락"), clickable = true)
        assertEquals(
            TextClickPolicy.Verdict.TEXT_NOT_FOUND,
            TextClickPolicy.selectTarget(listOf(button), listOf("  "), screen).verdict
        )
    }

    @Test
    fun guards_unusableBoundsRejectedForFallback() {
        val zero = node(texts = listOf("신규"), bounds = rect(100, 100, 100, 100))
        assertNull(TextClickPolicy.fallbackDecision(zero, listOf("신규"), screen))
        val nullBounds = node(texts = listOf("신규"), bounds = null)
        assertNull(TextClickPolicy.fallbackDecision(nullBounds, listOf("신규"), screen))
    }
}
