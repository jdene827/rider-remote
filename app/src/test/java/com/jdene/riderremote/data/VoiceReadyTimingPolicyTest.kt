package com.jdene.riderremote.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.20 순수 단위 테스트 — 마이크 준비 완료 진동 + 구간별 소요 시간(ms) 진단 로그
 *
 *  ① `onReadyForSpeech()` 2회 진동 가드 — 일반 시작 ON / 상시 듣기 자동 재시작 OFF / 중복 호출 방지
 *  ② 진동 패턴 — 시작 진동(28ms 1회)과 구분되는 35ms · 55ms · 35ms 2회 톡톡
 *  ③ 타이밍 문자열 포맷 — 정상값 · 누락값 · 순서 뒤집힘/음수 방지
 *  ④ 소스 가드 — `VoiceTouchController` 시각 기록·진동·로그 연결, 버전 1.2.20 (46), 옛 앱명 문구 정리
 */
class VoiceReadyTimingPolicyTest {

    // ---- ① onReadyForSpeech 2회 진동 가드 ----

    @Test
    fun readyVibration_firesOnNormalManualStart() {
        assertTrue(
            "일반 VOICE 버튼 시작에서는 울려야 합니다",
            VoiceReadyTimingPolicy.shouldVibrateOnReady(alwaysOn = false, isRestart = false, alreadyVibrated = false)
        )
        assertTrue(
            "상시 듣기 최초 ON(수동 시작)에서도 울려야 합니다",
            VoiceReadyTimingPolicy.shouldVibrateOnReady(alwaysOn = true, isRestart = false, alreadyVibrated = false)
        )
    }

    @Test
    fun readyVibration_isSilentOnAlwaysOnAutoRestart() {
        assertFalse(
            "상시 듣기 자동 재시작에서는 매 사이클 진동을 울리지 않습니다",
            VoiceReadyTimingPolicy.shouldVibrateOnReady(alwaysOn = true, isRestart = true, alreadyVibrated = false)
        )
    }

    @Test
    fun readyVibration_isGuardedAgainstDuplicateOnReadyForSpeech() {
        for (alwaysOn in listOf(false, true)) {
            for (isRestart in listOf(false, true)) {
                assertFalse(
                    "같은 세션에서 이미 처리했으면 다시 울리지 않습니다 (alwaysOn=$alwaysOn, isRestart=$isRestart)",
                    VoiceReadyTimingPolicy.shouldVibrateOnReady(alwaysOn, isRestart, alreadyVibrated = true)
                )
            }
        }
    }

    // ---- ② 진동 패턴 ----

    @Test
    fun readyVibrationPattern_isTwoShortPulsesDistinctFromStartVibration() {
        assertArrayEquals(longArrayOf(0L, 35L, 55L, 35L), VoiceReadyTimingPolicy.READY_VIBRATION_PATTERN_MS)
        // 대기 1개 + 울림 2번 + 사이 쉼 1번 (반복 없음 = -1)
        val p = VoiceReadyTimingPolicy.READY_VIBRATION_PATTERN_MS
        assertEquals(4, p.size)
        assertEquals(0L, p[0])
        assertTrue("울림 1", p[1] > 0L)
        assertTrue("쉼", p[2] > 0L)
        assertTrue("울림 2", p[3] > 0L)
        assertEquals(VoiceReadyTimingPolicy.READY_VIBRATION_FALLBACK_MS, 70L)
    }

    // ---- ③ 타이밍 문자열 포맷 ----

    @Test
    fun format_normalPipeline_matchesRequestedExample() {
        val line = VoiceReadyTimingPolicy.format(
            VoiceReadyTimingPolicy.Timeline(
                sessionStartElapsed = 1_000L,
                micServiceReadyElapsed = 1_210L, // 서비스 210
                btRouteDoneElapsed = 1_540L,
                startListeningElapsed = 1_550L, // BT 340 (1210→1550)
                onReadyForSpeechElapsed = 4_420L // 인식기 2870 · 합계 3420
            )
        )
        assertEquals("마이크 열림 3420ms (서비스 210 · BT 340 · 인식기 2870)", line)
        assertEquals("마이크 준비", VoiceReadyTimingPolicy.LOG_ACTION)
    }

    @Test
    fun format_usesBluetoothRouteDoneWhenStartListeningMissing() {
        val line = VoiceReadyTimingPolicy.format(
            VoiceReadyTimingPolicy.Timeline(
                sessionStartElapsed = 1_000L,
                micServiceReadyElapsed = 1_210L,
                btRouteDoneElapsed = 1_540L,
                startListeningElapsed = 0L,
                onReadyForSpeechElapsed = 4_420L
            )
        )
        assertEquals("마이크 열림 3420ms (서비스 210 · BT 330 · 인식기 2880)", line)
    }

