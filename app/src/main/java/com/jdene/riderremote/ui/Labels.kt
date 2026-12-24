package com.jdene.riderremote.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jdene.riderremote.R
import com.jdene.riderremote.data.ActionType
import com.jdene.riderremote.data.DeliveryPreset
import com.jdene.riderremote.data.KeyFilterMode
import com.jdene.riderremote.data.MacroBinding
import com.jdene.riderremote.data.MacroGroup
import com.jdene.riderremote.data.MacroVoiceTriggerPolicy
import com.jdene.riderremote.data.PressType
import com.jdene.riderremote.data.SwipeDirection
import com.jdene.riderremote.data.TriggerButton
import com.jdene.riderremote.data.VisualStyle
import kotlin.math.roundToInt

fun presetLabelRes(preset: DeliveryPreset?): Int = when (preset) {
    DeliveryPreset.CUSTOM -> R.string.preset_custom
    DeliveryPreset.TAP -> R.string.preset_tap
    DeliveryPreset.ACCEPT -> R.string.preset_accept
    DeliveryPreset.REJECT -> R.string.preset_reject
    DeliveryPreset.NEW -> R.string.preset_new
    DeliveryPreset.SWIPE_UP -> R.string.preset_swipe_up
    DeliveryPreset.SWIPE_DOWN -> R.string.preset_swipe_down
    DeliveryPreset.SWIPE_LEFT -> R.string.preset_swipe_left
    DeliveryPreset.SWIPE_RIGHT -> R.string.preset_swipe_right
    DeliveryPreset.BACK -> R.string.preset_back
    DeliveryPreset.LAUNCH -> R.string.preset_launch
    null -> 0
}

fun actionLabelRes(type: ActionType): Int = when (type) {
    ActionType.TAP -> R.string.action_tap
    ActionType.SWIPE -> R.string.action_swipe
    ActionType.AUTO_TEXT -> R.string.action_autotext
    ActionType.LAUNCH_APP -> R.string.action_launch
    ActionType.BACK -> R.string.action_back
    ActionType.VOICE -> R.string.action_voice
}

fun pressLabelRes(type: PressType): Int = when (type) {
    PressType.SINGLE -> R.string.press_single
    PressType.DOUBLE -> R.string.press_double
    PressType.TRIPLE -> R.string.press_triple
    PressType.LONG -> R.string.press_long
}

/** 1.2.5: 글자 인식 뒤 미는 방향 이름 — 프리셋의 밀기 이름을 그대로 씁니다. */
fun swipeDirectionLabelRes(direction: SwipeDirection): Int = when (direction) {
    SwipeDirection.UP -> R.string.preset_swipe_up
    SwipeDirection.DOWN -> R.string.preset_swipe_down
    SwipeDirection.LEFT -> R.string.preset_swipe_left
    SwipeDirection.RIGHT -> R.string.preset_swipe_right
}

@Composable
fun swipeDirectionLabel(direction: SwipeDirection): String =
    stringResource(swipeDirectionLabelRes(direction))

fun triggerLabelRes(button: TriggerButton): Int = when (button.keyCode) {
    85 -> R.string.trigger_play
    87 -> R.string.trigger_next
    88 -> R.string.trigger_prev
    24 -> R.string.trigger_vol_up
    25 -> R.string.trigger_vol_down
    else -> 0
}

fun keyFilterLabelRes(mode: KeyFilterMode): Int = when (mode) {
    KeyFilterMode.EXTERNAL_ONLY -> R.string.keyfilter_external_only_label
    KeyFilterMode.INCLUDE_VIRTUAL -> R.string.keyfilter_include_virtual_label
    KeyFilterMode.ALL_DEVICES -> R.string.keyfilter_all_devices_label
}

fun keyFilterSummaryRes(mode: KeyFilterMode): Int = when (mode) {
    KeyFilterMode.EXTERNAL_ONLY -> R.string.keyfilter_external_only_summary
    KeyFilterMode.INCLUDE_VIRTUAL -> R.string.keyfilter_include_virtual_summary
    KeyFilterMode.ALL_DEVICES -> R.string.keyfilter_all_devices_summary
}

fun visualSummary(context: Context, style: VisualStyle): String {
    val durationText = context.getString(R.string.visual_duration_value, style.clampedDurationMs / 1000f)
    return context.getString(R.string.visual_summary, durationText, style.clampedAlphaPercent)
}

@Composable
fun presetLabel(preset: DeliveryPreset?): String {
    val resId = presetLabelRes(preset)
    return if (resId != 0) stringResource(resId) else ""
}

@Composable
fun actionLabel(type: ActionType): String {
    return stringResource(actionLabelRes(type))
}

