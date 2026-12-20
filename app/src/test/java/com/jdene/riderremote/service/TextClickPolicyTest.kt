package com.jdene.riderremote.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.11 팝업 인식 개선 · 1.2.12 일반 창/큰 바텀시트 짧은 문구 인식 개선 ·
 * 1.2.13 수락 요청 문구 인식 확대(+16자) · 경고 문구 가드 · 3차 글자 중심 직접 탭 폴백의
 * 핵심 판정 로직 단위 테스트. 안드로이드 API 없이 [TextClickPolicy]의 순수 규칙만 검증합니다.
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

    // ---- selectTarget: 1차 우선, 1차 0건일 때만 2차 → 3차 ----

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
    fun selectTarget_popupContainsText_passesViaContainerOrTextCenter() {
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            inPopupWindow = true
        )
        // 1.2.13: 클릭 가능한 조상이 없어도 3차 폴백(글자 중심 직접 탭)으로 통과합니다.
        val textSelection = TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, textSelection.verdict)
        assertNull(textSelection.fallback!!.clickableAncestorIndex)
        assertFalse(textSelection.fallback!!.exact)

        // 팝업 안 + 클릭 가능한 카드 컨테이너 → 2차 폴백(컨테이너 클릭) 통과(비정확)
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
    fun selectTarget_nonPopupContainsTextWithoutClickableAncestor_passesViaTextCenterFallback() {
        // 1.2.13: 일반 창에서도 클릭 가능한 조상이 없으면 3차 폴백(글자 중심 직접 탭)으로 통과합니다.
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            inPopupWindow = false
        )
        val selection = TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, selection.verdict)
        assertEquals(0, selection.nodeIndex)
        assertNull(selection.fallback!!.clickableAncestorIndex)
    }

    @Test
    fun selectTarget_containerFallbackHasPriorityOverTextCenterFallback() {
        // 3차 대상(클릭 가능한 조상 없음)이 앞에 있어도, 2차 대상(컨테이너)을 먼저 고릅니다.
        val plainText = node(
            texts = listOf("신규 배달 1건을 수락해주세요."),
            bounds = rect(100, 100, 900, 180),
            inPopupWindow = false
        )
        val cardLabel = node(
            texts = listOf("신규 배달 1건을 수락해주세요."),
            bounds = rect(100, 500, 900, 580),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        )
        val selection = TextClickPolicy.selectTarget(listOf(plainText, cardLabel), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, selection.verdict)
        assertEquals(1, selection.nodeIndex)
        assertEquals(0, selection.fallback!!.clickableAncestorIndex)
    }

    // ---- 1.2.12: 팝업·일반 창 공통 짧은 문구 폴백 ----

    @Test
    fun fallback_1_2_12_acceptPhraseWithClickableContainer_passesInPopupAndFullScreen() {
        // "배달을 수락하세요" → 공백 제거 8자, 키워드 "수락"(2자) + 16자 이내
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

        // 1.2.13: 클릭 가능한 조상이 없어도 3차 폴백(글자 중심 직접 탭)으로 통과합니다.
        val noAncestorText = node(
            texts = listOf("배달을 수락하세요"),
            bounds = bounds,
            inPopupWindow = false
        )
        val noAncestorSelection = TextClickPolicy.selectTarget(listOf(noAncestorText), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, noAncestorSelection.verdict)
        assertNull(noAncestorSelection.fallback!!.clickableAncestorIndex)
        assertEquals("수락", noAncestorSelection.fallback!!.keyword)
    }

    @Test
    fun fallback_1_2_12_pricePhraseWithClickableContainer_passes() {
        // "12,500원 수락하기" → 공백 제거 11자, 키워드 "수락"(2자) + 16자 이내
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

        // 1.2.13: 클릭 가능한 조상이 없어도 3차 폴백으로 통과합니다.
        val plainPriceText = priceText.copy(ancestors = emptyList())
        val plainSelection = TextClickPolicy.selectTarget(listOf(plainPriceText), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, plainSelection.verdict)
        assertNull(plainSelection.fallback!!.clickableAncestorIndex)
        assertEquals("수락", plainSelection.fallback!!.keyword)
    }

    @Test
    fun fallback_1_2_13_newDeliveryAcceptPrompt_passesWithAndWithoutClickableAncestor() {
        // 실기기 문구: "신규 배달 1건을 수락해주세요." → 공백 제거 14자, 키워드 "수락"(2자) + 16 = 18자 이내
        val bounds = rect(100, 500, 900, 580)
        val withContainer = node(
            texts = listOf("신규 배달 1건을 수락해주세요."),
            bounds = bounds,
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = true
        )
        assertFalse(TextClickPolicy.isButtonLike(withContainer))

        // 클릭 가능한 조상 컨테이너가 있으면 2차 폴백으로 컨테이너를 누릅니다.
        val containerSelection = TextClickPolicy.selectTarget(listOf(withContainer), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK, containerSelection.verdict)
        assertEquals(0, containerSelection.fallback!!.clickableAncestorIndex)
        assertEquals("수락", containerSelection.fallback!!.keyword)
        assertFalse(containerSelection.fallback!!.exact)

        // 클릭 가능한 조상이 없어도 3차 폴백(글자 중심 직접 탭)으로 통과해야 합니다.
        val plain = withContainer.copy(ancestors = emptyList(), inPopupWindow = false)
        assertFalse(TextClickPolicy.isButtonLike(plain))
        val textSelection = TextClickPolicy.selectTarget(listOf(plain), listOf("수락"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, textSelection.verdict)
        assertEquals(0, textSelection.nodeIndex)
        assertNull(textSelection.fallback!!.clickableAncestorIndex)
        assertFalse(textSelection.fallback!!.exact)
        assertEquals("수락", textSelection.fallback!!.keyword)
        assertEquals(500f, textSelection.fallback!!.anchorBounds.centerX)
        assertEquals(540f, textSelection.fallback!!.anchorBounds.centerY)
    }

    @Test
    fun fallback_1_2_12_longNoticeSentence_rejected() {
        // "배달을 수락하시면 취소할 수 없습니다" → 공백 제거 16자(키워드 2자 + 16 이내)이지만
        // 1.2.13 경고·안내 문구 가드("취소할 수 없습니다")로 거부됩니다.
        val sentenceBounds = rect(100, 500, 900, 580)
        val ancestorCases = listOf(
            listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200))),
            emptyList()
        )
        ancestorCases.forEach { ancestors ->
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
    }

    @Test
    fun fallback_1_2_13_warningMarkersRejectedForContainsMatch() {
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        val warnings = listOf(
            "배달을 수락하시면 취소할 수 없습니다",
            "수락 불가",
            "수락 실패",
            "수락 오류",
            "수락 안내",
            "수락 cannot",
            "수락 unavailable",
            "수락 failed"
        )
        warnings.forEach { warning ->
            listOf(true, false).forEach { hasContainer ->
                val label = node(
                    texts = listOf(warning),
                    bounds = rect(100, 500, 900, 580),
                    ancestors = if (hasContainer) ancestors else emptyList(),
                    inPopupWindow = false
                )
                assertNull(TextClickPolicy.fallbackDecision(label, listOf("수락"), screen))
                assertEquals(
                    TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
                    TextClickPolicy.selectTarget(listOf(label), listOf("수락"), screen).verdict
                )
            }
        }
    }

    @Test
    fun fallback_1_2_13_exactKeywordMatchNotBlockedByWarningGuard() {
        // 정확 일치는 사용자가 그 글자 자체를 등록한 것이므로 경고 단어라도 허용합니다.
        assertEquals("안내", TextClickPolicy.fallbackTextMatch(listOf("안내"), listOf("안내")))
        val exact = node(texts = listOf("안내"), bounds = rect(100, 100, 300, 160))
        val decision = TextClickPolicy.fallbackDecision(exact, listOf("안내"), screen)
        assertNotNull(decision)
        assertTrue(decision!!.exact)
        assertNull(decision.clickableAncestorIndex)
    }

    @Test
    fun fallback_1_2_12_containerLengthLimit_allowsKeywordPlusSixteenOnly() {
        // 키워드 "수락"(2자): +16자(18자) 통과, +17자(19자) 거부 — 컨테이너·3차 공통
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        val atLimit = node(
            texts = listOf("수락" + "가".repeat(16)),
            bounds = rect(100, 500, 900, 580),
            ancestors = ancestors
        )
        assertEquals(
            TextClickPolicy.Verdict.FALLBACK,
            TextClickPolicy.selectTarget(listOf(atLimit), listOf("수락"), screen).verdict
        )
        assertEquals(
            TextClickPolicy.Verdict.FALLBACK_TEXT,
            TextClickPolicy.selectTarget(listOf(atLimit.copy(ancestors = emptyList())), listOf("수락"), screen).verdict
        )
        val overLimit = atLimit.copy(texts = listOf("수락" + "가".repeat(17)))
        assertNull(TextClickPolicy.fallbackDecision(overLimit, listOf("수락"), screen))
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(overLimit), listOf("수락"), screen).verdict
        )
        assertNull(TextClickPolicy.fallbackDecision(overLimit.copy(ancestors = emptyList()), listOf("수락"), screen))
    }

    @Test
    fun fallback_1_2_13_containsLimit_inFallbackTextMatch() {
        // "신규"(2자) + 16자 = 18자 이하 포함 일치 허용, + 17자 거부
        assertEquals("신규", TextClickPolicy.fallbackTextMatch(listOf("신규배달도착완료"), listOf("신규")))
        assertEquals(
            "신규",
            TextClickPolicy.fallbackTextMatch(listOf("신규" + "가".repeat(16)), listOf("신규"))
        )
        assertNull(TextClickPolicy.fallbackTextMatch(listOf("신규" + "가".repeat(17)), listOf("신규")))
    }

    // ---- 2·3차: 긴 문장 오클릭 차단 ----

    @Test
    fun fallback_longSentenceInPopup_blockedEvenWithClickableContainer() {
        // 공백 제거 23자 > 키워드 "신규"(2자) + 16자 → 길이 상한 차단
        val sentence = node(
            texts = listOf("신규 배달 요청이 도착했습니다 지금 바로 확인해 주세요"),
            bounds = rect(100, 500, 900, 580),
            ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = true
        )
        assertNull(TextClickPolicy.fallbackTextMatch(sentence.texts, listOf("신규")))
        assertNull(TextClickPolicy.fallbackDecision(sentence, listOf("신규"), screen))
        val selection = TextClickPolicy.selectTarget(listOf(sentence), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE, selection.verdict)
    }

    @Test
    fun fallback_longSentenceWithoutClickableAncestor_blocked() {
        // 공백 제거 23자 > 키워드 "신규"(2자) + 16자 → 3차 폴백에서도 차단
        val sentence = node(
            texts = listOf("신규 배달 요청이 도착했습니다 지금 바로 확인해 주세요"),
            bounds = rect(100, 500, 900, 580),
            inPopupWindow = true
        )
        assertNull(TextClickPolicy.fallbackDecision(sentence, listOf("신규"), screen))
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(sentence), listOf("신규"), screen).verdict
        )
    }

    @Test
    fun fallback_1_2_13_overLongPromptRejectedInBothPasses() {
        // 23자 글자는 키워드 "신규"(2자)·"수락"(2자) 모두에게 +16자를 넘습니다.
        val overLong = "신규 배달 요청이 도착했습니다 지금 바로 확인해 주세요"
        val ancestors = listOf(ancestor(clickable = true, bounds = rect(0, 400, 1080, 1200)))
        val candidates = listOf(
            node(texts = listOf(overLong), bounds = rect(100, 500, 900, 580), ancestors = ancestors),
            node(texts = listOf(overLong), bounds = rect(100, 500, 900, 580))
        )
        candidates.forEach { target ->
            assertNull(TextClickPolicy.fallbackDecision(target, listOf("신규"), screen))
            assertEquals(
                TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
                TextClickPolicy.selectTarget(listOf(target), listOf("신규"), screen).verdict
            )
        }
    }

    // ---- 2·3차: 정확 일치 직접 탭 + 큰 배경 차단 ----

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
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, selection.verdict)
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
    fun fallback_disabledClickableAncestor_fallsThroughToTextCenter() {
        // 비활성 클릭 가능 조상은 컨테이너로 쓰지 않고, 3차 폴백(글자 중심 직접 탭)으로 처리합니다.
        val text = node(
            texts = listOf("신규 배달"),
            bounds = rect(200, 500, 600, 580),
            ancestors = listOf(ancestor(clickable = true, enabled = false, bounds = rect(0, 400, 1080, 1200))),
            inPopupWindow = true
        )
        val decision = TextClickPolicy.fallbackDecision(text, listOf("신규"), screen)
        assertNotNull(decision)
        assertNull(decision!!.clickableAncestorIndex)
        val selection = TextClickPolicy.selectTarget(listOf(text), listOf("신규"), screen)
        assertEquals(TextClickPolicy.Verdict.FALLBACK_TEXT, selection.verdict)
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

    @Test
    fun fallback_1_2_13_thirdPassGuards_stillRejectOwnPackageInvisibleAndHugeNode() {
        val prompt = "신규 배달 1건을 수락해주세요."
        val bounds = rect(100, 500, 900, 580)
        val own = node(texts = listOf(prompt), bounds = bounds, ownPackage = true)
        val invisible = node(texts = listOf(prompt), bounds = bounds, visible = false)
        val huge = node(texts = listOf(prompt), bounds = rect(0, 400, 1080, 2000))

        listOf(own, invisible, huge).forEach { target ->
            assertNull(TextClickPolicy.textCenterFallbackDecision(target, listOf("수락"), screen))
            assertNull(TextClickPolicy.fallbackDecision(target, listOf("수락"), screen))
        }
        assertEquals(
            TextClickPolicy.Verdict.TEXT_NOT_FOUND,
            TextClickPolicy.selectTarget(listOf(own), listOf("수락"), screen).verdict
        )
        assertEquals(
            TextClickPolicy.Verdict.TEXT_NOT_FOUND,
            TextClickPolicy.selectTarget(listOf(invisible), listOf("수락"), screen).verdict
        )
        assertEquals(
            TextClickPolicy.Verdict.TEXT_FOUND_NOT_CLICKABLE,
            TextClickPolicy.selectTarget(listOf(huge), listOf("수락"), screen).verdict
        )
    }
}
