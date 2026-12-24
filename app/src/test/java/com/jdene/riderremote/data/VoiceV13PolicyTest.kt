package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v13 순수 단위 테스트 — **숨은 이름 → 별칭 연결** (`#38585` → `#38590`)
 *
 *  ① 별칭 정확 일치 매칭(정규화·대소문자·문장부호) / 꺼 둔 별칭 제외
 *  ② 패키지 필터 — 앱 제한 별칭은 같은 앱 화면에서만(다른 앱·알 수 없음 → 불일치), 모든 앱 공통 별칭은 어디서든
 *  ③ 우선순위 — 사용자 커스텀 좌표 명령 > 숨은 이름 별칭 > 내장 명령 > 일반 화면 매칭
 *  ④ `isFinal == false`(중간 인식) 차단
 *  ⑤ `targetHiddenName` 이 `hiddenName == true`(contentDescription 등 숨은 이름) 노드를 정상 찾는지
 *  ⑥ 중복(하나/둘/셋) · 같은 영역 병합 · 대상 없음/비정상 영역 제외
 *  ⑦ 소스 가드 — handleNormal·테스트 엔진·MacroStore·VoiceScreen·문자열 연결 확인
 */
class VoiceV13PolicyTest {

    private fun node(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        pkg: String = APP,
        hiddenName: Boolean = false,
        clickableLike: Boolean = true,
        isButtonClass: Boolean = true,
        isOverlayWindow: Boolean = false,
        isStaleBounds: Boolean = false
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = VoiceMatchPolicy.IntRect(left, top, right, bottom),
        clickableLike = clickableLike,
        isButtonClass = isButtonClass,
        bottomRatio = 0.5f,
        packageName = pkg,
        isOverlayWindow = isOverlayWindow,
        isStaleBounds = isStaleBounds,
        hiddenName = hiddenName
    )

    private fun alias(
        phrase: String,
        target: String,
        pkg: String = APP,
        enabled: Boolean = true,
        id: String = "alias-1"
    ) = VoiceHiddenAlias(
        id = id,
        packageName = pkg,
        targetHiddenName = target,
        spokenPhrase = phrase,
        enabled = enabled
    )

    // ---- ① 정확 일치 ----

    @Test
    fun v13_alias_exactPhraseMatch() {
        val menu = alias("메뉴", "button-base")
        assertEquals(menu, VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(menu), APP))
        // 공백·문장부호·대소문자는 정규화해서 같은 단어로 봅니다.
        assertEquals(menu, VoiceMatchPolicy.matchHiddenAlias(" 메 뉴! ", listOf(menu), APP))
        val eng = alias("menu", "button-base", id = "alias-2")
        assertEquals(eng, VoiceMatchPolicy.matchHiddenAlias(" MENU. ", listOf(eng), APP))

