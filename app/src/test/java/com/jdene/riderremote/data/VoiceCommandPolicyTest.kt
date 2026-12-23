package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 2차 — 내장 방향·시스템 명령, 사용자 커스텀 좌표 명령(우선순위·공백/대소문자·오인식 방지),
 * 천분율 좌표 변환, 상시 듣기 backoff 규칙의 순수 단위 테스트.
 */
class VoiceCommandPolicyTest {

    private fun rect(l: Int, t: Int, r: Int, b: Int) = VoiceMatchPolicy.IntRect(l, t, r, b)

    private fun node(
        text: String,
        bounds: VoiceMatchPolicy.IntRect = rect(100, 100, 400, 200),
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

    private fun cmd(
        phrase: String,
        kind: VoiceCommandKind = VoiceCommandKind.TAP,
        start: ScreenPoint = ScreenPoint(500f, 500f),
        end: ScreenPoint = ScreenPoint(500f, 280f),
        enabled: Boolean = true
    ) = VoiceCustomCommand(
        id = phrase,
        phrase = phrase,
        kind = kind,
        start = start,
        end = end,
        enabled = enabled
    )

    // ---- 내장 방향 명령 별칭 ----

    @Test
    fun builtin_upAliasesMatchExactly() {
        val upAliases = listOf("위로", "위", "올려", "올리기", "위로 올려", "스크롤 업")
        for (phrase in upAliases) {
            assertEquals("alias=$phrase", VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor(phrase))
        }
        // 공백·문장부호·대소문자는 정규화 후 일치
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("  스크롤   업! "))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("위로올려"))
    }

    @Test
    fun builtin_downLeftRightBackAliases() {
        for (phrase in listOf("아래로", "아래", "내려", "내리기", "아래로 내려", "스크롤 다운")) {
            assertEquals("alias=$phrase", VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN, VoiceMatchPolicy.builtinFor(phrase))
        }
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, VoiceMatchPolicy.builtinFor("왼쪽"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, VoiceMatchPolicy.builtinFor("왼쪽으로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, VoiceMatchPolicy.builtinFor("오른쪽"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, VoiceMatchPolicy.builtinFor("오른쪽으로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.BACK, VoiceMatchPolicy.builtinFor("뒤로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.BACK, VoiceMatchPolicy.builtinFor("뒤로가기"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.BACK, VoiceMatchPolicy.builtinFor(" 뒤로 가기 "))
    }

    @Test
    fun builtin_doesNotMatchLongerOrUnrelatedUtterances() {
        // 내장 명령은 정확 토큰 일치만 — 문장 속 단어나 비슷한 소리는 내장 명령으로 잡지 않습니다.
        val notBuiltin = listOf(
            "위로 가는 길", "올려다봐", "내려놓을게", "뒤로 걸어", "왼쪽에 있어",
            "수락", "거절", "확인", "", "  "
        )
        for (phrase in notBuiltin) {
            assertNull("must not be builtin: $phrase", VoiceMatchPolicy.builtinFor(phrase))
        }
    }

    // ---- 내장 스와이프 좌표 (72% ↔ 28%) ----

    @Test
    fun builtinSwipePoints_scrollUpIsFingerDownToUp() {
        // 정보 올리기: 아래 내용을 위로 올려 보기 = 손가락 아래(72%) → 위(28%)
        val points = VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, 1080f, 2400f)
        assertNotNull(points)
        val (start, end) = points!!
        assertEquals(540f, start.x, 0.01f)
        assertEquals(1728f, start.y, 0.01f)
        assertEquals(540f, end.x, 0.01f)
        assertEquals(672f, end.y, 0.01f)
        assertTrue("finger moves upward", end.y < start.y)
    }

    @Test
    fun builtinSwipePoints_scrollDownIsFingerUpToDown() {
        val (start, end) = VoiceMatchPolicy.builtinSwipePoints(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN, 1080f, 2400f
        )!!
        assertEquals(540f, start.x, 0.01f)
        assertEquals(672f, start.y, 0.01f)
        assertEquals(540f, end.x, 0.01f)
        assertEquals(1728f, end.y, 0.01f)
        assertTrue("finger moves downward", end.y > start.y)
    }

    @Test
    fun builtinSwipePoints_sidewaysAndBack() {
        val left = VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, 1000f, 2000f)!!
        assertEquals(720f, left.first.x, 0.01f)
        assertEquals(1000f, left.first.y, 0.01f)
        assertEquals(280f, left.second.x, 0.01f)
        assertEquals(1000f, left.second.y, 0.01f)

        val right = VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, 1000f, 2000f)!!
        assertEquals(280f, right.first.x, 0.01f)
        assertEquals(720f, right.second.x, 0.01f)

        assertNull(VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.BACK, 1000f, 2000f))
        assertNull(VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, 0f, 0f))
    }

    // ---- 사용자 커스텀 명령 매칭 ----

    @Test
    fun customCommand_matchesIgnoringSpacesPunctuationAndCase() {
        val commands = listOf(
            cmd("정보 올려"),
            cmd("Open Menu"),
            cmd("닫기")
        )
        assertEquals("정보 올려", VoiceMatchPolicy.matchCustomCommand("정보올려", commands)?.phrase)
        assertEquals("정보 올려", VoiceMatchPolicy.matchCustomCommand("  정보  올려! ", commands)?.phrase)
        assertEquals("Open Menu", VoiceMatchPolicy.matchCustomCommand("open menu", commands)?.phrase)
        assertEquals("Open Menu", VoiceMatchPolicy.matchCustomCommand("OPEN  MENU", commands)?.phrase)
        assertEquals("닫기", VoiceMatchPolicy.matchCustomCommand("닫기", commands)?.phrase)
    }

    @Test
    fun customCommand_rejectsPartialOrSuperstringMisrecognition() {
        val commands = listOf(cmd("닫기"), cmd("정보 올려"))
        // 부분 문자열·문장 속 단어는 커스텀 명령이 아닙니다(오인식 방지).
        assertNull(VoiceMatchPolicy.matchCustomCommand("닫기요", commands))
        assertNull(VoiceMatchPolicy.matchCustomCommand("문 닫기", commands))
        assertNull(VoiceMatchPolicy.matchCustomCommand("정보", commands))
        assertNull(VoiceMatchPolicy.matchCustomCommand("정보 올려줘", commands))
        assertNull(VoiceMatchPolicy.matchCustomCommand("", commands))
    }

    @Test
    fun customCommand_disabledOrBlankPhraseIsIgnored() {
        val commands = listOf(
            cmd("닫기", enabled = false),
            cmd("   ", enabled = true),
            cmd("확인")
        )
        assertNull(VoiceMatchPolicy.matchCustomCommand("닫기", commands))
        assertNull(VoiceMatchPolicy.matchCustomCommand("   ", commands))
        assertEquals("확인", VoiceMatchPolicy.matchCustomCommand("확인", commands)?.phrase)
    }

    // ---- 우선순위: 커스텀 > 내장(정확 토큰) > 화면 클릭 버튼 예외 > 화면 글자 동적 매칭 ----

    @Test
    fun fixed_customBeatsBuiltinEvenForSameWord() {
        // 커스텀 명령의 호출 단어가 내장 명령과 같아도(예: "위로") 커스텀 명령이 우선합니다.
        val commands = listOf(cmd("위로", VoiceCommandKind.SWIPE))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), commands, emptyList())
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Custom)
        assertEquals("위로", (fixed as VoiceMatchPolicy.FixedCommand.Custom).command.phrase)
    }

    @Test
    fun fixed_customBeatsDynamicScreenText() {
        val commands = listOf(cmd("수락"))
        val nodes = listOf(node("수락", clickableLike = true, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("수락"), commands, nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Custom)
    }

    @Test
    fun fixed_builtinWhenNoExactClickableButtonOnScreen() {
        val nodes = listOf(node("수락", clickableLike = true, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            (fixed as VoiceMatchPolicy.FixedCommand.Builtin).action
        )
    }

    @Test
    fun fixed_builtinStillAppliesWhenOnlyNonClickableTextMatches() {
        // 화면에 "위로" 라는 글자(제목·안내)가 있어도 클릭 가능한 버튼이 아니면 내장 스크롤이 동작합니다.
        val nodes = listOf(node("위로", clickableLike = false, isButtonClass = false))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
    }

    @Test
    fun fixed_builtinStillAppliesWhenOnlyContainsButtonMatches() {
        // "위로 스크롤" 처럼 포함 일치하는 버튼은 "정확히 일치하는 클릭 버튼"이 아니므로 내장 명령이 우선합니다.
        val nodes = listOf(node("위로 스크롤", clickableLike = true, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
    }

    @Test
    fun fixed_exactClickableButtonBeatsBuiltin() {
        // 화면에 글자가 정확히 같은 클릭 버튼("위로")이 있으면 그 버튼을 누릅니다.
        val nodes = listOf(
            node("수락", rect(80, 500, 400, 600), clickableLike = true, isButtonClass = true),
            node("위로", rect(600, 500, 900, 600), clickableLike = true, isButtonClass = true)
        )
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.ScreenButton)
        val resolution = (fixed as VoiceMatchPolicy.FixedCommand.ScreenButton).resolution
        assertTrue(resolution is VoiceMatchPolicy.Resolution.Match)
        assertEquals("위로", (resolution as VoiceMatchPolicy.Resolution.Match).match.node.text)
        assertFalse(resolution.forceSwipe)
    }

    @Test
    fun fixed_exactClickableButtonByButtonClassOnlyAlsoCounts() {
        // Button 클래스만 있고 clickableLike 가 false 여도 버튼으로 봅니다.
        val nodes = listOf(node("뒤로", clickableLike = false, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("뒤로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.ScreenButton)
    }

    @Test
    fun fixed_multipleExactClickableButtonsBecomeDuplicateChoice() {
        val nodes = listOf(
            node("위로", rect(80, 300, 400, 400), clickableLike = true, isButtonClass = true, bottomRatio = 0.15f),
            node("위로", rect(80, 1200, 400, 1300), clickableLike = true, isButtonClass = true, bottomRatio = 0.52f)
        )
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.ScreenButton)
        val resolution = (fixed as VoiceMatchPolicy.FixedCommand.ScreenButton).resolution
        assertTrue(resolution is VoiceMatchPolicy.Resolution.Duplicate)
        assertEquals(2, (resolution as VoiceMatchPolicy.Resolution.Duplicate).choices.size)
    }

    @Test
    fun fixed_nullFallsThroughToDynamicTextMatching() {
        val nodes = listOf(node("수락", clickableLike = true, isButtonClass = true))
        assertNull(VoiceMatchPolicy.resolveFixedCommand(listOf("수락"), emptyList(), nodes))
        assertNull(VoiceMatchPolicy.resolveFixedCommand(emptyList(), listOf(cmd("닫기")), nodes))
        assertNull(VoiceMatchPolicy.resolveFixedCommand(listOf("   "), emptyList(), nodes))
    }

    @Test
    fun fixed_candidateFallbackFindsCustomOrBuiltinInLaterCandidate() {
        val commands = listOf(cmd("정보 올려"))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("정보올려줘", "정보 올려"), commands, emptyList()
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Custom)

        val builtin = VoiceMatchPolicy.resolveFixedCommand(
            listOf("뭐라고", "아래로"), emptyList(), emptyList()
        )
        assertTrue(builtin is VoiceMatchPolicy.FixedCommand.Builtin)
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            (builtin as VoiceMatchPolicy.FixedCommand.Builtin).action
        )
    }

    @Test
    fun fixed_builtinWinsOverLaterDynamicCandidate() {
        // 우선순위: 내장 명령 > 화면 글자 동적 매칭 — 후보 목록 어디에 있든 내장 명령이 먼저 잡힙니다.
        val nodes = listOf(node("수락", clickableLike = true, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("수락", "왼쪽"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            (fixed as VoiceMatchPolicy.FixedCommand.Builtin).action
        )
    }

    // ---- 천분율 좌표 변환 ----

    @Test
    fun perMilleToPx_scalesToScreenAndClamps() {
        val p = ScreenPoint(500f, 720f).perMilleToPx(1080f, 2400f)
        assertEquals(540f, p.x, 0.01f)
        assertEquals(1728f, p.y, 0.01f)

        val edge = ScreenPoint(1000f, 1000f).perMilleToPx(1080f, 2400f)
        assertEquals(1079f, edge.x, 0.01f)
        assertEquals(2399f, edge.y, 0.01f)

        val zero = ScreenPoint(0f, 0f).perMilleToPx(1080f, 2400f)
        assertEquals(0f, zero.x, 0.01f)
        assertEquals(0f, zero.y, 0.01f)

        val invalid = ScreenPoint(500f, 500f).perMilleToPx(0f, 0f)
        assertEquals(0f, invalid.x, 0.01f)
    }

    @Test
    fun pxToPerMille_roundTripsAndClamps() {
        val n = ScreenPoint(540f, 1728f).pxToPerMille(1080f, 2400f)
        assertEquals(500f, n.x, 0.01f)
        assertEquals(720f, n.y, 0.01f)

        val out = ScreenPoint(-50f, 99999f).pxToPerMille(1080f, 2400f)
        assertEquals(0f, out.x, 0.01f)
        assertEquals(1000f, out.y, 0.01f)

        assertEquals(0f, clampPerMille(Float.NaN), 0.01f)
        assertEquals(1000f, clampPerMille(1500f), 0.01f)
    }

    // ---- 상시 듣기 backoff 규칙 ----

    @Test
    fun alwaysRestartDelay_baseAndBackoffCap() {
        assertEquals(VoiceAlwaysPolicy.RESTART_DELAY_MS, VoiceAlwaysPolicy.restartDelayMs(0))
        assertEquals(VoiceAlwaysPolicy.RESTART_DELAY_MS, VoiceAlwaysPolicy.restartDelayMs(-3))
        // 1.2.14 v8: 기본 1200ms, 연속 오류면 1600 → 2000 → 2400(상한) 로 늘어납니다.
        assertEquals(1600L, VoiceAlwaysPolicy.restartDelayMs(1))
        assertEquals(2000L, VoiceAlwaysPolicy.restartDelayMs(2))
        assertEquals(VoiceAlwaysPolicy.MAX_BACKOFF_MS, VoiceAlwaysPolicy.restartDelayMs(3))
        assertEquals(VoiceAlwaysPolicy.MAX_BACKOFF_MS, VoiceAlwaysPolicy.restartDelayMs(99))
        // 자동 재시작이 너무 잦아 "띠링" 비프음·배터리 소모가 커지지 않게 1200~1800ms 수준을 유지합니다.
        assertTrue(VoiceAlwaysPolicy.RESTART_DELAY_MS in 1200L..1800L)
        assertEquals(1200L, VoiceAlwaysPolicy.RESTART_DELAY_MS)
    }

    @Test
    fun alwaysErrorCount_isCappedAndClassifiesSilenceAsNormal() {
        assertEquals(1, VoiceAlwaysPolicy.nextErrorCount(0))
        assertEquals(2, VoiceAlwaysPolicy.nextErrorCount(1))
        assertEquals(VoiceAlwaysPolicy.MAX_ERROR_COUNT, VoiceAlwaysPolicy.nextErrorCount(99))
        assertEquals(VoiceAlwaysPolicy.MAX_ERROR_COUNT, VoiceAlwaysPolicy.nextErrorCount(VoiceAlwaysPolicy.MAX_ERROR_COUNT))

        // 무음 시간 초과(6)·일치 없음(7)은 말하지 않았을 때 나오는 정상 종료 → 반복 오류로 세지 않습니다.
        assertFalse(VoiceAlwaysPolicy.countsAsError(VoiceAlwaysPolicy.SPEECH_TIMEOUT_CODE))
        assertFalse(VoiceAlwaysPolicy.countsAsError(VoiceAlwaysPolicy.NO_MATCH_CODE))
        assertTrue(VoiceAlwaysPolicy.countsAsError(2))
        assertTrue(VoiceAlwaysPolicy.countsAsError(8))
    }

    @Test
    fun alwaysTemplateCommands_useSwipeDefaultsAndTapDefaults() {
        val tap = VoiceCustomCommand.newTemplate(VoiceCommandKind.TAP)
        assertEquals(ScreenPoint(500f, 500f), tap.start)
        assertEquals(ScreenPoint(500f, 500f), tap.end)

        val swipe = VoiceCustomCommand.newTemplate(VoiceCommandKind.SWIPE)
        assertEquals(ScreenPoint(500f, 720f), swipe.start)
        assertEquals(ScreenPoint(500f, 280f), swipe.end)
    }

    // ---- 1.2.14 v6 차단 3: 중간 인식값(!isFinal)은 내장 방향·뒤로·커스텀 좌표 명령을 실행하지 않음 ----

    @Test
    fun v6_intermediateResult_blocksCustomAndBuiltinCommands() {
        val commands = listOf(cmd("정보 올려", VoiceCommandKind.SWIPE))
        val custom = VoiceMatchPolicy.resolveFixedCommand(listOf("정보 올려"), commands, emptyList())
        assertTrue(custom is VoiceMatchPolicy.FixedCommand.Custom)
        assertFalse(
            "isFinal=false 중간 결과에서는 커스텀 좌표 명령을 실행하지 않음",
            VoiceMatchPolicy.canExecuteFixedCommand(custom as VoiceMatchPolicy.FixedCommand.Custom, false)
        )
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(custom, true))

        for (phrase in listOf("위로", "아래로", "왼쪽", "오른쪽", "뒤로", "뒤로가기")) {
            val builtin = VoiceMatchPolicy.resolveFixedCommand(listOf(phrase), emptyList(), emptyList())
            assertTrue("phrase=$phrase", builtin is VoiceMatchPolicy.FixedCommand.Builtin)
            assertFalse(
                "isFinal=false 중간 결과에서는 내장 명령($phrase)을 실행하지 않음",
                VoiceMatchPolicy.canExecuteFixedCommand(builtin!!, false)
            )
            assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(builtin, true))
        }
    }

    @Test
    fun v7_screenButtonBlockedOnIntermediateResult() {
        // 1.2.14 v7: 같은 글자의 화면 버튼(ScreenButton) 분기도 최종 결과(isFinal)일 때만 실행합니다.
        val nodes = listOf(node("위로", clickableLike = true, isButtonClass = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), nodes)
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.ScreenButton)
        assertTrue(VoiceMatchPolicy.requiresFinalResult(fixed!!))
        assertFalse(
            "isFinal=false 중간 결과에서는 화면 버튼(ScreenButton) 분기를 실행하지 않음",
            VoiceMatchPolicy.canExecuteFixedCommand(fixed, false)
        )
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(fixed, true))

        // 중복 선택(하나/둘/셋)으로 넘어가는 ScreenButton 도 마찬가지로 최종 결과에서만 실행합니다.
        val dupNodes = listOf(
            node("위로", rect(80, 500, 500, 620), clickableLike = true, isButtonClass = true),
            node("위로", rect(560, 900, 980, 1020), clickableLike = true, isButtonClass = true)
        )
        val dup = VoiceMatchPolicy.resolveFixedCommand(listOf("위로"), emptyList(), dupNodes)
        assertTrue(dup is VoiceMatchPolicy.FixedCommand.ScreenButton)
        val dupFixed = dup as VoiceMatchPolicy.FixedCommand.ScreenButton
        assertTrue(dupFixed.resolution is VoiceMatchPolicy.Resolution.Duplicate)
        assertFalse(VoiceMatchPolicy.canExecuteFixedCommand(dupFixed, false))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(dupFixed, true))
    }

    // ---- 1.2.14 v6 차단 3: 커스텀 좌표 화면 방향/크기 검증 ----

    @Test
    fun v6_customScreenCheck_allowsSameScreen() {
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.OK,
            VoiceMatchPolicy.checkCustomCommandScreen(1080, 2400, 1080f, 2400f)
        )
        // 25% 허용 범위 안의 작은 크기 변화는 그대로 허용
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.OK,
            VoiceMatchPolicy.checkCustomCommandScreen(1080, 2400, 1100f, 2350f)
        )
        assertTrue(VoiceMatchPolicy.isCustomScreenCheckAllowed(VoiceMatchPolicy.CustomScreenCheck.OK))
    }

    @Test
    fun v7_legacyZeroScreenSizeRejectedWithResaveNotice() {
        // 1.2.14 v7: 저장 당시 화면 크기(0×0)를 기록하지 않은 예전 좌표는 자동 실행하지 않고 거부합니다.
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.LEGACY_UNSPECIFIED,
            VoiceMatchPolicy.checkCustomCommandScreen(0, 0, 1080f, 2400f)
        )
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.LEGACY_UNSPECIFIED,
            VoiceMatchPolicy.checkCustomCommandScreen(0, 2400, 1080f, 2400f)
        )
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.LEGACY_UNSPECIFIED,
            VoiceMatchPolicy.checkCustomCommandScreen(1080, 0, 1080f, 2400f)
        )
        assertFalse(
            "저장 당시 화면 크기 정보가 없는 구좌표(0×0)는 실행을 거부해야 함",
            VoiceMatchPolicy.isCustomScreenCheckAllowed(VoiceMatchPolicy.CustomScreenCheck.LEGACY_UNSPECIFIED)
        )
        // 지금 화면 크기를 알 수 없을 때(0)도 실행하지 않습니다.
        assertEquals(
            VoiceMatchPolicy.CustomScreenCheck.CURRENT_SIZE_UNKNOWN,
            VoiceMatchPolicy.checkCustomCommandScreen(1080, 2400, 0f, 0f)
        )
        assertFalse(
            VoiceMatchPolicy.isCustomScreenCheckAllowed(VoiceMatchPolicy.CustomScreenCheck.CURRENT_SIZE_UNKNOWN)
        )
    }

    @Test
    fun v7_overlayWindowType_doesNotClassifyAndroidPackageAsOverlay() {
        // 1.2.14 v7: TYPE_SYSTEM(3) 이면서 android 패키지(시스템 권한 다이얼로그)는 일반 앱 창(overlay=false)
        assertFalse(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_SYSTEM, "android"))
        // SystemUI(상태바·내비게이션바)도 오버레이가 아닙니다.
        assertFalse(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_SYSTEM, "com.android.systemui"))
        assertFalse(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_SYSTEM, "com.android.systemui.volume"))
        // 제3자 앱의 TYPE_SYSTEM 창(플로팅 버튼 등)은 오버레이입니다.
        assertTrue(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_SYSTEM, "app.baro.test"))
        assertTrue(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_SYSTEM, "com.jdene.riderremote"))
        // 타입 자체가 오버레이(접근성 오버레이 4 · 앱 오버레이 2038)인 경우는 패키지와 무관하게 오버레이입니다.
        assertTrue(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_ACCESSIBILITY_OVERLAY, "android"))
        assertTrue(VoiceMatchPolicy.isOverlayWindowType(VoiceMatchPolicy.WINDOW_TYPE_APPLICATION_OVERLAY, "com.android.systemui"))
        // 일반 앱 창(TYPE_APPLICATION=1)은 오버레이가 아닙니다.
        assertFalse(VoiceMatchPolicy.isOverlayWindowType(1, "com.baemin.rider"))
    }

    @Test
    fun v6_customScreenCheck_rejectsOrientationAndSizeMismatch() {
        // 세로(1080×2400)에 저장한 좌표를 가로 화면에서 실행하려 하면 거부
        val rotated = VoiceMatchPolicy.checkCustomCommandScreen(1080, 2400, 2400f, 1080f)
        assertEquals(VoiceMatchPolicy.CustomScreenCheck.ORIENTATION_CHANGED, rotated)
        assertFalse(VoiceMatchPolicy.isCustomScreenCheckAllowed(rotated))

        // 같은 방향이지만 크기가 25% 넘게 다르면 거부
        val resized = VoiceMatchPolicy.checkCustomCommandScreen(1080, 2400, 720f, 1600f)
        assertEquals(VoiceMatchPolicy.CustomScreenCheck.SIZE_CHANGED, resized)
        assertFalse(VoiceMatchPolicy.isCustomScreenCheckAllowed(resized))

        // 화면 크기를 기록한 커스텀 명령은 실행 전에 방향/크기 검증을 받습니다.
        val saved = VoiceCustomCommand(
            id = "1", phrase = "닫기", kind = VoiceCommandKind.TAP,
            start = ScreenPoint(500f, 500f), end = ScreenPoint(500f, 500f),
            screenWidth = 1080, screenHeight = 2400
        )
        val mismatch = VoiceMatchPolicy.checkCustomCommandScreen(
            saved.screenWidth, saved.screenHeight, 2400f, 1080f
        )
        assertFalse(VoiceMatchPolicy.isCustomScreenCheckAllowed(mismatch))
        assertTrue(
            VoiceMatchPolicy.isCustomScreenCheckAllowed(
                VoiceMatchPolicy.checkCustomCommandScreen(
                    saved.screenWidth, saved.screenHeight, 1080f, 2400f
                )
            )
        )
    }

    // ---- 1.2.14 v8: 내장 전역 명령 3종(홈으로 · 최근 앱 · 알림창) ----

    @Test
    fun v8_globalCommandAliases_homeRecentsNotifications() {
        for (p in listOf("홈", "홈으로", "홈화면", "홈 화면", "바탕화면", "home", "HOME", " 홈으로! ")) {
            assertEquals("alias=$p", VoiceMatchPolicy.VoiceBuiltin.HOME, VoiceMatchPolicy.builtinFor(p))
        }
        for (p in listOf("최근 앱", "최근앱", "멀티태스킹", "앱 전환", "recents", "Recents")) {
            assertEquals("alias=$p", VoiceMatchPolicy.VoiceBuiltin.RECENTS, VoiceMatchPolicy.builtinFor(p))
        }
        for (p in listOf("알림창", "알림 내려", "알림창 내려", "notifications", "Notifications")) {
            assertEquals("alias=$p", VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS, VoiceMatchPolicy.builtinFor(p))
        }
        // 전역 동작(HOME·RECENTS·NOTIFICATIONS)은 스와이프 좌표가 없습니다.
        assertNull(VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.HOME, 1080f, 2400f))
        assertNull(VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.RECENTS, 1080f, 2400f))
        assertNull(VoiceMatchPolicy.builtinSwipePoints(VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS, 1080f, 2400f))
        assertEquals(VoiceMatchPolicy.GlobalAction.HOME, VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.HOME))
        assertEquals(VoiceMatchPolicy.GlobalAction.RECENTS, VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.RECENTS))
        assertEquals(VoiceMatchPolicy.GlobalAction.NOTIFICATIONS, VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS))
        assertEquals(VoiceMatchPolicy.GlobalAction.BACK, VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.BACK))
        assertNull(VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP))
    }

    @Test
    fun v8_globalCommands_requireFinalResultAndKeepCustomPriority() {
        for ((phrase, action) in listOf(
            "홈으로" to VoiceMatchPolicy.VoiceBuiltin.HOME,
            "최근 앱" to VoiceMatchPolicy.VoiceBuiltin.RECENTS,
            "알림창" to VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS
        )) {
            val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf(phrase), emptyList(), emptyList())
            assertTrue("phrase=$phrase", fixed is VoiceMatchPolicy.FixedCommand.Builtin)
            fixed as VoiceMatchPolicy.FixedCommand.Builtin
            assertEquals("phrase=$phrase", action, fixed.action)
            assertTrue(VoiceMatchPolicy.requiresFinalResult(fixed))
            // 뒤로가기와 동일: 중간 인식 결과(isFinal=false)에서는 실행하지 않습니다.
            assertFalse("phrase=$phrase", VoiceMatchPolicy.canExecuteFixedCommand(fixed, false))
            assertTrue("phrase=$phrase", VoiceMatchPolicy.canExecuteFixedCommand(fixed, true))
        }
        // 사용자 커스텀 명령이 내장 명령보다 먼저 적용되는 우선순위 유지
        val custom = cmd("홈으로")
        val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf("홈으로"), listOf(custom), emptyList())
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Custom)
        assertFalse(VoiceMatchPolicy.canExecuteFixedCommand(fixed!!, false))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(fixed, true))
        // 화면에 같은 글자의 클릭 버튼이 있으면 뒤로가기와 동일하게 그 버튼이 우선
        val nodes = listOf(node("홈", clickableLike = true, isButtonClass = true))
        val onScreen = VoiceMatchPolicy.resolveFixedCommand(listOf("홈"), emptyList(), nodes)
        assertTrue(onScreen is VoiceMatchPolicy.FixedCommand.ScreenButton)
    }
}