@Composable
fun pressLabel(type: PressType): String {
    return stringResource(pressLabelRes(type))
}

@Composable
fun triggerLabel(button: TriggerButton): String {
    val resId = triggerLabelRes(button)
    return if (resId != 0) stringResource(resId) else button.label
}

/**
 * 1.2.3: 슬롯(또는 등록된 키)에 보여 줄 키 이름.
 *
 * 기본 5키는 기기 언어로 번역해 보여 주고, 자벼 정의 키는 사용자가 붙인 이름을 씁니다.
 */
@Composable
fun slotKeyText(keyCode: Int, label: String?): String {
    val preset = TriggerButton.fromKeyCode(keyCode)
    if (preset != null) return triggerLabel(preset)
    val stored = label?.trim()?.takeIf { it.isNotEmpty() }
    return stored ?: TriggerButton.keyCodeName(keyCode)
}

/** Compose 밖(토스트·저장소)에서 쓰는 같은 이름 보기. */
fun slotKeyText(context: Context, keyCode: Int, label: String?): String {
    val resId = triggerLabelRes(TriggerButton.of(keyCode))
    if (resId != 0) return context.getString(resId)
    val stored = label?.trim()?.takeIf { it.isNotEmpty() }
    return stored ?: TriggerButton.keyCodeName(keyCode)
}

@Composable
fun keyFilterLabel(mode: KeyFilterMode): String {
    return stringResource(keyFilterLabelRes(mode))
}

@Composable
fun keyFilterSummary(mode: KeyFilterMode): String {
    return stringResource(keyFilterSummaryRes(mode))
}

@Composable
fun visualSummary(style: VisualStyle): String {
    val context = LocalContext.current
    return visualSummary(context, style)
}

@Composable
fun groupDisplayName(group: MacroGroup): String =
    group.name.takeIf { it.isNotBlank() } ?: stringResource(R.string.group_name_default)

/**
 * 1.2.4: 보드 슬롯과 동작 목록에 보여 줄 **실제 설정 요약**.
 *
 * `화면 버튼 자동` 처럼 모호한 이름 대신 `수락`·`직접설정`처럼 고른 프리셋을 보이고,
 * 앱을 여는 매크로는 어떤 앱인지까지 적습니다(예: `앱실행(배달의민족)`).
 */
@Composable
fun macroActionSummary(binding: MacroBinding): String {
    // 1.2.14: VOICE(보이스 터치) 동작은 프리셋 이름(직접설정) 대신 동작 이름을 그대로 보여 줍니다.
    if (binding.actionType == ActionType.VOICE) {
        return stringResource(R.string.action_voice)
    }
    if (binding.actionType == ActionType.LAUNCH_APP) {
        val appName = binding.launchLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: binding.launchPackage?.trim()?.takeIf { it.isNotEmpty() }
        return if (appName != null) {
            safeString(R.string.macro_summary_launch, appName)
        } else {
            stringResource(R.string.preset_launch)
        }
    }
    val presetText = presetLabel(DeliveryPreset.fromName(binding.preset))
    // 1.2.5: 글자를 찾은 뒤 미는 동작이면 `수락 → 오른쪽 밀기`처럼 방향까지 보여 줍니다.
    val textSwipe = binding.autoTextSwipeDirection
    if (textSwipe != null) {
        val firstWord = binding.keywords.firstOrNull()
        val base = when {
            presetText.isNotEmpty() -> presetText
            firstWord != null -> safeString(R.string.macro_summary_text, firstWord)
            else -> actionLabel(binding.actionType)
        }
        return safeString(R.string.macro_summary_text_swipe, base, swipeDirectionLabel(textSwipe))
    }
    if (presetText.isNotEmpty()) return presetText
    // 1.2.4 이전에 만든 매크로(프리셋 없음)는 찾는 글자라도 같이 보여 줍니다.
    if (binding.actionType == ActionType.AUTO_TEXT) {
        val firstWord = binding.keywords.firstOrNull()
        if (firstWord != null) {
            return safeString(R.string.macro_summary_text, firstWord)
        }
    }
    return actionLabel(binding.actionType)
}