        // 정확 일치가 아니면 별칭이 아닙니다(부분·긴 문장 금지).
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴판", listOf(menu), APP))
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴 열어줘", listOf(menu), APP))
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메", listOf(menu), APP))
        assertNull(VoiceMatchPolicy.matchHiddenAlias("", listOf(menu), APP))
        // 꺼 둔 별칭은 건너뜁니다.
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(menu.copy(enabled = false)), APP))
    }

    // ---- ② 패키지 필터 ----

    @Test
    fun v13_alias_packageFilter() {
        val appAlias = alias("메뉴", "button-base", pkg = APP)
        val allAlias = alias("메뉴", "button-base", pkg = "", id = "alias-all")

        // 같은 앱 화면 -> 앱 제한 별칭이 모든 앱 공통 별칭보다 우선합니다.
        assertEquals(
            appAlias,
            VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(allAlias, appAlias), APP)
        )
        // 다른 앱 화면 -> 앱 제한 별칭은 제외되고 모든 앱 공통 별칭이 동작합니다.
        assertEquals(
            allAlias,
            VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(appAlias, allAlias), "com.coupang.mobile")
        )
        // 다른 앱 화면 — 앱 제한 별칭만 있으면 매칭되지 않습니다.
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(appAlias), "com.coupang.mobile"))
        // 활성 패키지를 모를 때(null/빈값)에도 앱 제한 별칭은 적용하지 않습니다.
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(appAlias), null))
        assertNull(VoiceMatchPolicy.matchHiddenAlias("메뉴", listOf(appAlias), ""))

        assertTrue(VoiceMatchPolicy.aliasPackageMatches(appAlias, APP))
        assertFalse(VoiceMatchPolicy.aliasPackageMatches(appAlias, "com.coupang.mobile"))
        assertFalse(VoiceMatchPolicy.aliasPackageMatches(appAlias, null))
        // 모든 앱 공통(packageName == "")은 항상 일치합니다.
        assertTrue(VoiceMatchPolicy.aliasPackageMatches(allAlias, APP))
        assertTrue(VoiceMatchPolicy.aliasPackageMatches(allAlias, "com.coupang.mobile"))
        assertTrue(VoiceMatchPolicy.aliasPackageMatches(allAlias, null))
    }

    // ---- ③ 우선순위: 커스텀 좌표 명령 > 숨은 이름 별칭 > 내장 명령 > 일반 화면 매칭 ----

    @Test
    fun v13_priority_customThenAliasThenBuiltinThenGeneral() {
        val nodes = listOf(
            node("메뉴", 100, 100, 400, 200),                              // 같은 단어의 보이는 글씨 버튼(일반 매칭 대상)
            node("button-base", 900, 80, 1020, 200, hiddenName = true)    // 스캔된 숨은 이름 아이콘(별칭 대상)
        )
        val menuAlias = alias("메뉴", "button-base")

        // ② 별칭이 ④ 일반 화면 매칭보다 먼저 — 화면에 `메뉴` 글씨 버튼이 있어도 별칭 대상(button-base)을 누릅니다.
        val aliasFixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("메뉴"), emptyList(), nodes, listOf(menuAlias), APP
        )
        assertTrue(aliasFixed is VoiceMatchPolicy.FixedCommand.HiddenAlias)
        aliasFixed as VoiceMatchPolicy.FixedCommand.HiddenAlias
        assertEquals("메뉴", aliasFixed.alias.spokenPhrase)
        assertEquals("button-base", aliasFixed.alias.targetHiddenName)
        val aliasMatch = aliasFixed.resolution as VoiceMatchPolicy.Resolution.Match
        assertEquals(1, aliasMatch.match.index)

        // ① 사용자 커스텀 좌표 명령이 ② 별칭보다 먼저
        val custom = VoiceCustomCommand(
            id = "custom-1",
            phrase = "메뉴",
            kind = VoiceCommandKind.TAP,
            start = ScreenPoint(500f, 500f),
            end = ScreenPoint(500f, 500f)
        )
        val customFixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("메뉴"), listOf(custom), nodes, listOf(menuAlias), APP
        )
        assertTrue(customFixed is VoiceMatchPolicy.FixedCommand.Custom)

        // ② 별칭이 ③ 내장 명령보다 먼저 — 별칭 단어가 `뒤로`여도 내장 BACK 보다 별칭을 씁니다.
        val backAlias = alias("뒤로", "button-base", id = "alias-back")
        val aliasOverBuiltin = VoiceMatchPolicy.resolveFixedCommand(
            listOf("뒤로"), emptyList(), nodes, listOf(backAlias), APP
        )
        assertTrue(aliasOverBuiltin is VoiceMatchPolicy.FixedCommand.HiddenAlias)

        // 별칭이 없으면 같은 문장은 기존처럼 ③ 내장 명령(BACK)입니다.
        val builtinFixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("뒤로"), emptyList(), nodes, listOf(menuAlias), APP
        )
        assertTrue(builtinFixed is VoiceMatchPolicy.FixedCommand.Builtin)
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.BACK,
            (builtinFixed as VoiceMatchPolicy.FixedCommand.Builtin).action
        )

        // 별칭도 내장도 아니면 null -> ④ 일반 화면 매칭으로 넘어갑니다.
        assertNull(VoiceMatchPolicy.resolveFixedCommand(listOf("메뉴"), emptyList(), nodes, emptyList(), APP))
    }

    // ---- ④ 최종 인식 결과(isFinal) 전용 ----

    @Test
    fun v13_hiddenAlias_blockedOnPartialResult() {
        val nodes = listOf(node("button-base", 900, 80, 1020, 200, hiddenName = true))
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("메뉴"), emptyList(), nodes, listOf(alias("메뉴", "button-base")), APP
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.HiddenAlias)
        val hiddenAlias = fixed as VoiceMatchPolicy.FixedCommand.HiddenAlias
        assertTrue(VoiceMatchPolicy.requiresFinalResult(hiddenAlias))
        // 중간 인식(isFinal=false)에서는 절대 실행하지 않습니다.
        assertFalse(VoiceMatchPolicy.canExecuteFixedCommand(hiddenAlias, isFinal = false))
        // 최종 결과(isFinal=true)에서만 실행합니다.
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(hiddenAlias, isFinal = true))
    }

    // ---- ⑤ `hiddenName == true` 노드 정상 매칭 ----

    @Test
    fun v13_resolveHiddenAlias_findsHiddenNameNode() {
        val hidden = node("button-base", 900, 80, 1020, 200, hiddenName = true)
        val nodes = listOf(
            node("메뉴", 100, 100, 400, 200), // 말한 단어와 같은 글씨의 다른 버튼은 누르지 않습니다.
            hidden
        )
        val res = VoiceMatchPolicy.resolveHiddenAlias(alias("메뉴", "button-base"), nodes)
        assertTrue(res is VoiceMatchPolicy.Resolution.Match)
        val match = (res as VoiceMatchPolicy.Resolution.Match).match
        assertEquals(1, match.index)
        assertTrue("숨은 이름(hiddenName=true) 노드를 허용해야 합니다", match.node.hiddenName)
        assertEquals("button-base", match.node.text)
        assertEquals("메뉴", (res as VoiceMatchPolicy.Resolution.Match).heard)

        // 숨은 이름에 밑줄·공백이 섞여도 정규화해서 같은 이름으로 봅니다.
        val stateNode = node("신규배차_켜기버튼", 900, 600, 1020, 720, hiddenName = true)
        val res2 = VoiceMatchPolicy.resolveHiddenAlias(
            alias("신규배차", "신규배차 켜기버튼"), listOf(stateNode)
        )
        assertTrue(res2 is VoiceMatchPolicy.Resolution.Match)
        assertEquals(0, (res2 as VoiceMatchPolicy.Resolution.Match).match.index)

        // 보이는 글씨(node.text)가 대상 이름과 같은 노드도 정상 매칭합니다.
        val visible = node("마이페이지", 100, 1600, 1000, 1720, hiddenName = false)
        val res3 = VoiceMatchPolicy.resolveHiddenAlias(alias("마이", "마이페이지"), listOf(visible))
        assertTrue(res3 is VoiceMatchPolicy.Resolution.Match)
        assertEquals(0, (res3 as VoiceMatchPolicy.Resolution.Match).match.index)
    }

    // ---- ⑥ 중복 선택 · 병합 · 대상 없음 · 비정상 영역 ----

    @Test
    fun v13_resolveHiddenAlias_duplicatesUseChoice() {
        val a = alias("신규배차", "신규배차_켜기버튼")
        val two = listOf(
            node("신규배차_켜기버튼", 100, 200, 900, 320, hiddenName = true),
            node("신규배차_켜기버튼", 100, 800, 900, 920, hiddenName = true)
        )
        val res = VoiceMatchPolicy.resolveHiddenAlias(a, two)
        assertTrue(res is VoiceMatchPolicy.Resolution.Duplicate)
        val choices = (res as VoiceMatchPolicy.Resolution.Duplicate).choices
        assertEquals(2, choices.size)
        assertEquals(listOf(0, 1), choices.map { it.index })

        // 같은 버튼 영역의 부모·자식 중복은 하나로 합치고 클릭 가능한 노드를 남깁니다.
        val merged = listOf(
            node(
                "신규배차_켜기버튼", 100, 200, 900, 320,
                hiddenName = true, clickableLike = false, isButtonClass = false
            ),
            node("신규배차_켜기버튼", 110, 210, 890, 310, hiddenName = true)
        )
        val one = VoiceMatchPolicy.resolveHiddenAlias(a, merged)
        assertTrue(one is VoiceMatchPolicy.Resolution.Match)
        assertTrue((one as VoiceMatchPolicy.Resolution.Match).match.node.clickableLike)
    }

    @Test
    fun v13_resolveHiddenAlias_noMatchWhenMissingOrStale() {
        val a = alias("메뉴", "button-base")
        // 대상 이름과 일치하는 노드가 없으면 NoMatch — 엉뚱한 버튼을 누르지 않습니다.
        assertTrue(
            VoiceMatchPolicy.resolveHiddenAlias(a, listOf(node("다른버튼", 100, 100, 400, 200))) is
                VoiceMatchPolicy.Resolution.NoMatch
        )
        // 일반 앱 창(비오버레이)의 비정상(캐시 잔여) 영역 노드는 제외합니다.
        val stale = node("button-base", 0, 0, 20, 20, hiddenName = true, isStaleBounds = true)
        assertTrue(VoiceMatchPolicy.resolveHiddenAlias(a, listOf(stale)) is VoiceMatchPolicy.Resolution.NoMatch)
        // 크기 0(빈 영역) 노드도 제외합니다.
        val empty = node("button-base", 0, 0, 0, 0, hiddenName = true)
        assertTrue(VoiceMatchPolicy.resolveHiddenAlias(a, listOf(empty)) is VoiceMatchPolicy.Resolution.NoMatch)
        // 오버레이 창의 정상 좌표 노드는 그대로 허용합니다.
        val overlay = node("button-base", 900, 80, 1020, 200, hiddenName = true, isOverlayWindow = true)
        assertTrue(VoiceMatchPolicy.resolveHiddenAlias(a, listOf(overlay)) is VoiceMatchPolicy.Resolution.Match)
        // 대상 이름이 빈 별칭은 절대 매칭하지 않습니다.
        assertTrue(
            VoiceMatchPolicy.resolveHiddenAlias(alias("메뉴", "   "), listOf(overlay)) is
                VoiceMatchPolicy.Resolution.NoMatch
        )
    }

    @Test
    fun v13_resolveFixedCommand_aliasWithMissingTarget_isNoMatch() {
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("메뉴"), emptyList(),
            listOf(node("다른버튼", 100, 100, 400, 200)),
            listOf(alias("메뉴", "button-base")), APP
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.HiddenAlias)
        assertTrue(
            (fixed as VoiceMatchPolicy.FixedCommand.HiddenAlias).resolution is
                VoiceMatchPolicy.Resolution.NoMatch
        )
    }

    @Test
    fun v13_resolveFixedCommand_packageFilterAppliesAtResolve() {
        val appAlias = alias("메뉴", "button-base", pkg = APP)
        val nodes = listOf(node("button-base", 900, 80, 1020, 200, hiddenName = true))

        // 같은 앱 화면 -> 별칭 매칭
        assertTrue(
            VoiceMatchPolicy.resolveFixedCommand(listOf("메뉴"), emptyList(), nodes, listOf(appAlias), APP) is
                VoiceMatchPolicy.FixedCommand.HiddenAlias
        )
        // 다른 앱 화면 -> 별칭 무시(null -> 일반 화면 매칭으로)
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("메뉴"), emptyList(), nodes, listOf(appAlias), "com.coupang.mobile"
            )
        )
        // 활성 패키지를 모를 때도 앱 제한 별칭은 적용하지 않습니다.
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(listOf("메뉴"), emptyList(), nodes, listOf(appAlias), "")
        )
        // 모든 앱 공통 별칭(packageName == "")은 다른 앱 화면에서도 동작합니다.
        val common = alias("메뉴", "button-base", pkg = "", id = "alias-all")
        assertTrue(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("메뉴"), emptyList(), nodes, listOf(common), "com.coupang.mobile"
            ) is VoiceMatchPolicy.FixedCommand.HiddenAlias
        )
    }

    // ---- ⑦ 소스 가드 ----

    @Test
    fun v13_sourceGuards_wiring() {
        val engine = locateSource("src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")
        assertNotNull("VoiceActionEngine.kt 소스를 찾지 못했습니다", engine)
        val engineSrc = engine!!.readText()

        val handleNormal = engineSrc.substringAfter("fun handleNormal(", "").substringBefore("fun onSessionFinished")
        assertTrue(handleNormal.isNotEmpty())
        // MacroStore 에서 숨은 이름 별칭을 읽어 resolveFixedCommand 에 넘겨야 합니다.
        // (1.2.14 v17: 매크로 음성 명령 인자 `voiceMacros` 가 뒤에 붙었습니다.)
        assertTrue(handleNormal.contains("voiceHiddenAliases()"))
        assertTrue(
            handleNormal.contains(
                "cleaned, customCommands, nodes, hiddenAliases, activePkg, voiceMacros"
            )
        )
        // HiddenAlias 분기에도 최종 인식 결과 가드가 있어야 합니다.
        val aliasBranch = handleNormal.substringAfter("is VoiceMatchPolicy.FixedCommand.HiddenAlias ->", "")
        assertTrue(aliasBranch.isNotEmpty())
        assertTrue(aliasBranch.contains("canExecuteFixedCommand(fixed, isFinal)"))
        // 기존 v12 가드(일반 매칭 Match·Duplicate 두 분기)가 그대로 남아 있어야 합니다.
        val normalResolve = handleNormal.substringAfter(
            "when (val resolution = VoiceMatchPolicy.resolve(cleaned, nodes))", ""
        )
        assertEquals(
            2,
            Regex("canExecuteResolution\\(resolution, isFinal\\)").findAll(normalResolve).count()
        )

        // 테스트 모드 엔진도 숨은 이름 별칭을 같은 우선순위로 처리합니다.
        val testHeard = engineSrc.substringAfter("fun handleHeard(", "")
            .substringBefore("private fun describeCustomTestAction")
        assertTrue(testHeard.contains("voiceHiddenAliases()"))
        assertTrue(testHeard.contains("MOCK_PACKAGE"))
        assertTrue(testHeard.contains("is VoiceMatchPolicy.FixedCommand.HiddenAlias ->"))

        // MacroStore: JSONArray 저장 키 `voice_hidden_aliases` 와 CRUD
        val store = locateSource("src/main/java/com/jdene/riderremote/data/MacroStore.kt")
        assertNotNull(store)
        val storeSrc = store!!.readText()
        assertTrue(storeSrc.contains("const val KEY_VOICE_HIDDEN_ALIASES = \"voice_hidden_aliases\""))
        assertTrue(storeSrc.contains("fun voiceHiddenAliases()"))
        assertTrue(storeSrc.contains("fun saveVoiceHiddenAliases("))
        assertTrue(storeSrc.contains("fun upsertVoiceHiddenAlias("))
        assertTrue(storeSrc.contains("fun removeVoiceHiddenAlias("))

        // VoiceScreen: `+ 별칭` 버튼 · 입력 다이얼로그 · 등록된 별칭 목록
        val screen = locateSource("src/main/java/com/jdene/riderremote/ui/VoiceScreen.kt")
        assertNotNull(screen)
        val screenSrc = screen!!.readText()
        assertTrue(screenSrc.contains("VoiceHiddenAliasDialog"))
        assertTrue(screenSrc.contains("R.string.voice_alias_add"))
        assertTrue(screenSrc.contains("R.string.voice_alias_dialog_prompt"))
        assertTrue(screenSrc.contains("VoiceAliasRow"))
        assertTrue(screenSrc.contains("onAddHiddenAlias"))
        assertTrue(screenSrc.contains("onRemoveHiddenAlias"))

        // ko/en 문자열 키가 모두 있어야 합니다.
        val ko = locateSource("src/main/res/values-ko/strings_v1214_v13.xml")
        val en = locateSource("src/main/res/values/strings_v1214_v13.xml")
        assertNotNull("한국어 v13 문자열 파일이 없습니다", ko)
        assertNotNull("영문 v13 문자열 파일이 없습니다", en)
        for (key in listOf(
            "voice_alias_add", "voice_alias_dialog_prompt", "voice_alias_list_title",
            "voice_alias_all_apps", "voice_action_hidden_alias",
            "voice_note_hidden_alias_not_found", "voice_overlay_hidden_alias_not_found"
        )) {
            assertTrue("ko missing $key", ko!!.readText().contains("name=\"$key\""))
            assertTrue("en missing $key", en!!.readText().contains("name=\"$key\""))
        }
    }

    /** Gradle 단위 테스트 작업 디렉터리(모듈 `app/` 또는 저장소 루트)에서 소스 파일을 찾습니다. */
    private fun locateSource(relative: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var hops = 0
        while (dir != null && hops < 8) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct
            val underApp = File(dir, "app/$relative")
            if (underApp.isFile) return underApp
            dir = dir.parentFile
            hops++
        }
        return null
    }

    private companion object {
        const val APP = "com.woowahan.bros"
    }
}
