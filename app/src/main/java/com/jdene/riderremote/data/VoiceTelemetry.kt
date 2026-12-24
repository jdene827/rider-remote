package com.jdene.riderremote.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 1.2.14: 보이스 터치(VOICE) 실시간 진단 상태.
 *
 * 접근성 서비스/음성 세션(`VoiceTouchController`·`VoiceActionEngine`)이 상태·RMS dB·오류 코드·
 * 마지막 결과를 여기 기록하면, 별도 테스트 화면(`VoiceTestScreen`)이 그대로 받아 보여 줍니다.
 * 앱 프로세스 안에서만 도는 메모리 상태입니다(저장하지 않음).
 */
data class VoiceLogEntry(
    val atMillis: Long,
    val heard: String,
    val matched: String,
    val action: String,
    val elapsedMs: Long,
    val success: Boolean,
    val note: String = "",
    /** 1.2.14 v16: 이 기록을 남긴 인식의 후보 목록 전체(최대 5개). */
    val candidates: List<String> = emptyList(),
    /** 1.2.14 v16: 이 기록을 남길 때의 인식 상태 문구(`stateText`). */
    val stateText: String = "",
    /** 1.2.14 v16: 실행 결과가 아닌 진단 기록(확정 예약/취소·상시 듣기 무음 종료). */
    val info: Boolean = false
)

data class VoiceUiState(
    val kind: String = VoiceTelemetry.KIND_IDLE,
    val stateText: String = "대기",
    val rmsDb: Float = 0f,
    val listening: Boolean = false,
    val testMode: Boolean = false,
    val lastHeard: String = "",
    val lastMatched: String = "",
    val lastAction: String = "",
    val lastElapsedMs: Long = 0L,
    val lastErrorCode: Int = 0,
    val lastErrorLabel: String = "",
    val candidates: List<String> = emptyList(),
    val recognitionAvailable: Boolean? = null,
    val micGranted: Boolean = false,
    val fgsNote: String = "",
    /** 중복 항목이 여러 개일 때 뜬 선택 배지 이름 (예: 하나, 둘, 셋) */
    val duplicateLabels: List<String> = emptyList(),
    /** 1.2.14 수정: 중복 선택이 뜬 항목의 진단용 한 줄(pkg · text · overlay/app). 메모리 전용. */
    val duplicateNote: String = "",
    val logs: List<VoiceLogEntry> = emptyList()
)

object VoiceTelemetry {

    const val KIND_IDLE = "idle"
    const val KIND_STARTING = "starting"
    const val KIND_READY = "ready"
    const val KIND_SPEECH = "speech"
    const val KIND_PROCESSING = "processing"
    const val KIND_CHOOSING = "choosing"
    const val KIND_RESULT = "result"
    const val KIND_ERROR = "error"

    private const val MAX_LOGS = 30

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    fun setKind(kind: String, text: String) = _state.update {
        it.copy(kind = kind, stateText = text)
    }

    fun setRms(db: Float) = _state.update {
        it.copy(rmsDb = if (db.isNaN()) 0f else db.coerceIn(0f, 10f))
    }

    fun setSession(listening: Boolean, testMode: Boolean) = _state.update {
        val resetToIdle = !listening && it.kind != KIND_RESULT && it.kind != KIND_ERROR
        it.copy(
            listening = listening,
            testMode = testMode,
            rmsDb = if (listening) it.rmsDb else 0f,
            kind = if (resetToIdle) KIND_IDLE else it.kind,
            stateText = if (resetToIdle) "대기" else it.stateText
        )
    }

    fun setHeard(text: String, candidates: List<String> = emptyList()) = _state.update {
        it.copy(lastHeard = text, candidates = candidates.take(VoiceMatchPolicy.MAX_CANDIDATES))
    }

    fun setError(code: Int, label: String) = _state.update {
        it.copy(
            kind = KIND_ERROR,
            stateText = "에러: $label",
            rmsDb = 0f,
            lastErrorCode = code,
            lastErrorLabel = label
        )
    }

    fun clearError() = _state.update { it.copy(lastErrorCode = 0, lastErrorLabel = "") }

    fun setRecognitionAvailable(available: Boolean) = _state.update {
        it.copy(recognitionAvailable = available)
    }

    fun setMicGranted(granted: Boolean) = _state.update { it.copy(micGranted = granted) }

    fun setFgsNote(note: String) = _state.update { it.copy(fgsNote = note) }

