package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v17 순수 단위 테스트 — **매크로 음성 명령어(`MacroBinding.voiceTrigger`)**
 *
 *  ① 모델/JSON: `voiceTrigger` 직렬화·하위 호환(`optString("voiceTrigger", "")` → null)·정규화
 *  ② `ActionType.VOICE` 제외(재귀 실행 금지)·꺼 둔 매크로 제외
 *  ③ 공백·대소문자·쉼표 별칭 매칭
 *  ④ `isFinal == true` 일 때만 실행(고정 명령 가드 유지) + 매칭 우선순위
 *     (커스텀 명령 > 매크로 음성 명령 > 숨은 이름 별칭 > 내장 명령 > 같은 글자 버튼 > 동적 글자 매칭)
 *  ⑤ 지금 앱 대상 매크로 우선·모든 앱 공통 폴백
 *  ⑥ 기본 스와이프 4종 별칭 `올리기`·`내리기`·`왼쪽으로`·`오른쪽으로` 확인 (`#39255`)
 *  ⑦ 소스 가드 — 모델·엔진·편집창·보드 카드·보이스 탭·문자열 리소스 연결
 */
class MacroVoiceTriggerTest {

    private fun binding(
        id: String = "m1",
        actionType: ActionType = ActionType.TAP,
        voiceTrigger: String? = null,
        preset: String? = DeliveryPreset.CUSTOM.name,
        enabled: Boolean = true,
        targetPackage: String? = null,
        keywords: List<String> = emptyList(),
        launchPackage: String? = null,
        launchLabel: String? = null
    ) = MacroBinding(
        id = id,
        button = TriggerButton(85, "Play"),
        pressType = PressType.SINGLE,
        targetPackage = targetPackage,
        targetLabel = null,
        actionType = actionType,
        start = ScreenPoint(100f, 200f),
        end = ScreenPoint(100f, 200f),
        enabled = enabled,
        keywords = keywords,
        preset = preset,
        launchPackage = launchPackage,
        launchLabel = launchLabel,
        voiceTrigger = voiceTrigger
    )

    private fun node(
        text: String,
        bounds: VoiceMatchPolicy.IntRect = VoiceMatchPolicy.IntRect(100, 100, 400, 200),
        clickableLike: Boolean = true,
        isButtonClass: Boolean = true
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = bounds,
        clickableLike = clickableLike,
        isButtonClass = isButtonClass,
        bottomRatio = 0.5f,
        packageName = "test"
    )

    private fun custom(phrase: String) = VoiceCustomCommand(
        id = phrase,
        phrase = phrase,
        kind = VoiceCommandKind.TAP,
        start = ScreenPoint(500f, 500f),
        end = ScreenPoint(500f, 500f)
    )

    // ---- ① 모델/JSON — 저장·복원 하위 호환 ----

