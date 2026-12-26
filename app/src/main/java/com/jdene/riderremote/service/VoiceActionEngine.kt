package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.AutoTextSlidePolicy
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroStore
import com.jdene.riderremote.data.OwnAppState
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.VoiceCommandKind
import com.jdene.riderremote.data.VoiceCustomCommand
import com.jdene.riderremote.data.VoiceFailureStage
import com.jdene.riderremote.data.VoiceMatchPolicy
import com.jdene.riderremote.data.VoiceTelemetry
import com.jdene.riderremote.data.perMilleToPx
import com.jdene.riderremote.ui.macroVoiceName
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 1.2.14: 보이스 터치(VOICE) 1차 — 말한 글자를 **현재 화면**에서 찾아 실행하는 엔진.
 *
 * 흐름
 *  1. 보이는 노드(접근성 트리, 자기 앱 제외)를 글자·영역과 함께 모읍니다.
 *  2. `VoiceMatchPolicy.resolve` 로 말한 후보(최대 5개)를 대조합니다.
 *     1.2.14 추가: 사용자 커스텀 음성 명령(단어 → 좌표 탭/스와이프) → 매크로 음성 명령 → 숨은 이름 별칭
 *     → 내장 전역 명령(뒤로/홈/최근 앱/알림창/버튼 이름) → 화면 글자 동적 매칭 순으로 판정합니다.
 *  3. 일치 → 즉시 마이크를 끄고(`VoiceTouchController.stopNow()`)
 *     - "밀어서/슬라이드" 문구가 있는 항목·가로 슬라이더 영역이거나 말이 "밀어서 …"면
 *       **왼쪽→오른쪽 스와이프(dispatchGesture, 420ms)**
 *     - 아니면 접근성 클릭 → 제스처 탭 순서로 누르기
 *     - 내장 전역 명령은 "뒤로"·"홈으로"·"최근 앱"·"알림창" →
 *       GLOBAL_ACTION_BACK · HOME · RECENTS · NOTIFICATIONS (1.2.14 v18: 내장 스와이프 4종 제거)
 *     - 커스텀 명령은 저장한 천분율 좌표(0~1000)를 화면 픽셀로 바꿔 탭/스와이프
 *  4. 같은 이름 항목이 2개 이상이면 그 자리에 `하나 · 둘 · 셋` 배지를 띄우고
 *     한 번 더 짧게 들어 "하나/둘/셋"(또는 "첫번째/두번째/세번째")을 말하게 합니다.
 *  5. 동적 일치가 없으면 기존 `TextButtonClicker` 1·2·3차 폴백으로 한 번 더 찾아 누릅니다.
 *
 * 테스트 모드([VoiceTestEngine])는 같은 판정 로직을 **내장 샘플 화면**에만 적용하고
 * 외부 앱에는 절대 손대지 않습니다.
 */

/** 정상 모드 세션 리스너 — 화면을 찾아 실제로 실행합니다. */
class NormalVoiceSession(private val service: RiderAccessibilityService) : VoiceTouchController.SessionListener {
    override fun onHeard(candidates: List<String>, isFinal: Boolean): Boolean =
        VoiceActionEngine.handleNormal(service, candidates, isFinal, VoiceTouchController.elapsedMs())

    override fun onFinished(reason: String, lastHeard: String) {
        VoiceActionEngine.onSessionFinished(service, reason, lastHeard)
    }
}

object VoiceActionEngine {

    private const val MAX_SCAN_NODES = 800
    private const val MAX_SCAN_DEPTH = 40
    private const val SLIDE_SWIPE_MS = 420L
    private const val TAP_MS = 60L
    private const val DEBOUNCE_MS = 1500L

    /**
     * 1.2.14 v10: 중복 항목(`하나`/`둘`/`셋`) 선택을 기다리는 시간 — `5초` (`#38317` → `#38328` 정정).
     * `취소`/`닫기`/`그만`/`아니` 라고 하면 기다리지 않고 바로 닫습니다.
     */
    const val CHOICE_LISTEN_SECONDS = VoiceMatchPolicy.CHOICE_LISTEN_SECONDS

    /**
     * 1.2.14 v9: 음성 세션을 정리한 직후(`stopNow()` → SpeechRecognizer 해제)에 바로 제스처를 쪼내면
     * 마이크 세션 종료와 겹칩니다. 메인 루퍼에서 잠깐 쉰 뒤 `dispatchGesture`를 보내도록 합니다.
     * (매크로 스와이프 `GestureRunner`와 같은 조건으로 제스처를 보내기 위한 것)
     */
    private const val DISPATCH_SETTLE_DELAY_MS = 120L

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 1.2.14 v9: 실제 활성 창의 패키지명(`rootInActiveWindow`). 비어 있으면 null. */
    fun activeWindowPackage(service: AccessibilityService): String? =
        runCatching {
            service.rootInActiveWindow?.packageName?.toString()?.trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }

    /**
     * 1.2.14 v9: 지금 화면이 우리 앱인지 판별합니다.
     *
     * 1.2.14까지는 `OwnAppState.isForeground`(MainActivity.onResume/onPause)만 믿어서
     * One UI 멀티윈도우·빠른 전환 등에서 `onPause()`가 놓지면 다른 앱 화면인데도 `true`로 굳어
     * 모든 음성 명령이 `Remote Switch 화면에서는 실행하지 않음`으로 막혔습니다.
     * 이제 **실제 활성 창 패키지**를 먼저 보고, 그 값이 있을 때는 그것만 믿습니다.
     */
    fun isOwnAppActive(service: AccessibilityService): Boolean {
        val activePkg = activeWindowPackage(service)
        val ownPkg = runCatching { service.packageName?.toString() }.getOrNull()
        return VoiceMatchPolicy.isOwnAppPackage(activePkg, ownPkg, OwnAppState.isForeground)
    }

    /** 차단 로그 노트 — 감지된 활성 패키지명을 같이 남겨 오차단 디버깅을 쉽게 합니다. */
    private fun ownAppBlockNote(service: AccessibilityService): String {
        val active = activeWindowPackage(service) ?: "null"
        val own = runCatching { service.packageName?.toString() }.getOrNull() ?: "null"
        return service.getString(R.string.diag_reason_own_app_detail, active, own)
    }

    private class Scanned(
        val info: AccessibilityNodeInfo,
        val target: AccessibilityNodeInfo?,
        val node: VoiceMatchPolicy.Node
    )

    /** 1.2.14 수정: 접근성 창 하나의 루트와 그 창의 종류(오버레이 여부·패키지). */
    private class RootWindow(
        val root: AccessibilityNodeInfo,
        val windowId: Int,
        val isOverlayWindow: Boolean,
        val packageName: String
    )

    private var lastExecuteAt = 0L
    private var lastExecutedNorm = ""
    private var pendingChoices: List<Scanned> = emptyList()
    private var pendingForceSwipe: Boolean = false
    private var pendingHeard: String = ""
    private var pendingElapsedMs: Long = 0L
    private var pendingStartedAt: Long = 0L

    private fun cleanCandidates(candidates: List<String>): List<String> =
        candidates.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { VoiceMatchPolicy.normalize(it) }

    // ------------------------------------------------------------------ 정상 모드

    fun handleNormal(
        service: RiderAccessibilityService,
        candidates: List<String>,
        isFinal: Boolean,
        elapsedMs: Long
    ): Boolean {
        val cleaned = cleanCandidates(candidates)
        if (cleaned.isEmpty()) return false

        val now = SystemClock.elapsedRealtime()
        val firstNorm = VoiceMatchPolicy.normalize(cleaned.first())
        if (now - lastExecuteAt < DEBOUNCE_MS && firstNorm == lastExecutedNorm) return false

        val scanned = scanScreen(service)
        val nodes = scanned.map { it.node }
        val store = runCatching { MacroStore(service) }.getOrNull()
        val customCommands = runCatching { store?.voiceCommands() }.getOrNull().orEmpty()
        // 1.2.14 v13: 숨은 이름 별칭 — 말하기 편한 단어로 스캔된 숨은 아이콘 버튼을 누름
        val hiddenAliases = runCatching { store?.voiceHiddenAliases() }.getOrNull().orEmpty()
        // 1.2.14 v17: 음성 명령어(`voiceTrigger`)가 붙은 보드 매크로 — 커스텀 명령 다음 우선순위
        val voiceMacros = runCatching { store?.voiceMacroBindings() }.getOrNull().orEmpty()
        val activePkg = activeWindowPackage(service).orEmpty()

        // 1.2.14: 고정 명령(커스텀 → 매크로 음성 명령 → 숨은 이름 별칭 → 내장 전역 명령 → 같은 글자 클릭 버튼)을 먼저 판정합니다.
        when (val fixed = VoiceMatchPolicy.resolveFixedCommand(
                cleaned, customCommands, nodes, hiddenAliases, activePkg, voiceMacros
            )) {
            is VoiceMatchPolicy.FixedCommand.Custom -> {
                // 1.2.14 v6 수정: 커스텀 좌표 명령은 최종 인식 결과(isFinal)일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                lastExecuteAt = now
                lastExecutedNorm = firstNorm
                executeCustom(service, fixed.command, fixed.heard, elapsedMs)
                return true
            }

            is VoiceMatchPolicy.FixedCommand.MacroVoice -> {
                // 1.2.14 v17: 매크로 음성 명령도 최종 인식 결과(isFinal)일 때만 실행합니다(v12/v16 가드 유지).
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                lastExecuteAt = now
                lastExecutedNorm = firstNorm
                executeVoiceMacro(service, fixed.binding, fixed.alias, fixed.heard, elapsedMs)
                return true
            }

            is VoiceMatchPolicy.FixedCommand.HiddenAlias -> {
                // 1.2.14 v13: 숨은 이름 별칭도 최종 인식 결과(isFinal)에서만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                when (val res = fixed.resolution) {
                    is VoiceMatchPolicy.Resolution.Match -> {
                        val chosen = scanned.getOrNull(res.match.index)
                        if (chosen != null) {
                            VoiceTouchController.stopNow()
                            lastExecuteAt = now
                            lastExecutedNorm = firstNorm
                            execute(
                                service, chosen, res.forceSwipe, fixed.heard,
                                fixed.alias.targetHiddenName, elapsedMs
                            )
                            return true
                        }
                    }

                    is VoiceMatchPolicy.Resolution.Duplicate -> {
                        VoiceTouchController.stopNow()
                        lastExecuteAt = now
                        lastExecutedNorm = firstNorm
                        startChoiceSession(service, scanned, res, elapsedMs)
                        return true
                    }

                    is VoiceMatchPolicy.Resolution.NoMatch -> {
                        // 별칭 단어는 맞았지만 지금 화면에 대상 버튼이 없습니다.
                        // 엉뚱한 일반 화면 매칭으로 넘기지 않고 바로 안내합니다.
                        VoiceTouchController.stopNow()
                        lastExecuteAt = now
                        lastExecutedNorm = firstNorm
                        VoiceTelemetry.publishMiss(
                            heard = fixed.heard,
                            action = service.getString(R.string.voice_action_hidden_alias),
                            elapsedMs = elapsedMs,
                            note = service.getString(
                                R.string.voice_note_hidden_alias_not_found,
                                fixed.alias.targetHiddenName
                            )
                        )
                        VoiceTouchController.vibrate(service, 90L)
                        VoiceOverlay.showNotice(
                            service,
                            service.getString(
                                R.string.voice_overlay_hidden_alias_not_found,
                                fixed.alias.targetHiddenName
                            ),
                            2200L,
                            VoiceOverlay.NoticeStyle.ERROR
                        )
                        return true
                    }
                }
            }

            is VoiceMatchPolicy.FixedCommand.Builtin -> {
                // 1.2.14 v6 수정: 내장 전역 명령은 최종 인식 결과(isFinal)일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                lastExecuteAt = now
                lastExecutedNorm = firstNorm
                executeBuiltin(service, fixed.action, fixed.heard, elapsedMs)
                return true
            }

            is VoiceMatchPolicy.FixedCommand.ScreenButton -> {
                // 1.2.14 v7 수정: 같은 글자의 화면 버튼 분기도 최종 인식 결과(isFinal)일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                when (val res = fixed.resolution) {
                    is VoiceMatchPolicy.Resolution.Match -> {
                        VoiceTouchController.stopNow()
                        lastExecuteAt = now
                        lastExecutedNorm = firstNorm
                        val chosen = scanned.getOrNull(res.match.index)
                        if (chosen != null) {
                            execute(
                                service, chosen, res.forceSwipe, res.heard,
                                res.match.node.text, elapsedMs
                            )
                            return true
                        }
                    }

                    is VoiceMatchPolicy.Resolution.Duplicate -> {
                        VoiceTouchController.stopNow()
                        lastExecuteAt = now
                        lastExecutedNorm = firstNorm
                        startChoiceSession(service, scanned, res, elapsedMs)
                        return true
                    }

                    else -> Unit
                }
            }

