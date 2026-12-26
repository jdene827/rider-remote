package com.jdene.riderremote.data

import com.jdene.riderremote.data.VoiceMatchPolicy.IntRect
import com.jdene.riderremote.service.AutoTextSwipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 *
 * 1.2.18 (`#41382` 쿠팡 밀기 엉뚱 좌표 · `#41438` 밀기보다 아래에서 밀기됨):
 *  ⑤ 후보 점수화 — 상단 안내문·하단 일반 버튼보다 `밀어서 수락` 슬라이더를 고르는지
 *  ⑥ 슬라이더 트랙 선택 — 큰 컨테이너(아래로 처짐)를 배제하고 폭 55%↑ · 낮은 높이 트랙의 centerY 를 쓰는지
 *  ⑦ 트랙 경로 — left+12% → right−10%, 같은 y / 진단 로그 형식
 *  ⑧ 소스 가드 — 리모콘 autoAction · 보이스 경로 findSlideBounds · GestureRunner note
 *
 * 1.2.19 (쿠팡이츠 `픽업`/`완료` 슬라이더가 글자보다 아래에서 밀림):
 *  ⑨ 트랙 높이 상한 11% — 높이 15% 컨테이너는 트랙으로 잡지 않음
 *  ⑩ 쿠팡 스타일 회귀 — 아래 여백이 붙은 부모 컨테이너가 있어도 세로 y 는 글자 `centerY`(2095) 고정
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

    // ---- 1.2.18 ⑤ 후보 점수화 ----

    // 기준 화면: 1080 x 2400 (Galaxy S24 Ultra 계열)
    private val sw = 1080f
    private val sh = 2400f

    private fun rect(l: Int, t: Int, r: Int, b: Int) = IntRect(l, t, r, b)

    @Test
    fun pickBestCandidate_prefersBottomSlideTextOverTopInstruction() {
        // 화면 위쪽(y≈0.14) 안내문 "수락" (예: "주문을 수락해 주세요" 배너 영역) + 아래쪽(y≈0.80) "밀어서 수락" 슬라이더
        val topNotice = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(420, 300, 660, 380), // centerY 340 → 0.14
            buttonLike = true,
            ownSlideCue = false,
            trackShapeHint = false,
            exactKeyword = true,
            anchorOrder = 0
        )
        val bottomSliderText = AutoTextSlidePolicy.Candidate(
            texts = listOf("밀어서 수락"),
            bounds = rect(360, 1880, 720, 1960), // centerY 1920 → 0.80
            buttonLike = false,
            ownSlideCue = true,
            trackShapeHint = true,
            exactKeyword = false,
            anchorOrder = 1
        )
        val picked = AutoTextSlidePolicy.pickBestCandidate(listOf(topNotice, bottomSliderText), sw, sh)
        assertEquals(bottomSliderText, picked)
        // 점수 근거: 상단 안내 후보는 상단구역 감점, 슬라이더 후보는 자체 밀기 문구 가점
        val topScore = AutoTextSlidePolicy.scoreCandidate(topNotice, sw, sh)
        val sliderScore = AutoTextSlidePolicy.scoreCandidate(bottomSliderText, sw, sh)
        assertTrue(topScore.reasons.contains("상단구역"))
        assertTrue(sliderScore.reasons.contains("자체밀기문구"))
        assertTrue(sliderScore.score > topScore.score)
    }

    @Test
    fun pickBestCandidate_doesNotFavorPlainBottomButtonOverSlider() {
        // 화면 맨 아래(y≈0.90)의 평범한 "수락" 버튼(밀기 문구 없음) vs 슬라이더 위 "수락" 손잡이(같은 행 밀기 문구)
        val bottomButton = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(60, 2100, 1020, 2260), // 폭 960(89%) · 높이 160(6.7%) · centerY 2180 → 0.908
            buttonLike = true,
            ownSlideCue = false,
            trackShapeHint = true,
            exactKeyword = true,
            anchorOrder = 0
        )
        val sliderKnob = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(90, 1830, 240, 1910), // centerY 1870 → 0.78
            buttonLike = false,
            sameRowSlideCue = true,
            trackShapeHint = true,
            exactKeyword = true,
            anchorOrder = 1
        )
        val picked = AutoTextSlidePolicy.pickBestCandidate(listOf(bottomButton, sliderKnob), sw, sh)
        assertEquals("밀기 단서가 있는 슬라이더 손잡이를 골라야 합니다", sliderKnob, picked)
    }

    @Test
    fun pickBestCandidate_penalizesHugeContainerAndInstructionalText() {
        val hugeContainer = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(0, 900, 1080, 1900), // 높이 1000 = 41.7% → 거대 컨테이너
            exactKeyword = true,
            anchorOrder = 0
        )
        val instructional = AutoTextSlidePolicy.Candidate(
            texts = listOf("배달 요청을 수락하세요"),
            bounds = rect(80, 1900, 1000, 1980), // centerY 1940 → 0.808
            instructional = true,
            anchorOrder = 1
        )
        val plainShort = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(120, 1000, 300, 1080), // centerY 1040 → 0.433 (중간 영역)
            exactKeyword = true,
            anchorOrder = 2
        )
        val hugeScore = AutoTextSlidePolicy.scoreCandidate(hugeContainer, sw, sh)
        val instructionalScore = AutoTextSlidePolicy.scoreCandidate(instructional, sw, sh)
        assertTrue(hugeScore.reasons.contains("거대컨테이너"))
        assertTrue(hugeScore.score < -500.0)
        assertTrue(instructionalScore.reasons.contains("안내문구"))
        val picked = AutoTextSlidePolicy.pickBestCandidate(
            listOf(hugeContainer, instructional, plainShort), sw, sh
        )
        assertEquals(plainShort, picked)
        // 아무것도 없으면 null
        assertNull(AutoTextSlidePolicy.pickBestCandidate(emptyList(), sw, sh))
        // 빈 영역은 최하점
        val empty = AutoTextSlidePolicy.Candidate(texts = listOf("수락"), bounds = rect(0, 0, 0, 0))
        assertEquals(-10_000.0, AutoTextSlidePolicy.scoreCandidate(empty, sw, sh).score, 0.001)
    }

    @Test
    fun pickBestCandidate_exactKeywordAndShortTextWinAmongSimilar() {
        val longSentence = AutoTextSlidePolicy.Candidate(
            texts = listOf("고객에게 수락을 요청하면 주문이 진행되고 거절하면 취소됩니다"),
            bounds = rect(80, 1500, 1000, 1580),
            anchorOrder = 0
        )
        val exact = AutoTextSlidePolicy.Candidate(
            texts = listOf("수락"),
            bounds = rect(420, 1500, 660, 1580),
            exactKeyword = true,
            anchorOrder = 1
        )
        val longScore = AutoTextSlidePolicy.scoreCandidate(longSentence, sw, sh)
        assertTrue(longScore.reasons.contains("긴문장"))
        assertEquals(exact, AutoTextSlidePolicy.pickBestCandidate(listOf(longSentence, exact), sw, sh))
    }

    // ---- 1.2.18 ⑥ 슬라이더 트랙 선택 ----

    @Test
    fun isSliderTrackShape_usesWidth55AndHeight11Thresholds() {
        // 화면 폭 55% = 594px, 높이 11% = 264px (1.2.19: 18% → 11%)
        assertTrue(AutoTextSlidePolicy.isSliderTrackShape(rect(40, 1900, 1040, 2080), sw, sh))
        assertFalse(AutoTextSlidePolicy.isSliderTrackShape(rect(300, 1900, 780, 2080), sw, sh)) // 폭 480 < 594
        assertFalse(AutoTextSlidePolicy.isSliderTrackShape(rect(40, 1700, 1040, 2200), sw, sh)) // 높이 500 > 264
        assertFalse(AutoTextSlidePolicy.isSliderTrackShape(rect(0, 0, 0, 0), sw, sh))
        assertEquals(0.55f, AutoTextSlidePolicy.TRACK_MIN_WIDTH_RATIO, 0.0001f)
        assertEquals(0.11f, AutoTextSlidePolicy.TRACK_MAX_HEIGHT_RATIO, 0.0001f)
        assertEquals(0.12f, AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO, 0.0001f)
    }

    @Test
    fun isSliderTrackShape_rejects15PercentContainer() {
        // 높이 15% = 360px (구 18% 상한 432px 에서는 통과하던 큰 컨테이너)
        val at15 = rect(0, 2000, 1080, 2360)
        assertFalse(AutoTextSlidePolicy.isSliderTrackShape(at15, sw, sh))
        // 11% 경계: 264px 이하 통과, 265px 부터 탈락
        assertTrue(AutoTextSlidePolicy.isSliderTrackShape(rect(0, 2000, 1080, 2264), sw, sh))
        assertFalse(AutoTextSlidePolicy.isSliderTrackShape(rect(0, 2000, 1080, 2265), sw, sh))

        // 글자 [120,2060,960,2130] 기준: 15% 컨테이너는 트랙으로 선택되지 않고 글자 자신이 트랙(폭 77.8%·높이 2.9%)
        val own = rect(120, 2060, 960, 2130)
        val picked = AutoTextSlidePolicy.pickSliderTrack(own, listOf(at15), sw, sh)
        assertEquals(own, picked)
        assertFalse(picked == at15)
    }

    @Test
    fun coupangStyleSlider_keepsTextCenterYWithLowerContainerPadding() {
        // 회귀: 글자(픽업/완료) [120,2060,960,2130] centerY = 2095
        val own = rect(120, 2060, 960, 2130)
        // 아래쪽 여백·안내까지 묶인 부모 하단 컨테이너 [0,2030,1080,2340] — 높이 310(12.9%) > 11% 상한
        val lowerContainer = rect(0, 2030, 1080, 2340)
        // 실제 가로 트랙 [40,2040,1040,2200] — 높이 160(6.7%) · centerY 2120 (글자보다 25px 아래)
        val track = rect(40, 2040, 1040, 2200)

        assertFalse("12.9% 컨테이너는 트랙 모양이 아닙니다", AutoTextSlidePolicy.isSliderTrackShape(lowerContainer, sw, sh))
        val picked = AutoTextSlidePolicy.pickSliderTrack(own, listOf(track, lowerContainer), sw, sh)
        assertNotNull(picked)
        val pickedTrack = picked!!
        assertTrue("아래 여백 컨테이너를 트랙으로 고르면 안 됩니다", pickedTrack != lowerContainer)
        assertEquals(2095f, own.centerY, 0.01f)

        // 1.2.19: anchorY(글자 중심 2095)가 트랙 세로 범위 안이면 세로 y 는 반드시 2095 (트랙 centerY 2120 아님)
        val anchorY = own.centerY.takeIf {
            own.height <= sh * AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO
        }
        assertEquals(2095f, anchorY!!, 0.01f)
        assertTrue(anchorY >= track.top && anchorY <= track.bottom)
        val (from, to) = AutoTextSlidePolicy.trackPath(pickedTrack, SwipeDirection.RIGHT, sw, sh, anchorY)!!
        assertEquals(2095f, from.y, 0.01f)
        assertEquals(2095f, to.y, 0.01f)
        assertTrue("트랙 centerY(2120)보다 위에서 밀어야 합니다", from.y < track.centerY)
        // 가로 범위는 고른 트랙 기준 left+12% → right−10%
        assertEquals(pickedTrack.left + pickedTrack.width * 0.12f, from.x, 0.01f)
        assertEquals(pickedTrack.right - pickedTrack.width * 0.10f, to.x, 0.01f)
        // anchorY 를 주지 않으면 기존처럼 트랙 centerY
        val (legacyFrom, _) = AutoTextSlidePolicy.trackPath(pickedTrack, SwipeDirection.RIGHT, sw, sh)!!
        assertEquals(pickedTrack.centerY, legacyFrom.y, 0.01f)
    }

    @Test
    fun resolveTrackY_usesAnchorOnlyWhenInsideTrack() {
        val track = rect(40, 2040, 1040, 2200) // top 2040 · bottom 2200 · centerY 2120
        assertEquals(2095f, AutoTextSlidePolicy.resolveTrackY(track, 2095f), 0.01f)
        // ±2px 여유 안이면 anchorY 그대로
        assertEquals(2038f, AutoTextSlidePolicy.resolveTrackY(track, 2038f), 0.01f)
        assertEquals(2202f, AutoTextSlidePolicy.resolveTrackY(track, 2202f), 0.01f)
        // 범위 밖·null 이면 트랙 centerY
        assertEquals(2120f, AutoTextSlidePolicy.resolveTrackY(track, 1900f), 0.01f)
        assertEquals(2120f, AutoTextSlidePolicy.resolveTrackY(track, 2300f), 0.01f)
        assertEquals(2120f, AutoTextSlidePolicy.resolveTrackY(track, null), 0.01f)
        // 화면(2400) 밖으로는 나가지 않게 clamp — trackPath 에서 clamp
        val lowTrack = rect(40, 2360, 1040, 2440)
        val (from, to) = AutoTextSlidePolicy.trackPath(lowTrack, SwipeDirection.RIGHT, sw, sh, 2435f)!!
        assertEquals(2399f, from.y, 0.01f)
        assertEquals(2399f, to.y, 0.01f)
    }

    @Test
    fun pickSliderTrack_ignoresTallContainerBelowAndPicksTrackCenterY() {
        // 글자 "밀어서 수락" 영역 centerY = 2030
        val text = rect(360, 1990, 720, 2070)
        // 트랙: 폭 1000(92.6%) · 높이 180(7.5%) · centerY 2030
        val track = rect(40, 1940, 1040, 2120)
        // 아래 내용까지 포함한 큰 컨테이너: 폭 1080 · 높이 560(23.3%) → 트랙 모양 아님(높이 > 11%)
        // 그리고 더 아래에 버튼 줄을 포함한 리스트 컨테이너: centerY 가 2300 쪽으로 처짐
        val tallContainer = rect(0, 1900, 1080, 2460)
        val picked = AutoTextSlidePolicy.pickSliderTrack(text, listOf(track, tallContainer), sw, sh)
        assertEquals(track, picked)
        assertEquals(2030f, picked!!.centerY, 0.01f)
        assertTrue(picked.centerY < tallContainer.centerY)
    }

    @Test
    fun pickSliderTrack_requiresContainingNodeCenterAndNearCenter() {
        // 글자 centerY 2030. 아래에 떨어진 다른 줄의 넓은 버튼(centerY 2260)은 포함하지도 않음
        val text = rect(360, 1990, 720, 2070)
        val buttonBelow = rect(40, 2200, 1040, 2320)
        // 다른 줄 버튼만 있으면 트랙으로 고르지 않습니다.
        assertNull(AutoTextSlidePolicy.pickSliderTrack(text, listOf(buttonBelow), sw, sh))

        // 글자 자신이 넓고 낮은 슬라이더(폭 90% · 높이 6%)이면 자기 자신이 트랙
        val selfTrack = rect(40, 1960, 1040, 2100)
        assertEquals(selfTrack, AutoTextSlidePolicy.pickSliderTrack(selfTrack, emptyList(), sw, sh))

        // 글자 영역과 같은 중심을 가진 트랙과, 중심이 조금 처진 더 넓은 컨테이너가 함께 있으면
        // 중심이 같은 트랙(높이 7.5%)을 고릅니다(넓이만 보고 처진 컨테이너를 고르지 않음).
        val track = rect(60, 1950, 1020, 2110) // centerY 2030
        val slightlyLower = rect(0, 1980, 1080, 2260) // 높이 280(11.7% → 1.2.19 상한 11% 초과로 트랙 모양 아님) centerY 2120
        val picked = AutoTextSlidePolicy.pickSliderTrack(text, listOf(track, slightlyLower), sw, sh)
        assertEquals(track, picked)

        // 1.2.19: 트랙 모양(≤11%)이면서 중심이 살짝 어긋난 더 넓은 컨테이너가 함께 있으면
        // 보수적인 concentric 허용 오차(트랙 높이 8%) 밖이면 글자 중심과 같은 트랙을 고릅니다.
        val validLower = rect(0, 1990, 1080, 2250) // 높이 260(10.8% ≤ 11%) · centerY 2120 → 글자 중심과 90 차이
        assertTrue(AutoTextSlidePolicy.isSliderTrackShape(validLower, sw, sh))
        val picked2 = AutoTextSlidePolicy.pickSliderTrack(text, listOf(track, validLower), sw, sh)
        assertEquals(track, picked2)
    }

    // ---- 1.2.18 ⑦ 트랙 경로·진단 로그 ----

    @Test
    fun trackPath_goesFromLeft12ToRight90AtTrackCenterY() {
        val track = rect(40, 1940, 1040, 2120) // width 1000, centerY 2030
        val (from, to) = AutoTextSlidePolicy.trackPath(track, SwipeDirection.RIGHT, sw, sh)!!
        assertEquals(40f + 1000f * 0.12f, from.x, 0.01f) // 160
        assertEquals(1040f - 1000f * 0.10f, to.x, 0.01f) // 940
        assertEquals(2030f, from.y, 0.01f)
        assertEquals(2030f, to.y, 0.01f)

        // 왼쪽 방향은 반대
        val (lFrom, lTo) = AutoTextSlidePolicy.trackPath(track, SwipeDirection.LEFT, sw, sh)!!
        assertEquals(to.x, lFrom.x, 0.01f)
        assertEquals(from.x, lTo.x, 0.01f)

        // 1.2.19: anchorY(글자 중심 1995)가 트랙 안이면 왼쪽 방향도 같은 y = anchorY
        val (aFrom, aTo) = AutoTextSlidePolicy.trackPath(track, SwipeDirection.RIGHT, sw, sh, 1995f)!!
        assertEquals(1995f, aFrom.y, 0.01f)
        assertEquals(1995f, aTo.y, 0.01f)
        // 트랙 밖 anchorY 는 무시하고 트랙 centerY
        val (oFrom, oTo) = AutoTextSlidePolicy.trackPath(track, SwipeDirection.RIGHT, sw, sh, 1800f)!!
        assertEquals(2030f, oFrom.y, 0.01f)
        assertEquals(2030f, oTo.y, 0.01f)

        // 위/아래는 트랙 경로를 쓰지 않음(기존 글자 중심 경로 유지)
        assertNull(AutoTextSlidePolicy.trackPath(track, SwipeDirection.UP, sw, sh))
        assertNull(AutoTextSlidePolicy.trackPath(track, SwipeDirection.DOWN, sw, sh))
    }

    @Test
    fun swipeLogNote_containsTextNodeBoundsTrackBoundsAndCoordinates() {
        val node = rect(360, 1990, 720, 2070)
        val track = rect(40, 1940, 1040, 2120)
        val from = ScreenPoint(160f, 2030f)
        val to = ScreenPoint(940f, 2030f)
        val line = AutoTextSlidePolicy.swipeLogNote("밀어서 수락", node, track, from, to)
        assertTrue(line.contains("'밀어서 수락'"))
        assertTrue(line.contains("[360,1990,720,2070]"))
        assertTrue(line.contains("트랙 [40,1940,1040,2120]"))
        assertTrue(line.contains("(160,2030)→(940,2030)"))
        // 트랙이 없으면 글자중심 폴백으로 표기
        val fallback = AutoTextSlidePolicy.swipeLogNote("수락", node, null, from, to)
        assertTrue(fallback.contains("트랙 없음(글자중심)"))
    }

    // ---- 소스 가드 ----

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
        // 1.2.18: 자동 밀기 진단 상세(swipeNote)를 진단 카드 note 에 붙입니다.
        assertTrue(autoBranch.contains("auto.swipeNote"))

        // 1.2.18 글자 찾기 자동: 후보 전체 수집 → 점수화 → 밀기 단서 있으면 트랙 우선 경로 → 없으면 탭
        val autoFn = clicker.substringAfter("fun autoAction(", "")
            .substringBefore("private fun pickChosenCandidate(")
        assertTrue(autoFn.contains("pickChosenCandidate(service, keywords, screenWidth, screenHeight)"))
        assertTrue(autoFn.contains("chosen.policy.hasSlideCue"))
        assertTrue(autoFn.contains("AutoTextSlidePolicy.pickSliderTrack("))
        // 1.2.19: 글자 중심 anchorY 를 trackPath 에 넘겨 세로 y 를 글자 높이로 고정
        assertTrue(autoFn.contains("slideAnchorY(chosen.policy.bounds, screenHeight)"))
        assertTrue(autoFn.contains("AutoTextSlidePolicy.trackPath(it, SwipeDirection.RIGHT, screenWidth, screenHeight, anchorY)"))
        assertTrue(autoFn.contains("AutoTextSwipe.path(chosen.bounds, SwipeDirection.RIGHT, screenWidth, screenHeight)"))
        assertTrue(autoFn.contains("AutoTextSlidePolicy.swipeLogNote("))
        assertTrue(autoFn.contains("VoiceTelemetry.publishInfo(AutoTextSlidePolicy.SWIPE_LOG_ACTION, note)"))
        assertTrue(autoFn.contains("AutoTextSwipe.durationMs(SwipeDirection.RIGHT)"))
        assertTrue(autoFn.contains("clickWithResult(service, keywords, onTap)"))

        // 후보 수집: 첫 일치에서 return 하지 않고 전부 모아 점수화
        val pickFn = clicker.substringAfter("private fun pickChosenCandidate(", "")
            .substringBefore("private fun collectMatchCandidates(")
        assertTrue(pickFn.contains("collectMatchCandidates(service, keywords, screenWidth, screenHeight)"))
        assertTrue(pickFn.contains("AutoTextSlidePolicy.pickBestCandidate("))
        val collectFn = clicker.substringAfter("private fun collectMatchCandidates(", "")
            .substringBefore("private fun buildMatchCandidate(")
        assertTrue(collectFn.contains("MAX_VISITED_NODES"))
        assertFalse("첫 일치에서 바로 return 하면 안 됩니다", collectFn.contains("return node"))

        // 후보 판정 재료: 행 크기 부모(30%)·같은 행 형제·자체 문구·트랙 모양
        val buildFn = clicker.substringAfter("private fun buildMatchCandidate(", "")
            .substringBefore("private fun collectTextsBounded(")
        assertTrue(buildFn.contains("AutoTextSlidePolicy.MAX_PARENT_LEVELS"))
        assertTrue(buildFn.contains("AutoTextSlidePolicy.PARENT_CUE_MAX_HEIGHT_RATIO"))
        assertTrue(buildFn.contains("AutoTextSlidePolicy.SAME_ROW_SIBLING_MAX_HEIGHT_RATIO"))
        assertTrue(buildFn.contains("AutoTextSlidePolicy.isSameRow("))
        assertTrue(buildFn.contains("AutoTextSlidePolicy.isSlideCue("))
        assertTrue(buildFn.contains("AutoTextSlidePolicy.pickSliderTrack("))

        // 방향 스와이프(swipe)도 점수화 후보 + 트랙 우선
        val swipeFn = clicker.substringAfter("fun swipe(", "")
            .substringBefore("fun autoAction(")
        assertTrue(swipeFn.contains("pickChosenCandidate(service, keywords, screenWidth, screenHeight)"))
        assertTrue(swipeFn.contains("AutoTextSlidePolicy.pickSliderTrack("))
        assertTrue(swipeFn.contains("slideAnchorY(chosen.policy.bounds, screenHeight)"))
        assertTrue(swipeFn.contains("AutoTextSlidePolicy.trackPath(it, direction, screenWidth, screenHeight, anchorY)"))
        val anchorFn = clicker.substringAfter("private fun slideAnchorY(", "")
            .substringBefore("private fun pickChosenCandidate(")
        assertTrue(anchorFn.contains("AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO"))
        assertTrue(anchorFn.contains("centerY"))

        // 보이스 경로(executeSlide): 조상 큰 컨테이너 대신 트랙 우선 + 진단 로그
        val engine = readSource("app/src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")
        val slideFn = engine.substringAfter("private fun executeSlide(", "")
            .substringBefore("private fun notifySlideFailed(")
        assertTrue(slideFn.contains("findSlideBounds(item.info, screenW, screenH)"))
        assertTrue(slideFn.contains("AutoTextSlidePolicy.swipeLogNote("))
        // 1.2.19: 보이스 경로도 매칭 글자 중심을 세로 y 로 고정
        assertTrue(slideFn.contains("AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO"))
        assertTrue(slideFn.contains("ownCenterY"))
        val findSlideFn = engine.substringAfter("private fun findSlideBounds(", "")
            .substringBefore("private fun tapGesture(")
        assertTrue(findSlideFn.contains("AutoTextSlidePolicy.pickSliderTrack("))
        assertTrue(findSlideFn.contains("AutoTextSlidePolicy.TRACK_MAX_HEIGHT_RATIO"))
        assertTrue(findSlideFn.contains("AutoTextSlidePolicy.PARENT_CUE_MAX_HEIGHT_RATIO"))
        assertTrue(
            "트랙 판정이 큰 조상 폴백보다 먼저여야 합니다",
            findSlideFn.indexOf("AutoTextSlidePolicy.pickSliderTrack(") <
                findSlideFn.indexOf("for (r in ancestorRects)")
        )

        // 오른쪽 밀기 시간은 약 420ms (AutoTextSwipe.RIGHT_DURATION_MS)
        assertEquals(420L, AutoTextSwipe.RIGHT_DURATION_MS)

        // 문자열 ko/en (기존 유지)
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