    @Test
    fun v17_voiceTriggerJsonFieldRoundTripAndLegacyCompat() {
        // 예전 JSON·백업에는 필드가 없다 → optString("voiceTrigger", "") 는 "" 또는 "null" → null
        assertNull(MacroVoiceTriggerPolicy.fromJsonField(null))
        assertNull(MacroVoiceTriggerPolicy.fromJsonField(""))
        assertNull(MacroVoiceTriggerPolicy.fromJsonField("   "))
        assertNull(MacroVoiceTriggerPolicy.fromJsonField("null"))

        // 값이 있으면 정리해서 보관
        assertEquals("지도", MacroVoiceTriggerPolicy.fromJsonField("지도"))
        assertEquals("지도, 네이버", MacroVoiceTriggerPolicy.fromJsonField(" 지도 , 네이버 ,, "))
        assertEquals("지도, 네이버", MacroVoiceTriggerPolicy.fromJsonField("지도，네이버"))
        // 정규화 결과가 같은 별칭은 하나만 남깁니다("지도" == "지 도")
        assertEquals("지도", MacroVoiceTriggerPolicy.fromJsonField("지도, 지 도"))
        // 문장부호만 있는 별칭은 버립니다
        assertNull(MacroVoiceTriggerPolicy.sanitize(" , . , ! "))
        // 별칭 최대 개수
        val many = (1..20).joinToString(", ") { "명령$it" }
        assertEquals(
            MacroVoiceTriggerPolicy.MAX_ALIASES_PER_MACRO,
            MacroVoiceTriggerPolicy.rawAliases(many).size
        )

        // 소스 가드: 모델 직렬화/역직렬화가 voiceTrigger 를 JSON 에 넣고 optString 으로 읽습니다.
        val models = source("app/src/main/java/com/jdene/riderremote/data/MacroModels.kt")
        assertNotNull(models)
        assertTrue(models!!.contains("val voiceTrigger: String? = null"))
        assertTrue(models.contains("put(\"voiceTrigger\", voiceTrigger ?: JSONObject.NULL)"))
        assertTrue(models.contains("json.optString(\"voiceTrigger\", \"\")"))
        assertTrue(models.contains("MacroVoiceTriggerPolicy.fromJsonField(json.optString(\"voiceTrigger\", \"\"))"))
        // VOICE 매크로는 JSON 에서 읽을 때도 voiceTrigger 를 비웁니다.
        assertTrue(
            Regex("""voiceTrigger = if \(actionType == ActionType\.VOICE\) \{\s*null\s*\} else \{""")
                .containsMatchIn(models)
        )

        // 백업/복원은 MacroBinding.toJson/fromJson 을 그대로 거칩니다(별도 필드 목록 없음).
        val backup = source("app/src/main/java/com/jdene/riderremote/data/MacroBackup.kt")
        assertNotNull(backup)
        assertTrue(backup!!.contains("store.bindings().forEach { macros.put(it.toJson()) }"))
        assertTrue(backup.contains("MacroBinding.fromJson(json)"))
    }

    // ---- ② ActionType.VOICE 제외(재귀 금지) · 꺼 둔 매크로 제외 ----

