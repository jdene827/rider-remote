package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v11 순수 단위 테스트 —
 *  ① 종료 비프음 지연 원복: 듣는 중에는 유지, 종료 이벤트 뒤 450ms, 12초 안전 최대치, 재시작 시 예약 취소
 *  ② AudioFocus 미요청 정책(일부 음악 앱이 MAY_DUCK 에도 음악을 멈추던 문제) + 컨트롤러 소스 가드
 *  ③ 내장 `버튼 이름`(INSPECT_BUTTONS): 별칭 정확 일치 · 최종 결과에서만 실행 · 커스텀 명령 우선
 */
class VoiceV11PolicyTest {

    // ---- ① 종료 시점 지연 복원 · 최대 안전망 ----

    @Test
    fun v11_beepMute_holdsThroughSession_andRestores450msAfterEndEvents() {
        assertEquals(450L, VoiceBeepMutePolicy.END_HOLD_MS)
        // 시작 준비 완료(onReadyForSpeech) 뒤에는 풀지 않고 세션 진행 중(듣는 중) 동안 계속 유지합니다.
        assertNull(VoiceBeepMutePolicy.restoreDelayMsAfter(VoiceBeepMutePolicy.BeepEvent.READY_FOR_SPEECH))
        val endEvents = listOf(
            VoiceBeepMutePolicy.BeepEvent.END_OF_SPEECH,
            VoiceBeepMutePolicy.BeepEvent.ERROR,
            VoiceBeepMutePolicy.BeepEvent.RESULTS,
            VoiceBeepMutePolicy.BeepEvent.STOP_LISTENING,
            VoiceBeepMutePolicy.BeepEvent.CANCEL,
            VoiceBeepMutePolicy.BeepEvent.CLEANUP
        )
        for (event in endEvents) {
            assertEquals("event=$event", 450L, VoiceBeepMutePolicy.restoreDelayMsAfter(event))
        }
        assertEquals(450L, VoiceBeepMutePolicy.END_HOLD_MS)
    }

    @Test
    fun v11_beepMute_safetyMax12s_coversLongestListenWindow_andOnlyWhenMuted() {
        assertEquals(12_000L, VoiceBeepMutePolicy.MAX_MUTE_MS)
        // 최대 듣기 창(10초)보다 길어야 어떤 이유로 원복 예약을 놓쳐도 안전합니다.
        assertTrue(VoiceBeepMutePolicy.MAX_MUTE_MS > 10_000L)
        assertTrue(VoiceBeepMutePolicy.MAX_MUTE_MS > VoiceBeepMutePolicy.END_HOLD_MS)
        // 음소거 중인 스트림이 있을 때만 안전 타이머를 겁니다.
        assertFalse(VoiceBeepMutePolicy.shouldScheduleSafetyRestore(0))
        assertTrue(VoiceBeepMutePolicy.shouldScheduleSafetyRestore(1))
        assertTrue(VoiceBeepMutePolicy.shouldScheduleSafetyRestore(2))
        // 새 startListening 이 들어오면 이전 지연 원복 예약을 취소해야 합니다.
        assertTrue(VoiceBeepMutePolicy.shouldCancelPendingRestoreOnNewSession(hasPendingRestore = true))
        assertFalse(VoiceBeepMutePolicy.shouldCancelPendingRestoreOnNewSession(hasPendingRestore = false))
    }

    // ---- ② AudioFocus 미요청 정책 ----

    @Test
    fun v11_audioFocus_isNeverRequested_byPolicy() {
        assertFalse(VoiceBeepMutePolicy.REQUESTS_AUDIO_FOCUS)
        // 보호 스트림(벨소리·음악·알람) 보호 원칙은 그대로입니다.
        assertEquals(setOf(2, 3, 4), VoiceBeepMutePolicy.PROTECTED_STREAMS)
        assertEquals(
            listOf(VoiceBeepMutePolicy.STREAM_SYSTEM, VoiceBeepMutePolicy.STREAM_NOTIFICATION),
            VoiceBeepMutePolicy.ALLOWED_STREAMS
        )
    }