    /**
     * 1.2.14 수정: 중복 선택(하나/둘/셋)이 떴을 때만 메모리 기록에 간단한 노트(pkg · text · overlay/app)를
     * 남깁니다. 외부로 보내지 않습니다(메모리 상태라 결과 기록·초기화 시 사라집니다).
     */
    fun setDuplicates(labels: List<String>, text: String, note: String = "") = _state.update { current ->
        val entry = if (note.isNotBlank()) {
            VoiceLogEntry(
                atMillis = System.currentTimeMillis(),
                heard = "-",
                matched = labels.joinToString("/"),
                action = "중복 선택",
                elapsedMs = 0L,
                success = true,
                note = note,
                candidates = current.candidates,
                stateText = text
            )
        } else null
        current.copy(
            kind = KIND_CHOOSING,
            stateText = text,
            duplicateLabels = labels,
            duplicateNote = note,
            logs = if (entry != null) (listOf(entry) + current.logs).take(MAX_LOGS) else current.logs
        )
    }

    fun clearDuplicates() = _state.update {
        it.copy(duplicateLabels = emptyList(), duplicateNote = "")
    }

    fun publishResult(
        heard: String,
        matched: String,
        action: String,
        elapsedMs: Long,
        success: Boolean,
        note: String = ""
    ) = _state.update { current ->
        val entry = VoiceLogEntry(
            atMillis = System.currentTimeMillis(),
            heard = heard,
            matched = matched,
            action = action,
            elapsedMs = elapsedMs,
            success = success,
            note = note,
            candidates = current.candidates,
            stateText = current.stateText
        )
        current.copy(
            kind = if (success) KIND_RESULT else KIND_ERROR,
            stateText = if (success) "성공 · $action" else "실패 · $action",
            lastHeard = heard.ifBlank { current.lastHeard },
            lastMatched = matched,
            lastAction = action,
            lastElapsedMs = elapsedMs,
            lastErrorCode = if (success) 0 else current.lastErrorCode,
            lastErrorLabel = if (success) "" else current.lastErrorLabel,
            duplicateLabels = emptyList(),
            duplicateNote = "",
            logs = (listOf(entry) + current.logs).take(MAX_LOGS)
        )
    }

    /**
     * 매칭 없음·취소·오류처럼 실행하지 못하고 끝난 경우를 기록합니다.
     *
     * 1.2.14 v16: [failureStage] 를 주면 실패 3단계(인식 실패/제스처 거부/제스처 취소) 라벨을
     * note 앞에 붙이고(`인식 실패: <사유>`) 상태 문구를 `실패 · <단계>` 로 남깁니다.
     */
    fun publishMiss(
        heard: String,
        action: String,
        elapsedMs: Long,
        note: String,
        failureStage: VoiceFailureStage? = null
    ) = _state.update { current ->
        val finalNote = failureStage?.note(note) ?: note
        val entry = VoiceLogEntry(
            atMillis = System.currentTimeMillis(),
            heard = heard,
            matched = "-",
            action = action,
            elapsedMs = elapsedMs,
            success = false,
            note = finalNote,
            candidates = current.candidates,
            stateText = current.stateText
        )
        current.copy(
            kind = if (failureStage != null) KIND_ERROR else KIND_IDLE,
            stateText = if (failureStage != null) "실패 · ${failureStage.label}" else finalNote,
            lastHeard = heard.ifBlank { current.lastHeard },
            lastMatched = "-",
            lastAction = action,
            lastElapsedMs = elapsedMs,
            duplicateLabels = emptyList(),
            duplicateNote = "",
            logs = (listOf(entry) + current.logs).take(MAX_LOGS)
        )
    }

    /**
     * 1.2.14 v16: 400ms 침묵 확정 **예약** 기록 — `<단어> → (0.4초 확정 대기)` + 후보 전체.
     * 실행 결과가 아닌 진단 기록이라 현재 상태(`kind`/`stateText`/`lastAction`)는 건드리지 않고
     * 최근 기록에만 남깁니다.
     */
    fun publishCommitPending(word: String, candidates: List<String>) = _state.update { current ->
        val entry = VoiceLogEntry(
            atMillis = System.currentTimeMillis(),
            heard = word,
            matched = VoiceV16Policy.COMMIT_PENDING_LABEL,
            action = "확정 예약",
            elapsedMs = 0L,
            success = true,
            note = "",
            candidates = candidates.take(VoiceMatchPolicy.MAX_CANDIDATES),
            stateText = current.stateText,
            info = true
        )
        current.copy(logs = (listOf(entry) + current.logs).take(MAX_LOGS))
    }

