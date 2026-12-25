package com.jdene.riderremote.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.DisplayGeometry
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.OwnAppState
import com.jdene.riderremote.data.ScreenPoint
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.isUsableOnScreen
import com.jdene.riderremote.ui.actionLabelRes
import com.jdene.riderremote.ui.presetLabelRes
import com.jdene.riderremote.ui.swipeDirectionLabelRes

/**
 * 저장된 좌표로 탭·스와이프하거나 화면 텍스트 버튼을 찾아 실행합니다.
 *
 * 실행 직전에 [ExecutionVisual]로 "어디를 눌렀는지"를 화면에 잠깐 보여 줍니다.
 * 시각화는 투명한 `FLAG_NOT_TOUCHABLE` 창이라 이 실행 자체를 방해하지 않고,
 * 꺼져 있거나 권한이 없으면 조용히 건너뜁니다.
 * 이 앱은 소리를 내지 않습니다(소리 재생 코드 없음).
 *
 * 스와이프는 좌표를 **한 번만 계산**해 시각화와 `dispatchGesture`에 같은 값을 넘깁니다.
 * (시각화에 보이는 선과 실제로 미는 경로가 어긋나지 않게)
 * 또 프리셋(위로 밀기·아래로 밀기) 스와이프가 대각선으로 저장돼 있으면
 * [DeliveryPreset.resolveSwipePoints]가 화면 수직 중앙선 좌표로 바로잡아 실행합니다.
 *
 * 1.2.8: 실행 결과를 [ExecutionResult]로 돌려줍니다. 제스처 실패·취소·조기 반환을
 * 호출자(`RiderAccessibilityService.fire`)가 구분해 진단 카드에 실제 사유를 남길 수 있습니다.
 * 또한 `TAP`·`SWIPE`도 실행 전에 저장 좌표가 화면 안인지 [isUsableOnScreen]로 검사합니다.
 *
 * 1.2.11: `글자 인식` 실행은 [TextButtonClicker.clickWithResult]의 결과 상태로
 * 글자 없음·버튼 판정 탈락·탭 제스처 실패를 구분하고, 2차 폴백으로 눌렀으면 진단 메모에 남깁니다.
 */
object GestureRunner {

    /** 1.2.8: 한 번의 매크로 실행 결과 상태. */
    enum class Status {
        /** 실행을 마쳤습니다. */
        EXECUTED,

        /** 제스처를 시스템에 넘겼고 완료/취소 콜백을 기다리는 중입니다. */
        PENDING,

        /** 실행하지 못했거나 시스템이 거부했습니다. */
        FAILED,

        /** 시스템이 제스처를 취소했습니다(완료 콜백 대신 취소 콜백). */
        CANCELLED
    }

    /**
     * 1.2.8: [run]의 반환값.
     *
     * @param note 자동 글자 인식처럼 사람이 읽는 상세 메모(있으면 진단 문구 뒤에 붙입니다).
     * @param reason 실패·취소 사유(진단 문구에 표시합니다).
     */
    data class ExecutionResult(
        val status: Status,
        val note: String? = null,
        val reason: String? = null
    ) {
        /** 실행 요청이 받아들여졌는지(완료 또는 제스처 대기 중). */
        val accepted: Boolean
            get() = status == Status.EXECUTED || status == Status.PENDING
    }

    /**
     * 마지막 `화면 버튼 자동` 실행 결과 메모.
     * 테스트 실행 토스트와 기존 호출부 호환을 위해 계속 유지합니다.
     */
    var lastAutoTextNote: String? = null

