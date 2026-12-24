package com.jdene.riderremote.data

import android.content.Context
import org.json.JSONArray
import java.util.UUID

/**
 * 매크로 설정 저장소. SharedPreferences 에 JSON 문자열로 보관합니다.
 * (서버·DB 없이 폰 안에서만 도는 개인용 앱이라 이 정도면 충분합니다.)
 */
class MacroStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 리모콘 키 감지 전체 켜기/끄기 */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /**
     * 1.2.14: 보이스 터치(VOICE) 전체 켜기/끄기 — 기본값 OFF.
     * 꺼져 있으면 버튼에 VOICE 동작을 붙여 두어도 듣지 않습니다.
     */
    var voiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ENABLED, value).apply()

    /**
     * 1.2.14: 한 번 들을 때 인식 시간(초). 기본 6초, 3~10초.
     * 무음이 이어지면 시간이 남아도 조기 종료합니다.
     */
    var voiceListenSeconds: Int
        get() = prefs.getInt(KEY_VOICE_LISTEN_SECONDS, DEFAULT_VOICE_LISTEN_SECONDS)
            .coerceIn(MIN_VOICE_LISTEN_SECONDS, MAX_VOICE_LISTEN_SECONDS)
        set(value) = prefs.edit()
            .putInt(
                KEY_VOICE_LISTEN_SECONDS,
                value.coerceIn(MIN_VOICE_LISTEN_SECONDS, MAX_VOICE_LISTEN_SECONDS)
            )
            .apply()

    /**
     * 1.2.14: 보이스 터치 `상시 듣기(계속 듣기)` — 기본값 OFF.
     * 켜져 있으면 인식 세션이 끝날 때마다 짧은 간격으로 다시 들어 계속 듣습니다.
     */
    var voiceAlwaysListen: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ALWAYS_LISTEN, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ALWAYS_LISTEN, value).apply()

    /**
     * 1.2.14 v7: 상시 듣기 **자동 재개 허용** 플래그 — 기본값 OFF.
     *
     * 신뢰 발신자(`바로` 정식·테스트 · 자기 자신 · 사용자가 앱 안 스위치로 직접 ON)가 보이스 터치를
     * 켰을 때만 `true` 로 두고, 미신뢰 발신의 `VoiceToggleReceiver` 가 `voiceEnabled` 만 켰을 때는
     * `false` 로 둡니다. `RiderAccessibilityService.onServiceConnected` 는
     * `voiceEnabled && voiceAlwaysListen && voiceAlwaysAutoResumeAllowed` 일 때만 상시 듣기를 자동 시작합니다.
     */
    var voiceAlwaysAutoResumeAllowed: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ALWAYS_AUTO_RESUME_ALLOWED, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ALWAYS_AUTO_RESUME_ALLOWED, value).apply()

    /** 1.2.14: 리모콘 자체의 `플로팅 ON/OFF 버튼` 표시 여부 — 기본값 OFF. */
    var voiceFloatingButton: Boolean
        get() = prefs.getBoolean(KEY_VOICE_FLOATING, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_FLOATING, value).apply()

    /** 플로팅 ON/OFF 버튼의 마지막 화면 위치(px). -1 이면 아직 정하지 않음(기본 위치 사용). */
    var voiceFloatingX: Int
        get() = prefs.getInt(KEY_VOICE_FLOATING_X, -1)
        set(value) = prefs.edit().putInt(KEY_VOICE_FLOATING_X, value).apply()

    var voiceFloatingY: Int
        get() = prefs.getInt(KEY_VOICE_FLOATING_Y, -1)
        set(value) = prefs.edit().putInt(KEY_VOICE_FLOATING_Y, value).apply()

    /**
     * 1.2.14 v17: 음성 명령어(`voiceTrigger`)가 붙은 매크로만 추립니다.
     *
     * 접근성 서비스의 보이스 터치 엔진이 말할 때마다 읽습니다(저장 시점이 아니라 실행 시점에 읽어
     * 편집 화면에서 바꾼 음성 명령어가 바로 반영됩니다). 꺼 둔 매크로·꺼 둔 그룹·`ActionType.VOICE`
     * 매크로는 제외합니다.
     */
    fun voiceMacroBindings(): List<MacroBinding> {
        val groupEnabled = groupEnabledLookup()
        return bindings().filter {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.actionType != ActionType.VOICE &&
                !it.voiceTrigger.isNullOrBlank()
        }
    }

    /**
     * 1.2.14: 사용자가 등록한 커스텀 음성 명령(단어 → 좌표 탭 / 좌표 스와이프) 목록.
     * SharedPreferences JSON 문자열로만 저장합니다(인식 문장 로그·외부 전송 없음).
     */
    fun voiceCommands(): List<VoiceCustomCommand> {
        val raw = prefs.getString(KEY_VOICE_COMMANDS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { VoiceCustomCommand.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveVoiceCommands(list: List<VoiceCustomCommand>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_VOICE_COMMANDS, array.toString()).apply()
    }

    fun upsertVoiceCommand(command: VoiceCustomCommand) {
        val list = voiceCommands().toMutableList()
        val index = list.indexOfFirst { it.id == command.id }
        if (index >= 0) list[index] = command else list.add(command)
        saveVoiceCommands(list)
    }

    fun removeVoiceCommand(id: String) {
        saveVoiceCommands(voiceCommands().filterNot { it.id == id })
    }

    /**
     * 1.2.14 v9: 기본 내장 스와이프 4종(위로·아래로·왼쪽·오른쪽)의 사용자 좌표 오버라이드 목록.
     * 저장된 값이 없으면 빈 목록 → 실행 시 기존 기본값(세로 72%↔28%, 가로 72%↔28%)을 그대로 씁니다.
     */
    fun builtinSwipeOverrides(): List<VoiceBuiltinSwipeOverride> {
        val raw = prefs.getString(KEY_VOICE_BUILTIN_SWIPE_OVERRIDES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { VoiceBuiltinSwipeOverride.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBuiltinSwipeOverrides(list: List<VoiceBuiltinSwipeOverride>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_VOICE_BUILTIN_SWIPE_OVERRIDES, array.toString()).apply()
    }

    fun builtinSwipeOverride(action: VoiceMatchPolicy.VoiceBuiltin): VoiceBuiltinSwipeOverride? =
        builtinSwipeOverrides().overrideFor(action)

    fun upsertBuiltinSwipeOverride(override: VoiceBuiltinSwipeOverride) {
        saveBuiltinSwipeOverrides(builtinSwipeOverrides().upsertOverride(override))
    }

    fun removeBuiltinSwipeOverride(action: VoiceMatchPolicy.VoiceBuiltin) {
        saveBuiltinSwipeOverrides(builtinSwipeOverrides().removeOverride(action))
    }

    /**
     * 1.2.14 v10: `화면 버튼 이름 보기` 로 스캔한 **앱별 버튼 숨은 이름 목록**(최근 스캔 순, 앱당 최신 1건).
     * 보이스 탭의 접힘 섹션 "앱별 버튼 숨은 이름 목록"에서 읽습니다.
     */
    fun inspectorScans(): List<VoiceInspectorScan> {
        val raw = prefs.getString(KEY_VOICE_INSPECTOR_SCANS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { VoiceInspectorScan.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    /** 같은 앱의 이전 스캔은 새 스캔으로 교체하고, 최근 [MAX_VOICE_INSPECTOR_SCANS]개 앱만 남깁니다. */
    fun saveInspectorScan(scan: VoiceInspectorScan) {
        val kept = inspectorScans().filterNot { it.packageName == scan.packageName }
        val next = (listOf(scan) + kept).take(MAX_VOICE_INSPECTOR_SCANS)
        val array = JSONArray()
        next.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_VOICE_INSPECTOR_SCANS, array.toString()).apply()
    }

    fun removeInspectorScan(packageName: String) {
        val next = inspectorScans().filterNot { it.packageName == packageName }
        val array = JSONArray()
        next.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_VOICE_INSPECTOR_SCANS, array.toString()).apply()
    }

    /**
     * 1.2.14 v13: 숨은 이름 → 별칭 연결 목록(`spokenPhrase` → 화면의 `targetHiddenName` 버튼).
     * SharedPreferences JSON 문자열(`voice_hidden_aliases`)로만 저장합니다(외부 전송 없음).
     */
    fun voiceHiddenAliases(): List<VoiceHiddenAlias> {
        val raw = prefs.getString(KEY_VOICE_HIDDEN_ALIASES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { VoiceHiddenAlias.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveVoiceHiddenAliases(list: List<VoiceHiddenAlias>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_VOICE_HIDDEN_ALIASES, array.toString()).apply()
    }

    fun upsertVoiceHiddenAlias(alias: VoiceHiddenAlias) {
        val list = voiceHiddenAliases().toMutableList()
        val index = list.indexOfFirst { it.id == alias.id }
        if (index >= 0) list[index] = alias else list.add(alias)
        saveVoiceHiddenAliases(list)
    }

    fun removeVoiceHiddenAlias(id: String) {
        saveVoiceHiddenAliases(voiceHiddenAliases().filterNot { it.id == id })
    }

    /** 사용자가 고른 리모콘 이름 (비어 있으면 외부 기기 전체를 받습니다) */
    var remoteDeviceName: String
        get() = prefs.getString(KEY_REMOTE_NAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_REMOTE_NAME, value).apply()

    /**
     * 0.2.5: 리모콘 키를 어디까지 받을지.
     *
     * 0.2.4까지는 외부 입력 장치(isExternal)로 확인된 키만 받아서, 갤럭시에서 리모콘 신호가
     * 기기 정보 없이(가상·미디어 키로) 들어오면 매크로가 안 먹었습니다. 기본값은 그런 키까지
     * 받는 [KeyFilterMode.INCLUDE_VIRTUAL]입니다.
     */
    var keyFilterMode: KeyFilterMode
        get() = KeyFilterMode.fromStorage(prefs.getString(KEY_KEY_FILTER_MODE, null))
        set(value) = prefs.edit().putString(KEY_KEY_FILTER_MODE, value.storageValue).apply()

    /**
     * 0.2.4: 매크로가 실행될 때 눌리는 위치·스와이프 경로를 화면에 잠깐 보여 줄지.
     * 기본값은 켜짐이고, 홈 화면 설정 타일에서 끌 수 있습니다.
     */
    var showExecutionVisual: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EXECUTION_VISUAL, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_EXECUTION_VISUAL, value).apply()

    /**
     * 0.2.7: 시각화가 화면에 보이는 시간(ms). 기본 500ms, 범위 200~1500ms.
     * 범위를 벗어난 값이 들어와도 저장할 때 잘라 냅니다.
     */
    var visualDurationMs: Int
        get() = prefs.getInt(KEY_VISUAL_DURATION_MS, VisualStyle.DEFAULT_DURATION_MS)
            .coerceIn(VisualStyle.MIN_DURATION_MS, VisualStyle.MAX_DURATION_MS)
        set(value) = prefs.edit().putInt(
            KEY_VISUAL_DURATION_MS,
            value.coerceIn(VisualStyle.MIN_DURATION_MS, VisualStyle.MAX_DURATION_MS)
        ).apply()

    /** 0.2.7: 시각화 색(ARGB). 기본 민트 `#2AC1BC`. */
    var visualColorArgb: Int
        get() = prefs.getInt(KEY_VISUAL_COLOR_ARGB, VisualStyle.DEFAULT_COLOR_ARGB)
        set(value) = prefs.edit().putInt(KEY_VISUAL_COLOR_ARGB, value).apply()

    /** 0.2.7: 시각화 투명도(%). 기본 85%, 범위 20~100%. */
    var visualAlphaPercent: Int
        get() = prefs.getInt(KEY_VISUAL_ALPHA_PERCENT, VisualStyle.DEFAULT_ALPHA_PERCENT)
            .coerceIn(VisualStyle.MIN_ALPHA_PERCENT, VisualStyle.MAX_ALPHA_PERCENT)
        set(value) = prefs.edit().putInt(
            KEY_VISUAL_ALPHA_PERCENT,
            value.coerceIn(VisualStyle.MIN_ALPHA_PERCENT, VisualStyle.MAX_ALPHA_PERCENT)
        ).apply()

    /** 0.2.7: 지금 저장된 시각화 모양 세 가지를 한 번에 읽습니다. */
    val visualStyle: VisualStyle
        get() = VisualStyle(
            durationMs = visualDurationMs,
            colorArgb = visualColorArgb,
            alphaPercent = visualAlphaPercent
        )

    /** 0.2.7: 다이얼로그에서 고른 모양을 한 번에 저장합니다. */
    fun saveVisualStyle(style: VisualStyle) {
        val safe = style.clamped
        prefs.edit()
            .putInt(KEY_VISUAL_DURATION_MS, safe.durationMs)
            .putInt(KEY_VISUAL_COLOR_ARGB, safe.colorArgb)
            .putInt(KEY_VISUAL_ALPHA_PERCENT, safe.alphaPercent)
            .apply()
    }

    /**
     * 1.1.0: 마지막으로 백업을 내보내거나 불러온 시각(ms). 0 이면 아직 없음.
     * 홈 화면 백업 카드에 "마지막 백업"으로 보여 줍니다.
     */
    var lastBackupAtMillis: Long
        get() = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_BACKUP_AT, value).apply()

    /** 조준점으로 마지막에 찍은 시작 좌표 */
    var draftStart: ScreenPoint?
        get() = readPoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y)
        set(value) = writePoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y, value)

    /** 조준점으로 마지막에 찍은 도착 좌표 (스와이프용) */
    var draftEnd: ScreenPoint?
        get() = readPoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y)
        set(value) = writePoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y, value)

    /**
     * 조준점 저장 횟수와 마지막 저장이 찍은 범위.
     *
     * 배달앱 화면에 갔다 오는 사이 앱이 다시 만들어지면 편집 화면의 메모리 상태가 날아가므로,
     * 저장된 찍기 결과를 잃지 않도록 번호를 남겨 두고 앱이 돌아올 때 편집 화면에 다시 채웁니다.
     */
    val aimSeq: Int
        get() = prefs.getInt(KEY_AIM_SEQ, 0)

    val aimSlotName: String
        get() = prefs.getString(KEY_AIM_SLOT, AimSlot.BOTH.name) ?: AimSlot.BOTH.name

    /**
     * 1.1.5: 편집 화면이 마지막으로 적용한 조준점 결과 번호([aimSeq]).
     * 앱 프로세스가 다시 떠도 "이 조준점은 이미 편집창에 넣었다"를 알 수 있게 저장해 둡니다.
     */
    var appliedAimSeq: Int
        get() = prefs.getInt(KEY_APPLIED_AIM_SEQ, 0)
        set(value) = prefs.edit().putInt(KEY_APPLIED_AIM_SEQ, value).apply()

    fun recordAimCapture(slot: AimSlot) {
        prefs.edit()
            .putInt(KEY_AIM_SEQ, aimSeq + 1)
            .putString(KEY_AIM_SLOT, slot.name)
            .apply()
    }

    /**
     * 1.1.1: 마지막으로 저장한 매크로 id.
     *
     * 조준점을 띄울 때 "가장 마지막에 저장된 좌표"에서 시작하려고 기억해 둡니다.
     */
    var lastSavedBindingId: String
        get() = prefs.getString(KEY_LAST_SAVED_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_SAVED_ID, value).apply()

    /**
     * 1.1.1: 마지막으로 저장한 매크로(없으면 목록의 마지막 항목).
     * 백업으로 목록을 통째로 바꿨거나 아직 저장한 적이 없으면 null 일 수 있습니다.
     */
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
        // 1.2.1: 지운 매크로가 보드 슬롯에 남아 빈 카드로 보이지 않게 매핑도 함께 정리합니다.
        val cleaned = boardLayout().withoutMacro(id)
        saveBoardLayout(cleaned)
    }

    // ----------------------------------------------------------------
    // 1.2.1: 보드 레이아웃(board_layout_v2) — 슬롯 틀 + 앱별 매크로 매핑
    // ----------------------------------------------------------------

    /**
     * 지금 보드 레이아웃을 읽습니다.
     *
     * 저장된 값이 없으면(1.2.0 → 1.2.1 첫 실행) 1.2.0의 매크로 목록을 26칸 기준 타일로 옮겨
     * 슬롯·매핑을 만들고, 옮기기 전 값을 `board_v1_backup` 에 보관합니다.
     */
    /** 1.2.10: 1.2.9 이하에서 쓰던 저장값이 이미 있는지(보상형 잠금 마이그레이션 판단용). */
    fun hasStoredState(): Boolean =
        prefs.contains(KEY_BOARD_LAYOUT_V2) || prefs.contains(KEY_BINDINGS) || prefs.contains(KEY_MACRO_GROUPS)

    fun boardLayout(): BoardLayout {
        val raw = prefs.getString(KEY_BOARD_LAYOUT_V2, null)
        val stored = BoardLayout.fromJson(raw)
        var base = stored ?: run {
            backupLegacyBoardOnce()
            BoardLayout.fromLegacy(bindings(), groups()).also { saveBoardLayout(it) }
        }

        // 1.2.2: 같은 물리 버튼의 동작들을 슬롯 하나로 한 번만 합칩니다.
        //         (이후에는 사용자가 정한 배치를 그대로 존중합니다.)
        if (!prefs.getBoolean(KEY_BOARD_BUTTON_MERGE, false)) {
            base = base.consolidated(bindings())
            saveBoardLayout(base)
            prefs.edit().putBoolean(KEY_BOARD_BUTTON_MERGE, true).apply()
        }

        // 1.2.3: 슬롯마다 담당 리모콘 키를 한 번 채워 둡니다(기존 매크로의 키코드 승격 + 중복 정리).
        if (!prefs.getBoolean(KEY_BOARD_SLOT_KEY, false)) {
            val promoted = base.promoteKeys(bindings())
            if (promoted != base) saveBoardLayout(promoted)
            prefs.edit().putBoolean(KEY_BOARD_SLOT_KEY, true).apply()
            base = promoted
        }
        return base
    }

    fun saveBoardLayout(layout: BoardLayout) {
        prefs.edit().putString(KEY_BOARD_LAYOUT_V2, layout.toJson().toString()).apply()
    }

    /** 꾸미기 모드 초안 — [완료] 전까지는 이 값만 바뀌고 보드에는 반영되지 않습니다. */
    fun boardDraft(): BoardLayout? = BoardLayout.fromJson(prefs.getString(KEY_BOARD_LAYOUT_DRAFT, null))

    fun saveBoardDraft(layout: BoardLayout) {
        prefs.edit().putString(KEY_BOARD_LAYOUT_DRAFT, layout.toJson().toString()).apply()
    }

    fun clearBoardDraft() {
        prefs.edit().remove(KEY_BOARD_LAYOUT_DRAFT).apply()
    }

    /**
     * 1.2.2: 그 앱(그룹)의 슬롯 하나(물리 버튼 하나)에 매크로를 더합니다.
     * 누름 방식이 다른 동작들이 같은 슬롯에 함께 들어갑니다.
     */
    fun addSlotMacro(groupId: String, slotId: String, macroId: String) {
        saveBoardLayout(boardLayout().withMacro(groupId, slotId, macroId))
    }

    /** 그 슬롯(버튼)의 동작 하나만 매핑에서 뺍니다(매크로 자체는 남겨 둡니다). */
    fun removeSlotMacro(groupId: String, slotId: String, macroId: String) {
        saveBoardLayout(boardLayout().withoutMacroAt(groupId, slotId, macroId))
    }

    /** 그 슬롯(버튼)을 그 앱에서 통째로 비웁니다. */
    fun clearSlotMapping(groupId: String, slotId: String) {
        saveBoardLayout(boardLayout().withMapping(groupId, slotId, emptyList()))
    }

    /**
     * 1.2.3: 슬롯에 리모콘 키를 정합니다(빈 슬롯이면 등록, 이미 키가 있으면 변경).
     *
     * 그 슬롯에 붙어 있던 동작(매크로)들의 키코드도 같이 바꿔, 화면에 보이는 키와 실제로
     * 실행되는 키가 어긋나지 않게 합니다. 이미 다른 슬롯이 쓰는 키면 아무것도 바꾸지 않고 false.
     */
    fun assignSlotKey(slotId: String, keyCode: Int, keyLabel: String?): Boolean {
        if (keyCode <= 0) return false
        val current = boardLayout()
        if (current.slotUsingKey(keyCode, slotId) != null) return false

        saveBoardLayout(current.withSlotKey(slotId, keyCode, keyLabel))

        val targetIds = current.macroIdsForSlot(slotId)
        if (targetIds.isNotEmpty()) {
            val updated = bindings().map { binding ->
                if (binding.id in targetIds && binding.button.keyCode != keyCode) {
                    binding.copy(button = TriggerButton.of(keyCode))
                } else {
                    binding
                }
            }
            saveBindings(updated)
        }
        return true
    }

    /** 그 슬롯에 붙은 동작 수 (키를 바꿨을 때 몇 개가 함께 바뀌었는지 알리려고). */
    fun slotMacroCount(slotId: String): Int = boardLayout().macroIdsForSlot(slotId).size

    /** 슬롯 하나를 없앱니다(모든 앱에서 함께 사라집니다). */
    fun removeBoardSlot(slotId: String) {
        saveBoardLayout(boardLayout().withoutSlot(slotId))
    }

    /**
     * 1.2.3: 꾸미기에서 슬롯을 지웠을 때, 그 슬롯에 묶여 있던 매크로도 함께 정리합니다.
     *
     * [groupId]는 지금 고른 앱 칩입니다. 그 그룹에 묶여 있던 동작만 지우고, 다른 앱 탭에서
     * 보던 공통(`미지정`) 동작은 매크로 자체를 지우지 않습니다(매핑만 정리됨).
     * 또 다른 슬롯에서도 쓰고 있는 매크로는 그대로 둡니다.
     *
     * @return 실제로 지운 매크로 수
     */
    fun removeBoardSlotWithActions(slotId: String, groupId: String, before: BoardLayout): Int {
        val candidates = before.macroIdsFor(groupId, slotId)
        saveBoardLayout(boardLayout().withoutSlot(slotId))
        return removeOrphanMacros(candidates, groupId)
    }

    /**
     * 1.2.3: 슬롯에서 키 연결을 해제합니다. 그 슬롯에 묶여 있던 이 앱의 동작도 정리해,
     * 보드에 키도 동작도 없던 매크로(고아)가 남지 않게 합니다.
     */
    fun detachSlotKey(slotId: String, groupId: String): Int {
        val current = boardLayout()
        val slot = current.slot(slotId) ?: return 0
        val candidates = current.macroIdsFor(groupId, slotId)
        val cleared = current
            .withMapping(groupId, slotId, emptyList())
            .withSlot(slot.copy(keyCode = null, keyLabel = null))
        saveBoardLayout(cleared)
        return removeOrphanMacros(candidates, groupId)
    }

    /**
     * 1.2.3: 보드 어느 슬롯에도 더 이상 묶이지 않은 매크로(고아)를 지웁니다.
     *
     * 고아 매크로가 남아 있으면 새 동작을 저장할 때 "기존 매크로에 덮어쓸까요?" 같은
     * 확인이 떠서 사용자를 헷갈리게 합니다.
     */
    private fun removeOrphanMacros(candidates: Collection<String>, groupId: String): Int {
        if (candidates.isEmpty()) return 0
        val groupOf = bindings().associate { it.id to it.groupId }
        val stillMapped = HashSet<String>()
        boardLayout().mapping.values.forEach { perSlot ->
            perSlot.values.forEach { ids -> stillMapped.addAll(ids) }
        }
        val deletable = candidates.filter { id ->
            val owningGroup = groupOf[id] ?: return@filter false
            owningGroup == groupId && id !in stillMapped
        }.toSet()
        if (deletable.isEmpty()) return 0
        saveBindings(bindings().filterNot { it.id in deletable })
        return deletable.size
    }

    /** 백업 복원 뒤 매크로·그룹에 맞춰 보드 매핑을 정리합니다. */
    fun pruneBoardMapping() {
        val validMacroIds = bindings().map { it.id }.toSet()
        val validGroupIds = groups().map { it.id }.toSet()
        val current = boardLayout()
        val retained = current.retainingMacros(validMacroIds)
        val cleaned = retained.copy(mapping = retained.mapping.filterKeys { it in validGroupIds })
        if (cleaned != current) saveBoardLayout(cleaned)
    }

    /**
     * 1.2.1 첫 변환 직전의 1.2.0 값(매크로 목록·그룹)을 한 번만 남겨 둡니다.
     * 사용자가 "꾸미기"로 배치를 갈아엎어도 예전 순서를 되돌아볼 수 있게 하기 위함입니다.
     */
    private fun backupLegacyBoardOnce() {
        if (prefs.contains(KEY_BOARD_V1_BACKUP)) return
        val array = JSONArray()
        bindings().forEach { array.put(it.toJson()) }
        val groupArray = JSONArray()
        groups().forEach { groupArray.put(it.toJson()) }
        val backup = org.json.JSONObject().apply {
            put("backedUpAt", System.currentTimeMillis())
            put("version", "1.2.0")
            put("bindings", array)
            put("groups", groupArray)
        }
        prefs.edit().putString(KEY_BOARD_V1_BACKUP, backup.toString()).apply()
    }

    // ----------------------------------------------------------------
    // 1.2.0: 등록된 리모콘 키(RegisteredKey) 관리
    // ----------------------------------------------------------------

    fun registeredKeys(): List<RegisteredKey> {
        val raw = prefs.getString(KEY_REGISTERED_KEYS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { RegisteredKey.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveRegisteredKeys(list: List<RegisteredKey>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_REGISTERED_KEYS, array.toString()).apply()
    }

    fun addRegisteredKey(
        keyCode: Int,
        label: String,
        deviceName: String?,
        isExternal: Boolean
    ): RegisteredKey {
        val current = registeredKeys().toMutableList()
        val existingIndex = current.indexOfFirst { it.keyCode == keyCode }
        val trimmedLabel = label.trim()
        val finalLabel = if (trimmedLabel.isNotEmpty()) {
            trimmedLabel
        } else if (existingIndex >= 0) {
            current[existingIndex].label
        } else {
            TriggerButton.labelFor(keyCode)
        }
        val dev = deviceName?.takeIf { it.isNotBlank() } ?: existingIndex.takeIf { it >= 0 }?.let { current[it].deviceName }

        val regKey = RegisteredKey(
            keyCode = keyCode,
            label = finalLabel,
            deviceName = dev,
            isExternal = isExternal,
            registeredAt = System.currentTimeMillis()
        )
        if (existingIndex >= 0) {
            current[existingIndex] = regKey
        } else {
            current.add(regKey)
        }
        saveRegisteredKeys(current)
        return regKey
    }

    fun renameRegisteredKey(keyCode: Int, label: String) {
        val current = registeredKeys().toMutableList()
        val index = current.indexOfFirst { it.keyCode == keyCode }
        if (index >= 0) {
            val item = current[index]
            current[index] = item.copy(label = label.trim())
            saveRegisteredKeys(current)
        }
    }

    fun removeRegisteredKey(keyCode: Int) {
        val current = registeredKeys().filterNot { it.keyCode == keyCode }
        saveRegisteredKeys(current)
    }

    // ----------------------------------------------------------------
    // 1.1.4: 그룹 내 순서 이동 및 안전한 복제 API
    // ----------------------------------------------------------------

    /**
     * 1.1.4: 특정 그룹 내에서 매크로의 순서를 바꿉니다.
     * 다른 그룹의 상대 순서와 위치는 그대로 유지됩니다.
     */
    fun moveWithinGroup(groupId: String, fromIndex: Int, toIndex: Int): Boolean {
        return runCatching {
            val all = bindings()
            if (all.isEmpty()) return false

            val knownGroupIds = groups().map { it.id }.toSet()
            val targetGroupId = if (groupId.isBlank() || groupId !in knownGroupIds) {
                MacroGroup.DEFAULT_ID
            } else {
                groupId
            }

            // 전체 목록 중 targetGroupId에 속하는 매크로들만 추출 (그룹 판정 규칙 일치)
            val groupMatches: (MacroBinding) -> Boolean = { binding ->
                val bGroupId = if (binding.groupId.isBlank() || binding.groupId !in knownGroupIds) {
                    MacroGroup.DEFAULT_ID
                } else {
                    binding.groupId
                }
                bGroupId == targetGroupId
            }

            val groupSubList = all.filter(groupMatches)
            if (fromIndex < 0 || fromIndex >= groupSubList.size ||
                toIndex < 0 || toIndex >= groupSubList.size ||
                fromIndex == toIndex
            ) {
                return false
            }

            // 그룹 내 서브리스트에서 순서 변경
            val mutableSub = groupSubList.toMutableList()
            val item = mutableSub.removeAt(fromIndex)
            mutableSub.add(toIndex, item)

            // 전체 목록에서 해당 그룹 아이템들의 위치에 새 순서대로 다시 채워 넣기
            var subIndex = 0
            val newAll = all.map { binding ->
                if (groupMatches(binding)) {
                    mutableSub[subIndex++]
                } else {
                    binding
                }
            }

            saveBindings(newAll)
            true
        }.getOrDefault(false)
    }

    /**
     * 1.1.4: 주어진 매크로 바로 뒤에 새 ID를 가진 복사본을 만들어 저장합니다.
     * 원본을 찾지 못하면 맨 뒤에 넣습니다. 예외를 밖으로 던지지 않습니다.
     */
    fun duplicateAfter(binding: MacroBinding): MacroBinding? {
        return runCatching {
            val all = bindings()
            val copy = binding.copy(id = UUID.randomUUID().toString())
            val mutable = all.toMutableList()
            val index = mutable.indexOfFirst { it.id == binding.id }
            if (index >= 0) {
                mutable.add(index + 1, copy)
            } else {
                mutable.add(copy)
            }
            saveBindings(mutable)
            lastSavedBindingId = copy.id
            copy
        }.getOrNull()
    }

    // ----------------------------------------------------------------
    // 1.1.2: 매크로 그룹(프로필) · 1.1.3: 그룹별 앱 자동 ON/OFF
    // ----------------------------------------------------------------

    fun groups(): List<MacroGroup> {
        val raw = prefs.getString(KEY_MACRO_GROUPS, null)
        if (raw == null) {
            // 1.2.2: 처음 실행에는 `미지정` 하나만 저장합니다.
            //         배민·쿠팡 같은 특정 앱을 미리 칩으로 만들지 않고, 다른 앱 칩은 사용자가
            //         보드의 `+ 앱 추가`로 직접 골랐을 때만 생깁니다.
            val seeded = listOf(MacroGroup.default())
            saveGroups(seeded)
            return seeded
        }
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

    fun addGroup(name: String, colorArgb: Int? = null): MacroGroup {
        val trimmed = name.trim()
        val created = MacroGroup(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            enabled = true,
            colorArgb = colorArgb
        )
        saveGroups(groups() + created)
        return created
    }

    /** 1.2.4: 앱 칩(탭) 색을 정합니다. null 이면 색을 지웁니다. */
    fun setGroupColor(id: String, colorArgb: Int?) {
        saveGroups(groups().map { if (it.id == id) it.copy(colorArgb = colorArgb) else it })
    }

    /** 1.2.4: 아직 색이 없는 그룹에 팔레트에서 겸치지 않는 색을 하나 정해 둡니다. */
    fun ensureGroupColor(id: String): MacroGroup? {
        val current = groups()
        val target = current.firstOrNull { it.id == id } ?: return null
        if (target.colorArgb != null) return target
        val picked = GroupColors.nextArgb(current.map { it.colorArgb })
        saveGroups(current.map { if (it.id == id) it.copy(colorArgb = picked) else it })
        return target.copy(colorArgb = picked)
    }

    fun renameGroup(id: String, name: String) {
        val trimmed = name.trim()
        saveGroups(groups().map { if (it.id == id) it.copy(name = trimmed) else it })
    }

    fun deleteGroup(id: String) {
        if (id == MacroGroup.DEFAULT_ID) return
        val moved = bindings().map { binding ->
            if (binding.groupId == id) binding.copy(groupId = MacroGroup.DEFAULT_ID) else binding
        }
        saveBindings(moved)
        saveGroups(groups().filterNot { it.id == id })
        // 1.2.1: 지운 앱(그룹)의 슬롯 매핑을 남겨 두면 매크로가 공통 보드에 튀어나오므로 함께 지웁니다.
        saveBoardLayout(boardLayout().withoutGroup(id))
        setGroupCollapsed(id, false)
    }

    fun setGroupEnabled(id: String, enabled: Boolean) {
        saveGroups(groups().map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun setGroupApps(id: String, packageNames: List<String>, packageLabels: List<String>) {
        val cleaned = mutableListOf<Pair<String, String>>()
        val seen = HashSet<String>()
        packageNames.forEachIndexed { index, rawPkg ->
            val pkg = rawPkg.trim()
            if (pkg.isEmpty() || pkg == "null" || !seen.add(pkg)) return@forEachIndexed
            val rawLabel = packageLabels.getOrNull(index)?.trim().orEmpty()
            val label = if (rawLabel.isEmpty() || rawLabel == "null") pkg else rawLabel
            cleaned.add(pkg to label)
        }
        val nextPkgs = cleaned.map { it.first }
        val nextLabels = cleaned.map { it.second }
        saveGroups(
            groups().map { group ->
                if (group.id == id) {
                    group.copy(packageNames = nextPkgs, packageLabels = nextLabels)
                } else {
                    group
                }
            }
        )
    }

    fun setGroupAutoToggle(id: String, auto: Boolean) {
        saveGroups(groups().map { if (it.id == id) it.copy(autoToggleByApp = auto) else it })
    }

    fun applyForegroundPackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() }
        val current = groups()
        var changed = false
        val updated = current.map { group ->
            if (group.autoToggleByApp && group.packageNames.isNotEmpty()) {
                val shouldEnable = pkg != null && pkg in group.packageNames
                if (group.enabled != shouldEnable) {
                    changed = true
                    group.copy(enabled = shouldEnable)
                } else {
                    group
                }
            } else {
                group
            }
        }
        if (!changed) return false
        saveGroups(updated)
        return true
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

    /**
     * 정보올리기·정보내리기 프리셋 매크로의 저장 좌표를 한 번만 정리합니다.
     *
     *  - 0.2.0까지의 기본값(72% ↔ 30%)으로 저장된 것 → 새 기본값으로
     *  - 0.2.1~0.2.5에서 X가 어긋나 **대각선**이 되었거나 방향이 반대로 꼬인 것 → 화면 수직 중앙선 기본값으로
     *    (0.2.5는 저장 좌표가 있으면 프리셋을 골라도 X를 그대로 둬서, 시작 1275,269 → 끝 720,1560 같은
     *     대각선 스와이프가 만들어졌습니다)
     *
     * 사용자가 직접 맞춘 **세로** 스와이프(예: 시트가 낮은 기기에서 80% → 45%)는 건드리지 않습니다.
     *
     * @return 실제로 바뀐 매크로가 있었는지
     */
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

    /**
     * 0.2.7: 이 키·이 누름 방식에 맞는 매크로가 있는지.
     *
     * 세 번 누르기(triple)를 넣으면서 "이 버튼은 두 번/세 번 중 무엇까지 기다려야 하나"를
     * 누를 때마다 판단해야 해서 따로 빼 두었습니다.
     */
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

    /** 0.2.7: 세 번 누르기 매크로가 등록된 버튼인지 (대기 시간을 늘릴지 판단) */
    fun hasTripleBinding(keyCode: Int, foregroundPackage: String?): Boolean =
        hasPressBinding(keyCode, PressType.TRIPLE, foregroundPackage)

    /**
     * 해당 키코드로 지금 화면 앞의 앱(또는 모든 앱)에서 실행될 매크로가 있는지 확인합니다.
     * 없으면 리모콘 키를 소비하지 않고 그대로 통과시킵니다.
     */
    fun hasBindingFor(keyCode: Int, foregroundPackage: String?): Boolean {
        val groupEnabled = groupEnabledLookup()
        return bindings().any {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.button.keyCode == keyCode &&
                it.matchesForeground(foregroundPackage)
        }
    }

    /**
     * 지금 눌린 키코드·누른 방식·화면 앞의 앱에 맞는 매크로를 찾습니다.
     * 앱을 지정한 매크로가 있으면 그쪽을 먼저 쓰고, 없으면 "모든 앱" 매크로를 씁니다.
     */
    fun find(keyCode: Int, pressType: PressType, foregroundPackage: String?): MacroBinding? {
        val groupEnabled = groupEnabledLookup()
        val candidates = bindings().filter {
            it.enabled &&
                groupEnabled(it.groupId) &&
                it.button.keyCode == keyCode &&
                it.pressType == pressType &&
                it.matchesForeground(foregroundPackage)
        }
        return candidates.firstOrNull { !it.isAllApps }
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

    companion object {
        /** 1.2.14: 보이스 터치 인식 시간 범위(초) */
        const val MIN_VOICE_LISTEN_SECONDS = 3
        const val MAX_VOICE_LISTEN_SECONDS = 10
        const val DEFAULT_VOICE_LISTEN_SECONDS = 6

        const val PREFS_NAME = "rider_remote"
        const val KEY_ENABLED = "enabled"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_VOICE_LISTEN_SECONDS = "voice_listen_seconds"
        const val KEY_VOICE_ALWAYS_LISTEN = "voice_always_listen"
        const val KEY_VOICE_ALWAYS_AUTO_RESUME_ALLOWED = "voice_always_auto_resume_allowed"
        const val KEY_VOICE_FLOATING = "voice_floating_button"
        const val KEY_VOICE_FLOATING_X = "voice_floating_x"
        const val KEY_VOICE_FLOATING_Y = "voice_floating_y"
        const val KEY_VOICE_COMMANDS = "voice_custom_commands"
        const val KEY_VOICE_BUILTIN_SWIPE_OVERRIDES = "voice_builtin_swipe_overrides"
        const val KEY_VOICE_INSPECTOR_SCANS = "voice_button_inspector_scans"
        const val MAX_VOICE_INSPECTOR_SCANS = 8
        const val KEY_VOICE_HIDDEN_ALIASES = "voice_hidden_aliases"
        const val KEY_REMOTE_NAME = "remote_device_name"
        const val KEY_KEY_FILTER_MODE = "key_filter_mode"
        const val KEY_SHOW_EXECUTION_VISUAL = "show_execution_visual"
        const val KEY_VISUAL_DURATION_MS = "visual_duration_ms"
        const val KEY_VISUAL_COLOR_ARGB = "visual_color_argb"
        const val KEY_VISUAL_ALPHA_PERCENT = "visual_alpha_percent"
        const val KEY_BINDINGS = "bindings"
        const val KEY_MACRO_GROUPS = "macro_groups"
        const val KEY_COLLAPSED_GROUPS = "collapsed_groups"
        const val KEY_REGISTERED_KEYS = "registered_keys"
        const val KEY_DRAFT_START_X = "draft_start_x"
        const val KEY_DRAFT_START_Y = "draft_start_y"
        const val KEY_DRAFT_END_X = "draft_end_x"
        const val KEY_DRAFT_END_Y = "draft_end_y"
        const val KEY_SWIPE_DEFAULT_VERSION = "swipe_default_version"
        const val KEY_AIM_SEQ = "aim_seq"
        const val KEY_AIM_SLOT = "aim_slot"
        const val KEY_APPLIED_AIM_SEQ = "applied_aim_seq"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
        const val KEY_LAST_SAVED_ID = "last_saved_binding_id"

        /* 1.2.1: 보드 레이아웃(슬롯 + 앱별 매핑) · 꾸미기 초안 · 1.2.0 값 백업 */
        const val KEY_BOARD_LAYOUT_V2 = "board_layout_v2"
        const val KEY_BOARD_LAYOUT_DRAFT = "board_layout_v2_draft"
        const val KEY_BOARD_V1_BACKUP = "board_v1_backup"

        /* 1.2.2: 같은 물리 버튼의 동작들을 슬롯 하나로 합쳤는지 */
        const val KEY_BOARD_BUTTON_MERGE = "board_button_merge_v3"

        /* 1.2.3: 슬롯마다 담당 리모콘 키를 채웠는지 */
        const val KEY_BOARD_SLOT_KEY = "board_slot_key_v4"

        /**
         * 1 = 0.2.0 기본값(72% ↔ 30%)
         * 2 = 0.2.1 기본값(86% ↔ 36%)
         * 3 = 0.2.6 기본값(수직 중앙선 84% ↔ 38%) + 대각선으로 꼬인 좌표 정리
         */
        const val SWIPE_DEFAULT_VERSION = 3
    }
}