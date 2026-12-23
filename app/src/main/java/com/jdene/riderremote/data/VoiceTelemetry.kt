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
    val note: String = ""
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

    private const val MAX_LOGS = 20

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
                note = note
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
            note = note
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

    /** 매칭 없음·취소·오류처럼 실행하지 못하고 끝난 경우를 기록합니다. */
    fun publishMiss(
        heard: String,
        action: String,
        elapsedMs: Long,
        note: String
    ) = _state.update { current ->
        val entry = VoiceLogEntry(
            atMillis = System.currentTimeMillis(),
            heard = heard,
            matched = "-",
            action = action,
            elapsedMs = elapsedMs,
            success = false,
            note = note
        )
        current.copy(
            kind = KIND_IDLE,
            stateText = note,
            lastHeard = heard.ifBlank { current.lastHeard },
            lastMatched = "-",
            lastAction = action,
            lastElapsedMs = elapsedMs,
            duplicateLabels = emptyList(),
            duplicateNote = "",
            logs = (listOf(entry) + current.logs).take(MAX_LOGS)
        )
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