    /**
     * 1.2.14 v16: 400ms 침묵 확정 **취소** 기록 — `확정 취소: <사유>`.
     * 사유는 `새 인식 도착`·`최종 결과 도착`·`타임아웃`·`cleanup`·`stopNow`·`onError(<코드>): <라벨>`
     * 등으로 구분합니다.
     */
    fun publishCommitCancelled(
        word: String,
        reason: String,
        candidates: List<String> = emptyList()
    ) = _state.update { current ->
        val entry = VoiceLogEntry(
            atMillis = System.currentTimeMillis(),
            heard = word,
            matched = VoiceV16Policy.COMMIT_CANCEL_LABEL,
            action = VoiceV16Policy.COMMIT_CANCEL_LABEL,
            elapsedMs = 0L,
            success = false,
            note = VoiceV16Policy.commitCancelLine(reason),
            candidates = candidates.take(VoiceMatchPolicy.MAX_CANDIDATES).ifEmpty { current.candidates },
            stateText = current.stateText,
            info = true
        )
        current.copy(logs = (listOf(entry) + current.logs).take(MAX_LOGS))
    }

    /**
     * 1.2.14 v16: 상시 듣기 중 무음 종료(`ERROR_NO_MATCH`·`ERROR_SPEECH_TIMEOUT`).
     * `publishMiss` 를 부르지 않고 이 함수로만 기록합니다. 바로 위 기록이 같은 상시 듣기 무음 종료면
     * 새 항목을 쌓지 않고 횟수를 합쳐 `무음 종료 x3` 처럼 한 줄로 유지합니다.
     */
    fun publishSilentAlways() = _state.update { current ->
        val now = System.currentTimeMillis()
        val top = current.logs.firstOrNull()
        if (top != null && VoiceV16Policy.shouldMergeSilentAlways(top.action, top.note)) {
            val count = VoiceV16Policy.silentAlwaysCount(top.note) + 1
            val merged = top.copy(
                atMillis = now,
                note = VoiceV16Policy.silentAlwaysNote(count),
                candidates = current.candidates,
                stateText = current.stateText
            )
            current.copy(
                stateText = merged.note,
                lastAction = VoiceV16Policy.SILENT_ALWAYS_ACTION,
                lastMatched = "-",
                lastElapsedMs = 0L,
                duplicateLabels = emptyList(),
                duplicateNote = "",
                logs = listOf(merged) + current.logs.drop(1)
            )
        } else {
            val entry = VoiceLogEntry(
                atMillis = now,
                heard = "-",
                matched = "-",
                action = VoiceV16Policy.SILENT_ALWAYS_ACTION,
                elapsedMs = 0L,
                success = true,
                note = VoiceV16Policy.silentAlwaysNote(1),
                candidates = current.candidates,
                stateText = current.stateText,
                info = true
            )
            current.copy(
                stateText = entry.note,
                lastAction = VoiceV16Policy.SILENT_ALWAYS_ACTION,
                lastMatched = "-",
                lastElapsedMs = 0L,
                duplicateLabels = emptyList(),
                duplicateNote = "",
                logs = (listOf(entry) + current.logs).take(MAX_LOGS)
            )
        }
    }

    /**
     * 1.2.14 v19: 실행 결과가 아닌 짧은 진단 안내(예: 헤드셋 마이크 라우팅)를 최근 기록에만 남깁니다.
     * 상시 듣기처럼 짧은 간격으로 세션이 다시 시작될 때 같은 줄이 쌓이지 않도록,
     * 바로 위 기록과 동작·안내가 같으면 새 항목을 만들지 않고 시각만 갱신합니다.
     */
    fun publishInfo(action: String, note: String) = _state.update { current ->
        val now = System.currentTimeMillis()
        val top = current.logs.firstOrNull()
        if (top != null && top.info && top.action == action && top.note == note) {
            current.copy(logs = listOf(top.copy(atMillis = now)) + current.logs.drop(1))
        } else {
            val entry = VoiceLogEntry(
                atMillis = now,
                heard = "-",
                matched = "-",
                action = action,
                elapsedMs = 0L,
                success = true,
                note = note,
                candidates = emptyList(),
                stateText = current.stateText,
                info = true
            )
            current.copy(logs = (listOf(entry) + current.logs).take(MAX_LOGS))
        }
    }

    fun resetIdle() = _state.update {
        it.copy(
            kind = KIND_IDLE,
            stateText = "대기",
            rmsDb = 0f,
            duplicateLabels = emptyList(),
            duplicateNote = ""
        )
    }

    fun clearLogs() = _state.update { it.copy(logs = emptyList()) }
}