    /**
     * 매크로 하나를 실행합니다.
     *
     * @param onResult 제스처를 비동기로 넘긴 경우(PENDING)에만 나중에 완료(EXECUTED) 또는
     *                 취소(CANCELLED) 결과를 알려 줍니다. 즉시 끝난 결과는 반환값으로 돌려줍니다.
     */
    fun run(
        service: AccessibilityService,
        binding: MacroBinding,
        onResult: ((ExecutionResult) -> Unit)? = null
    ): ExecutionResult {
        lastAutoTextNote = null

        // Remote Switch 앱 화면 위에서는 오클릭 및 광고 터치 방지를 위해 제스처를 실행하지 않습니다.
        if (OwnAppState.isForeground) {
            return result(Status.FAILED, reason = service.getString(R.string.diag_reason_own_app))
        }

        // 화면에 보여 줄 이름은 사용자가 고른 프리셋 이름(확인·위로 밀기 등)을 먼저 씁니다.
        val presetRes = presetLabelRes(DeliveryPreset.fromName(binding.preset))
        val visualLabel = if (presetRes != 0) {
            service.getString(presetRes)
        } else {
            service.getString(actionLabelRes(binding.actionType))
        }

        // '앱 켜기'는 제스처가 아니라 다른 앱을 띄우는 동작이라 여기서 바로 끝냅니다.
        if (binding.actionType == ActionType.LAUNCH_APP) {
            ExecutionVisual.badge(
                service,
                service.getString(R.string.toast_exec_launch, binding.launchDisplayName)
            )
            val launched = AppLauncher.launch(service, binding.launchPackage, binding.launchLabel)
            return if (launched) {
                result(Status.EXECUTED)
            } else {
                result(Status.FAILED, reason = service.getString(R.string.diag_reason_launch_failed))
            }
        }

        // '뒤로가기'는 좌표 대신 접근성 전역 동작을 부릅니다. 어느 앱에서든 시스템 뒤로가기와 같습니다.
        if (binding.actionType == ActionType.BACK) {
            ExecutionVisual.badge(service, service.getString(actionLabelRes(ActionType.BACK)))
            val wentBack = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            return if (wentBack) {
                result(Status.EXECUTED)
            } else {
                result(Status.FAILED, reason = service.getString(R.string.diag_reason_back_failed))
            }
        }

        if (binding.actionType == ActionType.AUTO_TEXT) {
            // 1.2.5: 글자를 찾은 뒤 그 자리에서 미는 동작이면, 누르지 않고 스와이프합니다.
            val swipeDirection = binding.autoTextSwipeDirection
            if (swipeDirection != null) {
                return runAutoTextSwipe(service, binding, swipeDirection, visualLabel, onResult)
            }
            // 1.2.14 v19: `자동(밀어서면 밀기)` — 찾은 글자·주변에 밀기 문구가 있으면 오른쪽 드래그(약 420ms),
            // 없으면 기존과 똑같이 탭합니다.
            val clickStatus = if (binding.autoTextSwipeAuto) {
                val auto = runCatching {
                    TextButtonClicker.autoAction(
                        service,
                        binding.keywords,
                        onTap = { x, y -> ExecutionVisual.tap(service, x, y, visualLabel) },
                        onSwipe = { fromX, fromY, toX, toY ->
                            ExecutionVisual.swipe(service, fromX, fromY, toX, toY, visualLabel)
                        }
                    )
                }.getOrNull()
                if (auto?.swiped == true) {
                    // 1.2.18: 진단 카드에 매칭 글자·영역·트랙·실제 밀기 좌표를 함께 남깁니다.
                    val baseNote = service.getString(R.string.diag_autotext_auto_swiped)
                    val detail = auto.swipeNote?.takeIf { it.isNotBlank() }
                    return result(
                        Status.EXECUTED,
                        note = if (detail != null) "$baseNote · $detail" else baseNote
                    )
                }
                auto?.clickStatus ?: TextButtonClicker.ClickStatus.TEXT_NOT_FOUND
            } else {
                runCatching {
                    TextButtonClicker.clickWithResult(service, binding.keywords) { x, y ->
                        // 글자를 찾아 누르는 자리도 시각화합니다(실제로 누른 노드의 중심).
                        ExecutionVisual.tap(service, x, y, visualLabel)
                    }
                }.getOrDefault(TextButtonClicker.ClickStatus.TEXT_NOT_FOUND)
            }
            when (clickStatus) {
                TextButtonClicker.ClickStatus.CLICKED_PRIMARY ->
                    return result(Status.EXECUTED, note = service.getString(R.string.diag_autotext_clicked))
                TextButtonClicker.ClickStatus.CLICKED_FALLBACK ->
                    return result(Status.EXECUTED, note = service.getString(R.string.diag_autotext_clicked_fallback))
                TextButtonClicker.ClickStatus.CLICKED_FALLBACK_TEXT ->
                    return result(Status.EXECUTED, note = service.getString(R.string.diag_autotext_clicked_fallback_text))
                else -> Unit
            }

            // 1.2.11: 글자 없음·버튼 판정 탈락·탭 제스처 실패를 진단 사유로 구분합니다.
            val cause = autoTextFailureReason(service, clickStatus)
            if (!binding.fallbackToCoordinate) {
                val note = service.getString(R.string.diag_autotext_fallback_off_reason, cause)
                return result(Status.FAILED, note = note, reason = note)
            }
            val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
            val fallback = binding.start
            if (!fallback.isUsableOnScreen(screenWidth, screenHeight)) {
                val note = service.getString(R.string.diag_autotext_fallback_outside_reason, cause)
                return result(Status.FAILED, note = note, reason = note)
            }
            ExecutionVisual.tap(service, fallback.x, fallback.y, visualLabel)
            val note = service.getString(
                R.string.diag_autotext_fallback_reason,
                cause,
                fallback.x.toInt(),
                fallback.y.toInt()
            )
            return dispatch(service, tapGesture(fallback.x, fallback.y), note, onResult)
        }

        if (binding.actionType == ActionType.SWIPE) {
            val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
            val (from, to) = DeliveryPreset.resolveSwipePoints(binding, screenWidth, screenHeight)
            // 1.2.8: 화면 밖 저장 좌표는 실행하지 않고 실패 사유를 남깁니다.
            if (!from.isUsableOnScreen(screenWidth, screenHeight) ||
                !to.isUsableOnScreen(screenWidth, screenHeight)
            ) {
                return result(Status.FAILED, reason = service.getString(R.string.diag_reason_coord_outside))
            }
            val duration = binding.durationMs.toLong().coerceAtLeast(120L)
            // 시각화와 실제 제스처에 같은 좌표를 씁니다.
            ExecutionVisual.swipe(service, from.x, from.y, to.x, to.y, visualLabel)
            return dispatch(service, swipeGesture(from, to, duration), null, onResult)
        }

        // TAP: 1.2.8부터 저장 좌표가 화면 안인지 검사한 뒤 실행합니다.
        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val start = binding.start
        if (!start.isUsableOnScreen(screenWidth, screenHeight)) {
            return result(Status.FAILED, reason = service.getString(R.string.diag_reason_coord_outside))
        }
        ExecutionVisual.tap(service, start.x, start.y, visualLabel)
        return dispatch(service, tapGesture(start.x, start.y), null, onResult)
    }

