package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object MacroBackup {

    const val FORMAT = "remote-switch-settings"
    const val FORMAT_VERSION = 3

    data class Settings(
        val enabled: Boolean = true,
        val remoteDeviceName: String = "",
        val keyFilterMode: KeyFilterMode = KeyFilterMode.INCLUDE_VIRTUAL,
        val showExecutionVisual: Boolean = true,
        val visualStyle: VisualStyle = VisualStyle()
    )

    data class Parsed(
        val macros: List<MacroBinding>,
        val settings: Settings?,
        val skipped: Int,
        val exportedAtMillis: Long?,
        val groups: List<MacroGroup> = emptyList()
    )

    sealed interface Result {
        data class Ok(val parsed: Parsed) : Result
        data class Failure(val reason: Reason) : Result
    }

    enum class Reason {
        NOT_JSON,
        WRONG_FORMAT,
        NO_MACROS
    }

    fun buildJson(
        store: MacroStore,
        versionName: String,
        versionCode: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val groups = JSONArray()
        store.groups().forEach { groups.put(it.toJson()) }

        val macros = JSONArray()
        store.bindings().forEach { macros.put(it.toJson()) }

        val settings = JSONObject().apply {
            put("enabled", store.enabled)
            put("remoteDeviceName", store.remoteDeviceName)
            put("keyFilterMode", store.keyFilterMode.storageValue)
            put("showExecutionVisual", store.showExecutionVisual)
            put("visualStyle", JSONObject().apply {
                put("durationMs", store.visualDurationMs)
                put("colorArgb", store.visualColorArgb)
                put("alphaPercent", store.visualAlphaPercent)
            })
        }

        return JSONObject().apply {
            put("format", FORMAT)
            put("formatVersion", FORMAT_VERSION)
            put("app", "Remote Switch")
            put("package", "com.jdene.riderremote")
            put("versionName", versionName)
            put("versionCode", versionCode)
            put("exportedAt", isoUtc(nowMillis))
            put("macroCount", macros.length())
            put("groups", groups)
            put("macros", macros)
            put("settings", settings)
        }.toString(2)
    }

    fun parse(text: String): Result {
        val trimmed = text.trim().removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return Result.Failure(Reason.NOT_JSON)

        return runCatching {
            when (trimmed.first()) {
                '[' -> {
                    val read = readMacros(JSONArray(trimmed))
                    if (read.macros.isEmpty()) {
                        Result.Failure(Reason.NO_MACROS)
                    } else {
                        val groups = listOf(MacroGroup.default())
                        Result.Ok(
                            Parsed(
                                macros = normalizeMacroGroups(read.macros, groups),
                                settings = null,
                                skipped = read.skipped,
                                exportedAtMillis = null,
                                groups = groups
                            )
                        )
                    }
                }

                '{' -> parseObject(JSONObject(trimmed))

                else -> Result.Failure(Reason.NOT_JSON)
            }
        }.getOrDefault(Result.Failure(Reason.NOT_JSON))
    }

    private fun parseObject(root: JSONObject): Result {
        val format = root.optString("format")
        if (format.isNotBlank() && format != FORMAT) return Result.Failure(Reason.WRONG_FORMAT)

        val formatVersion = root.optInt("formatVersion", 1)
        if (formatVersion > FORMAT_VERSION) return Result.Failure(Reason.WRONG_FORMAT)

        val array = root.optJSONArray("macros") ?: root.optJSONArray("bindings")
            ?: return Result.Failure(Reason.WRONG_FORMAT)

        val read = readMacros(array)
        if (read.macros.isEmpty()) return Result.Failure(Reason.NO_MACROS)

        val groups = readGroups(root.optJSONArray("groups"))
        val normalizedMacros = normalizeMacroGroups(read.macros, groups)

        return Result.Ok(
            Parsed(
                macros = normalizedMacros,
                settings = root.optJSONObject("settings")?.let { readSettings(it) },
                skipped = read.skipped,
                exportedAtMillis = parseIsoUtc(root.optString("exportedAt")),
                groups = groups
            )
        )
    }

    private fun readGroups(array: JSONArray?): List<MacroGroup> {
        if (array == null || array.length() == 0) {
            return listOf(MacroGroup.default())
        }
        val parsed = (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { MacroGroup.fromJson(it) }
        }
        val distinct = parsed.distinctBy { it.id }
        val defaultGroup = distinct.firstOrNull { it.id == MacroGroup.DEFAULT_ID }
            ?: MacroGroup.default()
        val others = distinct.filter { it.id != MacroGroup.DEFAULT_ID }
        return listOf(defaultGroup) + others
    }

    private fun normalizeMacroGroups(
        macros: List<MacroBinding>,
        groups: List<MacroGroup>
    ): List<MacroBinding> {
        val validIds = groups.map { it.id }.toSet()
        return macros.map { binding ->
            if (binding.groupId in validIds) {
                binding
            } else {
                binding.copy(groupId = MacroGroup.DEFAULT_ID)
            }
        }
    }

    private class ReadMacros(val macros: List<MacroBinding>, val skipped: Int)

    private fun readMacros(array: JSONArray): ReadMacros {
        val macros = ArrayList<MacroBinding>(array.length())
        var skipped = 0
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index)
            if (json == null || json.optInt("keyCode", 0) <= 0) {
                skipped++
                continue
            }
            val binding = runCatching { MacroBinding.fromJson(json) }.getOrNull()
            if (binding == null) {
                skipped++
                continue
            }
            macros.add(
                if (binding.id.isBlank()) {
                    binding.copy(id = UUID.randomUUID().toString())
                } else {
                    binding
                }
            )
        }
        return ReadMacros(macros, skipped)
    }

    private fun readSettings(json: JSONObject): Settings {
        val styleJson = json.optJSONObject("visualStyle")
        val style = if (styleJson == null) {
            VisualStyle()
        } else {
            VisualStyle(
                durationMs = styleJson.optInt("durationMs", VisualStyle.DEFAULT_DURATION_MS),
                colorArgb = styleJson.optInt("colorArgb", VisualStyle.DEFAULT_COLOR_ARGB),
                alphaPercent = styleJson.optInt("alphaPercent", VisualStyle.DEFAULT_ALPHA_PERCENT)
            ).clamped
        }
        return Settings(
            enabled = json.optBoolean("enabled", true),
            remoteDeviceName = json.optString("remoteDeviceName").takeIf { it != "null" }.orEmpty(),
            keyFilterMode = KeyFilterMode.fromStorage(
                json.optString("keyFilterMode").takeIf { it.isNotBlank() && it != "null" }
            ),
            showExecutionVisual = json.optBoolean("showExecutionVisual", true),
            visualStyle = style
        )
    }

    fun applyTo(store: MacroStore, parsed: Parsed, nowMillis: Long = System.currentTimeMillis()): Int {
        val groupsToSave = if (parsed.groups.isEmpty()) {
            listOf(MacroGroup.default())
        } else {
            parsed.groups
        }
        store.saveGroups(groupsToSave)
        val savedGroups = store.groups()
        val normalizedMacros = normalizeMacroGroups(parsed.macros, savedGroups)
        store.saveBindings(normalizedMacros)

        parsed.settings?.let { settings ->
            store.enabled = settings.enabled
            store.keyFilterMode = settings.keyFilterMode
            store.showExecutionVisual = settings.showExecutionVisual
            store.saveVisualStyle(settings.visualStyle)
        }
        store.lastBackupAtMillis = nowMillis
        return normalizedMacros.size
    }

    private fun isoUtc(millis: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(millis))
    }

    private fun parseIsoUtc(raw: String): Long? {
        val value = raw.trim()
        if (value.isEmpty() || value == "null") return null
        return runCatching {
            val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            format.parse(value)?.time
        }.getOrNull()
    }
}