    @Test
    fun format_missingValuesShowDashWithoutCrashing() {
        // onReadyForSpeech 시각이 없으면 합계·인식기는 '-'
        assertEquals(
            "마이크 열림 - (서비스 210 · BT 340 · 인식기 -)",
            VoiceReadyTimingPolicy.format(
                VoiceReadyTimingPolicy.Timeline(
                    sessionStartElapsed = 1_000L,
                    micServiceReadyElapsed = 1_210L,
                    btRouteDoneElapsed = 0L,
                    startListeningElapsed = 1_550L,
                    onReadyForSpeechElapsed = 0L
                )
            )
        )
        // 마이크 서비스 준비 시각이 없으면 서비스 '-', BT 는 세션 시작부터 잼
        assertEquals(
            "마이크 열림 3420ms (서비스 - · BT 550 · 인식기 2870)",
            VoiceReadyTimingPolicy.format(
                VoiceReadyTimingPolicy.Timeline(
                    sessionStartElapsed = 1_000L,
                    micServiceReadyElapsed = 0L,
                    btRouteDoneElapsed = 0L,
                    startListeningElapsed = 1_550L,
                    onReadyForSpeechElapsed = 4_420L
                )
            )
        )
        // 세션 시작 시각 자체가 누락되면 모두 '-'
        assertEquals(
            "마이크 열림 - (서비스 - · BT - · 인식기 -)",
            VoiceReadyTimingPolicy.format(
                VoiceReadyTimingPolicy.Timeline(
                    sessionStartElapsed = 0L,
                    micServiceReadyElapsed = 1_210L,
                    btRouteDoneElapsed = 1_540L,
                    startListeningElapsed = 1_550L,
                    onReadyForSpeechElapsed = 4_420L
                )
            )
        )
        // 음수 시각도 미기록으로 취급
        assertEquals(
            "마이크 열림 - (서비스 - · BT - · 인식기 -)",
            VoiceReadyTimingPolicy.format(
                VoiceReadyTimingPolicy.Timeline(
                    sessionStartElapsed = 1_000L,
                    micServiceReadyElapsed = -5L,
                    btRouteDoneElapsed = -1L,
                    startListeningElapsed = -100L,
                    onReadyForSpeechElapsed = -100L
                )
            )
        )
    }

    @Test
    fun format_neverProducesNegativeNumbers() {
        // 모든 시각이 뒤집혀도 음수 없이 0
        val reversed = VoiceReadyTimingPolicy.format(
            VoiceReadyTimingPolicy.Timeline(
                sessionStartElapsed = 5_000L,
                micServiceReadyElapsed = 4_000L,
                btRouteDoneElapsed = 3_000L,
                startListeningElapsed = 2_000L,
                onReadyForSpeechElapsed = 1_000L
            )
        )
        assertEquals("마이크 열림 0ms (서비스 0 · BT 0 · 인식기 0)", reversed)
        assertFalse("음수 부호가 나오면 안 됩니다", reversed.contains("-"))

        // 마이크 서비스 시각만 세션 시작보다 앞선 경우 — 그 구간은 음수 대신 0으로 잘리고 나머지는 정상
        val partial = VoiceReadyTimingPolicy.format(
            VoiceReadyTimingPolicy.Timeline(
                sessionStartElapsed = 1_000L,
                micServiceReadyElapsed = 500L,
                btRouteDoneElapsed = 1_050L,
                startListeningElapsed = 1_100L,
                onReadyForSpeechElapsed = 4_000L
            )
        )
        assertEquals("마이크 열림 3000ms (서비스 0 · BT 100 · 인식기 2900)", partial)
        assertFalse("숫자에 음수 부호가 나오면 안 됩니다", partial.contains("(-"))
    }

    // ---- ④ 소스 가드 ----

