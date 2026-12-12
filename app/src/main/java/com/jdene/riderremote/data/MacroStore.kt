package com.jdene.riderremote.data

import android.content.Context
import org.json.JSONArray
import java.util.UUID

class MacroStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var remoteDeviceName: String
        get() = prefs.getString(KEY_REMOTE_NAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_REMOTE_NAME, value).apply()

    var keyFilterMode: KeyFilterMode
        get() = KeyFilterMode.fromStorage(prefs.getString(KEY_KEY_FILTER_MODE, null))
        set(value) = prefs.edit().putString(KEY_KEY_FILTER_MODE, value.storageValue).apply()

    var showExecutionVisual: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EXECUTION_VISUAL, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_EXECUTION_VISUAL, value).apply()

    var visualDurationMs: Int
        get() = prefs.getInt(KEY_VISUAL_DURATION_MS, VisualStyle.DEFAULT_DURATION_MS)
            .coerceIn(VisualStyle.MIN_DURATION_MS, VisualStyle.MAX_DURATION_MS)
        set(value) = prefs.edit().putInt(
            KEY_VISUAL_DURATION_MS,
            value.coerceIn(VisualStyle.MIN_DURATION_MS, VisualStyle.MAX_DURATION_MS)
        ).apply()

    var visualColorArgb: Int
        get() = prefs.getInt(KEY_VISUAL_COLOR_ARGB, VisualStyle.DEFAULT_COLOR_ARGB)
        set(value) = prefs.edit().putInt(KEY_VISUAL_COLOR_ARGB, value).apply()

    var visualAlphaPercent: Int
        get() = prefs.getInt(KEY_VISUAL_ALPHA_PERCENT, VisualStyle.DEFAULT_ALPHA_PERCENT)
            .coerceIn(VisualStyle.MIN_ALPHA_PERCENT, VisualStyle.MAX_ALPHA_PERCENT)
        set(value) = prefs.edit().putInt(
            KEY_VISUAL_ALPHA_PERCENT,
            value.coerceIn(VisualStyle.MIN_ALPHA_PERCENT, VisualStyle.MAX_ALPHA_PERCENT)
        ).apply()

    val visualStyle: VisualStyle
        get() = VisualStyle(
            durationMs = visualDurationMs,
            colorArgb = visualColorArgb,
            alphaPercent = visualAlphaPercent
        )

    fun saveVisualStyle(style: VisualStyle) {
        val safe = style.clamped
        prefs.edit()
            .putInt(KEY_VISUAL_DURATION_MS, safe.durationMs)
            .putInt(KEY_VISUAL_COLOR_ARGB, safe.colorArgb)
            .putInt(KEY_VISUAL_ALPHA_PERCENT, safe.alphaPercent)
            .apply()
    }

    var lastBackupAtMillis: Long
        get() = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_BACKUP_AT, value).apply()

    var draftStart: ScreenPoint?
        get() = readPoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y)
        set(value) = writePoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y, value)

    var draftEnd: ScreenPoint?
        get() = readPoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y)
        set(value) = writePoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y, value)

    val aimSeq: Int
        get() = prefs.getInt(KEY_AIM_SEQ, 0)

    val aimSlotName: String
        get() = prefs.getString(KEY_AIM_SLOT, AimSlot.BOTH.name) ?: AimSlot.BOTH.name

    fun recordAimCapture(slot: AimSlot) {
        prefs.edit()
            .putInt(KEY_AIM_SEQ, aimSeq + 1)
            .putString(KEY_AIM_SLOT, slot.name)
            .apply()
    }

    var lastSavedBindingId: String
        get() = prefs.getString(KEY_LAST_SAVED_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_SAVED_ID, value).apply()

    fun lastSavedBinding(): MacroBinding? {
        val id = lastSavedBindingId
        if (id.isBlank()) return bindings().lastOrNull()
        return bindings().firstOrNull { it.id == id } ?: bindings().lastOrNull()
    }

    fun bindings(): List<MacroBinding> {
        val raw = prefs.getString(KEY_BINDINGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { MacroBinding.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBindings(list: List<MacroBinding>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_BINDINGS, array.toString()).apply()
    }

    fun upsert(binding: MacroBinding) {
        val list = bindings().toMutableList()
        val index = list.indexOfFirst { it.id == binding.id }
        if (index >= 0) list[index] = binding else list.add(binding)
        saveBindings(list)
        lastSavedBindingId = binding.id
    }

    fun remove(id: String) {
        saveBindings(bindings().filterNot { it.id == id })
    }

    fun groups(): List<MacroGroup> {
        val raw = prefs.getString(KEY_MACRO_GROUPS, null) ?: return listOf(MacroGroup.default())
        val parsed = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { MacroGroup.fromJson(it) }
            }
        }.getOrDefault(emptyList())
        return normalizeGroups(parsed)
    }

    fun saveGroups(groups: List<MacroGroup>) {
        val normalized = normalizeGroups(groups)
        val array = JSONArray()
        normalized.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_MACRO_GROUPS, array.toString()).apply()
    }

    fun addGroup(name: String): MacroGroup {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return groups().first()
        val created = MacroGroup(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            enabled = true
        )
        saveGroups(groups() + created)
        return created
    }

    fun renameGroup(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        saveGroups(groups().map { if (it.id == id) it.copy(name = trimmed) else it })
    }

    fun deleteGroup(id: String) {
        if (id == MacroGroup.DEFAULT_ID) return
        val moved = bindings().map { binding ->
            if (binding.groupId == id) binding.copy(groupId = MacroGroup.DEFAULT_ID) else binding
        }
        saveBindings(moved)
        saveGroups(groups().filterNot { it.id == id })
        setGroupCollapsed(id, false)
    }

    fun setGroupEnabled(id: String, enabled: Boolean) {
        saveGroups(groups().map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun setGroupApps(id: String, packageNames: List<String>, packageLabels: List<String>) {
        saveGroups(groups().map { group ->
            if (group.id == id) {
                group.copy(packageNames = packageNames, packageLabels = packageLabels)
            } else {
                group
            }
        })
    }

    fun setGroupAutoToggle(id: String, auto: Boolean) {
        saveGroups(groups().map { group ->
            if (group.id == id) {
                group.copy(autoToggleByApp = auto)
            } else {
                group
            }
        })
    }

    /**
     * 포그라운드 앱 패키지에 따라 자동 ON/OFF가 켜진 그룹들의 상태를 갱신합니다.
     * 실제로 상태가 바뀐 그룹이 있을 때만 저장 후 true를 반환합니다.
     */
    fun applyForegroundPackage(packageName: String?): Boolean {
        val currentGroups = groups()
        val pkg = packageName?.takeIf { it.isNotBlank() && it != "null" }
        var changed = false

        val updated = currentGroups.map { group ->
            if (group.autoToggleByApp && group.packageNames.isNotEmpty()) {
                val shouldBeEnabled = pkg != null && pkg in group.packageNames
                if (group.enabled != shouldBeEnabled) {
                    changed = true
                    group.copy(enabled = shouldBeEnabled)
                } else {
                    group
                }
            } else {
                group
            }
        }

        if (changed) {
            saveGroups(updated)
            return true
        }
        return false
    }

    fun isGroupEnabled(groupId: String): Boolean {
        val list = groups()
        val found = list.firstOrNull { it.id == groupId }
            ?: list.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
        return found?.enabled ?: true
    }

    fun collapsedGroupIds(): Set<String> =
        prefs.getStringSet(KEY_COLLAPSED_GROUPS, emptySet())?.toSet() ?: emptySet()

    fun setGroupCollapsed(id: String, collapsed: Boolean) {
        val next = collapsedGroupIds().toMutableSet()
        if (collapsed) next.add(id) else next.remove(id)
        prefs.edit().putStringSet(KEY_COLLAPSED_GROUPS, next).apply()
    }

    private fun normalizeGroups(raw: List<MacroGroup>): List<MacroGroup> {
        val distinct = raw.distinctBy { it.id }
        val defaultGroup = distinct.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
            ?: MacroGroup.default()
        val others = distinct.filter { it.id != MacroGroup.DEFAULT_ID }
        return listOf(defaultGroup) + others
    }

    private fun groupEnabledLookup(): (String) -> Boolean {
        val list = groups()
        val map = list.associateBy { it.id }
        val defaultEnabled = map[MacroGroup.DEFAULT_ID]?.enabled ?: true
        return { groupId -> map[groupId]?.enabled ?: defaultEnabled }
    }

    fun migrateSwipePresetDefaults(width: Float, height: Float): Boolean {
        if (prefs.getInt(KEY_SWIPE_DEFAULT_VERSION, 1) >= SWIPE_DEFAULT_VERSION) return false

        var changed = false
        val updated = bindings().map { binding ->
            val preset = DeliveryPreset.fromName(binding.preset)
            if (preset == null || preset.actionType != ActionType.SWIPE) return@map binding

            val legacy = DeliveryPreset.looksLikeLegacySwipe(binding, height)
            val offVertical = DeliveryPreset.looksOffVerticalSwipe(binding, width)
            if (!legacy && !offVertical) return@map binding

            val defaults = preset.defaultSwipePoints(width, height) ?: return@map binding
            changed = true
            binding.copy(start = defaults.first, end = defaults.second)
        }

        if (changed) saveBindings(updated)
        prefs.edit().putInt(KEY_SWIPE_DEFAULT_VERSION, SWIPE_DEFAULT_VERSION).apply()
        return changed
    }

    fun hasPressBinding(keyCode: Int, pressType: PressType, foregroundPackage: String?): Boolean {
        val groupEnabled = groupEnabledLookup()
        return bindings().any {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.button.keyCode == keyCode &&
                it.pressType == pressType &&
                it.matchesForeground(foregroundPackage)
        }
    }

    fun hasTripleBinding(keyCode: Int, foregroundPackage: String?): Boolean =
        hasPressBinding(keyCode, PressType.TRIPLE, foregroundPackage)

    fun hasBindingFor(keyCode: Int, foregroundPackage: String?): Boolean {
        val groupEnabled = groupEnabledLookup()
        return bindings().any {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.button.keyCode == keyCode &&
                it.matchesForeground(foregroundPackage)
        }
    }

    fun find(keyCode: Int, pressType: PressType, foregroundPackage: String?): MacroBinding? {
        val groupEnabled = groupEnabledLookup()
        val candidates = bindings().filter {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.button.keyCode == keyCode &&
                it.pressType == pressType
        }
        return candidates.firstOrNull { !it.isAllApps && it.matchesForeground(foregroundPackage) }
            ?: candidates.firstOrNull { it.isAllApps }
    }

    private fun readPoint(xKey: String, yKey: String): ScreenPoint? {
        if (!prefs.contains(xKey) || !prefs.contains(yKey)) return null
        return ScreenPoint(prefs.getFloat(xKey, 0f), prefs.getFloat(yKey, 0f))
    }

    private fun writePoint(xKey: String, yKey: String, point: ScreenPoint?) {
        val editor = prefs.edit()
        if (point == null) {
            editor.remove(xKey).remove(yKey)
        } else {
            editor.putFloat(xKey, point.x).putFloat(yKey, point.y)
        }
        editor.apply()
    }

    private companion object {
        const val PREFS_NAME = "rider_remote"
        const val KEY_ENABLED = "enabled"
        const val KEY_REMOTE_NAME = "remote_device_name"
        const val KEY_KEY_FILTER_MODE = "key_filter_mode"
        const val KEY_SHOW_EXECUTION_VISUAL = "show_execution_visual"
        const val KEY_VISUAL_DURATION_MS = "visual_duration_ms"
        const val KEY_VISUAL_COLOR_ARGB = "visual_color_argb"
        const val KEY_VISUAL_ALPHA_PERCENT = "visual_alpha_percent"
        const val KEY_BINDINGS = "bindings"
        const val KEY_MACRO_GROUPS = "macro_groups"
        const val KEY_COLLAPSED_GROUPS = "collapsed_groups"
        const val KEY_DRAFT_START_X = "draft_start_x"
        const val KEY_DRAFT_START_Y = "draft_start_y"
        const val KEY_DRAFT_END_X = "draft_end_x"
        const val KEY_DRAFT_END_Y = "draft_end_y"
        const val KEY_SWIPE_DEFAULT_VERSION = "swipe_default_version"
        const val KEY_AIM_SEQ = "aim_seq"
        const val KEY_AIM_SLOT = "aim_slot"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
        const val KEY_LAST_SAVED_ID = "last_saved_binding_id"

        const val SWIPE_DEFAULT_VERSION = 3
    }
}