            null -> Unit
        }

        when (val resolution = VoiceMatchPolicy.resolve(cleaned, nodes)) {
            is VoiceMatchPolicy.Resolution.NoMatch -> {
                if (isFinal) {
                    val slideIntent = cleaned.any { VoiceMatchPolicy.hasSlideIntent(it) }
                    if (!slideIntent && tryTextButtonFallback(service, cleaned, elapsedMs)) return true
                }
                return false
            }

            is VoiceMatchPolicy.Resolution.Match -> {
                // 1.2.14 v12 수정(`#38456`): 일반 화면 글자 매칭도 최종 인식 결과(isFinal)일 때만 실행합니다.
                // 중간 인식("버튼", "신규…")이 `신규배차` 같은 엉뚱한 버튼을 즉시 탭하던 오클릭을 막습니다.
                if (!VoiceMatchPolicy.canExecuteResolution(resolution, isFinal)) return false
                VoiceTouchController.stopNow()
                lastExecuteAt = now
                lastExecutedNorm = firstNorm
                val chosen = scanned[resolution.match.index]
                execute(
                    service, chosen, resolution.forceSwipe, resolution.heard,
                    resolution.match.node.text, elapsedMs
                )
                return true
            }

            is VoiceMatchPolicy.Resolution.Duplicate -> {
                // 1.2.14 v12 수정(`#38456`): 중복 선택 배지도 최종 인식 결과(isFinal)에서만 띄웁니다.
                if (!VoiceMatchPolicy.canExecuteResolution(resolution, isFinal)) return false
                VoiceTouchController.stopNow()
                lastExecuteAt = now
                lastExecutedNorm = firstNorm
                startChoiceSession(service, scanned, resolution, elapsedMs)
                return true
            }
        }
    }

    fun onSessionFinished(service: AccessibilityService, reason: String, lastHeard: String) {
        VoiceTelemetry.clearDuplicates()
        // 1.2.14 v16: 후보 없음·일치 없음·듣기 시간 초과·인식기 오류로 세션이 끝나면 `인식 실패` 단계다.
        notifyFailureStage(
            context = service,
            service = service,
            heard = lastHeard,
            action = service.getString(R.string.voice_action_none),
            elapsedMs = VoiceTouchController.elapsedMs(),
            stage = VoiceFailureStage.RECOGNITION_FAILED,
            detail = reason,
            overlayMessage = service.getString(R.string.voice_overlay_recognition_failed)
        )
    }

    /** 1.2.14: 동적 일치가 없을 때 기존 1·2·3차 글자 인식 폴백을 그대로 이용합니다. */
    private fun tryTextButtonFallback(
        service: AccessibilityService,
        candidates: List<String>,
        elapsedMs: Long
    ): Boolean {
        for (c in candidates) {
            val label = c.trim()
            if (label.isEmpty()) continue
            val status = runCatching {
                TextButtonClicker.clickWithResult(service, listOf(label)) { x, y ->
                    ExecutionVisual.tap(service, x, y, service.getString(R.string.voice_visual_tap, label))
                }
            }.getOrDefault(TextButtonClicker.ClickStatus.TEXT_NOT_FOUND)
            val clicked = status == TextButtonClicker.ClickStatus.CLICKED_PRIMARY ||
                status == TextButtonClicker.ClickStatus.CLICKED_FALLBACK ||
                status == TextButtonClicker.ClickStatus.CLICKED_FALLBACK_TEXT
            if (clicked) {
                VoiceTouchController.stopNow()
                VoiceTouchController.vibrate(service, 45L)
                VoiceFloatingButton.flashDone()
                val actionText = when (status) {
                    TextButtonClicker.ClickStatus.CLICKED_PRIMARY ->
                        service.getString(R.string.voice_action_click_primary)
                    TextButtonClicker.ClickStatus.CLICKED_FALLBACK ->
                        service.getString(R.string.voice_action_click_fallback)
                    else -> service.getString(R.string.voice_action_click_text)
                }
                VoiceTelemetry.publishResult(
                    heard = label,
                    matched = label,
                    action = actionText,
                    elapsedMs = elapsedMs,
                    success = true,
                    note = service.getString(R.string.voice_note_text_fallback)
                )
                return true
            }
        }
        return false
    }

    private fun startChoiceSession(
        service: RiderAccessibilityService,
        scanned: List<Scanned>,
        resolution: VoiceMatchPolicy.Resolution.Duplicate,
        elapsedMs: Long
    ) {
        val choices = resolution.choices.take(VoiceMatchPolicy.MAX_DUPLICATE_CHOICES)
        pendingChoices = choices.map { scanned[it.index] }
        pendingForceSwipe = resolution.forceSwipe
        pendingHeard = resolution.heard
        pendingElapsedMs = elapsedMs
        pendingStartedAt = SystemClock.elapsedRealtime()

        val labels = VoiceMatchPolicy.CHOICE_LABELS.take(choices.size)
        val dupNote = choices.joinToString(" | ") {
            VoiceMatchPolicy.describeMatchForTelemetry(it.node)
        }
        VoiceTelemetry.setDuplicates(
            labels,
            service.getString(R.string.voice_state_choosing, choices.size),
            dupNote
        )
        val badges = choices.mapIndexed { index, match ->
            VoiceOverlay.ChoiceBadge(
                bounds = match.node.bounds,
                label = labels.getOrElse(index) { "" }
            )
        }
        // 1.2.14 v10: 하단 안내 문구(토스트처럼 보이던 amber 알약)를 띄우지 않고 배지만 띄워
        // 배지 글자가 가려지지 않게 합니다. (`#38317`)
        VoiceOverlay.showChoices(service, badges, "")
        VoiceTouchController.vibrate(service, 40L)

        // 1.2.14 v10: 중복 선택 대기 시간은 딱 5초 (`#38328`). `취소`·` 닫기`·`그만`·`아니` 로 바로 닫습니다.
        val seconds = CHOICE_LISTEN_SECONDS

        val result = VoiceTouchController.start(
            context = service,
            service = service,
            listenSeconds = seconds,
            testMode = false,
            listener = object : VoiceTouchController.SessionListener {
                override fun onHeard(candidates: List<String>, isFinal: Boolean): Boolean {
                    for (c in cleanCandidates(candidates)) {
                        // 1.2.14 v10: `취소`/`닫기`/`그만`/`아니` → 배지를 즉시 닫고 선택 세션을 취소합니다. (`#38328`)
                        if (VoiceMatchPolicy.isChoiceCancel(c)) {
                            val elapsed = pendingElapsedMs +
                                (SystemClock.elapsedRealtime() - pendingStartedAt).coerceAtLeast(0L)
                            VoiceTouchController.stopNow()
                            VoiceOverlay.hide()
                            VoiceTelemetry.clearDuplicates()
                            VoiceTelemetry.publishMiss(
                                heard = c,
                                action = service.getString(R.string.voice_action_choose),
                                elapsedMs = elapsed,
                                note = service.getString(R.string.voice_note_choice_cancelled)
                            )
                            return true
                        }
                        val index = VoiceMatchPolicy.parseChoiceIndex(c) ?: continue
                        VoiceTouchController.stopNow()
                        val elapsed = pendingElapsedMs +
                            (SystemClock.elapsedRealtime() - pendingStartedAt).coerceAtLeast(0L)
                        val chosen = pendingChoices.getOrNull(index)
                        if (chosen == null) {
                            VoiceTelemetry.publishMiss(
                                heard = c,
                                action = service.getString(R.string.voice_action_choose),
                                elapsedMs = elapsed,
                                note = service.getString(R.string.voice_note_choice_out_of_range)
                            )
                            return true
                        }
                        val label = labels.getOrElse(index) { "" }
                        execute(
                            service, chosen, pendingForceSwipe, c,
                            "${chosen.node.text} ($label)", elapsed
                        )
                        return true
                    }
                    return false
                }

                override fun onFinished(reason: String, lastHeard: String) {
                    VoiceOverlay.hide()
                    VoiceTelemetry.clearDuplicates()
                    // 1.2.14 v16: 중복 선택 대기 중 시간 초과·오류로 끝난 것도 `인식 실패` 단계다.
                    notifyFailureStage(
                        context = service,
                        service = service,
                        heard = lastHeard,
                        action = service.getString(R.string.voice_action_choose),
                        elapsedMs = pendingElapsedMs,
                        stage = VoiceFailureStage.RECOGNITION_FAILED,
                        detail = reason,
                        overlayMessage = service.getString(R.string.voice_overlay_recognition_failed)
                    )
                }
            }
        )
        if (result != VoiceTouchController.StartResult.STARTED) {
            VoiceOverlay.hide()
            VoiceTelemetry.clearDuplicates()
            VoiceTelemetry.publishMiss(
                heard = pendingHeard,
                action = service.getString(R.string.voice_action_choose),
                elapsedMs = elapsedMs,
                note = service.getString(
                    R.string.voice_note_choice_start_failed,
                    if (result == VoiceTouchController.StartResult.FAILED) {
                        VoiceTouchController.lastFailureReason ?: result.name
                    } else {
                        result.name
                    }
                )
            )
        }
    }

    // ------------------------------------------------------------------ 실행

    private fun execute(
        service: AccessibilityService,
        item: Scanned,
        forceSwipe: Boolean,
        heard: String,
        matchedText: String,
        elapsedMs: Long
    ) {
        if (isOwnAppActive(service)) {
            VoiceTelemetry.publishMiss(
                heard = heard,
                action = service.getString(R.string.voice_action_none),
                elapsedMs = elapsedMs,
                note = ownAppBlockNote(service)
            )
            return
        }
        val (screenW, screenH) = DisplayGeometry.sizeOf(service)
        val slideByText = rowHasSlideText(item.info) || VoiceMatchPolicy.hasSlideKeyword(item.node.text)
        // 1.2.14 검토 수정: 넓고 낮은 영역이라도 Button 클래스·클릭 가능한 노드에 슬라이드 문구가 없으면
        // 하단 전체폭 '수락' 같은 일반 버튼으로 보고 스와이프 대신 탭으로 처리합니다.
        val sliderArea = VoiceMatchPolicy.shouldTreatAsSliderArea(item.node, screenW, screenH, slideByText)
        val needSlide = forceSwipe || slideByText || sliderArea

        if (needSlide) {
            executeSlide(service, item, heard, matchedText, elapsedMs, screenW, screenH)
        } else {
            executeClick(service, item, heard, matchedText, elapsedMs, screenW, screenH)
        }
    }

    private fun executeSlide(
        service: AccessibilityService,
        item: Scanned,
        heard: String,
        matchedText: String,
        elapsedMs: Long,
        screenW: Float,
        screenH: Float
    ) {
        // 1.2.18 (`#41438`): 조상 중 "폭만 넓은 큰 컨테이너"를 집으면 centerY 가 실제 트랙보다 아래로 처집니다.
        // 가로 슬라이더 트랙 모양(폭 55%↑ · 높이 11%↓ · 글자 중심 포함)을 우선 고르고,
        // 없으면 글자 중심을 포함하는 낮은 컨테이너까지만 허용합니다.
        val bar = findSlideBounds(item.info, screenW, screenH)
        if (bar.width() <= 0 || bar.height() <= 0) {
            VoiceTelemetry.publishMiss(
                heard, service.getString(R.string.voice_action_slide), elapsedMs,
                service.getString(R.string.diag_reason_unknown)
            )
            notifySlideFailed(service)
            return
        }
        val startX = (bar.left + bar.width() * AutoTextSlidePolicy.TRACK_START_INSET_RATIO)
            .coerceIn(0f, (screenW - 1f).coerceAtLeast(0f))
        val endX = (bar.right - bar.width() * AutoTextSlidePolicy.TRACK_END_INSET_RATIO)
            .coerceIn(0f, (screenW - 1f).coerceAtLeast(0f))
        // 1.2.19: 가로는 bar(트랙) 기준 left+12% → right−10% 그대로, 세로 y 는 매칭된 글자(own) 기준 —
        // own 이 한 줄 높이(화면 12% 이하)이고 own.centerY 가 bar.top..bar.bottom 안이면 own.centerY,
        // 아니면 bar.centerY 를 씁니다. (아래쪽 여백이 붙은 트랙에서 글자보다 아래로 밀리던 문제)
        val nodeRect = Rect()
        runCatching { item.info.getBoundsInScreen(nodeRect) }
        val ownCenterY = nodeRect.exactCenterY()
        val anchorY = ownCenterY.takeIf {
            !nodeRect.isEmpty &&
                nodeRect.height() <= screenH * AutoTextSlidePolicy.ANCHOR_Y_MAX_HEIGHT_RATIO &&
                ownCenterY >= bar.top && ownCenterY <= bar.bottom
        }
        val y = (anchorY ?: bar.exactCenterY()).coerceIn(0f, (screenH - 1f).coerceAtLeast(0f))
        if (endX <= startX) {
            VoiceTelemetry.publishMiss(
                heard, service.getString(R.string.voice_action_slide), elapsedMs,
                service.getString(R.string.diag_reason_unknown)
            )
            notifySlideFailed(service)
            return
        }
        // 1.2.18: 실기기 확인용 — 매칭 글자·영역·고른 트랙·실제 좌표를 최근 기록 note 에 남깁니다.
        val nodeIntRect = VoiceMatchPolicy.IntRect(nodeRect.left, nodeRect.top, nodeRect.right, nodeRect.bottom)
        val trackIntRect = bar.takeIf {
            it.width() >= screenW * AutoTextSlidePolicy.TRACK_MIN_WIDTH_RATIO &&
                it.height() <= screenH * AutoTextSlidePolicy.TRACK_MAX_HEIGHT_RATIO
        }?.let { VoiceMatchPolicy.IntRect(it.left, it.top, it.right, it.bottom) }
        val slideDetail = AutoTextSlidePolicy.swipeLogNote(
            item.node.text,
            nodeIntRect,
            trackIntRect,
            ScreenPoint(startX, y),
            ScreenPoint(endX, y)
        )
        val debug = VoiceMatchPolicy.swipeDebugText(startX, y, endX, y, screenW, screenH) +
            " · " + slideDetail
        // 1.2.14 v6 수정: 호출 시점에는 미리보기(시각화)만 보여 주고 성공 진동은 내지 않습니다.
        ExecutionVisual.swipe(
            service, startX, y, endX, y,
            service.getString(R.string.voice_visual_swipe, matchedText)
        )
        dispatchGestureWithFeedback(
            service,
            swipeGesture(startX, y, endX, y, SLIDE_SWIPE_MS),
            heard,
            matchedText,
            service.getString(R.string.voice_action_slide),
            elapsedMs,
            debug,
            debug
        )
    }

    /** 1.2.14: 스와이프 실패(취소·거부·경계 없음) 안내 — 진동 + 짧은 오버레이 문구 */
    private fun notifySlideFailed(service: AccessibilityService) {
        VoiceTouchController.vibrate(service, 90L)
        VoiceOverlay.showNotice(
            service,
            service.getString(R.string.voice_overlay_slide_failed),
            2200L
        )
    }

    private fun executeClick(
        service: AccessibilityService,
        item: Scanned,
        heard: String,
        matchedText: String,
        elapsedMs: Long,
        screenW: Float,
        screenH: Float
    ) {
        val target = item.target
        val tryNodes = ArrayList<AccessibilityNodeInfo>()
        target?.let { tryNodes.add(it) }
        tryNodes.add(item.info)
        findClickableAncestor(item.info)?.let { tryNodes.add(it) }
        var nodeClicked = false
        for (node in tryNodes) {
            val ok = runCatching {
                node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }.getOrDefault(false)
            if (ok) {
                nodeClicked = true
                break
            }
        }
        // 1.2.14 검토 수정: 제스처 탭 폴백 좌표는 큰 조상 컨테이너(target)가 아니라
        // 말한 노드(item.info)의 중심으로 둡니다. (item.node.bounds 가 item.info 의 화면 영역입니다.)
        val textBounds = item.node.bounds
        val cx = textBounds.centerX.coerceIn(0f, (screenW - 1f).coerceAtLeast(0f))
        val cy = textBounds.centerY.coerceIn(0f, (screenH - 1f).coerceAtLeast(0f))
        val actionText = service.getString(R.string.voice_action_click)

        // 1.2.14 v6 수정: 호출 시점에는 미리보기만 보여 주고, 성공 진동·로그는 실제로 눌린 뒤에만 냅니다.
        ExecutionVisual.tap(service, cx, cy, service.getString(R.string.voice_visual_tap, matchedText))
        if (nodeClicked) {
            // 접근성 노드 클릭은 performAction 반환값이 곧 실제 성공 결과입니다.
            VoiceTouchController.vibrate(service, 45L)
            showGestureDone()
            VoiceTelemetry.publishResult(heard, matchedText, actionText, elapsedMs, true)
            return
        }
        // 탭 폴백(제스처): 성공 피드백은 onCompleted 에서만, 실패는 onCancelled/거부에서 즉시 표시합니다.
        dispatchGestureWithFeedback(
            service,
            tapGesture(cx, cy),
            heard,
            matchedText,
            actionText,
            elapsedMs,
            ""
        )
    }

    // ------------------------------------------------------------------ 1.2.14: 커스텀·내장 명령 실행

    /** 사용자 커스텀 명령 — 저장한 천분율 좌표(0~1000)를 화면 픽셀로 바꿔 탭하거나 스와이프합니다. */
    private fun executeCustom(
        service: AccessibilityService,
        command: VoiceCustomCommand,
        heard: String,
        elapsedMs: Long
    ) {
        if (isOwnAppActive(service)) {
            VoiceTelemetry.publishMiss(
                heard = heard,
                action = service.getString(R.string.voice_action_none),
                elapsedMs = elapsedMs,
                note = ownAppBlockNote(service)
            )
            return
        }
        val (screenW, screenH) = DisplayGeometry.sizeOf(service)
        val label = command.phrase.trim().ifBlank { heard }

        // 1.2.14 v6 수정: 저장 당시 화면 방향·크기와 지금 화면이 크게 다르면 실행하지 않고 안내합니다.
        // 1.2.14 v7 수정: 저장 당시 화면 크기를 기록하지 않은 예전 저장분(0 이하)도 자동 실행하지 않고
        // "화면 크기 정보가 없어 좌표를 다시 저장해 주세요" 알약·로그로 안내합니다.
        val screenCheck = VoiceMatchPolicy.checkCustomCommandScreen(
            command.screenWidth, command.screenHeight, screenW, screenH
        )
        if (!VoiceMatchPolicy.isCustomScreenCheckAllowed(screenCheck)) {
            val legacyMissing = screenCheck == VoiceMatchPolicy.CustomScreenCheck.LEGACY_UNSPECIFIED
            val actionText = service.getString(
                if (legacyMissing) R.string.voice_action_custom_blocked_legacy
                else R.string.voice_action_custom_blocked
            )
            VoiceTelemetry.publishMiss(
                heard, actionText, elapsedMs,
                service.getString(
                    if (legacyMissing) R.string.voice_note_custom_screen_legacy
                    else R.string.voice_note_custom_screen_mismatch
                )
            )
            VoiceTouchController.vibrate(service, 90L)
            VoiceOverlay.showNotice(
                service,
                service.getString(
                    if (legacyMissing) R.string.voice_overlay_custom_size_missing
                    else R.string.voice_overlay_custom_screen_changed
                ),
                2600L,
                VoiceOverlay.NoticeStyle.ERROR
            )
            return
        }

        val start = command.start.perMilleToPx(screenW, screenH)
        val maxX = (screenW - 1f).coerceAtLeast(0f)
        val maxY = (screenH - 1f).coerceAtLeast(0f)
        val sx = start.x.coerceIn(0f, maxX)
        val sy = start.y.coerceIn(0f, maxY)
        val note = service.getString(R.string.voice_note_custom)

        when (command.kind) {
            VoiceCommandKind.TAP -> {
                // 1.2.14 v6 수정: 호출 시점엔 미리보기만, 성공 진동·로그·알약은 onCompleted 에서만.
                ExecutionVisual.tap(
                    service, sx, sy,
                    service.getString(R.string.voice_visual_custom_tap, label)
                )
                val action = service.getString(
                    R.string.voice_action_custom_tap, sx.roundToInt(), sy.roundToInt()
                )
                dispatchGestureWithFeedback(
                    service, tapGesture(sx, sy), heard, label, action, elapsedMs, note
                )
            }

            VoiceCommandKind.SWIPE -> {
                val end = command.end.perMilleToPx(screenW, screenH)
                val ex = end.x.coerceIn(0f, maxX)
                val ey = end.y.coerceIn(0f, maxY)
                if (abs(ex - sx) < 1f && abs(ey - sy) < 1f) {
                    VoiceTelemetry.publishMiss(
                        heard, service.getString(R.string.voice_action_custom_swipe_short),
                        elapsedMs,
                        VoiceMatchPolicy.swipeDebugNote("same_point", sx, sy, ex, ey, screenW, screenH)
                    )
                    notifySlideFailed(service)
                    return
                }
                ExecutionVisual.swipe(
                    service, sx, sy, ex, ey,
                    service.getString(R.string.voice_visual_custom_swipe, label)
                )
                val action = service.getString(
                    R.string.voice_action_custom_swipe,
                    sx.roundToInt(), sy.roundToInt(), ex.roundToInt(), ey.roundToInt()
                )
                dispatchGestureWithFeedback(
                    service, swipeGesture(sx, sy, ex, ey, SLIDE_SWIPE_MS),
                    heard, label, action, elapsedMs, note,
                    VoiceMatchPolicy.swipeDebugText(sx, sy, ex, ey, screenW, screenH)
                )
            }
        }
    }

    /**
     * 1.2.14 v17: 매크로 음성 명령 실행 — 
     * 물리 리모콘 버튼과 **같은 기존 매크로 실행 경로**([GestureRunner.run])를 그대로 호출합니다.
     * `TAP`·`SWIPE`·`AUTO_TEXT`·`LAUNCH_APP`·`BACK` 이 그대로 동작합니다.
     *
     *  - `ActionType.VOICE` 는 음성으로 다시 부를 수 없습니다(재귀 실행 금지 — 정책에서도 제외하지만 방어).
     *  - 성공하면 `매크로: <이름>` 으로 최근 기록에 남깁니다.
     *  - 다른 음성 제스처처럼 마이크 세션이 정리될 틈을 주려고 [DISPATCH_SETTLE_DELAY_MS] 뒤에 실행합니다.
     */
    private fun executeVoiceMacro(
        service: RiderAccessibilityService,
        binding: MacroBinding,
        alias: String,
        heard: String,
        elapsedMs: Long
    ) {
        if (isOwnAppActive(service)) {
            VoiceTelemetry.publishMiss(
                heard = heard,
                action = service.getString(R.string.voice_action_none),
                elapsedMs = elapsedMs,
                note = ownAppBlockNote(service)
            )
            return
        }
        if (binding.actionType == ActionType.VOICE) {
            VoiceTelemetry.publishMiss(
                heard = heard,
                action = service.getString(R.string.voice_action_none),
                elapsedMs = elapsedMs,
                note = service.getString(R.string.voice_note_macro_voice_blocked)
            )
            return
        }
        val macroName = macroVoiceName(service, binding)
        val action = service.getString(R.string.voice_action_macro, macroName)
        val note = service.getString(R.string.voice_note_macro) + " · " + alias
        mainHandler.postDelayed({
            val result = runCatching {
                GestureRunner.run(service, binding) { asyncResult ->
                    publishVoiceMacroResult(service, heard, macroName, action, elapsedMs, note, asyncResult)
                }
            }.getOrElse { error ->
                GestureRunner.ExecutionResult(
                    status = GestureRunner.Status.FAILED,
                    reason = error.message ?: error.javaClass.simpleName
                )
            }
            when (result.status) {
                GestureRunner.Status.EXECUTED ->
                    publishVoiceMacroResult(service, heard, macroName, action, elapsedMs, note, result)
                GestureRunner.Status.CANCELLED -> notifyVoiceMacroFailed(
                    service, heard, action, elapsedMs,
                    VoiceFailureStage.GESTURE_CANCELLED,
                    macroFailureDetail(service, result),
                    service.getString(R.string.voice_overlay_gesture_cancelled)
                )
                GestureRunner.Status.FAILED -> notifyVoiceMacroFailed(
                    service, heard, action, elapsedMs,
                    VoiceFailureStage.GESTURE_REJECTED,
                    macroFailureDetail(service, result),
                    service.getString(R.string.voice_overlay_gesture_rejected)
                )
                GestureRunner.Status.PENDING -> Unit
            }
        }, DISPATCH_SETTLE_DELAY_MS)
    }

    /** 1.2.14 v17: 매크로 실행 결과(완료/취소/거부)를 음성 피드백·최근 기록으로 남깁니다. */
    private fun publishVoiceMacroResult(
        service: RiderAccessibilityService,
        heard: String,
        macroName: String,
        action: String,
        elapsedMs: Long,
        note: String,
        result: GestureRunner.ExecutionResult
    ) {
        when (result.status) {
            GestureRunner.Status.EXECUTED -> {
                VoiceTouchController.vibrate(service, 45L)
                showGestureDone()
                VoiceTelemetry.publishResult(heard, macroName, action, elapsedMs, true, note)
            }
            GestureRunner.Status.CANCELLED -> notifyVoiceMacroFailed(
                service, heard, action, elapsedMs,
                VoiceFailureStage.GESTURE_CANCELLED,
                macroFailureDetail(service, result),
                service.getString(R.string.voice_overlay_gesture_cancelled)
            )
            GestureRunner.Status.FAILED -> notifyVoiceMacroFailed(
                service, heard, action, elapsedMs,
                VoiceFailureStage.GESTURE_REJECTED,
                macroFailureDetail(service, result),
                service.getString(R.string.voice_overlay_gesture_rejected)
            )
            GestureRunner.Status.PENDING -> Unit
        }
    }

    private fun macroFailureDetail(service: AccessibilityService, result: GestureRunner.ExecutionResult): String =
        result.reason ?: result.note ?: service.getString(R.string.diag_reason_unknown)

    private fun notifyVoiceMacroFailed(
        service: RiderAccessibilityService,
        heard: String,
        action: String,
        elapsedMs: Long,
        stage: VoiceFailureStage,
        detail: String,
        overlayMessage: String
    ) {
        notifyFailureStage(
            context = service,
            service = service,
            heard = heard,
            action = action,
            elapsedMs = elapsedMs,
            stage = stage,
            detail = detail,
            overlayMessage = overlayMessage
        )
    }

    /** 내장 전역 명령 — 뒤로가기 / 홈 / 최근 앱 / 알림창 / 버튼 이름. (1.2.14 v18: 내장 스와이프 4종 제거) */
    private fun executeBuiltin(
        service: RiderAccessibilityService,
        action: VoiceMatchPolicy.VoiceBuiltin,
        heard: String,
        elapsedMs: Long
    ) {
        // 1.2.14 v12 수정(`#38505`): 전역 동작 4종은 자사 앱(보이스 탭)에서도 바로 실행을 허용합니다.
        // `INSPECT_BUTTONS` 만 자사 앱 보호를 유지합니다.
        if (isOwnAppActive(service) && !VoiceMatchPolicy.isBuiltinAllowedInOwnApp(action)) {
            VoiceTelemetry.publishMiss(
                heard = heard,
                action = service.getString(R.string.voice_action_none),
                elapsedMs = elapsedMs,
                note = ownAppBlockNote(service)
            )
            return
        }
        val label = builtinLabel(service, action)
        val note = service.getString(R.string.voice_note_builtin)

        // 1.2.14 v11: 내장 `버튼 이름` — 3초 기다리지 않고 지금 화면의 숨은 버튼 이름을 바로 보여 줍니다.
        // (자사 앱은 위 isOwnAppActive 차단에서 걸러집니다)
        if (action == VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS) {
            val count = VoiceButtonInspector.scanNow(service)
            if (count > 0) {
                VoiceTouchController.vibrate(service, 45L)
                showGestureDone()
                val actionText = service.getString(
                    R.string.voice_action_builtin_inspect_buttons, count
                )
                VoiceTelemetry.publishResult(heard, label, actionText, elapsedMs, true, note)
            } else {
                // scanNow 가 이미 안내 토스트(다른 앱에서 다시 시도 / 찾지 못함)를 띄웠습니다.
                VoiceTelemetry.publishMiss(
                    heard, label, elapsedMs,
                    service.getString(R.string.toast_voice_inspector_empty)
                )
            }
            return
        }

        // 1.2.14 v8: 전역 동작(뒤로·홈·최근 앱·알림창) — performGlobalAction 반환값이 곧 실제 결과입니다.
        val globalAction = VoiceMatchPolicy.globalActionFor(action) ?: return
        val globalCode = when (globalAction) {
            VoiceMatchPolicy.GlobalAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            VoiceMatchPolicy.GlobalAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            VoiceMatchPolicy.GlobalAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            VoiceMatchPolicy.GlobalAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        }
        val ok = runCatching {
            service.performGlobalAction(globalCode)
        }.getOrDefault(false)
        val actionText = service.getString(
            when (globalAction) {
                VoiceMatchPolicy.GlobalAction.BACK -> R.string.voice_action_builtin_back
                VoiceMatchPolicy.GlobalAction.HOME -> R.string.voice_action_builtin_home
                VoiceMatchPolicy.GlobalAction.RECENTS -> R.string.voice_action_builtin_recents
                VoiceMatchPolicy.GlobalAction.NOTIFICATIONS -> R.string.voice_action_builtin_notifications
            }
        )
        if (ok) {
            // performGlobalAction 반환값이 곧 실제 결과이므로 성공했을 때만 성공 피드백을 냅니다.
            VoiceTouchController.vibrate(service, 45L)
            showGestureDone()
            VoiceTelemetry.publishResult(heard, label, actionText, elapsedMs, true, note)
        } else {
            val failedText = service.getString(
                when (globalAction) {
                    VoiceMatchPolicy.GlobalAction.BACK -> R.string.voice_overlay_back_failed
                    VoiceMatchPolicy.GlobalAction.HOME -> R.string.voice_overlay_home_failed
                    VoiceMatchPolicy.GlobalAction.RECENTS -> R.string.voice_overlay_recents_failed
                    VoiceMatchPolicy.GlobalAction.NOTIFICATIONS -> R.string.voice_overlay_notifications_failed
                }
            )
            // 1.2.14 v16: 시스템 전역 동작 거부 → `제스처 거부` 단계
            notifyFailureStage(
                context = service,
                service = service,
                heard = heard,
                action = actionText,
                elapsedMs = elapsedMs,
                stage = VoiceFailureStage.GESTURE_REJECTED,
                detail = service.getString(R.string.diag_reason_gesture_rejected),
                overlayMessage = "${failureStageLabel(service, VoiceFailureStage.GESTURE_REJECTED)} · $failedText"
            )
        }
    }

    /** 실패 사유에 진단 문구(좌표 등)를 덧붙입니다. */
    private fun withDebug(base: String, debug: String): String =
        if (debug.isBlank()) base else "$base · $debug"

    /**
     * 1.2.14 v6 수정: 제스처 실행과 피드백을 실제 결과에 묶습니다.
     *
     * - `onCompleted`: 성공 진동(45ms) · `완료` 알약 · 성공 로그를 여기서만 실행합니다.
     * - `onCancelled` 또는 `dispatchGesture == false`: 실패 사유(취소/거부)와 진단 좌표를
     *   오버레이 알약 · 진동(90ms) · 로그에 즉시 구분해 표시합니다.
     * - 1.2.14 v9: 호출 직후에는 오버레이 창을 새로 붙이지 않고, 음성 세션 정리가 끝날 짬을 주기 위해
     *   메인 루퍼에서 120ms 뒤 `dispatchGesture`를 보냅니다(매크로 스와이프와 같은 조건).
     */
    private fun dispatchGestureWithFeedback(
        service: AccessibilityService,
        gesture: GestureDescription,
        heard: String,
        matched: String,
        action: String,
        elapsedMs: Long,
        note: String,
        debug: String = ""
    ) {
        mainHandler.postDelayed({
            val accepted = runCatching {
                service.dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            // 1.2.14 v6: 성공 피드백(진동·알약·로그)은 완료 콜백 안에서만 실행합니다.
                            // 1.2.14 v10: `완료` 알약 제거 — 플로팅 아이콘 초록 번쩍 1회(300ms)로 대신합니다.
                            VoiceTouchController.vibrate(service, 45L)
                            showGestureDone()
                            VoiceTelemetry.publishResult(
                                heard, matched, action, elapsedMs, true, note
                            )
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            // 1.2.14 v16: 시스템이 제스처를 취소 → `제스처 취소` 단계
                            notifyGestureFailed(
                                service, heard, action, elapsedMs,
                                VoiceFailureStage.GESTURE_CANCELLED,
                                withDebug(service.getString(R.string.diag_reason_gesture_cancelled), debug),
                                service.getString(R.string.voice_overlay_gesture_cancelled)
                            )
                        }
                    },
                    mainHandler
                )
            }.getOrDefault(false)
            if (!accepted) {
                // 1.2.14 v16: dispatchGesture false·권한/접근성 미연결 → `제스처 거부` 단계
                notifyGestureFailed(
                    service, heard, action, elapsedMs,
                    VoiceFailureStage.GESTURE_REJECTED,
                    withDebug(service.getString(R.string.diag_reason_gesture_rejected), debug),
                    service.getString(R.string.voice_overlay_gesture_rejected)
                )
            }
        }, DISPATCH_SETTLE_DELAY_MS)
    }

    /**
     * 1.2.14 v10: 제스처 성공 피드백 — `완료` 알약을 없애고, 플로팅 아이콘이 짧고 깔끔하게
     * 초록 번쩍 1회(300ms 후 복귀) 하도록 합니다. 실제 완료가 확인된 뒤에만 부릅니다.
     */
    private fun showGestureDone() {
        VoiceFloatingButton.flashDone()
    }

    /** 1.2.14 v16: 제스처 실패(취소/거부) — 단계별 라벨·메모·진동 패턴·오버레이로 구분해 남깁니다. */
    private fun notifyGestureFailed(
        service: AccessibilityService,
        heard: String,
        action: String,
        elapsedMs: Long,
        stage: VoiceFailureStage,
        logDetail: String,
        overlayMessage: String
    ) {
        notifyFailureStage(
            context = service,
            service = service,
            heard = heard,
            action = action,
            elapsedMs = elapsedMs,
            stage = stage,
            detail = logDetail,
            overlayMessage = overlayMessage
        )
    }

    // ------------------------------------------------------------------ 화면 노드 읽기

    private fun scanScreen(service: AccessibilityService): List<Scanned> {
        val ownPkg = runCatching { service.packageName?.toString() }.getOrNull()
        val (screenW, screenH) = DisplayGeometry.sizeOf(service)
        val screenHInt = screenH.toInt().coerceAtLeast(1)
        val screenWInt = screenW.toInt().coerceAtLeast(1)
        val out = ArrayList<Scanned>()
        val seen = HashSet<String>()
        for (win in collectRoots(service)) {
            collectVisible(
                win.root, out, seen, ownPkg, screenWInt, screenHInt,
                win.isOverlayWindow, 0
            )
        }
        return out
    }

    /**
     * 1.2.14 수정: `rootInActiveWindow` 와 `service.windows` 를 모을 때
     *  - `windowId` 중복을 건너뛰고,
     *  - 비어 있거나(패키지·내용 없음) 캐시 잔여(창 id와 루트 windowId 불일치)인 루트를 안전하게 거릅니다.
     *  - 각 창이 `TYPE_APPLICATION_OVERLAY`(플로팅 버튼 등)인지 기록합니다.
     */
    private fun collectRoots(service: AccessibilityService): List<RootWindow> {
        val roots = ArrayList<RootWindow>()
        val seen = HashSet<Int>()
        val windows = runCatching { service.windows }.getOrNull()
        val windowTypes = HashMap<Int, Int>()
        if (windows != null) {
            for (w in windows) {
                val id = runCatching { w.id }.getOrNull() ?: continue
                val type = runCatching { w.type }.getOrNull() ?: -1
                val rootPkg = runCatching { w.root?.packageName?.toString() }.getOrNull().orEmpty()
                windowTypes[id] = if (isOverlayWindowType(type, rootPkg)) OVERLAY_TYPE_FLAG else type
            }
        }
        try {
            val active = service.rootInActiveWindow
            if (active != null && isUsableRoot(active)) {
                val id = runCatching { active.windowId }.getOrNull() ?: -1
                val type = if (id >= 0) windowTypes[id] ?: -1 else -1
                roots.add(
                    RootWindow(
                        root = active,
                        windowId = id,
                        isOverlayWindow = type == OVERLAY_TYPE_FLAG,
                        packageName = rootPackage(active)
                    )
                )
                if (id >= 0) seen.add(id)
            }
        } catch (_: Throwable) {
        }
        try {
            if (windows != null) {
                for (w in windows) {
                    val id = runCatching { w.id }.getOrNull() ?: continue
                    if (id < 0 || !seen.add(id)) continue
                    val root = runCatching { w.root }.getOrNull() ?: continue
                    if (!isUsableRoot(root)) continue
                    val rootId = runCatching { root.windowId }.getOrNull() ?: -1
                    // 창 id와 루트의 windowId가 어긋나면 캐시 잔여로 보고 거릅니다.
                    if (rootId >= 0 && rootId != id) continue
                    val type = runCatching { w.type }.getOrNull() ?: -1
                    val pkg = rootPackage(root)
                    roots.add(
                        RootWindow(
                            root = root,
                            windowId = id,
                            isOverlayWindow = isOverlayWindowType(type, pkg),
                            packageName = pkg
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return roots
    }

    private const val OVERLAY_TYPE_FLAG = Int.MIN_VALUE

    /**
     * 1.2.14 v7 수정: 이 창이 앱 오버레이(`TYPE_APPLICATION_OVERLAY`) 창인지 판별합니다.
     *
     * 판별 규칙은 JVM 단위 테스트가 가능한 [VoiceMatchPolicy.isOverlayWindowType] 로 옮겼습니다.
     * `TYPE_SYSTEM` 이면서 SystemUI(`com.android.systemui`·`com.android.systemui.*`)도 아니고
     * `android` 패키지(시스템 권한 다이얼로그)도 아닌 경우만 제3자 오버레이 창으로 봅니다.
     */
    private fun isOverlayWindowType(type: Int, packageName: String): Boolean =
        VoiceMatchPolicy.isOverlayWindowType(type, packageName)

    private fun rootPackage(root: AccessibilityNodeInfo): String =
        runCatching { root.packageName?.toString() }.getOrNull().orEmpty()

    /** 패키지·내용(영역 또는 자식)이 있는 유효한 루트인지. 비어 있거나 캐시 잔여인 창을 거릅니다. */
    private fun isUsableRoot(root: AccessibilityNodeInfo): Boolean {
        if (rootPackage(root).isEmpty()) return false
        val rect = Rect()
        runCatching { root.getBoundsInScreen(rect) }
        val hasBounds = !rect.isEmpty
        val hasChildren = runCatching { root.childCount > 0 }.getOrDefault(false)
        return hasBounds || hasChildren
    }

    private fun collectVisible(
        node: AccessibilityNodeInfo,
        out: MutableList<Scanned>,
        seen: HashSet<String>,
        ownPkg: String?,
        screenW: Int,
        screenH: Int,
        isOverlayWindow: Boolean,
        depth: Int
    ) {
        if (out.size >= MAX_SCAN_NODES || depth > MAX_SCAN_DEPTH) return
        try {
            if (node.isVisibleToUser) {
                val pkg = node.packageName?.toString().orEmpty()
                if (ownPkg.isNullOrEmpty() || pkg != ownPkg) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (!rect.isEmpty) {
                        val bounds = VoiceMatchPolicy.IntRect(rect.left, rect.top, rect.right, rect.bottom)
                        val stale = VoiceMatchPolicy.isSuspiciousStaleBounds(bounds, screenW, screenH)
                        val outsideScreen = rect.left >= screenW || rect.top >= screenH ||
                            rect.right <= 0 || rect.bottom <= 0
                        // 1.2.14 안전선: 일반 앱(One UI Home 등)에서 (0,0) 근처에 붙은 비정상
                        // (캐시 잔여) 노드·화면 밖 노드는 제외합니다. 오버레이 창은 정책에서 중복을 합칩니다.
                        val staleNormal = !isOverlayWindow && stale
                        if (!outsideScreen && !staleNormal) {
                            val target = findClickableTarget(node)
                            val cls = node.className?.toString() ?: ""
                            val isButton = cls.contains("Button", ignoreCase = true)
                            val bottomRatio = (rect.exactCenterY() / screenH.toFloat()).coerceIn(0f, 1f)
                            for (t in nodeTexts(node)) {
                                val key = "$pkg|${t.text}|${rect.toShortString()}|${t.hidden}"
                                if (!seen.add(key)) continue
                                val policyNode = VoiceMatchPolicy.Node(
                                    text = t.text,
                                    bounds = bounds,
                                    clickableLike = target != null,
                                    isButtonClass = isButton,
                                    bottomRatio = bottomRatio,
                                    packageName = pkg,
                                    isOverlayWindow = isOverlayWindow,
                                    isStaleBounds = stale,
                                    hiddenName = t.hidden
                                )
                                out.add(Scanned(node, target, policyNode))
                                if (out.size >= MAX_SCAN_NODES) return
                            }
                        }
                    }
                }
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (out.size >= MAX_SCAN_NODES) return
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                collectVisible(
                    child, out, seen, ownPkg, screenW, screenH,
                    isOverlayWindow, depth + 1
                )
            }
        } catch (_: Throwable) {
        }
    }

    /** 화면 노드 글자 1개 + 숨은 이름 여부. 1.2.14 v10: `node.text`(보이는 글씨)와 숨은 이름을 구분합니다. */
    private data class NodeText(val text: String, val hidden: Boolean)

    @Suppress("DEPRECATION")
    private fun nodeTexts(node: AccessibilityNodeInfo): List<NodeText> = buildList {
        // `node.text` = 화면에 실제로 보이는 글씨 → 1순위 매칭 대상
        runCatching { node.text?.toString() }.getOrNull()?.let { add(NodeText(it, false)) }
        // 아래는 화면에 글씨로 보이지 않는 숨은 이름 → 보이는 글씨 후보가 없을 때만 2순위 폴백
        runCatching { node.contentDescription?.toString() }.getOrNull()?.let { add(NodeText(it, true)) }
        runCatching { node.hintText?.toString() }.getOrNull()?.let { add(NodeText(it, true)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { node.paneTitle?.toString() }.getOrNull()?.let { add(NodeText(it, true)) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { node.stateDescription?.toString() }.getOrNull()?.let { add(NodeText(it, true)) }
        }
    }.map { NodeText(it.text.trim(), it.hidden) }
        .filter { it.text.isNotEmpty() }
        .distinctBy { it.text to it.hidden }

    private fun findClickableTarget(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth <= 6) {
            val c = current
            try {
                if (c.isVisibleToUser) {
                    if (c.isClickable && c.isEnabled) return c
                    val cls = c.className?.toString() ?: ""
                    if (cls.contains("Button", ignoreCase = true) && c.isEnabled) return c
                    if (c.isEnabled && c.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) return c
                }
            } catch (_: Throwable) {
            }
            current = runCatching { c.parent }.getOrNull()
            depth++
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = runCatching { node?.parent }.getOrNull()
        var depth = 0
        while (current != null && depth <= 6) {
            val c = current
            val ok = runCatching { c.isClickable && c.isEnabled }.getOrDefault(false)
            if (ok) return c
            current = runCatching { c.parent }.getOrNull()
            depth++
        }
        return null
    }

    private fun rowHasSlideText(node: AccessibilityNodeInfo): Boolean {
        val keys = listOf("밀어서", "슬라이드", "밀기")
        fun hasKey(value: CharSequence?): Boolean {
            val text = value?.toString() ?: return false
            return keys.any { text.contains(it) }
        }
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth <= 4) {
            val c = current
            try {
                if (hasKey(c.text) || hasKey(c.contentDescription)) return true
                if (depth <= 2) {
                    val parent = c.parent
                    if (parent != null) {
                        val count = parent.childCount
                        for (i in 0 until minOf(count, 30)) {
                            val child = runCatching { parent.getChild(i) }.getOrNull() ?: continue
                            if (hasKey(child.text) || hasKey(child.contentDescription)) return true
                        }
                    }
                }
                current = c.parent
            } catch (_: Throwable) {
                break
            }
            depth++
        }
        return false
    }

    /**
     * 1.2.18 (`#41438`): 밀기 기준 영역 `bar` — 실제 가로 슬라이더 트랙을 우선 고릅니다.
     * (1.2.19: 이 `bar` 는 **가로 시작·끝**과 트랙 진단용이고, 세로 y 는 [executeSlide] 에서 매칭 글자 중심을 우선합니다.)
     *
     * 실제 동작 순서:
     *  1. [AutoTextSlidePolicy.pickSliderTrack]: 폭 ≥ 화면 55% · 높이 ≤ 화면 11% (1.2.18 은 18%) · 글자 세로 중심 포함인
     *     트랙 중 글자와 중심이 가장 가깝고 넓은 것(글자 노드 자체도 후보에 포함).
     *  2. 폴백: 노드 자체가 폭 45%↑ · 높이 11%↓ 인 가로 영역이면 노드 자체.
     *  3. 폴백: 글자 세로 중심을 포함하고 폭 45%↑ · 높이 30%↓ 인 가장 가까운(가까운 조상부터 첫) 조상 —
     *     아래 여백까지 붙은 컨테이너일 수 있어 [executeSlide] 는 이 경우에도 세로 y 를 글자 중심으로 고정합니다.
     *  4. 그래도 없으면 **글자 노드 자체** — 큰 조상(아래 내용 포함)의 centerY 를 쓰지 않습니다.
     */
    private fun findSlideBounds(node: AccessibilityNodeInfo, screenW: Float, screenH: Float): Rect {
        val own = Rect()
        runCatching { node.getBoundsInScreen(own) }
        if (own.isEmpty) return own
        val ownInt = VoiceMatchPolicy.IntRect(own.left, own.top, own.right, own.bottom)
        val ancestors = ArrayList<VoiceMatchPolicy.IntRect>()
        val ancestorRects = ArrayList<Rect>()
        var current = runCatching { node.parent }.getOrNull()
        var depth = 0
        while (current != null && depth < AutoTextSlidePolicy.MAX_TRACK_ANCESTOR_LEVELS) {
            val c = current
            val rect = Rect()
            runCatching { c.getBoundsInScreen(rect) }
            if (!rect.isEmpty) {
                ancestors.add(VoiceMatchPolicy.IntRect(rect.left, rect.top, rect.right, rect.bottom))
                ancestorRects.add(Rect(rect))
            }
            current = runCatching { c.parent }.getOrNull()
            depth++
        }
        AutoTextSlidePolicy.pickSliderTrack(ownInt, ancestors, screenW, screenH)?.let { track ->
            return Rect(track.left, track.top, track.right, track.bottom)
        }
        val maxTrackHeight = (screenH * AutoTextSlidePolicy.TRACK_MAX_HEIGHT_RATIO).toInt().coerceAtLeast(1)
        if (own.width() >= screenW * 0.45f && own.height() <= maxTrackHeight) return own

        val cy = own.exactCenterY()
        val maxContainerHeight = (screenH * AutoTextSlidePolicy.PARENT_CUE_MAX_HEIGHT_RATIO).toInt().coerceAtLeast(1)
        for (r in ancestorRects) {
            if (r.width() >= screenW * 0.45f && r.height() <= maxContainerHeight &&
                cy >= r.top && cy <= r.bottom
            ) {
                return r
            }
        }
        return own
    }

    private fun tapGesture(x: Float, y: Float): GestureDescription {
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_MS)
        return GestureDescription.Builder().addStroke(stroke).build()
    }

    private fun swipeGesture(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        durationMs: Long
    ): GestureDescription {
        val path = Path().apply {
            moveTo(fromX, fromY)
            lineTo(toX, toY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return GestureDescription.Builder().addStroke(stroke).build()
    }
}

// ====================================================================== 1.2.14 v16: 실패 3단계 피드백

/** 1.2.14 v16: 실패 3단계의 지역화 단계 라벨 — 오버레이 알약 문구의 앞부분. */
private fun failureStageLabel(context: Context, stage: VoiceFailureStage): String =
    context.getString(
        when (stage) {
            VoiceFailureStage.RECOGNITION_FAILED -> R.string.voice_fail_stage_recognition
            VoiceFailureStage.GESTURE_REJECTED -> R.string.voice_fail_stage_gesture_rejected
            VoiceFailureStage.GESTURE_CANCELLED -> R.string.voice_fail_stage_gesture_cancelled
        }
    )

/**
 * 1.2.14 v16: 실패 3단계 공통 기록 — 라벨·메모(`<단계>: <사유>`)·진동 패턴·오버레이를 단계별로 구분합니다.
 *  - [VoiceTelemetry.publishMiss] 에 [VoiceFailureStage] 를 넘겨 note 를 `인식 실패: …` 처럼 남기고
 *    상태 문구를 `실패 · <단계>` 로 표시합니다.
 *  - [VoiceTouchController.vibrateFailure] 로 단계별 진동 패턴을 냅니다(1번 / 2번 / 3번).
 *  - 오버레이 알약은 단계 라벨로 시작하는 문구를 보여 줍니다.
 */
private fun notifyFailureStage(
    context: Context?,
    service: AccessibilityService?,
    heard: String,
    action: String,
    elapsedMs: Long,
    stage: VoiceFailureStage,
    detail: String,
    overlayMessage: String
) {
    VoiceTelemetry.publishMiss(
        heard = heard,
        action = action,
        elapsedMs = elapsedMs,
        note = detail,
        failureStage = stage
    )
    if (context != null) VoiceTouchController.vibrateFailure(context, stage)
    if (service != null) {
        VoiceOverlay.showNotice(
            service,
            overlayMessage,
            2400L,
            VoiceOverlay.NoticeStyle.ERROR
        )
    }
}

// ====================================================================== 테스트 모드

/** 내장 명령의 표시 이름(리소스). */
internal fun builtinLabel(context: Context, action: VoiceMatchPolicy.VoiceBuiltin): String =
    context.getString(
        when (action) {
            VoiceMatchPolicy.VoiceBuiltin.BACK -> R.string.voice_builtin_back
            VoiceMatchPolicy.VoiceBuiltin.HOME -> R.string.voice_builtin_home
            VoiceMatchPolicy.VoiceBuiltin.RECENTS -> R.string.voice_builtin_recents
            VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS -> R.string.voice_builtin_notifications
            VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS -> R.string.voice_builtin_inspect_buttons
        }
    )

/** 테스트 모드 세션 리스너 — 내장 샘플 화면에만 적용하고 외부 앱은 건드리지 않습니다. */
class TestVoiceSession(private val appContext: Context) : VoiceTouchController.SessionListener {
    override fun onHeard(candidates: List<String>, isFinal: Boolean): Boolean =
        VoiceTestEngine.handleHeard(appContext, candidates, isFinal, VoiceTouchController.elapsedMs())

    override fun onFinished(reason: String, lastHeard: String) {
        VoiceTestEngine.onFinished(appContext, reason, lastHeard)
    }
}

/**
 * 1.2.14: 고립된 보이스 테스트 화면용 — 외부 배달 앱을 누르지 않고
 * **내장 샘플 화면**(수락 2개 · 거절 · 밀어서 수락 · 확인)으로만 같은 판정 로직을 돌립니다.
 */
object VoiceTestEngine {

    const val MOCK_SCREEN_W = 1080f
    const val MOCK_SCREEN_H = 2400f

    private val mockNodes: List<VoiceMatchPolicy.Node> = listOf(
        VoiceMatchPolicy.Node(
            "수락", VoiceMatchPolicy.IntRect(80, 520, 520, 640),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.24f, packageName = "mock"
        ),
        VoiceMatchPolicy.Node(
            "수락", VoiceMatchPolicy.IntRect(560, 900, 1000, 1020),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.40f, packageName = "mock"
        ),
        VoiceMatchPolicy.Node(
            "거절", VoiceMatchPolicy.IntRect(80, 900, 520, 1020),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.40f, packageName = "mock"
        ),
        VoiceMatchPolicy.Node(
            "확인", VoiceMatchPolicy.IntRect(80, 1300, 520, 1420),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.57f, packageName = "mock"
        ),
        VoiceMatchPolicy.Node(
            "밀어서 수락", VoiceMatchPolicy.IntRect(60, 2000, 1020, 2120),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.86f, packageName = "mock"
        ),
        // 1.2.14 v13: 숨은 이름(contentDescription)만 있는 아이콘 버튼 예시 — 숨은 이름 별칭 데모용
        VoiceMatchPolicy.Node(
            "신규배차_켜기버튼", VoiceMatchPolicy.IntRect(900, 80, 1020, 200),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.06f, packageName = "mock",
            hiddenName = true
        ),
        VoiceMatchPolicy.Node(
            "button-base", VoiceMatchPolicy.IntRect(60, 1800, 180, 1920),
            clickableLike = true, isButtonClass = true, bottomRatio = 0.78f, packageName = "mock",
            hiddenName = true
        )
    )

    private const val MOCK_PACKAGE = "mock"

    private var pendingChoices: List<VoiceMatchPolicy.NodeMatch> = emptyList()
    private var pendingForceSwipe: Boolean = false
    private var pendingHeard: String = ""
    private var baseElapsedMs: Long = 0L
    private var choiceStartedAt: Long = 0L

    private fun cleanCandidates(candidates: List<String>): List<String> =
        candidates.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { VoiceMatchPolicy.normalize(it) }

    fun handleHeard(
        context: Context,
        candidates: List<String>,
        isFinal: Boolean,
        elapsedMs: Long
    ): Boolean {
        val cleaned = cleanCandidates(candidates)
        if (cleaned.isEmpty()) return false

        // 1.2.14: 테스트 모드에서도 커스텀 명령 → 매크로 음성 명령 → 숨은 이름 별칭 → 내장 명령 → 샘플 화면 글자 순으로 같은 판정을 돌립니다.
        val store = runCatching { MacroStore(context) }.getOrNull()
        val commands = runCatching { store?.voiceCommands() }.getOrNull().orEmpty()
        val hiddenAliases = runCatching { store?.voiceHiddenAliases() }.getOrNull().orEmpty()
        // 1.2.14 v17: 테스트 모드에서는 매크로를 실제로 실행하지 않고 판정 결과만 보여 줍니다.
        val voiceMacros = runCatching { store?.voiceMacroBindings() }.getOrNull().orEmpty()
        when (val fixed = VoiceMatchPolicy.resolveFixedCommand(
                cleaned, commands, mockNodes, hiddenAliases, MOCK_PACKAGE, voiceMacros
            )) {
            is VoiceMatchPolicy.FixedCommand.Custom -> {
                // 1.2.14 v6 수정: 테스트 모드에서도 커스텀·내장 명령은 최종 결과일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                val cmd = fixed.command
                val label = cmd.phrase.trim().ifBlank { fixed.heard }
                val action = describeCustomTestAction(context, cmd)
                VoiceTouchController.vibrate(context, 45L)
                VoiceTelemetry.publishResult(
                    heard = fixed.heard,
                    matched = label,
                    action = action,
                    elapsedMs = elapsedMs,
                    success = true,
                    note = context.getString(R.string.voice_note_custom_test_mode)
                )
                return true
            }

            is VoiceMatchPolicy.FixedCommand.MacroVoice -> {
                // 1.2.14 v17: 테스트 모드 — 외부 앱을 건드리지 않고 `매크로: <이름> (테스트)` 만 기록합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                val name = macroVoiceName(context, fixed.binding)
                VoiceTouchController.vibrate(context, 45L)
                VoiceTelemetry.publishResult(
                    heard = fixed.heard,
                    matched = name,
                    action = context.getString(R.string.voice_action_macro_test, name),
                    elapsedMs = elapsedMs,
                    success = true,
                    note = context.getString(R.string.voice_note_macro_test_mode)
                )
                return true
            }

            is VoiceMatchPolicy.FixedCommand.HiddenAlias -> {
                // 1.2.14 v13: 숨은 이름 별칭도 최종 인식 결과일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                when (val res = fixed.resolution) {
                    is VoiceMatchPolicy.Resolution.Match -> {
                        val node = res.match.node
                        val action = describeTestAction(node, res.forceSwipe)
                        VoiceTouchController.vibrate(context, 45L)
                        VoiceTelemetry.publishResult(
                            heard = fixed.heard,
                            matched = fixed.alias.targetHiddenName,
                            action = action,
                            elapsedMs = elapsedMs,
                            success = true,
                            note = context.getString(R.string.voice_note_hidden_alias_test_mode)
                        )
                        return true
                    }

                    is VoiceMatchPolicy.Resolution.Duplicate -> {
                        startChoice(context, res, elapsedMs)
                        return true
                    }

                    is VoiceMatchPolicy.Resolution.NoMatch -> {
                        VoiceTelemetry.publishMiss(
                            heard = fixed.heard,
                            action = context.getString(R.string.voice_action_hidden_alias),
                            elapsedMs = elapsedMs,
                            note = context.getString(
                                R.string.voice_note_hidden_alias_not_found,
                                fixed.alias.targetHiddenName
                            )
                        )
                        return true
                    }
                }
            }

            is VoiceMatchPolicy.FixedCommand.Builtin -> {
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                VoiceTouchController.stopNow()
                val action = describeBuiltinTestAction(context, fixed.action)
                VoiceTouchController.vibrate(context, 45L)
                VoiceTelemetry.publishResult(
                    heard = fixed.heard,
                    matched = builtinLabel(context, fixed.action),
                    action = action,
                    elapsedMs = elapsedMs,
                    success = true,
                    note = context.getString(R.string.voice_note_builtin_test_mode)
                )
                return true
            }

            is VoiceMatchPolicy.FixedCommand.ScreenButton -> {
                // 1.2.14 v7 수정: 테스트 모드의 화면 버튼 분기도 최종 인식 결과(isFinal)일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false
                when (val res = fixed.resolution) {
                    is VoiceMatchPolicy.Resolution.Match -> {
                        VoiceTouchController.stopNow()
                        val node = res.match.node
                        val action = describeTestAction(node, res.forceSwipe)
                        VoiceTouchController.vibrate(context, 45L)
                        VoiceTelemetry.publishResult(
                            heard = res.heard,
                            matched = node.text,
                            action = action,
                            elapsedMs = elapsedMs,
                            success = true,
                            note = context.getString(R.string.voice_note_test_mode)
                        )
                        return true
                    }

                    is VoiceMatchPolicy.Resolution.Duplicate -> {
                        VoiceTouchController.stopNow()
                        startChoice(context, res, elapsedMs)
                        return true
                    }

                    else -> Unit
                }
            }

            null -> Unit
        }

        when (val resolution = VoiceMatchPolicy.resolve(cleaned, mockNodes)) {
            is VoiceMatchPolicy.Resolution.NoMatch -> return false

            is VoiceMatchPolicy.Resolution.Match -> {
                // 1.2.14 v12 수정(`#38456`): 테스트 모드도 일반 화면 글자 매칭은 최종 결과일 때만 실행합니다.
                if (!VoiceMatchPolicy.canExecuteResolution(resolution, isFinal)) return false
                VoiceTouchController.stopNow()
                val node = resolution.match.node
                val action = describeTestAction(node, resolution.forceSwipe)
                VoiceTouchController.vibrate(context, 45L)
                VoiceTelemetry.publishResult(
                    heard = resolution.heard,
                    matched = node.text,
                    action = action,
                    elapsedMs = elapsedMs,
                    success = true,
                    note = context.getString(R.string.voice_note_test_mode)
                )
                return true
            }

            is VoiceMatchPolicy.Resolution.Duplicate -> {
                if (!VoiceMatchPolicy.canExecuteResolution(resolution, isFinal)) return false
                VoiceTouchController.stopNow()
                startChoice(context, resolution, elapsedMs)
                return true
            }
        }
    }

    /** 테스트 모드 커스텀 명령 동작 문구 — 좌표는 샘플 화면(1080×2400) 기준 픽셀. */
    private fun describeCustomTestAction(context: Context, cmd: VoiceCustomCommand): String {
        val s = cmd.start.perMilleToPx(MOCK_SCREEN_W, MOCK_SCREEN_H)
        val e = cmd.end.perMilleToPx(MOCK_SCREEN_W, MOCK_SCREEN_H)
        return when (cmd.kind) {
            VoiceCommandKind.TAP -> context.getString(
                R.string.voice_action_custom_tap_test,
                s.x.roundToInt(), s.y.roundToInt()
            )
            VoiceCommandKind.SWIPE -> context.getString(
                R.string.voice_action_custom_swipe_test,
                s.x.roundToInt(), s.y.roundToInt(), e.x.roundToInt(), e.y.roundToInt()
            )
        }
    }

    /** 테스트 모드 내장 명령 동작 문구 — 좌표는 샘플 화면(1080×2400) 기준 픽셀. */
    private fun describeBuiltinTestAction(
        context: Context,
        action: VoiceMatchPolicy.VoiceBuiltin
    ): String {
        // 1.2.14 v8: 전역 동작(뒤로·홈·최근 앱·알림창)은 각자의 테스트 문구를 돌려줍니다.
        val globalAction = VoiceMatchPolicy.globalActionFor(action)
        if (globalAction != null) {
            return context.getString(
                when (globalAction) {
                    VoiceMatchPolicy.GlobalAction.BACK -> R.string.voice_action_builtin_back_test
                    VoiceMatchPolicy.GlobalAction.HOME -> R.string.voice_action_builtin_home_test
                    VoiceMatchPolicy.GlobalAction.RECENTS -> R.string.voice_action_builtin_recents_test
                    VoiceMatchPolicy.GlobalAction.NOTIFICATIONS -> R.string.voice_action_builtin_notifications_test
                }
            )
        }
        // 1.2.14 v11: 테스트 모드에서는 실제 화면을 스캔하지 않고 문구만 보여 줍니다.
        if (action == VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS) {
            return context.getString(R.string.voice_action_builtin_inspect_buttons_test)
        }
        // 1.2.14 v18: 내장 스와이프 4종 제거 — 남은 내장 명령은 전역 동작 4종과 `버튼 이름` 뿐입니다.
        return builtinLabel(context, action)
    }

    fun onFinished(context: Context, reason: String, lastHeard: String) {
        VoiceOverlay.hide()
        VoiceTelemetry.clearDuplicates()
        // 1.2.14 v16: 테스트 모드도 후보 없음·일치 없음·시간 초과는 `인식 실패` 단계로 남깁니다.
        notifyFailureStage(
            context = context,
            service = RiderAccessibilityService.instance,
            heard = lastHeard,
            action = context.getString(R.string.voice_action_none),
            elapsedMs = VoiceTouchController.elapsedMs(),
            stage = VoiceFailureStage.RECOGNITION_FAILED,
            detail = reason,
            overlayMessage = context.getString(R.string.voice_overlay_recognition_failed)
        )
    }

    private fun startChoice(
        context: Context,
        resolution: VoiceMatchPolicy.Resolution.Duplicate,
        elapsedMs: Long
    ) {
        val choices = resolution.choices.take(VoiceMatchPolicy.MAX_DUPLICATE_CHOICES)
        pendingChoices = choices
        pendingForceSwipe = resolution.forceSwipe
        pendingHeard = resolution.heard
        baseElapsedMs = elapsedMs
        choiceStartedAt = SystemClock.elapsedRealtime()

        val labels = VoiceMatchPolicy.CHOICE_LABELS.take(choices.size)
        val dupNote = choices.joinToString(" | ") {
            VoiceMatchPolicy.describeMatchForTelemetry(it.node)
        }
        VoiceTelemetry.setDuplicates(
            labels,
            context.getString(R.string.voice_state_choosing, choices.size),
            dupNote
        )
        val service = RiderAccessibilityService.instance
        if (service != null) {
            val (screenW, screenH) = DisplayGeometry.sizeOf(context)
            val badges = choices.mapIndexed { index, match ->
                VoiceOverlay.ChoiceBadge(
                    bounds = scaleRect(match.node.bounds, screenW, screenH),
                    label = labels.getOrElse(index) { "" }
                )
            }
            // 1.2.14 v10: 하단 안내(토스트처럼 보이던 알약) 없이 배지만 띄웁니다. (`#38317`)
            VoiceOverlay.showChoices(service, badges, "")
        }
        VoiceTouchController.vibrate(context, 40L)

        val result = VoiceTouchController.start(
            context = context,
            service = service,
            listenSeconds = VoiceActionEngine.CHOICE_LISTEN_SECONDS,
            testMode = true,
            listener = object : VoiceTouchController.SessionListener {
                override fun onHeard(candidates: List<String>, isFinal: Boolean): Boolean {
                    for (c in cleanCandidates(candidates)) {
                        // 1.2.14 v10: 테스트 모드에서도 `취소`/`닫기`/`그만`/`아니` → 배지를 즉시 닫습니다. (`#38328`)
                        if (VoiceMatchPolicy.isChoiceCancel(c)) {
                            val total = baseElapsedMs +
                                (SystemClock.elapsedRealtime() - choiceStartedAt).coerceAtLeast(0L)
                            VoiceTouchController.stopNow()
                            VoiceOverlay.hide()
                            VoiceTelemetry.clearDuplicates()
                            VoiceTelemetry.publishMiss(
                                heard = c,
                                action = context.getString(R.string.voice_action_choose),
                                elapsedMs = total,
                                note = context.getString(R.string.voice_note_choice_cancelled)
                            )
                            return true
                        }
                        val index = VoiceMatchPolicy.parseChoiceIndex(c) ?: continue
                        VoiceTouchController.stopNow()
                        val total = baseElapsedMs +
                            (SystemClock.elapsedRealtime() - choiceStartedAt).coerceAtLeast(0L)
                        val chosen = pendingChoices.getOrNull(index)
                        if (chosen == null) {
                            VoiceTelemetry.publishMiss(
                                heard = c,
                                action = context.getString(R.string.voice_action_choose),
                                elapsedMs = total,
                                note = context.getString(R.string.voice_note_choice_out_of_range)
                            )
                            return true
                        }
                        val label = labels.getOrElse(index) { "" }
                        val action = describeTestAction(chosen.node, pendingForceSwipe)
                        VoiceTelemetry.publishResult(
                            heard = c,
                            matched = "${chosen.node.text} ($label)",
                            action = action,
                            elapsedMs = total,
                            success = true,
                            note = context.getString(R.string.voice_note_choice_test_mode)
                        )
                        return true
                    }
                    return false
                }

                override fun onFinished(reason: String, lastHeard: String) {
                    VoiceOverlay.hide()
                    VoiceTelemetry.clearDuplicates()
                    // 1.2.14 v16: 테스트 모드 중복 선택 시간 초과·오류도 `인식 실패` 단계
                    notifyFailureStage(
                        context = context,
                        service = service,
                        heard = lastHeard,
                        action = context.getString(R.string.voice_action_choose),
                        elapsedMs = baseElapsedMs,
                        stage = VoiceFailureStage.RECOGNITION_FAILED,
                        detail = reason,
                        overlayMessage = context.getString(R.string.voice_overlay_recognition_failed)
                    )
                }
            }
        )
        if (result != VoiceTouchController.StartResult.STARTED) {
            VoiceOverlay.hide()
            VoiceTelemetry.clearDuplicates()
            VoiceTelemetry.publishMiss(
                heard = pendingHeard,
                action = context.getString(R.string.voice_action_choose),
                elapsedMs = elapsedMs,
                note = context.getString(
                    R.string.voice_note_choice_start_failed,
                    if (result == VoiceTouchController.StartResult.FAILED) {
                        VoiceTouchController.lastFailureReason ?: result.name
                    } else {
                        result.name
                    }
                )
            )
        }
    }

    private fun describeTestAction(node: VoiceMatchPolicy.Node, forceSwipe: Boolean): String {
        val hasSlideText = VoiceMatchPolicy.hasSlideKeyword(node.text)
        val slide = forceSwipe || hasSlideText ||
            VoiceMatchPolicy.shouldTreatAsSliderArea(node, MOCK_SCREEN_W, MOCK_SCREEN_H, hasSlideText)
        return if (slide) {
            "오른쪽 슬라이드 (테스트)"
        } else {
            "버튼 클릭 (테스트)"
        }
    }

    private fun scaleRect(
        rect: VoiceMatchPolicy.IntRect,
        screenW: Float,
        screenH: Float
    ): VoiceMatchPolicy.IntRect {
        val sx = if (screenW > 0f) screenW / MOCK_SCREEN_W else 1f
        val sy = if (screenH > 0f) screenH / MOCK_SCREEN_H else 1f
        return VoiceMatchPolicy.IntRect(
            (rect.left * sx).toInt(),
            (rect.top * sy).toInt(),
            (rect.right * sx).toInt(),
            (rect.bottom * sy).toInt()
        )
    }
}