    @Test
    fun source_guard_voiceTouchControllerWiresReadyVibrationAndTimings() {
        val controller = locateSource("src/main/java/com/jdene/riderremote/service/VoiceTouchController.kt")
        assertNotNull("VoiceTouchController.kt 를 찾지 못했습니다", controller)
        val src = controller!!.readText()

        // 기존 시작 진동(28ms 1회)은 그대로 유지
        val beginListening = src.substringAfter("private fun beginListening(mySession: Int)", "")
            .substringBefore("private fun handleMicServiceStart(")
        assertTrue("기존 시작 진동 28ms 가 유지돼야 합니다", beginListening.contains("vibrate(ctx, 28L)"))
        assertTrue(beginListening.contains("VoiceAlwaysPolicy.shouldShowSessionStartFeedback(alwaysOn, sessionIsRestart)"))

        // 세션 시작 시 진동 플래그·구간 시각 초기화
        val startSession = src.substringAfter("private fun startSession(", "")
            .substringBefore("private fun beginListening(")
        assertTrue(startSession.contains("sessionReadyVibrated = false"))
        assertTrue(startSession.contains("micServiceReadyElapsed = 0L"))
        assertTrue(startSession.contains("btRouteDoneElapsed = 0L"))
        assertTrue(startSession.contains("startListeningElapsed = 0L"))

        // 마이크 서비스 준비 완료 시각
        val handleStart = src.substringAfter("private fun handleMicServiceStart(", "")
            .substringBefore("private fun failStart(")
        assertTrue(handleStart.contains("micServiceReadyElapsed = SystemClock.elapsedRealtime()"))

        // 헤드셋 라우팅 완료 → startListening → startListeningElapsed 순서
        val beginRecognition = src.substringAfter("private fun beginRecognition(", "")
            .substringBefore("private fun buildIntent(")
        val routeIdx = beginRecognition.indexOf("applyBluetoothMicRouting(ctx)")
        val btDoneIdx = beginRecognition.indexOf("btRouteDoneElapsed = SystemClock.elapsedRealtime()")
        val startIdx = beginRecognition.indexOf("rec.startListening(buildIntent(ctx))")
        val listenElapsedIdx = beginRecognition.indexOf("startListeningElapsed = SystemClock.elapsedRealtime()")
        assertTrue(routeIdx >= 0 && btDoneIdx > routeIdx && startIdx > btDoneIdx && listenElapsedIdx > startIdx)

        // onReadyForSpeech — 1회 가드 · 정책 기준 진동 · publishInfo 한 줄
        val onReady = src.substringAfter("override fun onReadyForSpeech(params: Bundle?) {", "")
            .substringBefore("override fun onBeginningOfSpeech()")
        assertTrue(onReady.contains("if (sessionReadyVibrated) return"))
        assertTrue(onReady.contains("VoiceReadyTimingPolicy.shouldVibrateOnReady("))
        assertTrue(onReady.contains("sessionReadyVibrated = true"))
        assertTrue(onReady.contains("vibrateReady(c)"))
        assertTrue(onReady.contains("VoiceTelemetry.publishInfo("))
        assertTrue(onReady.contains("VoiceReadyTimingPolicy.LOG_ACTION"))
        assertTrue(onReady.contains("VoiceReadyTimingPolicy.format("))
        assertTrue(onReady.contains("onReadyForSpeechElapsed = now"))

        // 진동 헬퍼 — 2회 파형 + 안전 폴백
        val vibrateReady = src.substringAfter("private fun vibrateReady(ctx: Context)", "")
            .substringBefore("fun vibrate(ctx: Context, ms: Long)")
        assertTrue(vibrateReady.contains("VibrationEffect.createWaveform("))
        assertTrue(vibrateReady.contains("VoiceReadyTimingPolicy.READY_VIBRATION_PATTERN_MS"))
        assertTrue(vibrateReady.contains("vibrate(ctx, VoiceReadyTimingPolicy.READY_VIBRATION_FALLBACK_MS)"))
    }

    @Test
    fun source_guard_versionBumpedAndOldAppNameCleaned() {
        val gradle = locateSource("app/build.gradle.kts")
        assertNotNull("app/build.gradle.kts 를 찾지 못했습니다", gradle)
        val gradleText = gradle!!.readText()
        assertTrue(gradleText.contains("versionCode = 46"))
        assertTrue(gradleText.contains("versionName = \"1.2.20\""))

        val koDiag = locateSource("src/main/res/values-ko/strings_diag.xml")
        assertNotNull(koDiag)
        val koText = koDiag!!.readText()
        assertFalse("진단 문구에 옛 앱명 Remote Switch 가 남으면 안 됩니다", koText.contains("Remote Switch"))
        assertTrue(koText.contains("퀵터치 화면에서는 실행하지 않음"))
        assertTrue(koText.contains("퀵터치 화면에서는 매크로가 실행되지 않습니다"))

        val enDiag = locateSource("src/main/res/values/strings_diag.xml")
        assertNotNull(enDiag)
        val enText = enDiag!!.readText()
        assertFalse("영문 진단 문구에 옛 앱명 Remote Switch 가 남으면 안 됩니다", enText.contains("Remote Switch"))
        assertTrue(enText.contains("RemoteKey &amp; Voice"))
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