    @Test
    fun v11_audioFocus_sourceGuard_controllerHasNoAudioFocusCalls() {
        val file = locateSource("src/main/java/com/jdene/riderremote/service/VoiceTouchController.kt")
        assertNotNull("VoiceTouchController.kt 소스를 찾지 못했습니다", file)
        val src = file!!.readText()
        for (forbidden in listOf(
            "requestAudioFocus", "abandonAudioFocus", "AudioFocusRequest", "AudioAttributes"
        )) {
            assertFalse("AudioFocus 흔적이 남아 있으면 안 됩니다: $forbidden", src.contains(forbidden))
        }
        // v11 지연 원복·안전 최대치 경로가 실제로 연결돼 있어야 합니다.
        assertTrue(src.contains("scheduleBeepRestoreAfterEvent"))
        assertTrue(src.contains("VoiceBeepMutePolicy.MAX_MUTE_MS"))
        assertTrue(src.contains("cancelPendingBeepRestores"))
        assertTrue(src.contains("restoreDelayMsAfter"))
        // 종료 이벤트 연결 (onEndOfSpeech · onError · onResults · stopListening · cleanupResources)
        for (event in listOf("END_OF_SPEECH", "ERROR", "RESULTS", "STOP_LISTENING", "CLEANUP")) {
            assertTrue("event=$event", src.contains("BeepEvent.$event"))
        }
        // v10 의 onReadyForSpeech + 350ms 즉시 해제는 더 이상 없어야 합니다.
        assertFalse(src.contains("scheduleBeepRestoreAfterReady"))
    }

    // ---- ③ 내장 `버튼 이름` (INSPECT_BUTTONS) ----

    @Test
    fun v11_inspectButtons_aliasesMatchExactly() {
        val aliases = listOf(
            "버튼 이름", "버튼이름", "이름 보기", "이름보기",
            "버튼 보기", "버튼보기", "숨은 이름", "숨은이름",
            "아이콘 이름", "아이콘이름",
            "  버튼   이름! ", "이름보기."
        )
        for (phrase in aliases) {
            assertEquals(
                "alias=$phrase",
                VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS,
                VoiceMatchPolicy.builtinFor(phrase)
            )
        }
        // 긴 문장·다른 단어는 내장 명령이 아닙니다(예전처럼 화면 글자 매칭으로 넘어감).
        for (phrase in listOf("버튼", "이름", "버튼 이름을 보여줘", "버튼 이름 보기 해줘", "아이콘", "숨은")) {
            assertNull("must not be builtin: $phrase", VoiceMatchPolicy.builtinFor(phrase))
        }
    }

    @Test
    fun v11_inspectButtons_runsOnlyOnFinalResult() {
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("버튼 이름"), emptyList(), emptyList()
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
        val builtin = fixed as VoiceMatchPolicy.FixedCommand.Builtin
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, builtin.action)
        // 부분 인식(isFinal=false)에서는 실행하지 않고, 최종 결과(isFinal=true)에서만 실행합니다.
        assertTrue(VoiceMatchPolicy.requiresFinalResult(builtin))
        assertFalse(VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = false))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = true))
    }

    @Test
    fun v11_inspectButtons_customCommandTakesPriority() {
        val custom = VoiceCustomCommand(
            id = "c1",
            phrase = "버튼 이름",
            kind = VoiceCommandKind.TAP,
            start = ScreenPoint(500f, 500f),
            end = ScreenPoint(500f, 280f),
            enabled = true
        )
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("버튼 이름"), listOf(custom), emptyList()
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Custom)
        assertEquals("c1", (fixed as VoiceMatchPolicy.FixedCommand.Custom).command.id)
    }

    @Test
    fun v11_inspectButtons_isNotGlobalActionOrSwipeOverride() {
        assertNull(VoiceMatchPolicy.globalActionFor(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS))
        assertNull(
            VoiceMatchPolicy.builtinSwipePoints(
                VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, 1080f, 2400f
            )
        )
        assertFalse(VoiceBuiltinSwipeOverride.isOverridable(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS))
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