    @Test
    fun v17_actionVoiceAndDisabledMacrosAreNeverMatched() {
        val voiceMacro = binding(id = "v", actionType = ActionType.VOICE, voiceTrigger = "지도")
        assertTrue(MacroVoiceTriggerPolicy.normalizedAliases(voiceMacro).isEmpty())
        assertFalse(MacroVoiceTriggerPolicy.matches("지도", voiceMacro))
        assertNull(MacroVoiceTriggerPolicy.match("지도", listOf(voiceMacro), "com.app"))
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("지도"), emptyList(), emptyList(), emptyList(), "com.app", listOf(voiceMacro)
            )
        )

        // 꺼 둔 매크로도 건너뜁니다.
        val disabled = binding(id = "d", voiceTrigger = "지도", enabled = false)
        assertFalse(MacroVoiceTriggerPolicy.matches("지도", disabled))
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("지도"), emptyList(), emptyList(), emptyList(), "com.app", listOf(disabled)
            )
        )

        // 같은 말에 VOICE 매크로와 TAP 매크로가 섞여 있으면 TAP 매크로만 고릅니다.
        val tap = binding(id = "t", actionType = ActionType.TAP, voiceTrigger = "지도")
        val matched = MacroVoiceTriggerPolicy.match("지도", listOf(voiceMacro, tap), "com.app")
        assertNotNull(matched)
        assertEquals("t", matched!!.binding.id)
    }

    // ---- ③ 공백·대소문자·쉼표 별칭 매칭 ----

    @Test
    fun v17_aliasMatchingHandlesSpacesCaseAndCommas() {
        val map = binding(id = "map", voiceTrigger = "지도, 네이버")
        assertTrue(MacroVoiceTriggerPolicy.matches("지도", map))
        assertTrue("공백 제거 일치", MacroVoiceTriggerPolicy.matches(" 지 도 ", map))
        assertTrue(MacroVoiceTriggerPolicy.matches("네이버", map))
        assertTrue(MacroVoiceTriggerPolicy.matches("네 이 버", map))
        assertFalse("포함 일치는 매크로가 아님", MacroVoiceTriggerPolicy.matches("지도앱", map))
        assertFalse(MacroVoiceTriggerPolicy.matches("네이버지도", map))

        val english = binding(id = "en", voiceTrigger = "NAVER, Map")
        assertTrue(MacroVoiceTriggerPolicy.matches("naver", english))
        assertTrue(MacroVoiceTriggerPolicy.matches("Naver", english))
        assertTrue(MacroVoiceTriggerPolicy.matches("map", english))
        assertTrue(MacroVoiceTriggerPolicy.matches("M A P", english))

        // 매칭 결과에는 매크로에 적어 둔 별칭 원문이 담깁니다.
        val m = MacroVoiceTriggerPolicy.match("지 도", listOf(map), null)
        assertNotNull(m)
        assertEquals("map", m!!.binding.id)
        assertEquals("지도", m.alias)
        assertEquals("지 도", m.heard)
    }

    // ---- ④ isFinal 전용 가드 + 우선순위 ----

    @Test
    fun v17_macroVoiceRequiresFinalResult() {
        val macro = binding(voiceTrigger = "지도")
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("지도"), emptyList(), emptyList(), emptyList(), "com.app", listOf(macro)
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.MacroVoice)
        val macroFixed = fixed as VoiceMatchPolicy.FixedCommand.MacroVoice
        assertEquals("m1", macroFixed.binding.id)
        assertEquals("지도", macroFixed.alias)
        assertTrue(VoiceMatchPolicy.requiresFinalResult(macroFixed))
        assertFalse("중간 인식(isFinal=false)에서는 실행하지 않음", VoiceMatchPolicy.canExecuteFixedCommand(macroFixed, false))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(macroFixed, true))
    }

    @Test
    fun v17_priorityCustomThenMacroThenHiddenAliasBuiltinButton() {
        val macro = binding(voiceTrigger = "지도, 위로, 수락")

        // 1) 커스텀 명령 > 매크로 음성 명령
        val customWins = VoiceMatchPolicy.resolveFixedCommand(
            listOf("지도"), listOf(custom("지도")), emptyList(), emptyList(), "com.app", listOf(macro)
        )
        assertTrue(customWins is VoiceMatchPolicy.FixedCommand.Custom)

        // 2) 매크로 음성 명령 > 숨은 이름 별칭
        val alias = VoiceHiddenAlias(
            id = "a1", packageName = "", targetHiddenName = "button-base", spokenPhrase = "지도"
        )
        val macroBeatsAlias = VoiceMatchPolicy.resolveFixedCommand(
            listOf("지도"), emptyList(), listOf(node("button-base")), listOf(alias), "com.app", listOf(macro)
        )
        assertTrue(macroBeatsAlias is VoiceMatchPolicy.FixedCommand.MacroVoice)

        // 3) 매크로 음성 명령 > 내장 방향 명령("위로" 를 매크로 이름으로 지정해도 매크로가 우선)
        val macroBeatsBuiltin = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로"), emptyList(), emptyList(), emptyList(), "com.app", listOf(macro)
        )
        assertTrue(macroBeatsBuiltin is VoiceMatchPolicy.FixedCommand.MacroVoice)

        // 4) 매크로 음성 명령 > 같은 글자의 화면 클릭 버튼(동적 글자 매칭보다 우선)
        val macroBeatsButton = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로"), emptyList(), listOf(node("위로")), emptyList(), "com.app", listOf(macro)
        )
        assertTrue(macroBeatsButton is VoiceMatchPolicy.FixedCommand.MacroVoice)

        // 매크로가 없으면 기존 우선순위 그대로(내장 명령·화면 버튼)
        val builtin = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로"), emptyList(), emptyList(), emptyList(), "com.app", emptyList()
        )
        assertTrue(builtin is VoiceMatchPolicy.FixedCommand.Builtin)
        val button = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로"), emptyList(), listOf(node("위로")), emptyList(), "com.app", emptyList()
        )
        assertTrue(button is VoiceMatchPolicy.FixedCommand.ScreenButton)
        // 매크로가 아닌 일반 버튼 이름(수락)은 지금처럼 null → 동적 화면 글자 매칭(resolve)으로 넘어갑니다.
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("수락"), emptyList(), listOf(node("수락")), emptyList(), "com.app", emptyList()
            )
        )

        // 후보 목록의 뒤쪽 후보에 매크로 명령이 있어도 찾습니다.
        val later = VoiceMatchPolicy.resolveFixedCommand(
            listOf("뭐라고", "지 도"), emptyList(), emptyList(), emptyList(), "com.app", listOf(macro)
        )
        assertTrue(later is VoiceMatchPolicy.FixedCommand.MacroVoice)
    }

    // ---- ⑤ 지금 앱 대상 매크로 우선 · 모든 앱 공통 폴백 ----

    @Test
    fun v17_macroAppScopePreference() {
        val baemin = binding(id = "baemin", voiceTrigger = "수락하기", targetPackage = "com.baemin")
        val common = binding(id = "common", voiceTrigger = "수락하기", targetPackage = null)

        // 지금 앱이 대상이면 그 앱 매크로 먼저
        val inBaemin = MacroVoiceTriggerPolicy.match("수락하기", listOf(common, baemin), "com.baemin")
        assertNotNull(inBaemin)
        assertEquals("baemin", inBaemin!!.binding.id)

        // 다른 앱에서는 모든 앱 공통 매크로로 폴백
        val inOther = MacroVoiceTriggerPolicy.match("수락하기", listOf(common, baemin), "com.coupang")
        assertNotNull(inOther)
        assertEquals("common", inOther!!.binding.id)

        // 공통 매크로가 없으면 다른 앱 전용 매크로는 실행하지 않습니다.
        assertNull(MacroVoiceTriggerPolicy.match("수락하기", listOf(baemin), "com.coupang"))

        // 활성 패키지를 모를 때(빈 값)는 공통 매크로를 먼저 씁니다.
        val unknown = MacroVoiceTriggerPolicy.match("수락하기", listOf(baemin, common), "")
        assertNotNull(unknown)
        assertEquals("common", unknown!!.binding.id)

        // resolveFixedCommand 도 activePackage 를 그대로 전달합니다.
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("수락하기"), emptyList(), emptyList(), emptyList(), "com.baemin", listOf(common, baemin)
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.MacroVoice)
        assertEquals("baemin", (fixed as VoiceMatchPolicy.FixedCommand.MacroVoice).binding.id)
    }

    // ---- ⑥ 기본 스와이프 4종 별칭 (`#39255`) ----

    @Test
    fun v17_builtinFourSwipeAliasesIncluded() {
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("올리기"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN, VoiceMatchPolicy.builtinFor("내리기"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, VoiceMatchPolicy.builtinFor("왼쪽으로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, VoiceMatchPolicy.builtinFor("오른쪽으로"))

        // 기존 별칭 유지
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("위로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN, VoiceMatchPolicy.builtinFor("아래로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, VoiceMatchPolicy.builtinFor("왼쪽"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT, VoiceMatchPolicy.builtinFor("오른쪽"))

        // 공백·반복 단어 축약 그대로 동작
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor(" 올 리 기 "))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("올리기 올리기"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT, VoiceMatchPolicy.builtinFor("왼쪽으로 왼쪽으로"))

        // 400ms 1순위 확정 규칙에도 그대로 반영됩니다.
        assertTrue(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("올리기")))
        assertTrue(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("내리기")))
        assertTrue(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("왼쪽으로")))
        assertTrue(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("오른쪽으로")))
        assertFalse(VoicePartialCommitPolicy.shouldSchedulePartialBuiltinCommit(listOf("수락", "올리기")))
    }

    // ---- ⑦ 소스 가드 — 모델·엔진·UI·리소스 연결 ----

    @Test
    fun v17_engineUiAndResourceSourceGuards() {
        val policy = source("app/src/main/java/com/jdene/riderremote/data/VoiceMatchPolicy.kt")!!
        assertTrue(policy.contains("data class MacroVoice("))
        assertTrue(policy.contains("is FixedCommand.MacroVoice -> true"))
        assertTrue(policy.contains("MacroVoiceTriggerPolicy.match(c, voiceMacroBindings, activePackage)"))

        val store = source("app/src/main/java/com/jdene/riderremote/data/MacroStore.kt")!!
        assertTrue(store.contains("fun voiceMacroBindings(): List<MacroBinding>"))
        assertTrue(store.contains("it.actionType != ActionType.VOICE"))
        assertTrue(store.contains("!it.voiceTrigger.isNullOrBlank()"))

        val engine = source("app/src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")!!
        // 엔진: 매크로 음성 명령 분기 + isFinal 가드 + 기존 매크로 실행 경로(GestureRunner.run) 호출
        assertTrue(engine.contains("is VoiceMatchPolicy.FixedCommand.MacroVoice -> {"))
        assertTrue(engine.contains("store?.voiceMacroBindings()"))
        assertTrue(engine.contains("executeVoiceMacro(service, fixed.binding, fixed.alias, fixed.heard, elapsedMs)"))
        assertTrue(engine.contains("private fun executeVoiceMacro("))
        assertTrue(engine.contains("GestureRunner.run(service, binding)"))
        assertTrue(engine.contains("if (binding.actionType == ActionType.VOICE) {"))
        assertTrue(engine.contains("R.string.voice_action_macro,"))
        assertTrue(engine.contains("R.string.voice_note_macro_voice_blocked"))
        // 최종 인식 결과 가드 (v12/v16)
        assertTrue(
            engine.contains(
                "is VoiceMatchPolicy.FixedCommand.MacroVoice -> {\n" +
                    "                // 1.2.14 v17: 매크로 음성 명령도 최종 인식 결과(isFinal)일 때만 실행합니다(v12/v16 가드 유지).\n" +
                    "                if (!VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal)) return false"
            )
        )
        // 테스트 모드에서는 실제 실행 없이 `매크로: <이름> (테스트)` 만 기록
        assertTrue(engine.contains("R.string.voice_action_macro_test"))

        val dialog = source("app/src/main/java/com/jdene/riderremote/ui/MacroEditDialog.kt")!!
        assertTrue(dialog.contains("R.string.macro_voice_trigger_label"))
        assertTrue(dialog.contains("R.string.macro_voice_trigger_hint"))
        assertTrue(dialog.contains("var voiceTriggerText by rememberSaveable"))
        assertTrue(dialog.contains("MacroVoiceTriggerPolicy.sanitize(voiceTriggerText)"))
        assertTrue(dialog.contains("if (actionType != ActionType.VOICE) {\n                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {\n                            Text(\n                                text = stringResource(R.string.macro_voice_trigger_label)"))

        val board = source("app/src/main/java/com/jdene/riderremote/ui/BoardScreen.kt")!!
        assertTrue(board.contains("macroVoiceBadge(macro)"))
        assertTrue(board.contains("macroVoiceBadge(binding)"))

        val voiceScreen = source("app/src/main/java/com/jdene/riderremote/ui/VoiceScreen.kt")!!
        assertTrue(voiceScreen.contains("macroVoiceTriggers: List<String> = emptyList()"))
        assertTrue(voiceScreen.contains("R.string.voice_tab_macro_triggers_title"))
        assertTrue(voiceScreen.contains("R.string.voice_tab_macro_triggers_empty"))
        assertTrue(voiceScreen.contains("R.string.voice_tab_macro_triggers_list"))

        val main = source("app/src/main/java/com/jdene/riderremote/MainActivity.kt")!!
        assertTrue(main.contains("macroVoiceTriggers = bindings.value"))
        assertTrue(main.contains("MacroVoiceTriggerPolicy.rawAliases(it.voiceTrigger)"))

        val labels = source("app/src/main/java/com/jdene/riderremote/ui/Labels.kt")!!
        assertTrue(labels.contains("fun macroVoiceName(context: Context, binding: MacroBinding): String"))
        assertTrue(labels.contains("fun macroVoiceBadge(binding: MacroBinding): String?"))

        val ko = source("app/src/main/res/values-ko/strings_v1214_v17.xml")!!
        assertTrue(ko.contains("<string name=\"macro_voice_trigger_label\">음성 명령어 (선택)</string>"))
        assertTrue(ko.contains("<string name=\"macro_voice_trigger_hint\">예: 지도, 네이버</string>"))
        assertTrue(ko.contains("<string name=\"voice_action_macro\">매크로: %1\$s</string>"))
        assertTrue(ko.contains("<string name=\"voice_tab_macro_triggers_title\">매크로 음성 명령 (%1\$d개)</string>"))

        val en = source("app/src/main/res/values/strings_v1214_v17.xml")!!
        assertTrue(en.contains("<string name=\"macro_voice_trigger_label\">Voice command (optional)</string>"))
        assertTrue(en.contains("<string name=\"voice_action_macro\">Macro: %1\$s</string>"))
    }

    /** Gradle 단위 테스트 작업 디렉터리(모듈 `app/` 또는 저장소 루트)에서 소스 파일을 찾습니다. */
    private fun source(relative: String): String? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var hops = 0
        while (dir != null && hops < 8) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct.readText()
            val underApp = File(dir, "app/$relative")
            if (underApp.isFile) return underApp.readText()
            dir = dir.parentFile
            hops++
        }
        return null
    }
}
