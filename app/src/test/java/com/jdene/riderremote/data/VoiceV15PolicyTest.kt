package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v15 순수 단위 테스트 — **내장 명령 `0.4초(400ms)` 침묵 확정 실행** (`#38751`·`#38756`·`#38770`)
 *
 *  ① 내장 방향·전역·반복 단어(`"위로"`, `"위로 위로"`, `"왼쪽"`, `"오른쪽"`, `"아래로"`, `"홈으로"`, `"뒤로"` 등)는
 *     400ms 침묵 확정 예약 대상 → true
 *  ② 비내장 일반 단어·문장(`"신규배차"`, `"버튼"`, `"위로 가는 길"`)은 예약 대상이 아님 → false
 *  ③ `PARTIAL_BUILTIN_COMMIT_MS == 400L` (0.7초 → 0.4초, `#38770`)
 *  ④ 중간 인식은 실행 금지 · 400ms 확정 실행(`isFinal=true`)에서만 1회 실행 · 일반 화면 버튼은 예약 제외
 *     (`"위로"` → `"위로 가는 길"` 로 이어지면 예약 취소 — v12 오클릭 차단 유지)
 *  ⑤ 소스 가드 — `VoiceTouchController` 의 예약·취소·1회 확정 실행·세션 번호 재검사 연결 확인
 */
class VoiceV15PolicyTest {

    // ---- ① 내장 전역 명령 · 반복 단어 → 예약 대상 (1.2.14 v18: 스와이프 방향 4종은 제외) ----

