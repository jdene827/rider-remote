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
        bottomRatio: Float = 0.5f,
        packageName: String = "test",
        isOverlayWindow: Boolean = false,
        isStaleBounds: Boolean = false
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = bounds,
        clickableLike = clickableLike,
        isButtonClass = isButtonClass,
        bottomRatio = bottomRatio,
        packageName = packageName,
        isOverlayWindow = isOverlayWindow,
        isStaleBounds = isStaleBounds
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

    // ---- 1.2.14 수정: 같은 버튼(부모 컨테이너 + 자식 글자) 중복 매칭 병합 ----

    @Test
    fun sameButtonArea_parentContainerAndChildText_collapsedToSingleMatch() {
        // 바로 플로팅 버튼처럼 바깥 container(contentDescription="손전등")와 안쪽 TextView(text="손전등")가
        // 같은 위치에 겹쳐 잡혀도 하나의 버튼으로 합쳐야 합니다(하나/둘 중복 배지 방지).
        val outer = node(
            "손전등", rect(40, 2100, 240, 2300),
            clickableLike = true, isButtonClass = false, bottomRatio = 0.70f
        )
        val inner = node(
            "손전등", rect(95, 2175, 185, 2225),
            clickableLike = false, isButtonClass = false, bottomRatio = 0.70f
        )
        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(inner, outer))
        assertEquals(1, matches.size)
        // 클릭 가능한 바깥 컨테이너 노드가 남습니다.
        assertEquals(outer.bounds, matches[0].node.bounds)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())

        val r = VoiceMatchPolicy.resolve(listOf("손전등"), listOf(inner, outer))
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        assertEquals("손전등", (r as VoiceMatchPolicy.Resolution.Match).match.node.text)
    }

    @Test
    fun sameButtonArea_overlappingNotContainedNodes_collapsedToSingleMatch() {
        // 완전히 포함하지 않아도 겹친 면적이 작은 쪽의 절반 이상이면 같은 버튼입니다.
        val a = node("확인", rect(100, 900, 400, 1000), clickableLike = true, isButtonClass = true)
        val b = node("확인", rect(120, 920, 380, 1010), clickableLike = true, isButtonClass = true)
        assertEquals(1, VoiceMatchPolicy.rankMatches("확인", listOf(a, b)).size)
    }

    @Test
    fun separatedSameNameButtons_stillProduceDuplicateTwoChoices() {
        // 서로 떨어진 같은 이름 버튼(배달 요청 1/2/3의 수락)은 기존처럼 하나/둘로 구분되어야 합니다.
        val nodes = listOf(
            node("수락", rect(80, 520, 520, 640), clickableLike = true, isButtonClass = true, bottomRatio = 0.24f),
            node("수락", rect(560, 900, 1000, 1020), clickableLike = true, isButtonClass = true, bottomRatio = 0.40f)
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(2, matches.size)
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(2, dups.size)
        assertEquals(listOf("수락", "수락"), dups.map { it.node.text })
        val r = VoiceMatchPolicy.resolve(listOf("수락"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate)
        assertEquals(2, (r as VoiceMatchPolicy.Resolution.Duplicate).choices.size)
    }

    @Test
    fun adjacentStackedSameNameButtons_areNotMerged() {
        val nodes = listOf(
            node("수락", rect(80, 900, 440, 1020), clickableLike = true, isButtonClass = true),
            node("수락", rect(80, 1020, 440, 1140), clickableLike = true, isButtonClass = true)
        )
        assertEquals(2, VoiceMatchPolicy.rankMatches("수락", nodes).size)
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

    // ---- 1.2.14 검토 회귀: 전체폭 Button/clickableLike + 슬라이드 문구 없음 → 탭 ----

    @Test
    fun sliderArea_fullWidthButtonWithoutSlideText_isTreatedAsTap() {
        // 화면 1080x2400 하단 전체폭 '수락' 버튼 (넓고 낮지만 일반 Button 클래스 + 클릭 가능)
        val fullWidthButton = node(
            "수락",
            rect(0, 2000, 1080, 2120),
            clickableLike = true,
            isButtonClass = true,
            bottomRatio = 0.86f
        )
        // 영역만 보면 가로 슬라이더 영역이 맞다.
        assertTrue(VoiceMatchPolicy.isHorizontalSliderArea(fullWidthButton.bounds, 1080f, 2400f))
        // 하지만 Button 클래스·클릭 가능 + 슬라이드 문구 없음 → 스와이프 대상에서 제외(탭).
        assertFalse(
            VoiceMatchPolicy.shouldTreatAsSliderArea(fullWidthButton, 1080f, 2400f, hasSlideText = false)
        )
    }

    @Test
    fun sliderArea_clickableLikeWithoutSlideText_isTreatedAsTap() {
        val fullWidthClickable = node(
            "수락",
            rect(0, 2000, 1080, 2120),
            clickableLike = true,
            isButtonClass = false,
            bottomRatio = 0.86f
        )
        assertTrue(VoiceMatchPolicy.isHorizontalSliderArea(fullWidthClickable.bounds, 1080f, 2400f))
        assertFalse(
            VoiceMatchPolicy.shouldTreatAsSliderArea(fullWidthClickable, 1080f, 2400f, hasSlideText = false)
        )
    }

    @Test
    fun sliderArea_fullWidthWithSlideText_isStillSwipe() {
        val slideText = "밀어서 수락"
        val slideNode = node(
            slideText,
            rect(0, 2000, 1080, 2120),
            clickableLike = true,
            isButtonClass = true,
            bottomRatio = 0.86f
        )
        assertTrue(
            VoiceMatchPolicy.shouldTreatAsSliderArea(
                slideNode, 1080f, 2400f,
                hasSlideText = VoiceMatchPolicy.hasSlideKeyword(slideNode.text)
            )
        )
    }

    @Test
    fun sliderArea_wideShortContainerWithoutButtonOrClickable_isStillSwipe() {
        // 클래스도 클릭도 없는 넓고 낮은 컨테이너(예: 커스텀 슬라이드 바)는 슬라이드 문구가 없어도 스와이프 영역
        val plainBar = node(
            "",
            rect(60, 2000, 1020, 2120),
            clickableLike = false,
            isButtonClass = false,
            bottomRatio = 0.86f
        )
        assertTrue(
            VoiceMatchPolicy.shouldTreatAsSliderArea(plainBar, 1080f, 2400f, hasSlideText = false)
        )
    }

    @Test
    fun sliderArea_smallButtonIsNeverSliderArea() {
        val smallButton = node(
            "수락",
            rect(80, 900, 320, 1020),
            clickableLike = true,
            isButtonClass = true,
            bottomRatio = 0.40f
        )
        assertFalse(
            VoiceMatchPolicy.shouldTreatAsSliderArea(smallButton, 1080f, 2400f, hasSlideText = false)
        )
    }

    // ---- 1.2.14 검토 회귀: 중복 선택 단어 경계 (하나요? 오인식 거부) ----

    @Test
    fun parseChoiceIndex_rejectsSyllableContainingWordsLikeHanaYo() {
        // "하나요?" 는 "하나" 로 시작하지만 정확한 단어가 아니므로 1번으로 잡히면 안 됩니다.
        assertNull(VoiceMatchPolicy.parseChoiceIndex("하나요?"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("하나요"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("하나인가요?"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("두번째요"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("둘러볼게요"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("셋팅해줘"))
    }

    @Test
    fun parseChoiceIndex_exactWordsStillMatch() {
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("하나"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("둘"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("셋"))
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("하나 할게"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("둘, 부탁해"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("셋!"))
        // 띄어 쓴 순서 말("첫 번째")도 인접 토큰을 합쳐 정상 매칭합니다.
        assertEquals(0, VoiceMatchPolicy.parseChoiceIndex("첫 번째"))
        assertEquals(1, VoiceMatchPolicy.parseChoiceIndex("두 번째 걸로"))
        assertEquals(2, VoiceMatchPolicy.parseChoiceIndex("세 번째"))
        // "일번 / 이번" 거부는 그대로 유지
        assertNull(VoiceMatchPolicy.parseChoiceIndex("일번"))
        assertNull(VoiceMatchPolicy.parseChoiceIndex("이번"))
    }

    // ---- 1.2.14 수정: 오버레이 창 중복 캐시 병합 (One UI Home 손전등 하나/둘 재발 방지) ----

    @Test
    fun overlayDuplicates_samePkgSameTextFarApartBounds_collapsedToSingleMatch() {
        // 같은 오버레이 앱(app.baro)의 손전등 플로팅 버튼이 삼성 One UI 접근성 캐시 때문에
        // 서로 멀리 떨어진 bounds로 2개 잡혀도 같은 버튼 하나로 합칩니다(하나/둘 배지 방지).
        val staleTopLeft = node(
            "손전등", rect(90, 130, 350, 390),
            clickableLike = true, bottomRatio = 0.08f,
            packageName = "app.baro", isOverlayWindow = true, isStaleBounds = true
        )
        val realButton = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, bottomRatio = 0.42f,
            packageName = "app.baro", isOverlayWindow = true
        )
        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(staleTopLeft, realButton))
        assertEquals(1, matches.size)
        // 우선순위: 정상 화면 좌표(좌상단 캐시가 아닌 진짜 버튼 자리) 유지
        assertEquals(realButton.bounds, matches[0].node.bounds)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())

        val r = VoiceMatchPolicy.resolve(listOf("손전등"), listOf(staleTopLeft, realButton))
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        val m = r as VoiceMatchPolicy.Resolution.Match
        assertEquals(realButton.bounds, m.match.node.bounds)
        assertTrue(m.match.node.isOverlayWindow)
    }

    @Test
    fun overlayDuplicates_samePkgFarApartNormalBounds_stillCollapsedToOne() {
        // 좌상단이 아니라 화면 안 서로 다른 위치(예: 이전 위치 캐시)로 벌어져도 같은 오버레이 앱의
        // 같은 글자는 1개로 합칩니다.
        val a = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, packageName = "app.baro", isOverlayWindow = true
        )
        val b = node(
            "손전등", rect(900, 300, 1160, 560),
            clickableLike = true, packageName = "app.baro", isOverlayWindow = true
        )
        assertEquals(1, VoiceMatchPolicy.rankMatches("손전등", listOf(a, b)).size)
        assertEquals(1, VoiceMatchPolicy.rankMatches("손전등", listOf(b, a)).size)
    }

    @Test
    fun overlayDuplicates_priorityClickableThenPlausibleThenScore() {
        // 1) 클릭 가능 > 정상 좌표 > 점수: 클릭 가능한 쪽을 남깁니다.
        val clickableStale = node(
            "손전등", rect(90, 130, 350, 390),
            clickableLike = true, bottomRatio = 0.08f,
            packageName = "app.baro", isOverlayWindow = true, isStaleBounds = true
        )
        val plainReal = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = false, bottomRatio = 0.42f,
            packageName = "app.baro", isOverlayWindow = true
        )
        val picked = VoiceMatchPolicy.rankMatches("손전등", listOf(plainReal, clickableStale))
        assertEquals(1, picked.size)
        assertTrue(picked[0].node.clickableLike)

        // 2) 둘 다 클릭 가능하고 좌상단 캐시 노드의 점수가 더 높게 전달돼도 정상 좌표를 남깁니다.
        val highScoreStale = node(
            "손전등", rect(90, 130, 350, 390),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.95f,
            packageName = "app.baro", isOverlayWindow = true, isStaleBounds = true
        )
        val normalButton = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, bottomRatio = 0.42f,
            packageName = "app.baro", isOverlayWindow = true
        )
        val kept = VoiceMatchPolicy.rankMatches("손전등", listOf(highScoreStale, normalButton))
        assertEquals(1, kept.size)
        assertEquals(normalButton.bounds, kept[0].node.bounds)
    }

    @Test
    fun overlayDuplicates_differentPackages_areNotMerged() {
        val baro = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, packageName = "app.baro", isOverlayWindow = true
        )
        val other = node(
            "손전등", rect(700, 900, 960, 1160),
            clickableLike = true, packageName = "com.other.app", isOverlayWindow = true
        )
        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(baro, other))
        assertEquals(2, matches.size)
        assertEquals(2, VoiceMatchPolicy.duplicateChoices(matches).size)
    }

    @Test
    fun normalAppDuplicates_samePkgSameTextFarApartBounds_keepTwoChoices() {
        // 일반 앱 창(isOverlayWindow == false)에서 서로 떨어진 같은 이름 버튼은 기존처럼 하나/둘 유지
        val nodes = listOf(
            node(
                "수락", rect(80, 520, 520, 640),
                clickableLike = true, isButtonClass = true, bottomRatio = 0.24f,
                packageName = "com.eatsomething", isOverlayWindow = false
            ),
            node(
                "수락", rect(560, 900, 1000, 1020),
                clickableLike = true, isButtonClass = true, bottomRatio = 0.40f,
                packageName = "com.eatsomething", isOverlayWindow = false
            )
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(2, matches.size)
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(2, dups.size)
        assertEquals(listOf("수락", "수락"), dups.map { it.node.text })
        val r = VoiceMatchPolicy.resolve(listOf("수락"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate)
        assertEquals(2, (r as VoiceMatchPolicy.Resolution.Duplicate).choices.size)
    }

    @Test
    fun normalApp_staleTopLeftOrZeroSizeBounds_excluded() {
        // 일반 앱(One UI Home 등)의 (0,0) 극소 캐시 영역·크기 0 노드는 매칭에서 제외합니다.
        // 1.2.14 v6: (0,0)에 붙은 극소 영역([0,0,12,12])만 캐시로 봅니다.
        val stale = node(
            "손전등", rect(0, 0, 12, 12),
            clickableLike = true, packageName = "com.sec.android.app.launcher", isStaleBounds = true
        )
        val zero = node(
            "손전등", rect(500, 500, 500, 500),
            clickableLike = true, packageName = "com.sec.android.app.launcher", isStaleBounds = true
        )
        val real = node("손전등", rect(80, 1200, 400, 1520), clickableLike = true, packageName = "com.sec.android.app.launcher")

        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(stale.bounds, 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(zero.bounds, 1080, 2400))
        assertFalse(VoiceMatchPolicy.isSuspiciousStaleBounds(real.bounds, 1080, 2400))

        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(stale, zero, real))
        assertEquals(1, matches.size)
        assertEquals(real.bounds, matches[0].node.bounds)
    }

    @Test
    fun v6_topToolbarButtons_areNotStale_andStillMatch() {
        // 1.2.14 v6 차단 1: 일반 앱 상단 툴바의 뒤로·메뉴·저장 버튼은 캐시로 제외되지 않고 정상 매칭됩니다.
        val menuBounds = rect(24, 120, 220, 240)
        val saveBounds = rect(860, 120, 1056, 240)
        assertFalse(VoiceMatchPolicy.isSuspiciousStaleBounds(menuBounds, 1080, 2400))
        assertFalse(VoiceMatchPolicy.isSuspiciousStaleBounds(saveBounds, 1080, 2400))

        val menu = node(
            "메뉴", menuBounds, clickableLike = true, isButtonClass = true,
            packageName = "com.example.shop",
            isStaleBounds = VoiceMatchPolicy.isSuspiciousStaleBounds(menuBounds, 1080, 2400)
        )
        val save = node(
            "저장", saveBounds, clickableLike = true, isButtonClass = true,
            packageName = "com.example.shop",
            isStaleBounds = VoiceMatchPolicy.isSuspiciousStaleBounds(saveBounds, 1080, 2400)
        )
        val menuMatches = VoiceMatchPolicy.rankMatches("메뉴", listOf(menu))
        assertEquals(1, menuMatches.size)
        assertEquals(menuBounds, menuMatches[0].node.bounds)
        val saveMatches = VoiceMatchPolicy.rankMatches("저장", listOf(save))
        assertEquals(1, saveMatches.size)
        assertEquals(saveBounds, saveMatches[0].node.bounds)
    }

    @Test
    fun v6_onlyTinyTopLeftCacheIsStale_andTouchableButtonNeverExcluded() {
        // 1.2.14 v6 차단 1: (0,0) 극소 캐시([0,0,12,12])만 제외, 터치 최소 크기(48dp≈120px) 버튼은 절대 제외 안 함.
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(0, 0, 12, 12), 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(0, 0, 40, 40), 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(8, 8, 48, 48), 1080, 2400))
        // 48dp(약 120px) 이상의 정상 버튼은 (0,0)에 붙어 있어도 제외하지 않습니다.
        assertFalse(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(0, 0, 120, 120), 1080, 2400))
        assertFalse(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(8, 8, 128, 128), 1080, 2400))
        // 화면 밖 완전 이탈·크기 0은 계속 제외합니다.
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(1080, 10, 1200, 120), 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(10, 2400, 120, 2500), 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(-50, -50, 0, 0), 1080, 2400))
        assertTrue(VoiceMatchPolicy.isSuspiciousStaleBounds(rect(300, 300, 300, 400), 1080, 2400))

        // 캐시 판정을 그대로 노드에 넣으면 (0,0) 극소 캐시는 매칭에서 빠집니다.
        val tiny = rect(0, 0, 12, 12)
        val cached = node(
            "저장", tiny, clickableLike = true, packageName = "com.example.shop",
            isStaleBounds = VoiceMatchPolicy.isSuspiciousStaleBounds(tiny, 1080, 2400)
        )
        assertTrue(VoiceMatchPolicy.rankMatches("저장", listOf(cached)).isEmpty())
    }

    @Test
    fun telemetryDescription_includesPkgTextAndOverlayKind() {
        val overlay = node("손전등", packageName = "app.baro", isOverlayWindow = true)
        val app = node("수락", packageName = "com.eatsomething", isOverlayWindow = false)
        assertEquals("app.baro · 손전등 · overlay", VoiceMatchPolicy.describeMatchForTelemetry(overlay))
        assertEquals("com.eatsomething · 수락 · app", VoiceMatchPolicy.describeMatchForTelemetry(app))
    }

    // ---- 1.2.14 수정: SystemUI 중복 우선순위 (삼성 상태바 손전등 아이콘 vs 플로팅 버튼) ----

    @Test
    fun isSystemUiPackage_onlyRecognizesSystemUiPackages() {
        // 1.2.14 v6 차단(경미 5): "android" 패키지는 시스템 권한 다이얼로그(허용 버튼)라서 SystemUI 가 아닙니다.
        assertTrue(VoiceMatchPolicy.isSystemUiPackage("com.android.systemui"))
        assertTrue(VoiceMatchPolicy.isSystemUiPackage("com.android.systemui.volume"))
        assertFalse(VoiceMatchPolicy.isSystemUiPackage("android"))
        assertFalse(VoiceMatchPolicy.isSystemUiPackage("app.baro.test"))
        assertFalse(VoiceMatchPolicy.isSystemUiPackage("com.baemin.rider"))
        assertFalse(VoiceMatchPolicy.isSystemUiPackage("com.android.systemui2"))
        assertFalse(VoiceMatchPolicy.isSystemUiPackage(""))
    }

    @Test
    fun systemUiDrop_doesNotRemoveAndroidPermissionDialogAllowButton() {
        // "허용" 버튼이 android 패키지(권한 다이얼로그)에 있고 같은 등급의 일반 앱 노드가 같이 있어도
        // android 를 SystemUI 로 잘못 보아 제거하지 않습니다(둘 다 중복 후보로 남아야 함).
        val allowDialog = node(
            "허용", rect(620, 1500, 1000, 1640),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.65f,
            packageName = "android", isOverlayWindow = false
        )
        val allowApp = node(
            "허용", rect(80, 1500, 460, 1640),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.65f,
            packageName = "com.example.shop", isOverlayWindow = false
        )
        val matches = VoiceMatchPolicy.rankMatches("허용", listOf(allowDialog, allowApp))
        assertEquals(2, matches.size)
        assertEquals(
            setOf("android", "com.example.shop"),
            matches.map { it.node.packageName }.toSet()
        )
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(2, dups.size)
        val r = VoiceMatchPolicy.resolve(listOf("허용"), listOf(allowDialog, allowApp))
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate)
        assertEquals(2, (r as VoiceMatchPolicy.Resolution.Duplicate).choices.size)
    }

    @Test
    fun systemUiDuplicates_baroFloatingAndSystemUiFlashlight_returnsOnlyBaroFloating() {
        // S24 Ultra v4 진단 로그: app.baro.test · 손전등 · overlay | com.android.systemui · 손전등 · app
        // 삼성 상태바 손전등 아이콘(com.android.systemui)과 바로 플로팅 버튼(app.baro.test)이
        // 같은 등급(EXACT)으로 2개 잡히면 비-SystemUI 인 플로팅 버튼만 남깁니다.
        val baroFloating = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, bottomRatio = 0.42f,
            packageName = "app.baro.test", isOverlayWindow = true
        )
        val systemUiStatusIcon = node(
            "손전등", rect(900, 20, 1000, 120),
            clickableLike = true, bottomRatio = 0.02f,
            packageName = "com.android.systemui", isOverlayWindow = false
        )
        val nodes = listOf(baroFloating, systemUiStatusIcon)

        val matches = VoiceMatchPolicy.rankMatches("손전등", nodes)
        assertEquals(1, matches.size)
        assertEquals("app.baro.test", matches[0].node.packageName)
        assertEquals(baroFloating.bounds, matches[0].node.bounds)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())

        // 입력 순서와 무관하게 SystemUI 노드를 제외하고 같은 결과를 돌려줍니다.
        val reversed = VoiceMatchPolicy.rankMatches("손전등", listOf(systemUiStatusIcon, baroFloating))
        assertEquals(1, reversed.size)
        assertEquals("app.baro.test", reversed[0].node.packageName)

        val r = VoiceMatchPolicy.resolve(listOf("손전등"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        val m = r as VoiceMatchPolicy.Resolution.Match
        assertEquals("app.baro.test", m.match.node.packageName)
        assertTrue(m.match.node.isOverlayWindow)
    }

    @Test
    fun systemUiDuplicates_baeminAcceptAndSystemUiAccept_returnsOnlyDeliveryApp() {
        // 일반 배달앱(com.baemin.rider)의 수락 버튼과 com.android.systemui 알림의 수락 버튼이
        // 같은 등급(EXACT)이면 배달앱만 남깁니다.
        val baemin = node(
            "수락", rect(80, 1800, 520, 1920),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.78f,
            packageName = "com.baemin.rider", isOverlayWindow = false
        )
        val systemUiNotification = node(
            "수락", rect(620, 180, 1000, 280),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.10f,
            packageName = "com.android.systemui", isOverlayWindow = false
        )
        val nodes = listOf(systemUiNotification, baemin)

        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(1, matches.size)
        assertEquals("com.baemin.rider", matches[0].node.packageName)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())

        val r = VoiceMatchPolicy.resolve(listOf("수락"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        assertEquals("com.baemin.rider", (r as VoiceMatchPolicy.Resolution.Match).match.node.packageName)
    }

    @Test
    fun systemUiOnly_quickPanelFlashlight_keepsFallbackMatch() {
        // 퀵패널을 직접 내리면 비-SystemUI 노드가 0개이고 com.android.systemui 노드만 있다.
        // 이때는 폴백으로 기존처럼 정상 1건을 반환해 클릭됩니다.
        val quickPanelFlashlight = node(
            "손전등", rect(120, 420, 380, 560),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.20f,
            packageName = "com.android.systemui", isOverlayWindow = false
        )
        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(quickPanelFlashlight))
        assertEquals(1, matches.size)
        assertEquals("com.android.systemui", matches[0].node.packageName)
        assertTrue(VoiceMatchPolicy.duplicateChoices(matches).isEmpty())

        val r = VoiceMatchPolicy.resolve(listOf("손전등"), listOf(quickPanelFlashlight))
        assertTrue(r is VoiceMatchPolicy.Resolution.Match)
        assertEquals("손전등", (r as VoiceMatchPolicy.Resolution.Match).match.node.text)

        // 퀵패널의 "와이파이" 타일처럼 SystemUI 단독 노드도 그대로 잡힙니다.
        val wifi = node(
            "와이파이", rect(420, 420, 680, 560),
            clickableLike = true, isButtonClass = true,
            packageName = "com.android.systemui", isOverlayWindow = false
        )
        assertEquals(1, VoiceMatchPolicy.rankMatches("와이파이", listOf(wifi)).size)
    }

    @Test
    fun normalAppDuplicates_deliveryAppTwoSeparatedAccept_keepsTwoChoices() {
        // 일반 배달앱의 떨어진 수락 2개는 SystemUI 가 없으면 여전히 중복 2건(하나/둘)을 유지합니다.
        val nodes = listOf(
            node(
                "수락", rect(80, 520, 520, 640),
                clickableLike = true, isButtonClass = true, bottomRatio = 0.24f,
                packageName = "com.baemin.rider", isOverlayWindow = false
            ),
            node(
                "수락", rect(560, 900, 1000, 1020),
                clickableLike = true, isButtonClass = true, bottomRatio = 0.40f,
                packageName = "com.baemin.rider", isOverlayWindow = false
            )
        )
        val matches = VoiceMatchPolicy.rankMatches("수락", nodes)
        assertEquals(2, matches.size)
        val dups = VoiceMatchPolicy.duplicateChoices(matches)
        assertEquals(2, dups.size)
        assertEquals(listOf("수락", "수락"), dups.map { it.node.text })

        val r = VoiceMatchPolicy.resolve(listOf("수락"), nodes)
        assertTrue(r is VoiceMatchPolicy.Resolution.Duplicate)
        assertEquals(2, (r as VoiceMatchPolicy.Resolution.Duplicate).choices.size)
    }

    @Test
    fun duplicateChoices_alsoDropsSystemUiWhenSameTierHasOther() {
        // rankMatches 를 거치지 않고 직접 합친 후보 목록이어도 duplicateChoices 가 같은 규칙을 적용합니다.
        val baro = node(
            "손전등", rect(60, 900, 320, 1160),
            clickableLike = true, packageName = "app.baro.test", isOverlayWindow = true
        )
        val systemUi = node(
            "손전등", rect(900, 20, 1000, 120),
            clickableLike = true, packageName = "com.android.systemui", isOverlayWindow = false
        )
        val baroMatch = VoiceMatchPolicy.rankMatches("손전등", listOf(baro)).single()
        val systemUiMatch = VoiceMatchPolicy.rankMatches("손전등", listOf(systemUi)).single()
        // 합친 목록을 그대로 넘겨도 같은 등급의 비-SystemUI 노드가 있으므로 중복이 아닙니다.
        assertTrue(VoiceMatchPolicy.duplicateChoices(listOf(systemUiMatch, baroMatch)).isEmpty())
    }
}
