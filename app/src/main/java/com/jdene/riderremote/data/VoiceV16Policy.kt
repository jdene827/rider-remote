package com.jdene.riderremote.data

/**
 * 1.2.14 v16: 로그 가시화·실패 3단계 구분의 **순수 판정·문구 정책** (`#2351`·`#2358`·`#2362`).
 *
 * Android API 를 쓰지 않아 JVM 단위 테스트로 확인합니다.
 *  - [VoiceFailureStage]: 실패를 `인식 실패` / `제스처 거부` / `제스처 취소` 3단계로 구분한 라벨과 진동 패턴
 *  - [VoiceV16Policy]: 400ms 확정 예약/취소 로그 문구, 상시 듣기 무음 종료 합치기 문구
 */

/**
 * 1.2.14 v16: 보이스 터치 실패 3단계.
 *
 * - [RECOGNITION_FAILED] **인식 실패** — 후보 없음 / 일치 없음 / 듣기 시간 초과 / 인식기 오류
 * - [GESTURE_REJECTED] **제스처 거부** — `dispatchGesture`가 `false` 반환, 권한·접근성 미연결,
 *   시스템 전역 동작(`performGlobalAction`) 거부
 * - [GESTURE_CANCELLED] **제스처 취소** — `GestureResultCallback.onCancelled`
 *
 * [vibratePatternMs] 는 `VibrationEffect.createWaveform` 에 그대로 넘기는 진동 패턴입니다
 * (0ms 쉼 → 진동 → 쉼 … 교대, 끝나면 반복 없음).
 *  - 인식 실패: 짧게 1번 (0, 60) — 60ms
 *  - 제스처 거부: 길게 2번 (0, 120, 80, 120) — 240ms
 *  - 제스처 취소: 짧게 3번 (0, 60, 60, 60, 60, 60) — 180ms
 */
enum class VoiceFailureStage(val label: String, val vibratePatternMs: LongArray) {
    RECOGNITION_FAILED("인식 실패", longArrayOf(0L, 60L)),
    GESTURE_REJECTED("제스처 거부", longArrayOf(0L, 120L, 80L, 120L)),
    GESTURE_CANCELLED("제스처 취소", longArrayOf(0L, 60L, 60L, 60L, 60L, 60L));

    /** 최근 기록 note 문구 — `인식 실패: <사유>`, `제스처 거부: <사유>` 처럼 단계 라벨을 앞에 붙입니다. */
    fun note(detail: String): String {
        val d = detail.trim()
        return if (d.isEmpty()) label else "$label: $d"
    }

    /** 진동 패턴의 총 진동 시간(ms) — 파형을 못 쓸 때 대체용. */
    fun totalVibrateMs(): Long = vibratePatternMs.filterIndexed { index, _ -> index % 2 == 1 }.sum()
}

object VoiceV16Policy {

    /** 400ms 확정 예약 로그 — `<단어> → (0.4초 확정 대기)` */
    const val COMMIT_PENDING_LABEL = "(0.4초 확정 대기)"

    /** 400ms 확정 취소 로그 라벨 — `확정 취소: <사유>` */
    const val COMMIT_CANCEL_LABEL = "확정 취소"

    /** 확정 취소 사유 — 새 중간 인식(`onPartialResults`)이 도착해 이전 예약을 취소 */
    const val CANCEL_REASON_NEW_PARTIAL = "새 인식 도착"

    /** 확정 취소 사유 — 최종 결과(`onResults`)가 먼저 와서 예약을 취소 */
    const val CANCEL_REASON_FINAL_RESULT = "최종 결과 도착"

    /** 확정 취소 사유 — 듣기 시간 초과 */
    const val CANCEL_REASON_TIMEOUT = "타임아웃"

    /** 확정 취소 사유 — 세션 자원 정리(`cleanupResources`) */
    const val CANCEL_REASON_CLEANUP = "cleanup"

    /** 확정 취소 사유 — 매칭 직후 세션 정리(`stopNow`) */
    const val CANCEL_REASON_STOP_NOW = "stopNow"

    /** 상시 듣기 무음 종료를 합쳐 남기는 최근 기록의 동작 이름 */
    const val SILENT_ALWAYS_ACTION = "상시 듣기"

    /** 상시 듣기 무음 종료 1회 문구 */
    const val SILENT_ALWAYS_NOTE = "무음 종료"

    /** 상시 듣기 무음 종료 2회 이상 문구 접두 — `무음 종료 x3` */
    const val SILENT_ALWAYS_COUNT_PREFIX = "무음 종료 x"

    /** 400ms 확정 예약 로그 첫 줄 — `<단어> → (0.4초 확정 대기)` */
    fun commitPendingLine(word: String): String = "${word.trim()} → $COMMIT_PENDING_LABEL"

    /** 400ms 확정 취소 로그 문구 — `확정 취소: <사유>` */
    fun commitCancelLine(reason: String): String = "$COMMIT_CANCEL_LABEL: ${reason.trim()}"

    /** `onError` 로 확정 예약이 취소될 때의 사유 — `onError(<코드>): <오류 라벨>` */
    fun cancelReasonOnError(errorCode: Int, errorLabel: String): String =
        "onError($errorCode): ${errorLabel.trim()}"

    /** 상시 듣기 무음 종료 합치기 문구 — 1회는 `무음 종료`, 2회 이상은 `무음 종료 x<횟수>` */
    fun silentAlwaysNote(count: Int): String {
        val n = count.coerceAtLeast(1)
        return if (n <= 1) SILENT_ALWAYS_NOTE else "$SILENT_ALWAYS_COUNT_PREFIX$n"
    }

    /** 최근 기록 note 가 상시 듣기 무음 종료 문구면 그 횟수(1 이상), 아니면 0. */
    fun silentAlwaysCount(note: String): Int {
        val t = note.trim()
        if (t == SILENT_ALWAYS_NOTE) return 1
        if (!t.startsWith(SILENT_ALWAYS_COUNT_PREFIX)) return 0
        val tail = t.removePrefix(SILENT_ALWAYS_COUNT_PREFIX).trim()
        return tail.toIntOrNull()?.takeIf { it >= 1 } ?: 0
    }

    /** 같은 상시 듣기 무음 종료 기록을 합칠지 — 바로 위 기록이 같은 종류의 무음 종료 기록일 때만. */
    fun shouldMergeSilentAlways(topAction: String, topNote: String): Boolean =
        topAction == SILENT_ALWAYS_ACTION && silentAlwaysCount(topNote) > 0
}
