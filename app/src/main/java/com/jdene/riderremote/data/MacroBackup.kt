package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * 1.1.0: 매크로 설정 백업/복원.
 * 1.1.2: 매크로 그룹 목록(`groups`)과 매크로의 `groupId` 를 함께 저장·복원합니다(`formatVersion = 2`).
 * 1.1.3: 다중 대상 앱(`extraTargetPackages`·`extraTargetLabels`)과 그룹 앱 자동 ON/OFF(`packageNames`·`packageLabels`·`autoToggleByApp`)를 저장·복원합니다(`formatVersion = 3`).
 * 1.2.1: 보드 레이아웃(`board_layout_v2` — 슬롯 틀 + 앱별 매크로 매핑)을 함께 저장·복원합니다(`formatVersion = 4`).
 *        v3 이하 백업에는 보드가 없으므로, 복원할 때 매크로 목록으로 기본 배치를 만듭니다.
 *
 * 서버·계정 없이 폰 안에서 끝나는 기능입니다. 매크로 목록과 화면 설정을 JSON 한 장으로
 * 내보내고, 같은 JSON 을 다시 읽어 복원합니다. 파일 선택·읽기·쓰기는 액티비티가
 * `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` 로 맡고, 이 객체는 텍스트만 다룹니다.
 */
object MacroBackup {

    /** 이 앱의 백업 파일임을 표시하는 값 */
    const val FORMAT = "remote-switch-settings"

    /** 파일 형식 번호. 형식이 바뀌면 올리고, 읽을 때 모르는 번호는 거부합니다. */
    const val FORMAT_VERSION = 4

    /**
     * 함께 저장하는 화면 설정.
     *
     * `remoteDeviceName` 은 저장만 하고 복원할 때는 적용하지 않습니다. 블루투스 리모콘 이름은
     * 폰마다 페어링 상태에 따라 다를 수 있어서, 다른 폰에서 그대로 덮어쓰면 리모콘 키를 하나도
     * 받지 못하는 상태가 될 수 있기 때문입니다.
     */
    data class Settings(
        val enabled: Boolean = true,
        val remoteDeviceName: String = "",
        val keyFilterMode: KeyFilterMode = KeyFilterMode.INCLUDE_VIRTUAL,
        val showExecutionVisual: Boolean = true,
        val visualStyle: VisualStyle = VisualStyle()
    )

    /** 파일을 읽어 들인 결과 (아직 저장소에 쓰지는 않은 상태) */
    data class Parsed(
        val macros: List<MacroBinding>,
        val settings: Settings?,
        val skipped: Int,
        val exportedAtMillis: Long?,
        val groups: List<MacroGroup> = emptyList(),
        /** 1.2.1: 백업에 들어 있던 보드 레이아웃. v3 이하 백업이면 null → 복원 시 기본 배치 */
        val boardLayout: BoardLayout? = null
    )

    /** 읽기 결과: 성공이면 [Ok], 실패면 [Failure] */
    sealed interface Result {
        data class Ok(val parsed: Parsed) : Result
        data class Failure(val reason: Reason) : Result
    }

    /** 실패 이유 — 화면에 보여 줄 문구는 UI 에서 고릅니다. */
    enum class Reason {
        /** JSON 이 아님 (빈 파일 포함) */
        NOT_JSON,

        /** JSON 이지만 Remote Switch 백업 파일이 아님 */
        WRONG_FORMAT,

        /** 백업 파일이지만 매크로가 하나도 없음 */
        NO_MACROS
    }

    /**
     * 지금 저장된 설정을 백업 JSON 텍스트로 만듭니다.
     *
     * @param versionName·versionCode 는 `BuildConfig` 값을 그대로 넘겨, 나중에 어떤 버전에서
     *   만든 백업인지 파일만 보고 알 수 있게 합니다.
     */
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
            put("boardLayout", store.boardLayout().toJson())
            put("settings", settings)
        }.toString(2)
    }

    /** 백업 텍스트를 읽어 매크로·그룹·설정으로 바꿉니다. 저장소는 건드리지 않습니다. */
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
                groups = groups,
                boardLayout = root.optJSONObject("boardLayout")?.let { board ->
                    BoardLayout.fromJson(board.toString())
                }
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

    /**
     * 배열에서 매크로를 읽습니다. 읽을 수 없는 항목은 세어 두었다가 사용자에게 알립니다.
     * (앱이 직접 만든 백업은 모두 읽히고, 손으로 고친 파일에서 깨진 항목만 건너뜁니다.)
     */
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

    /**
     * 읽어 둔 백업을 저장소에 적용합니다. 그룹과 매크로는 기존 목록을 **통째로 바꿉니다**
     * (호출 전에 사용자 확인을 받는 것은 화면 쪽 몫입니다).
     *
     * 리모콘 기기 선택(`remoteDeviceName`)은 이 폰에 맞게 그대로 둡니다.
     *
     * @return 복원한 매크로 개수
     */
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

        // 1.2.1: 보드 레이아웃도 함께 복원합니다. 옛 백업(v3 이하)은 매크로 목록으로 기본 배치를 만듭니다.
        val restoredLayout = parsed.boardLayout
            ?: BoardLayout.fromLegacy(normalizedMacros, savedGroups)
        val validGroupIds = savedGroups.map { it.id }.toSet()
        val validMacroIds = normalizedMacros.map { it.id }.toSet()
        val returned = restoredLayout.sanitized().retainingMacros(validMacroIds)
        // 1.2.2: 복원한 보드도 버튼 하나 = 슬롯 하나로 맞춥니다.
        val prepared = returned.copy(mapping = returned.mapping.filterKeys { it in validGroupIds })
            .consolidated(normalizedMacros)
        store.saveBoardLayout(prepared)
        store.clearBoardDraft()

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

    /** `exportedAt` 은 참고용이라, 읽지 못해도 복원은 그대로 진행합니다. */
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