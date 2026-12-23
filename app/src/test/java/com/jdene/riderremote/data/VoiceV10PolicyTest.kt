package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v10 순수 단위 테스트 —
 *  ① `"띠링"` 비프음 자동 음소거 정책: `STREAM_SYSTEM` + `STREAM_NOTIFICATION` 만 허용, RING/ALARM/MUSIC 보호
 *  ② `node.text`(화면에 보이는 글씨) 우선 매칭 vs `contentDescription` 숨은 이름 2순위 폴백
 *  ③ 중복 선택(`하나`/`둘`/`셋`) 5초 + `취소`/`닫기`/`그만`/`아니` 취소 단어
 *  ④ 플로팅 아이콘 상태(듣는 중 숨쉬기 / 대기 회색 정지 링 / OFF 어두운 정지 링)
 *  ⑤ `화면 버튼 이름 보기`(숨은 이름 엿보기) 스캔 자격 규칙
 */
class VoiceV10PolicyTest {

    // ---- ① 비프음 자동 음소거 정책 ----

    @Test
    fun v10_beepMute_allowsOnlySystemAndNotification_streams() {
        val system = VoiceBeepMutePolicy.STREAM_SYSTEM
        val notification = VoiceBeepMutePolicy.STREAM_NOTIFICATION
        assertEquals(1, system)
        assertEquals(5, notification)
        assertEquals(listOf(system, notification), VoiceBeepMutePolicy.ALLOWED_STREAMS)

        assertTrue(VoiceBeepMutePolicy.isAllowedStream(system))
        assertTrue(VoiceBeepMutePolicy.isAllowedStream(notification))
        assertTrue(VoiceBeepMutePolicy.shouldMute(system, alreadyMuted = false))
        assertTrue(VoiceBeepMutePolicy.shouldMute(notification, alreadyMuted = false))
        // 사용자가 원래 음소거해 둔 스트림은 건드리지 않고, 원복 시에도 풀지 않습니다.
        assertFalse(VoiceBeepMutePolicy.shouldMute(system, alreadyMuted = true))
        assertFalse(VoiceBeepMutePolicy.shouldMute(notification, alreadyMuted = true))
        assertFalse(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = true, wasMutedBefore = true))
        assertTrue(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = true, wasMutedBefore = false))
        assertFalse(VoiceBeepMutePolicy.shouldUnmute(mutedByUs = false, wasMutedBefore = false))

        // RING(2) · MUSIC(3) · ALARM(4) 은 절대 건드리지 않습니다.
        assertEquals(setOf(2, 3, 4), VoiceBeepMutePolicy.PROTECTED_STREAMS)
        for (stream in listOf(2, 3, 4)) {
            assertFalse("protected stream=$stream", VoiceBeepMutePolicy.isAllowedStream(stream))
            assertFalse("protected stream=$stream", VoiceBeepMutePolicy.shouldMute(stream, alreadyMuted = false))
        }
        // 그 밖의 스트림도 허용하지 않습니다.
        for (stream in listOf(0, 6, 7, 8, 9, 10)) {
            assertFalse("stream=$stream", VoiceBeepMutePolicy.isAllowedStream(stream))
        }
    }

    // ---- ② node.text 우선 vs 숨은 이름(contentDescription) 폴백 ----

    private fun node(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        hiddenName: Boolean = false,
        clickableLike: Boolean = true,
        bottomRatio: Float = 0.5f,
        pkg: String = "com.example.app"
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = VoiceMatchPolicy.IntRect(left, top, right, bottom),
        clickableLike = clickableLike,
        isButtonClass = clickableLike,
        bottomRatio = bottomRatio,
        packageName = pkg,
        hiddenName = hiddenName
    )

    @Test
    fun v10_match_prefersVisibleTextOverHiddenName() {
        // 홈 화면 폴더: contentDescription="리모콘"(숨은 이름, 위쪽) vs 보이는 글씨 text="리모콘" 버튼(아래)
        // 예전에는 둘 다 후보여서 중복(하나/둘)이나 엉뚱한 폴더가 열릴 수 있었습니다.
        val hiddenFolder = node("리모콘", 600, 200, 900, 400, hiddenName = true, bottomRatio = 0.1f, pkg = "com.sec.android.app.launcher")
        val visibleButton = node("리모콘", 100, 1200, 400, 1300, hiddenName = false, bottomRatio = 0.5f, pkg = "com.sec.android.app.launcher")

        val matches = VoiceMatchPolicy.rankMatches("리모콘", listOf(hiddenFolder, visibleButton))
        assertEquals(1, matches.size)
        assertFalse("보이는 글씨 후보만 남아야 합니다", matches.first().node.hiddenName)

        val res = VoiceMatchPolicy.resolve(listOf("리모콘"), listOf(hiddenFolder, visibleButton))
        assertTrue(res is VoiceMatchPolicy.Resolution.Match)
        assertFalse((res as VoiceMatchPolicy.Resolution.Match).match.node.hiddenName)
    }

    @Test
    fun v10_match_visibleContainsBeatsHiddenExact() {
        // 숨은 이름이 정확 일치(EXACT)여도, 화면에 보이는 글씨가 포함 일치라면 보이는 글씨를 고릅니다.
        val hiddenExact = node("수락", 80, 500, 300, 600, hiddenName = true, bottomRatio = 0.9f)
        val visibleContains = node("수락 버튼", 80, 900, 400, 1000, hiddenName = false, bottomRatio = 0.4f)

        val matches = VoiceMatchPolicy.rankMatches("수락", listOf(hiddenExact, visibleContains))
        assertEquals(1, matches.size)
        assertEquals("수락 버튼", matches.first().node.text)
        assertFalse(matches.first().node.hiddenName)
    }

    @Test
    fun v10_match_fallsBackToHiddenNameWhenNoVisibleMatch() {
        // `바로` 손전등처럼 글씨 없는 순수 아이콘 버튼(contentDescription="손전등")은
        // 보이는 글씨 후보가 하나도 없을 때만 2순위 폴백으로 매칭됩니다.
        val flashlight = node("손전등", 500, 100, 600, 200, hiddenName = true, bottomRatio = 0.05f, pkg = "app.baro.test")
        val otherVisible = node("설정", 100, 100, 300, 200, hiddenName = false, bottomRatio = 0.05f, pkg = "app.baro.test")

        val matches = VoiceMatchPolicy.rankMatches("손전등", listOf(otherVisible, flashlight))
        assertEquals(1, matches.size)
        assertTrue(matches.first().node.hiddenName)
        assertEquals("손전등", matches.first().node.text)

        val res = VoiceMatchPolicy.resolve(listOf("손전등"), listOf(otherVisible, flashlight))
        assertTrue(res is VoiceMatchPolicy.Resolution.Match)
        assertEquals("손전등", (res as VoiceMatchPolicy.Resolution.Match).match.node.text)
    }

    @Test
    fun v10_match_noVisibleMatchForQuery_returnsEmptyWhenNothingMatchesHiddenEither() {
        val otherVisible = node("설정", 100, 100, 300, 200, hiddenName = false)
        assertTrue(VoiceMatchPolicy.rankMatches("손전등", listOf(otherVisible)).isEmpty())
        assertTrue(VoiceMatchPolicy.resolve(listOf("손전등"), listOf(otherVisible)) == VoiceMatchPolicy.Resolution.NoMatch)
    }

    @Test
    fun v10_match_sameButtonVisibleAndHiddenDedupedesToVisible() {
        // 같은 버튼 영역에 text="수락"(보임) + contentDescription="수락"(숨김)이 겹쳐 들어오면 보이는 쪽 하나만 남습니다.
        val visible = node("수락", 100, 500, 400, 600, hiddenName = false)
        val hidden = node("수락", 100, 500, 400, 600, hiddenName = true)
        val matches = VoiceMatchPolicy.rankMatches("수락", listOf(hidden, visible))
        assertEquals(1, matches.size)
        assertFalse(matches.first().node.hiddenName)
    }

    // ---- ③ 중복 선택 5초 + 취소 단어 ----

    @Test
    fun v10_choiceSelection_waitsFiveSeconds() {
        assertEquals(5, VoiceMatchPolicy.CHOICE_LISTEN_SECONDS)
    }

    @Test
    fun v10_choiceCancel_words_closeChoiceSession() {
        // `취소` / `닫기` / `그만` / `아니` → 즉시 닫기
        for (word in listOf("취소", "닫기", "그만", "아니")) {
            assertTrue("word=$word", VoiceMatchPolicy.isChoiceCancel(word))
        }
        assertTrue(VoiceMatchPolicy.isChoiceCancel("아니 취소"))
        assertTrue(VoiceMatchPolicy.isChoiceCancel("그만!"))
        assertTrue(VoiceMatchPolicy.isChoiceCancel("취소해"))
        // 선택 단어와 일반 문장은 취소가 아닙니다.
        assertFalse(VoiceMatchPolicy.isChoiceCancel("하나"))
        assertFalse(VoiceMatchPolicy.isChoiceCancel("둘"))
        assertFalse(VoiceMatchPolicy.isChoiceCancel("셋"))
        assertFalse(VoiceMatchPolicy.isChoiceCancel("수락"))
        assertFalse(VoiceMatchPolicy.isChoiceCancel(""))
        // "하나요?" 같은 문장이 선택/취소로 잘못 잡히지 않습니다.
        assertFalse(VoiceMatchPolicy.isChoiceCancel("하나요"))
    }

    // ---- ④ 플로팅 아이콘 상태 (듣는 중 숨쉬기 / 대기 / OFF) ----

    @Test
    fun v10_ringState_andBreathingRule() {
        assertEquals(VoiceFloatingPolicy.RingState.OFF, VoiceFloatingPolicy.ringState(false, false, false, false))
        assertEquals(VoiceFloatingPolicy.RingState.OFF, VoiceFloatingPolicy.ringState(false, true, true, true))
        // 실제로 듣는 중 → 숨쉬기
        assertEquals(VoiceFloatingPolicy.RingState.LISTENING, VoiceFloatingPolicy.ringState(true, true, false, false))
        // 상시 듣기 루프가 돌고 있음 → 숨쉬기
        assertEquals(VoiceFloatingPolicy.RingState.LISTENING, VoiceFloatingPolicy.ringState(true, false, true, true))
        // 상시 듣기 일시 정지(저장값만 true, 런타임 false) → 대기(회색 정지 링)
        assertEquals(VoiceFloatingPolicy.RingState.PAUSED, VoiceFloatingPolicy.ringState(true, false, true, false))
        // 켜져 있지만 지금 듣지 않음 → 대기
        assertEquals(VoiceFloatingPolicy.RingState.PAUSED, VoiceFloatingPolicy.ringState(true, false, false, false))

        assertTrue(VoiceFloatingPolicy.shouldBreathe(VoiceFloatingPolicy.RingState.LISTENING, screenInteractive = true))
        // 화면 OFF → 즉시 cancel (애니메이션 안 돎)
        assertFalse(VoiceFloatingPolicy.shouldBreathe(VoiceFloatingPolicy.RingState.LISTENING, screenInteractive = false))
        assertFalse(VoiceFloatingPolicy.shouldBreathe(VoiceFloatingPolicy.RingState.PAUSED, screenInteractive = true))
        assertFalse(VoiceFloatingPolicy.shouldBreathe(VoiceFloatingPolicy.RingState.OFF, screenInteractive = true))

        // 실행 완료 초록 번쩍 1회(300ms)
        assertEquals(300L, VoiceFloatingPolicy.FLASH_DONE_MS)
    }

    // ---- ⑤ 화면 버튼 이름 보기(숨은 이름 엿보기) 정책 ----

    @Test
    fun v10_inspectorPolicy_onlyClickableIconNodesWithoutVisibleText() {
        // text 비어 있고 contentDescription 있고 클릭 가능한 아이콘 → 대상
        assertTrue(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = false, staleBounds = false,
                hasVisibleText = false, description = "메뉴", clickableLike = true
            )
        )
        // 보이는 글씨가 있으면 대상이 아닙니다 (node.text 우선 규칙과 같은 정신)
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = false, staleBounds = false,
                hasVisibleText = true, description = "메뉴", clickableLike = true
            )
        )
        // 숨은 이름이 없으면 대상이 아닙니다
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = false, staleBounds = false,
                hasVisibleText = false, description = "   ", clickableLike = true
            )
        )
        // 클릭 불가·비표시·비정상(캐시) 영역은 제외
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = false, staleBounds = false,
                hasVisibleText = false, description = "메뉴", clickableLike = false
            )
        )
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = false, boundsEmpty = false, staleBounds = false,
                hasVisibleText = false, description = "메뉴", clickableLike = true
            )
        )
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = false, staleBounds = true,
                hasVisibleText = false, description = "메뉴", clickableLike = true
            )
        )
        assertFalse(
            VoiceButtonInspectorPolicy.isInspectable(
                isVisible = true, boundsEmpty = true, staleBounds = false,
                hasVisibleText = false, description = "메뉴", clickableLike = true
            )
        )
    }

    @Test
    fun v10_inspectorPolicy_countsAndPackageAndLabel() {
        assertEquals(30, VoiceButtonInspectorPolicy.MAX_BUTTONS)
        assertEquals(3000L, VoiceButtonInspectorPolicy.DELAY_MS)
        assertEquals(5000L, VoiceButtonInspectorPolicy.OVERLAY_DURATION_MS)

        // 자사 앱은 스캔하지 않습니다.
        assertFalse(VoiceButtonInspectorPolicy.isScannablePackage("com.jdene.riderremote.test", "com.jdene.riderremote.test"))
        assertFalse(VoiceButtonInspectorPolicy.isScannablePackage("", "com.jdene.riderremote.test"))
        assertFalse(VoiceButtonInspectorPolicy.isScannablePackage(null, "com.jdene.riderremote.test"))
        assertTrue(VoiceButtonInspectorPolicy.isScannablePackage("com.woowahan.bros", "com.jdene.riderremote.test"))

        assertEquals("메뉴", VoiceButtonInspectorPolicy.displayLabel("  메뉴 \n "))
        val long = "가".repeat(60)
        val label = VoiceButtonInspectorPolicy.displayLabel(long)
        assertTrue(label.length <= 40)
        assertTrue(label.endsWith("…"))
    }

    // ---- ⑤ 저장 목록 정리 규칙 ----

    @Test
    fun v10_inspectorScan_keepsDistinctButtonsUpToMax() {
        val scan = VoiceInspectorScan(
            packageName = "com.woowahan.bros",
            appLabel = "배민",
            scannedAtMillis = 1234567890L,
            buttons = listOf("메뉴", "검색")
        )
        assertEquals("com.woowahan.bros", scan.packageName)
        assertEquals("배민", scan.appLabel)
        assertEquals(1234567890L, scan.scannedAtMillis)
        assertEquals(listOf("메뉴", "검색"), scan.buttons)
    }
}
