package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v16 순수 단위 테스트 — 로그 가시화·1순위 확정·실패 3단계 구분 (`#2351`·`#2358`·`#2362`)
 *
 *  ① `VoicePartialCommitPolicy`: **1순위 후보**만 내장 명령과 정확 일치할 때 예약, 2순위 이하만 내장이면 예약 안 함
 *  ② 상시 듣기 무음 종료(`ERROR_NO_MATCH`·`ERROR_SPEECH_TIMEOUT`): `publishMiss` 대신 같은 note 연속 합치기
 *     (`무음 종료 x3`) · `VoiceAlwaysPolicy.shouldNotifyMiss` 로 리스너 미호출 확인
 *  ③ 실패 3단계 라벨(`인식 실패` / `제스처 거부` / `제스처 취소`)과 서로 다른 진동 패턴
 *  ④ `VoiceLogEntry` 의 후보 전체(`candidates`)·`stateText` 기록 + 확정 예약/취소 로그 포맷
 *  ⑤ 소스 가드 — `VoiceTouchController`·`VoiceActionEngine`·`VoiceScreen` 연결 확인
 */
class VoiceV16PolicyTest {

    // ---- ① 1순위 후보만 400ms 확정 예약 대상 ----

    @Test
    fun v16_firstCandidateOnlySchedulesBuiltinCommit() {
        // 1순위가 내장 명령 → 예약 (1.2.14 v18: 스와이프 4종 제거, 전역 4종·버튼 이름만)
        val firstBuiltin = listOf(
            listOf("홈으로"),
            listOf("뒤로"),
            listOf("뒤로 뒤로"),
            listOf("  뒤로  "),
            listOf("뒤로", "홈으로"),
            listOf("", "  ", "알림창"),
            listOf("", "홈으로", "신규배차")
        )
        for (cands in firstBuiltin) {
            assertTrue(
                "1순위가 내장 명령이면 예약해야 합니다: $cands",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)
            )
        }

