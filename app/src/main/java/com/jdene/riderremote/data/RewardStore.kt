package com.jdene.riderremote.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 1.2.10: 보상형 광고로 여는 잠금 해제 상태.
 *
 * - **버튼(보드 슬롯) 수**: 기본 [FREE_SLOT_LIMIT]개까지 무료입니다. 보상형 광고를 한 번
 *   끝까지 보면 추가 버튼 수 상한이 1개씩 영구히 늘어납니다([grantSlotBonus]).
 * - **동작(누름 방식)**: [PressType.SINGLE] 한 번 누르기만 무료입니다. 두 번·세 번·길게
 *   누르기는 보상형 광고를 한 번 끝까지 보면 그 동작 종류 전체가 영구히 열립니다([unlockPress]).
 *
 * 이 값은 매크로 설정(`rider_remote`)과 분리된 `reward_entitlement_prefs` 에 저장해,
 * 설정 백업/복원으로 광고 해제 상태가 바뀌지 않게 합니다.
 * 1.2.9 이하에서 올라온 설치(이미 저장된 설정이 있는 경우)는 쓰던 버튼 수와 누름 방식을
 * 그대로 유지하도록 첫 실행 때 한 번 맞춰 둡니다([migrateIfNeeded]).
 */
object RewardStore {

    private const val PREFS_NAME = "reward_entitlement_prefs"
    private const val KEY_MIGRATED = "reward_state_migrated_v1"
    private const val KEY_SLOT_BONUS = "rewarded_slot_bonus"
    private const val KEY_UNLOCKED_PRESS = "unlocked_press_types"

    /** 광고 없이 쓸 수 있는 버튼(보드 슬롯) 수 */
    const val FREE_SLOT_LIMIT = 5

    /** 보상형 광고로 해제할 수 있는 누름 방식 (한 번 누르기는 항상 무료) */
    val LOCKABLE_PRESS_TYPES: List<PressType> = listOf(
        PressType.DOUBLE,
        PressType.TRIPLE,
        PressType.LONG
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 지금 쓸 수 있는 버튼(보드 슬롯) 수 상한 — 기본 5개 + 광고로 늘린 수 */
    fun allowedSlotCount(context: Context): Int =
        FREE_SLOT_LIMIT + prefs(context).getInt(KEY_SLOT_BONUS, 0).coerceAtLeast(0)

    /** 보상형 광고로 영구히 열어 둔 누름 방식(두 번·세 번·길게) */
    fun unlockedPressTypes(context: Context): Set<PressType> =
        prefs(context).getStringSet(KEY_UNLOCKED_PRESS, emptySet()).orEmpty()
            .mapNotNull { raw -> runCatching { PressType.valueOf(raw) }.getOrNull() }
            .filter { it != PressType.SINGLE }
            .toSet()

    /** [press] 동작을 보상형 광고 없이 쓸 수 있는지. 한 번 누르기는 항상 무료입니다. */
    fun isPressUnlocked(context: Context, press: PressType): Boolean =
        press == PressType.SINGLE || press in unlockedPressTypes(context)

    /** 보상형 광고를 끝까지 본 뒤 버튼 상한을 1개 영구히 늘립니다. 늘어난 상한을 돌려줍니다. */
    fun grantSlotBonus(context: Context): Int {
        val p = prefs(context)
        val next = p.getInt(KEY_SLOT_BONUS, 0).coerceAtLeast(0) + 1
        p.edit().putInt(KEY_SLOT_BONUS, next).commit()
        return FREE_SLOT_LIMIT + next
    }

    /** 보상형 광고를 끝까지 본 뒤 [press] 동작 종류를 영구히 엽니다. 새로 열렸으면 true. */
    fun unlockPress(context: Context, press: PressType): Boolean {
        if (press == PressType.SINGLE) return false
        val p = prefs(context)
        val current = p.getStringSet(KEY_UNLOCKED_PRESS, emptySet()).orEmpty().toMutableSet()
        if (!current.add(press.name)) return false
        p.edit().putStringSet(KEY_UNLOCKED_PRESS, current).commit()
        return true
    }

    /**
     * 1.2.10 첫 실행 마이그레이션.
     *
     * 1.2.9 이하에서 올라온 설치(이미 저장된 설정이 있는 경우)는 쓰던 버튼 수와 누름 방식을
     * 그대로 유지할 수 있게 상한·해제 상태를 맞춰 둡니다. 새 설치에는 아무것도 풀지 않습니다.
     */
    fun migrateIfNeeded(context: Context, store: MacroStore) {
        val p = prefs(context)
        if (p.getBoolean(KEY_MIGRATED, false)) return
        if (store.hasStoredState()) {
            adoptUsage(p, store.boardLayout().slots.size, store.bindings().map { it.pressType })
        }
        p.edit().putBoolean(KEY_MIGRATED, true).commit()
    }

    /**
     * 백업 불러오기처럼 저장된 설정을 통째로 되살린 뒤, 그 설정이 잠금에 막히지 않게
     * 지금 들어 있는 버튼 수·누름 방식에 맞춰 상한과 해제 상태를 올려 둡니다.
     */
    fun adoptRestoredUsage(context: Context, store: MacroStore) {
        adoptUsage(
            rewardPrefs = prefs(context),
            slotCount = store.boardLayout().slots.size,
            pressTypes = store.bindings().map { it.pressType }
        )
    }

    private fun adoptUsage(
        rewardPrefs: SharedPreferences,
        slotCount: Int,
        pressTypes: Collection<PressType>
    ) {
        val editor = rewardPrefs.edit()
        var changed = false

        val neededBonus = (slotCount - FREE_SLOT_LIMIT).coerceAtLeast(0)
        val currentBonus = rewardPrefs.getInt(KEY_SLOT_BONUS, 0).coerceAtLeast(0)
        if (neededBonus > currentBonus) {
            editor.putInt(KEY_SLOT_BONUS, neededBonus)
            changed = true
        }

        val unlocked = rewardPrefs.getStringSet(KEY_UNLOCKED_PRESS, emptySet()).orEmpty().toMutableSet()
        var unlockedChanged = false
        pressTypes.forEach { press ->
            if (press != PressType.SINGLE && unlocked.add(press.name)) {
                unlockedChanged = true
            }
        }
        if (unlockedChanged) {
            editor.putStringSet(KEY_UNLOCKED_PRESS, unlocked)
            changed = true
        }

        if (changed) editor.commit()
    }
}