    @Test
    fun v15_shouldSchedule_builtinDirectionsGlobalsAndRepeats() {
        val single = listOf(
            "홈으로", "뒤로", "최근 앱", "알림창", "버튼 이름", "홈 화면", "바탕화면", "home",
            " 뒤로! ", "BUTTON NAME"
        )
        for (p in single) {
            assertNotNull("must be builtin: $p", VoiceMatchPolicy.builtinFor(p))
            assertTrue(
                "must schedule: $p",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf(p))
            )
        }
        val repeated = listOf(
            "홈으로 홈으로", "뒤로 뒤로", "최근앱 최근앱", "알림창 알림창"
        )
        for (p in repeated) {
            assertTrue(
                "must schedule: $p",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf(p))
            )
        }
        // 1.2.14 v18: 실기기에서 안 되던 내장 스와이프 방향 4종은 내장 명령이 아니므로 예약하지 않습니다.
        val removedSwipes = listOf(
            "위로", "아래로", "왼쪽", "오른쪽", "올려", "내려",
            "위로요", "아래로요", "올려요", "내려요", "왼쪽으로", "오른쪽으로",
            "올리기", "내리기", "위로 위로", "아래로 아래로", "왼쪽 왼쪽", "오른쪽 오른쪽"
        )
        for (p in removedSwipes) {
            assertNull("must not be builtin: $p", VoiceMatchPolicy.builtinFor(p))
            assertFalse(
                "must not schedule: $p",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf(p))
            )
        }
        // 1.2.14 v16: 후보 목록 전체가 아니라 **1순위**(첫 비어 있지 않은 후보)만 판정합니다.
        // 2순위 이하에 우연히 내장 명령이 섞여 있어도 예약하지 않습니다.
        assertFalse(
            VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("뒤로 가는 길", "뒤로"))
        )
        assertFalse(
            VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("신규배차", "뒤로"))
        )
        assertTrue(
            VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("", "  ", "알림창"))
        )
    }

    // ---- ② 비내장 일반 단어·문장 → 절대 예약하지 않음 ----

    @Test
    fun v15_nonBuiltinWordsNeverSchedule() {
        val notBuiltin = listOf(
            "신규배차", "버튼", "위로 가는 길", "수락", "거절", "배달",
            "위로 아래로", "신규배차 수락", "위로 위로 가는 길",
            "홈 화면 홈 화면", "왼쪽 오른쪽", "", "   "
        )
        for (p in notBuiltin) {
            assertNull("must not be builtin: $p", VoiceMatchPolicy.builtinFor(p))
            assertFalse(
                "must not schedule: $p",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf(p))
            )
        }
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(emptyList()))
    }

    // ---- ③ 0.4초(400ms) — 0.7초에서 추가 단축(`#38770`) ----

    @Test
    fun v15_partialBuiltinCommitMsIs400Millis() {
        assertEquals(400L, VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS)
        // 400ms 는 무음 조기 종료 기준(800ms, SILENCE_AFTER_PARTIAL_MS)보다 짧아
        // 침묵 확정 실행이 반드시 먼저 도달합니다.
        assertTrue(VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS < 800L)
    }

    // ---- ④ 확정 실행 의미 — 내장 명령만 · isFinal=true 1회 · 일반 화면 버튼 제외 ----

    @Test
    fun v15_commitIsFinalOnceForBuiltinOnly() {
        // 중간 인식(isFinal=false)은 아직 실행 금지 — 400ms 침묵 확정(isFinal=true)일 때만 실행됩니다.
        val builtin = VoiceMatchPolicy.resolveFixedCommand(listOf("뒤로"), emptyList(), emptyList())
        assertTrue(builtin is VoiceMatchPolicy.FixedCommand.Builtin)
        builtin as VoiceMatchPolicy.FixedCommand.Builtin
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.BACK, builtin.action)
        assertTrue(VoiceMatchPolicy.requiresFinalResult(builtin))
        assertFalse(VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = false))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = true))

        // 일반 화면 버튼(`신규배차`)은 예약 대상이 아니라서 400ms 확정 경로에 들어가지 않습니다.
        val signup = VoiceMatchPolicy.Node(
            text = "신규배차",
            bounds = VoiceMatchPolicy.IntRect(100, 800, 500, 920),
            clickableLike = true,
            isButtonClass = true,
            bottomRatio = 0.5f,
            packageName = "com.woowahan.bros"
        )
        val resolution = VoiceMatchPolicy.resolve(listOf("신규"), listOf(signup))
        assertTrue(resolution is VoiceMatchPolicy.Resolution.Match)
        assertFalse(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = false))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("신규")))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("신규배차")))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("수락")))

        // `"뒤로"` 가 `"뒤로 가는 길"` 로 이어지면 예약 대상이 사라져 이전 타이머가 취소됩니다.
        assertTrue(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("뒤로")))
        assertFalse(
            VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("뒤로 가는 길"))
        )
        assertNull(VoiceMatchPolicy.builtinFor("뒤로 가는 길"))
    }

    // ---- ⑤ 소스 가드 — 예약·취소·1회 확정 실행(중복 실행 방지) ----

    @Test
    fun v15_controllerSourceGuard_scheduleCancelAndSingleCommit() {
        val file = locateSource("src/main/java/com/jdene/riderremote/service/VoiceTouchController.kt")
        assertNotNull("VoiceTouchController.kt 소스를 찾지 못했습니다", file)
        val src = file!!.readText()

        // onPartialResults: 이전 타이머 취소 → 중간 인식 처리 → 내장 명령일 때만 예약
        val partialBody = src.substringAfter("override fun onPartialResults(", "")
            .substringBefore("override fun onResults(")
        assertTrue(partialBody.isNotEmpty())
        val cancelIdx = partialBody.indexOf("cancelPartialCommit(")
        val shouldIdx = partialBody.indexOf("VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)")
        val scheduleIdx = partialBody.indexOf("schedulePartialCommit(mySession, cands)")
        assertTrue("onPartialResults 에서 이전 타이머를 먼저 취소해야 합니다", cancelIdx >= 0)
        assertTrue("내장 명령 예약 판정이 있어야 합니다", shouldIdx > cancelIdx)
        assertTrue("예약 호출이 있어야 합니다", scheduleIdx > shouldIdx)
        assertTrue(
            "예약 호출은 shouldSchedulePartialBuiltinCommit if 블록 안에 있어야 합니다",
            partialBody.contains("if (VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)) {")
        )

        // onResults·onError: 최종 결과/오류가 먼저 오면 타이머 취소(중복 실행 0%)
        val resultsBody = src.substringAfter("override fun onResults(", "")
            .substringBefore("override fun onError(")
        assertTrue(resultsBody.contains("cancelPartialCommit("))
        val errorBody = src.substringAfter("override fun onError(", "")
            .substringBefore("private fun allCandidates(")
        assertTrue(errorBody.contains("cancelPartialCommit("))

        // cleanupResources: stopNow()·cancel()·release()·onError 등 모든 정리 경로에서 취소
        val cleanup = src.substringAfter("private fun cleanupResources(", "")
            .substringBefore("// ------------------------------------------------------------------ 1.2.14 v15")
        assertTrue("cleanupResources 에서 타이머를 무조건 취소해야 합니다", cleanup.contains("cancelPartialCommit("))

        // 타임아웃: 대기 중 타이머 취소 후 종료
        val timeoutBlock = src.substringAfter("val timeout = Runnable {", "")
            .substringBefore("timeoutRunnable = timeout")
        assertTrue("타임아웃 시점에도 대기 중 타이머를 취소해야 합니다", timeoutBlock.contains("cancelPartialCommit("))

        // schedulePartialCommit: 정책 상수(400ms)로 예약 · 세션 번호·듣기 상태 재검사 · 1회성 Runnable
        val schedule = src.substringAfter("private fun schedulePartialCommit(", "")
            .substringBefore("private fun cancelPartialCommit(")
        assertTrue(schedule.contains("main.postDelayed(r, VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS)"))
        assertTrue(schedule.contains("if (!listening || sessionId != mySession) return@Runnable"))
        assertTrue(schedule.contains("partialCommitRunnable = null"))
        assertTrue(schedule.contains("cancelPartialCommit("))

        // commitPartialBuiltin: isFinal=true 로 1회만 호출 · 호출 직후 세션 소비 여부를 다시 검사
        val commit = src.substringAfter("private fun commitPartialBuiltin(", "")
            .substringBefore("// ------------------------------------------------------------------ 진동")
        assertTrue(commit.isNotEmpty())
        assertEquals(
            "확정 실행은 한 곳에서 1회만 호출해야 합니다",
            1,
            Regex("onHeard\\(cands, true\\)").findAll(commit).count()
        )
        val afterHeard = commit.substringAfter("listener.onHeard(cands, true)", "")
        assertTrue(
            "확정 실행 직후 세션이 이미 소비됐는지 다시 검사해야 합니다",
            afterHeard.contains("if (!listening || sessionId != mySession) return")
        )

        // 확정 실행 호출 지점은 schedulePartialCommit 의 Runnable 한 곳뿐입니다.
        assertEquals(
            "commitPartialBuiltin 호출은 타이머 Runnable 한 곳뿐이어야 합니다",
            2,
            Regex("commitPartialBuiltin\\(").findAll(src).count()
        )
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