    /**
     * 1.2.5: 글자 인식 후 `글자 찾은 자리에서 미는` 실행.
     *
     * 글자를 찾으면 그 노드의 위치를 기준으로 [AutoTextSwipe] 가 만든 경로로 밉니다.
     * 못 찾았으면 `좌표 폴백` 설정에 따라 저장 좌표를 기준으로 같은 방향 스와이프를 합니다.
     */
    private fun runAutoTextSwipe(
        service: AccessibilityService,
        binding: MacroBinding,
        direction: SwipeDirection,
        visualLabel: String,
        onResult: ((ExecutionResult) -> Unit)?
    ): ExecutionResult {
        val directionLabel = service.getString(swipeDirectionLabelRes(direction))
        val swiped = runCatching {
            TextButtonClicker.swipe(service, binding.keywords, direction) { fromX, fromY, toX, toY ->
                ExecutionVisual.swipe(service, fromX, fromY, toX, toY, visualLabel)
            }
        }.getOrDefault(false)
        if (swiped) {
            val note = service.getString(R.string.diag_autotext_swiped, directionLabel)
            return result(Status.EXECUTED, note = note)
        }
        if (!binding.fallbackToCoordinate) {
            val note = service.getString(R.string.diag_autotext_swipe_fallback_off, directionLabel)
            return result(Status.FAILED, note = note, reason = note)
        }

        val (screenWidth, screenHeight) = DisplayGeometry.sizeOf(service)
        val anchor = binding.start
        if (!anchor.isUsableOnScreen(screenWidth, screenHeight)) {
            val note = service.getString(R.string.diag_autotext_fallback_outside)
            return result(Status.FAILED, note = note, reason = note)
        }
        val (from, to) = AutoTextSwipe.pathFrom(anchor.x, anchor.y, direction, screenWidth, screenHeight)
        if (!from.isUsableOnScreen(screenWidth, screenHeight) ||
            !to.isUsableOnScreen(screenWidth, screenHeight)
        ) {
            val note = service.getString(R.string.diag_autotext_fallback_outside)
            return result(Status.FAILED, note = note, reason = note)
        }
        val duration = AutoTextSwipe.durationMs(direction)
        ExecutionVisual.swipe(service, from.x, from.y, to.x, to.y, visualLabel)
        val note = service.getString(
            R.string.diag_autotext_swipe_fallback,
            directionLabel,
            from.x.toInt(),
            from.y.toInt()
        )
        return dispatch(service, swipeGesture(from, to, duration), note, onResult)
    }