        // 2순위 이하에만 내장 명령 → 예약하지 않음 (v16 축소)
        val onlyLowerBuiltin = listOf(
            listOf("뒤로 가는 길", "뒤로"),
            listOf("신규배차", "뒤로"),
            listOf("수락", "뒤로"),
            listOf("버튼", "홈으로"),
            listOf("", "신규배차", "알림창")
        )
        for (cands in onlyLowerBuiltin) {
            assertFalse(
                "2순위 이하의 내장 명령으로는 예약하면 안 됩니다: $cands",
                VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)
            )
        }

        // 1순위가 일반 단어·빈 목록 → 예약하지 않음
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(emptyList()))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("", "   ")))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("신규배차", "뒤로")))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("뒤로 가는 길")))
        // 1.2.14 v18: 스와이프 방향 4종은 이제 내장 명령이 아니므로 예약하지 않습니다.
        for (p in listOf("위로", "아래로", "왼쪽", "오른쪽", "올리기", "내리기", "위로 위로")) {
            assertFalse("must not schedule: $p", VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf(p)))
        }

        // firstCommitCandidate: 첫 번째 비어 있지 않은 후보를 trim 해서 돌려줍니다.
        assertEquals("위로", VoicePartialCommitPolicy.firstCommitCandidate(listOf("", "  ", " 위로 ", "뒤로")))
        assertEquals("신규배차", VoicePartialCommitPolicy.firstCommitCandidate(listOf(" ", "신규배차", "위로")))
        assertEquals(null, VoicePartialCommitPolicy.firstCommitCandidate(listOf("", "  ")))
        assertEquals(null, VoicePartialCommitPolicy.firstCommitCandidate(emptyList()))
        // 400ms 상수 유지(v15)
        assertEquals(400L, VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS)
    }

    // ---- ② 상시 듣기 무음 종료 합치기 + publishMiss 미호출 ----

    @Test
    fun v16_silentAlwaysErrorsAggregateAndSkipMiss() {
        // 무음 종료(ERROR_NO_MATCH=7, ERROR_SPEECH_TIMEOUT=6)는 상시 듣기에서만 무음 종료로 본다.
        assertEquals(7, VoiceAlwaysPolicy.NO_MATCH_CODE)
        assertEquals(6, VoiceAlwaysPolicy.SPEECH_TIMEOUT_CODE)
        assertTrue(VoiceAlwaysPolicy.isSilentAlwaysError(true, 7))
        assertTrue(VoiceAlwaysPolicy.isSilentAlwaysError(true, 6))
        // 상시 듣기가 아니면 무음 종료라도 그대로 인식 실패로 남긴다.
        assertFalse(VoiceAlwaysPolicy.isSilentAlwaysError(false, 7))
        assertFalse(VoiceAlwaysPolicy.isSilentAlwaysError(false, 6))
        // 실제 오류(권한·네트워크·오디오 등)는 상시 듣기에서도 무음 종료로 보지 않는다.
        assertFalse(VoiceAlwaysPolicy.isSilentAlwaysError(true, 2))
        assertFalse(VoiceAlwaysPolicy.isSilentAlwaysError(true, 3))
        assertFalse(VoiceAlwaysPolicy.isSilentAlwaysError(true, 8))
        // 리스너(onFinished → publishMiss) 알림 여부
        assertFalse(VoiceAlwaysPolicy.shouldNotifyMiss(true, 7))
        assertFalse(VoiceAlwaysPolicy.shouldNotifyMiss(true, 6))
        assertTrue(VoiceAlwaysPolicy.shouldNotifyMiss(false, 7))
        assertTrue(VoiceAlwaysPolicy.shouldNotifyMiss(true, 2))

        // 연속 무음 종료는 한 항목으로 합쳐진다: 무음 종료 → x2 → x3
        VoiceTelemetry.clearLogs()
        VoiceTelemetry.setHeard("", emptyList())
        VoiceTelemetry.publishSilentAlways()
        assertEquals(1, VoiceTelemetry.state.value.logs.size)
        assertEquals("무음 종료", VoiceTelemetry.state.value.logs.first().note)
        VoiceTelemetry.publishSilentAlways()
        VoiceTelemetry.publishSilentAlways()
        assertEquals(1, VoiceTelemetry.state.value.logs.size)
        val merged = VoiceTelemetry.state.value.logs.first()
        assertEquals("무음 종료 x3", merged.note)
        assertEquals(VoiceV16Policy.SILENT_ALWAYS_ACTION, merged.action)
        assertTrue("진단 기록은 info 로 구분합니다", merged.info)
        assertTrue("무음 종료는 실패로 남기지 않습니다", merged.success)
        // publishMiss 가 불렸다면 생겼을 '인식 실패' 항목이 없어야 한다.
        assertTrue(VoiceTelemetry.state.value.logs.none { it.note.startsWith("인식 실패") })

        // 사이에 실제 명령 기록이 있으면 연속이 끊겨 새 항목으로 시작한다.
        VoiceTelemetry.publishResult(
            heard = "위로", matched = "위로", action = "위로 스와이프",
            elapsedMs = 320L, success = true
        )
        VoiceTelemetry.publishSilentAlways()
        assertEquals(3, VoiceTelemetry.state.value.logs.size)
        assertEquals("무음 종료", VoiceTelemetry.state.value.logs.first().note)
        assertEquals("위로", VoiceTelemetry.state.value.logs[1].heard)
        // 문구/파서 상호 확인
        assertEquals("무음 종료", VoiceV16Policy.silentAlwaysNote(1))
        assertEquals("무음 종료 x3", VoiceV16Policy.silentAlwaysNote(3))
        assertEquals(1, VoiceV16Policy.silentAlwaysCount("무음 종료"))
        assertEquals(3, VoiceV16Policy.silentAlwaysCount("무음 종료 x3"))
        assertEquals(0, VoiceV16Policy.silentAlwaysCount("인식 실패: 음성인식 종료"))
        assertTrue(VoiceV16Policy.shouldMergeSilentAlways(VoiceV16Policy.SILENT_ALWAYS_ACTION, "무음 종료 x2"))
        assertFalse(VoiceV16Policy.shouldMergeSilentAlways("확정 예약", "무음 종료"))
    }

    // ---- ③ 실패 3단계 라벨 + 서로 다른 진동 패턴 ----

    @Test
    fun v16_failureStagesHaveDistinctLabelsAndVibrations() {
        val stages = VoiceFailureStage.values().toList()
        assertEquals(3, stages.size)
        assertEquals("인식 실패", VoiceFailureStage.RECOGNITION_FAILED.label)
        assertEquals("제스처 거부", VoiceFailureStage.GESTURE_REJECTED.label)
        assertEquals("제스처 취소", VoiceFailureStage.GESTURE_CANCELLED.label)
        assertEquals(3, stages.map { it.label }.distinct().size)
        assertEquals("인식 실패: 일치 없음", VoiceFailureStage.RECOGNITION_FAILED.note("일치 없음"))
        assertEquals("제스처 거부: 거부됨", VoiceFailureStage.GESTURE_REJECTED.note(" 거부됨 "))
        assertEquals("제스처 취소", VoiceFailureStage.GESTURE_CANCELLED.note(""))

        // 진동 패턴은 단계마다 달라야 한다 (인식 실패 1번 · 제스처 거부 2번 · 제스처 취소 3번).
        val patterns = stages.map { it.vibratePatternMs.toList() }
        assertEquals(3, patterns.distinct().size)
        for (stage in stages) {
            val p = stage.vibratePatternMs
            assertTrue("진동 패턴은 0ms 에서 시작해야 합니다", p.isNotEmpty() && p.first() == 0L)
            assertEquals("진동 패턴은 짝수 길이여야 합니다", 0, p.size % 2)
            assertTrue(stage.totalVibrateMs() > 0L)
        }
        assertEquals(60L, VoiceFailureStage.RECOGNITION_FAILED.totalVibrateMs())
        assertEquals(240L, VoiceFailureStage.GESTURE_REJECTED.totalVibrateMs())
        assertEquals(180L, VoiceFailureStage.GESTURE_CANCELLED.totalVibrateMs())
        assertEquals(1, VoiceFailureStage.RECOGNITION_FAILED.vibratePatternMs.size / 2)
        assertEquals(2, VoiceFailureStage.GESTURE_REJECTED.vibratePatternMs.size / 2)
        assertEquals(3, VoiceFailureStage.GESTURE_CANCELLED.vibratePatternMs.size / 2)
        assertNotEquals(patterns[0], patterns[1])
        assertNotEquals(patterns[1], patterns[2])
        assertNotEquals(patterns[0], patterns[2])
    }

    // ---- ④ 후보 전체·stateText 기록 + 확정 예약/취소 로그 포맷 ----

    @Test
    fun v16_commitPendingAndCancelLogFormats() {
        assertEquals("위로 → (0.4초 확정 대기)", VoiceV16Policy.commitPendingLine("위로"))
        assertEquals("확정 취소: 타임아웃", VoiceV16Policy.commitCancelLine("타임아웃"))
        assertEquals("확정 취소: 새 인식 도착", VoiceV16Policy.commitCancelLine(VoiceV16Policy.CANCEL_REASON_NEW_PARTIAL))
        assertEquals("확정 취소: 최종 결과 도착", VoiceV16Policy.commitCancelLine(VoiceV16Policy.CANCEL_REASON_FINAL_RESULT))
        assertEquals("확정 취소: cleanup", VoiceV16Policy.commitCancelLine(VoiceV16Policy.CANCEL_REASON_CLEANUP))
        assertEquals("확정 취소: stopNow", VoiceV16Policy.commitCancelLine(VoiceV16Policy.CANCEL_REASON_STOP_NOW))
        assertEquals(
            "onError(7): ERROR_NO_MATCH · 일치하는 말 없음",
            VoiceV16Policy.cancelReasonOnError(7, "ERROR_NO_MATCH · 일치하는 말 없음")
        )
        assertEquals(
            "확정 취소: onError(6): ERROR_SPEECH_TIMEOUT · 말소리 없음(시간 초과)",
            VoiceV16Policy.commitCancelLine(
                VoiceV16Policy.cancelReasonOnError(6, "ERROR_SPEECH_TIMEOUT · 말소리 없음(시간 초과)")
            )
        )

        // 텔레메트리: 예약 기록은 `<단어> → (0.4초 확정 대기)` + 후보 전체, 상태는 건드리지 않는다.
        VoiceTelemetry.clearLogs()
        VoiceTelemetry.resetIdle()
        VoiceTelemetry.setHeard("위로", listOf("위로", "위로요", "위로 가는 길", "위로 위로"))
        val before = VoiceTelemetry.state.value
        val pendingCands = listOf("위로", "위로요", "위로 가는 길", "위로 위로")
        VoiceTelemetry.publishCommitPending("위로", pendingCands)
        val pending = VoiceTelemetry.state.value.logs.first()
        assertEquals("위로 → (0.4초 확정 대기)", "${pending.heard} → ${pending.matched}")
        assertEquals("위로 → (0.4초 확정 대기)", VoiceV16Policy.commitPendingLine(pending.heard))
        assertEquals("확정 예약", pending.action)
        assertEquals(pendingCands, pending.candidates)
        assertTrue(pending.info)
        assertEquals("예약 기록은 진행 중인 상태를 바꾸지 않습니다", before.kind, VoiceTelemetry.state.value.kind)
        assertEquals("예약 기록은 lastAction 을 바꾸지 않습니다", before.lastAction, VoiceTelemetry.state.value.lastAction)

        // 취소 기록: `확정 취소: <사유>` + 후보 전체 + stateText
        VoiceTelemetry.publishCommitCancelled("위로", VoiceV16Policy.CANCEL_REASON_NEW_PARTIAL, pendingCands)
        val cancel = VoiceTelemetry.state.value.logs.first()
        assertEquals("확정 취소", cancel.matched)
        assertEquals("확정 취소: 새 인식 도착", cancel.note)
        assertEquals(pendingCands, cancel.candidates)
        assertTrue(cancel.info)
        assertTrue(cancel.stateText.isNotBlank())
        // 최근 기록에 두 항목(취소 → 예약)이 모두 남는다.
        assertEquals(2, VoiceTelemetry.state.value.logs.size)
    }

    @Test
    fun v16_logEntryCarriesCandidatesAndStateText() {
        VoiceTelemetry.clearLogs()
        VoiceTelemetry.resetIdle()
        val cands = listOf("신규배차", "신규 배차", "신규", "배차")
        VoiceTelemetry.setKind(VoiceTelemetry.KIND_PROCESSING, "인식 중…")
        VoiceTelemetry.setHeard("신규배차", cands)
        VoiceTelemetry.publishResult(
            heard = "신규배차", matched = "신규배차", action = "버튼 클릭",
            elapsedMs = 850L, success = true, note = "테스트"
        )
        val ok = VoiceTelemetry.state.value.logs.first()
        assertEquals(cands, ok.candidates)
        assertEquals("인식 중…", ok.stateText)
        assertFalse(ok.info)

        // 실패 3단계: note 앞에 단계 라벨, 상태 문구는 `실패 · <단계>`, 후보 전체는 그대로 남는다.
        VoiceTelemetry.setKind(VoiceTelemetry.KIND_PROCESSING, "인식 중…")
        VoiceTelemetry.setHeard("위로 가는 길", listOf("위로 가는 길", "위로"))
        VoiceTelemetry.publishMiss(
            heard = "위로 가는 길", action = "없음", elapsedMs = 1200L,
            note = "인식 종료(일치 없음)", failureStage = VoiceFailureStage.RECOGNITION_FAILED
        )
        val rec = VoiceTelemetry.state.value.logs.first()
        assertEquals("인식 실패: 인식 종료(일치 없음)", rec.note)
        assertEquals("실패 · 인식 실패", VoiceTelemetry.state.value.stateText)
        assertEquals(listOf("위로 가는 길", "위로"), rec.candidates)
        assertEquals("인식 중…", rec.stateText)

        VoiceTelemetry.publishMiss(
            heard = "수락", action = "오른쪽 밀기", elapsedMs = 900L,
            note = "제스처 요청이 시스템에 거부됨", failureStage = VoiceFailureStage.GESTURE_REJECTED
        )
        assertEquals("제스처 거부: 제스처 요청이 시스템에 거부됨", VoiceTelemetry.state.value.logs.first().note)
        assertEquals("실패 · 제스처 거부", VoiceTelemetry.state.value.stateText)

        VoiceTelemetry.publishMiss(
            heard = "수락", action = "오른쪽 밀기", elapsedMs = 950L,
            note = "제스처가 시스템에 의해 취소됨", failureStage = VoiceFailureStage.GESTURE_CANCELLED
        )
        assertEquals("제스처 취소: 제스처가 시스템에 의해 취소됨", VoiceTelemetry.state.value.logs.first().note)
        assertEquals("실패 · 제스처 취소", VoiceTelemetry.state.value.stateText)

        // failureStage 없는 기존 publishMiss 는 문구·상태를 그대로 유지한다.
        VoiceTelemetry.publishMiss("수락", "없음", 500L, "기존 사유")
        assertEquals("기존 사유", VoiceTelemetry.state.value.logs.first().note)
        assertEquals("기존 사유", VoiceTelemetry.state.value.stateText)
    }

    // ---- ⑤ 소스 가드 ----

    @Test
    fun v16_controllerAndEngineSourceGuards() {
        val controllerFile = locateSource("src/main/java/com/jdene/riderremote/service/VoiceTouchController.kt")
        assertNotNull("VoiceTouchController.kt 소스를 찾지 못했습니다", controllerFile)
        val controller = controllerFile!!.readText()
        val engineFile = locateSource("src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")
        assertNotNull("VoiceActionEngine.kt 소스를 찾지 못했습니다", engineFile)
        val engine = engineFile!!.readText()
        val screenFile = locateSource("src/main/java/com/jdene/riderremote/ui/VoiceScreen.kt")
        assertNotNull("VoiceScreen.kt 소스를 찾지 못했습니다", screenFile)
        val screen = screenFile!!.readText()
        val stringsKo = locateSource("src/main/res/values-ko/strings_v1214_v16.xml")
        assertNotNull("values-ko/strings_v1214_v16.xml 을 찾지 못했습니다", stringsKo)
        val koXml = stringsKo!!.readText()

        // [VoiceTouchController] 확정 예약/취소 사유가 구분돼 기록된다.
        val partialBody = controller.substringAfter("override fun onPartialResults(", "")
            .substringBefore("override fun onResults(")
        assertTrue(partialBody.contains("cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_NEW_PARTIAL)"))
        assertTrue(
            partialBody.contains("if (VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(cands)) {")
        )
        assertTrue(partialBody.contains("schedulePartialCommit(mySession, cands)"))
        val resultsBody = controller.substringAfter("override fun onResults(", "")
            .substringBefore("override fun onError(")
        assertTrue(resultsBody.contains("cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_FINAL_RESULT)"))
        val errorBody = controller.substringAfter("override fun onError(", "")
            .substringBefore("private fun allCandidates(")
        assertTrue(errorBody.contains("cancelPartialCommit(VoiceV16Policy.cancelReasonOnError(error, label))"))
        assertTrue(errorBody.contains("VoiceAlwaysPolicy.shouldNotifyMiss(alwaysOn, error)"))
        assertTrue(errorBody.contains("if (silentAlwaysError) VoiceTelemetry.publishSilentAlways()"))
        assertFalse("상시 듣기 무음 종료 경로(onError)에서 publishMiss 를 부르면 안 됩니다", errorBody.contains("publishMiss("))
        val timeoutBlock = controller.substringAfter("val timeout = Runnable {", "")
            .substringBefore("timeoutRunnable = timeout")
        assertTrue(timeoutBlock.contains("cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_TIMEOUT)"))
        val cleanup = controller.substringAfter("private fun cleanupResources(", "")
            .substringBefore("// ------------------------------------------------------------------ 1.2.14 v15")
        assertTrue(cleanup.contains("cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_CLEANUP)"))
        val stopNow = controller.substringAfter("fun stopNow() {", "").substringBefore("fun cancel() {")
        assertTrue(stopNow.contains("cancelPartialCommit(VoiceV16Policy.CANCEL_REASON_STOP_NOW)"))

        val schedule = controller.substringAfter("private fun schedulePartialCommit(", "")
            .substringBefore("private fun cancelPartialCommit(")
        assertTrue(schedule.contains("val word = VoicePartialCommitPolicy.firstCommitCandidate(cands) ?: cands.first()"))
        assertTrue(schedule.contains("VoiceTelemetry.publishCommitPending(word, cands)"))
        assertTrue(schedule.contains("main.postDelayed(r, VoicePartialCommitPolicy.PARTIAL_BUILTIN_COMMIT_MS)"))

        val cancelFn = controller.substringAfter("private fun cancelPartialCommit(reason: String?) {", "")
            .substringBefore("private fun commitPartialBuiltin(")
        assertTrue("대기 중인 타이머가 없으면 취소 로그를 남기지 않습니다", cancelFn.contains("val r = partialCommitRunnable ?: return"))
        assertTrue(cancelFn.contains("if (reason != null) {"))
        assertTrue(
            cancelFn.contains("VoiceTelemetry.publishCommitCancelled(pendingCommitWord, reason, pendingCommitCandidates)")
        )
        assertTrue(controller.contains("fun vibrateFailure(ctx: Context, stage: VoiceFailureStage)"))
        assertTrue(controller.contains("vibrator.vibrate(VibrationEffect.createWaveform(stage.vibratePatternMs, -1))"))

        // [VoiceActionEngine] 실패 3단계 라벨·진동 연결
        val finished = engine.substringAfter("fun onSessionFinished(", "").substringBefore("private fun tryTextButtonFallback(")
        assertTrue(finished.contains("VoiceFailureStage.RECOGNITION_FAILED"))
        assertFalse("onSessionFinished 는 공통 notifyFailureStage 로만 기록합니다", finished.contains("VoiceTelemetry.publishMiss("))
        val cancelled = engine.substringAfter("override fun onCancelled(", "")
            .substringBefore("},\n                    mainHandler")
        assertTrue(cancelled.contains("VoiceFailureStage.GESTURE_CANCELLED"))
        val rejected = engine.substringAfter("if (!accepted) {", "").substringBefore("}, DISPATCH_SETTLE_DELAY_MS)")
        assertTrue(rejected.contains("VoiceFailureStage.GESTURE_REJECTED"))
        val notifyFn = engine.substringAfter("private fun notifyFailureStage(", "")
            .substringBefore("// ====================================================================== 테스트 모드")
        assertTrue(notifyFn.contains("failureStage = stage"))
        assertTrue(notifyFn.contains("VoiceTouchController.vibrateFailure(context, stage)"))
        assertTrue(notifyFn.contains("VoiceOverlay.showNotice("))
        assertTrue(engine.contains("VoiceMatchPolicy.GlobalAction.BACK -> R.string.voice_overlay_back_failed"))
        assertTrue(engine.contains("stage = VoiceFailureStage.GESTURE_REJECTED,"))
        assertTrue(engine.contains("detail = service.getString(R.string.diag_reason_gesture_rejected)"))

        // [VoiceScreen] 최근 기록에 후보 전체·stateText 표시
        assertTrue(screen.contains("R.string.voice_log_state"))
        assertTrue(screen.contains("R.string.voice_log_candidates"))
        assertTrue(screen.contains("entry.stateText"))
        assertTrue(screen.contains("entry.candidates.joinToString(\" / \")"))

        // 실패 3단계 라벨 리소스(한국어)
        assertTrue(koXml.contains("<string name=\"voice_fail_stage_recognition\">인식 실패</string>"))
        assertTrue(koXml.contains("<string name=\"voice_fail_stage_gesture_rejected\">제스처 거부</string>"))
        assertTrue(koXml.contains("<string name=\"voice_fail_stage_gesture_cancelled\">제스처 취소</string>"))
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