/** 1.2.4: 프리셋 이름 밑에 한 줄로 붙는 상세(인식 글자·누를 자리·앱 이름). */
@Composable
fun macroDetailSummary(binding: MacroBinding): String {
    return when (binding.actionType) {
        ActionType.AUTO_TEXT -> {
            val words = binding.keywords.joinToString(", ")
            val keywordText = if (words.isBlank()) {
                stringResource(R.string.macro_detail_no_keyword)
            } else {
                safeString(R.string.macro_detail_keywords, words)
            }
            val direction = binding.autoTextSwipeDirection
            if (direction == null) {
                keywordText
            } else {
                safeString(R.string.macro_detail_text_swipe, keywordText, swipeDirectionLabel(direction))
            }
        }

        ActionType.SWIPE -> safeString(
            R.string.macro_detail_swipe,
            binding.durationMs,
            binding.start.x.roundToInt(),
            binding.start.y.roundToInt(),
            binding.end.x.roundToInt(),
            binding.end.y.roundToInt()
        )

        ActionType.TAP -> safeString(
            R.string.macro_detail_tap,
            binding.start.x.roundToInt(),
            binding.start.y.roundToInt()
        )

        ActionType.LAUNCH_APP -> safeString(R.string.macro_detail_launch, binding.launchDisplayName)
        ActionType.BACK -> stringResource(R.string.macro_detail_back)
        ActionType.VOICE -> stringResource(R.string.macro_detail_voice)
    }
}

/**
 * 1.2.14 v17: 보이스 터치 기록(`매크로: <이름>`)에 넣을 매크로 이름 — Compose 밖에서 쓰는 버전.
 *
 * 보드 카드의 [macroActionSummary] 와 같은 기준(프리셋 이름 → 글자 인식 키워드 → 동작 이름)입니다.
 */
fun macroVoiceName(context: Context, binding: MacroBinding): String {
    if (binding.actionType == ActionType.VOICE) return context.getString(R.string.action_voice)
    if (binding.actionType == ActionType.LAUNCH_APP) {
        val appName = binding.launchLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: binding.launchPackage?.trim()?.takeIf { it.isNotEmpty() }
            ?: binding.launchDisplayName
        return appName
    }
    val presetText = presetLabelRes(DeliveryPreset.fromName(binding.preset)).let { resId ->
        if (resId != 0) context.getString(resId) else ""
    }
    val textSwipe = binding.autoTextSwipeDirection
    if (textSwipe != null) {
        val firstWord = binding.keywords.firstOrNull()
        val base = when {
            presetText.isNotEmpty() -> presetText
            firstWord != null -> context.getString(R.string.macro_summary_text, firstWord)
            else -> context.getString(actionLabelRes(binding.actionType))
        }
        return context.getString(R.string.macro_summary_text_swipe, base, context.getString(swipeDirectionLabelRes(textSwipe)))
    }
    if (presetText.isNotEmpty()) return presetText
    if (binding.actionType == ActionType.AUTO_TEXT) {
        val firstWord = binding.keywords.firstOrNull()
        if (firstWord != null) return context.getString(R.string.macro_summary_text, firstWord)
    }
    return context.getString(actionLabelRes(binding.actionType))
}

/**
 * 1.2.14 v17: 보드 카드에 붙는 작은 음성 명령 배지(예: `🎙 지도`, 별칭 여러 개면 `🎙 지도, 네이버`).
 * 음성 명령어가 없거나 `VOICE` 동작이면 `null`.
 */
@Composable
fun macroVoiceBadge(binding: MacroBinding): String? {
    if (binding.actionType == ActionType.VOICE) return null
    val aliases = MacroVoiceTriggerPolicy.rawAliases(binding.voiceTrigger)
    if (aliases.isEmpty()) return null
    return "🎙 " + aliases.joinToString(", ")
}

@Composable
fun targetSummaryText(binding: MacroBinding): String {
    val packages = binding.allTargetPackages
    if (packages.isEmpty()) {
        return stringResource(R.string.common_all_apps)
    }
    val firstPackage = packages.first()
    val firstLabel = if (firstPackage == binding.targetPackage?.trim()) {
        binding.targetLabel?.takeIf { it.isNotBlank() } ?: firstPackage
    } else {
        val extraIndex = binding.extraTargetPackages.indexOfFirst { it.trim() == firstPackage }
        binding.extraTargetLabels.getOrNull(extraIndex)?.takeIf { it.isNotBlank() } ?: firstPackage
    }
    return if (packages.size == 1) {
        firstLabel
    } else {
        stringResource(R.string.macro_target_summary_more, firstLabel, packages.size - 1)
    }
}

/**
 * 1.1.5: 문자열 리소스의 포맷이 깨져 있어도(예: 번역에 리터럴 `%` 가 들어간 경우)
 * 앱이 종료되지 않도록 `String.format` 예외를 잡고 인자 없는 원문을 돌려줍니다.
 */
@Composable
fun safeString(@StringRes id: Int, vararg args: Any): String {
    val context = LocalContext.current
    return if (args.isEmpty()) {
        remember(id) { context.getString(id) }
    } else {
        val key = args.toList()
        remember(id, key) {
            runCatching { context.getString(id, *args) }.getOrElse { context.getString(id) }
        }
    }
}