    /** 1.2.11: 글자 인식 실패 상태를 진단 사유 문구로 바꿉니다(특정 앱 이름 없이 범용). */
    private fun autoTextFailureReason(
        service: AccessibilityService,
        status: TextButtonClicker.ClickStatus
    ): String = when (status) {
        TextButtonClicker.ClickStatus.TEXT_NOT_FOUND ->
            service.getString(R.string.diag_reason_text_not_found)
        TextButtonClicker.ClickStatus.TEXT_FOUND_NOT_CLICKABLE ->
            service.getString(R.string.diag_reason_text_not_clickable)
        TextButtonClicker.ClickStatus.GESTURE_FAILED ->
            service.getString(R.string.diag_reason_tap_failed)
        TextButtonClicker.ClickStatus.NO_ROOTS ->
            service.getString(R.string.diag_reason_no_roots)
        else -> service.getString(R.string.diag_reason_unknown)
    }

    private fun tapGesture(x: Float, y: Float): GestureDescription {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return GestureDescription.Builder().addStroke(stroke).build()
    }

    private fun swipeGesture(from: ScreenPoint, to: ScreenPoint, durationMs: Long): GestureDescription {
        val path = Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return GestureDescription.Builder().addStroke(stroke).build()
    }

    /**
     * 1.2.8: 제스처를 시스템에 넘기고 결과를 [ExecutionResult]로 돌려줍니다.
     *
     * `dispatchGesture`가 false를 돌려주면 즉시 실패입니다. true면 PENDING을 돌려주고,
     * 시스템이 완료/취소 콜백을 보내면 [onResult]로 실제 결과를 알려 줍니다.
     */
    private fun dispatch(
        service: AccessibilityService,
        gesture: GestureDescription,
        note: String?,
        onResult: ((ExecutionResult) -> Unit)?
    ): ExecutionResult {
        val callback = if (onResult != null) {
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onResult(result(Status.EXECUTED, note = note))
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onResult(
                        result(
                            Status.CANCELLED,
                            note = note,
                            reason = service.getString(R.string.diag_reason_gesture_cancelled)
                        )
                    )
                }
            }
        } else {
            null
        }
        val accepted = runCatching {
            service.dispatchGesture(gesture, callback, null)
        }.getOrDefault(false)
        return if (accepted) {
            result(Status.PENDING, note = note)
        } else {
            result(
                Status.FAILED,
                note = note,
                reason = service.getString(R.string.diag_reason_gesture_rejected)
            )
        }
    }

    private fun result(
        status: Status,
        note: String? = null,
        reason: String? = null
    ): ExecutionResult {
        if (!note.isNullOrBlank()) lastAutoTextNote = note
        return ExecutionResult(status = status, note = note, reason = reason)
    }
}
