package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v12 순수 단위 테스트 — `#38456` (버튼 이름을 말하다 중간 인식이 `신규배차`를 즉시 탭)
 *  ① 일반 화면 글자 매칭([VoiceMatchPolicy.resolve])의 Match·Duplicate는 최종 결과(isFinal)에서만 실행
 *  ② 내장 `버튼 이름`(INSPECT_BUTTONS) 영문 별칭(button name / buttons / button / show buttons / show names)
 *  ③ 중간 인식(isFinal=false)에서는 일반 매칭·중복 선택·INSPECT_BUTTONS 모두 차단
 *  ④ handleNormal · 테스트 엔진 소스에 차단 가드가 실제로 연결돼 있는지 확인
 */
class VoiceV12PolicyTest {

    private fun node(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        pkg: String = "com.woowahan.bros"
    ) = VoiceMatchPolicy.Node(
        text = text,
        bounds = VoiceMatchPolicy.IntRect(left, top, right, bottom),
        clickableLike = true,
        isButtonClass = true,
        bottomRatio = 0.5f,
        packageName = pkg
    )

    // ---- ① 일반 화면 글자 매칭도 최종 결과에서만 ----

    @Test
    fun v12_generalMatch_requiresFinalResult() {
        val signup = node("신규배차", 100, 800, 500, 920)
        val resolution = VoiceMatchPolicy.resolve(listOf("신규"), listOf(signup))
        assertTrue("일반 매칭이 Match 로 나와야 합니다", resolution is VoiceMatchPolicy.Resolution.Match)

        assertTrue(VoiceMatchPolicy.requiresFinalResult(resolution))
        // 중간 인식(isFinal=false)에서는 절대 실행하지 않습니다.
        assertFalse(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = false))
        // 최종 결과(isFinal=true)에서만 실행합니다.
        assertTrue(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = true))
    }

    @Test
    fun v12_generalDuplicate_requiresFinalResult() {
        val a = node("수락", 100, 800, 400, 900)
        val b = node("수락", 100, 1000, 400, 1100)
        val resolution = VoiceMatchPolicy.resolve(listOf("수락"), listOf(a, b))
        assertTrue("중복 매칭이 Duplicate 로 나와야 합니다", resolution is VoiceMatchPolicy.Resolution.Duplicate)

        assertTrue(VoiceMatchPolicy.requiresFinalResult(resolution))
        assertFalse(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = false))
        assertTrue(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = true))
    }

    @Test
    fun v12_noMatch_isNotAnExecutionTarget() {
        val resolution = VoiceMatchPolicy.resolve(listOf("없는버튼"), listOf(node("신규배차", 100, 800, 500, 920)))
        assertTrue(resolution is VoiceMatchPolicy.Resolution.NoMatch)
        assertFalse(VoiceMatchPolicy.requiresFinalResult(resolution))
        assertTrue(VoiceMatchPolicy.canExecuteResolution(resolution, isFinal = false))
    }

    // ---- ② INSPECT_BUTTONS 영문 별칭 ----

    @Test
    fun v12_inspectButtons_englishAliasesMatchExactly() {
        val aliases = listOf(
            "button name", "button names", "buttons", "button",
            "show buttons", "show names",
            "Button Name", " SHOW   BUTTONS! ", "Button", "button names."
        )
        for (phrase in aliases) {
            assertEquals(
                "alias=$phrase",
                VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS,
                VoiceMatchPolicy.builtinFor(phrase)
            )
        }
        // 기존 한글 별칭도 그대로 동작합니다.
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, VoiceMatchPolicy.builtinFor("버튼 이름"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, VoiceMatchPolicy.builtinFor("버튼 보기"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, VoiceMatchPolicy.builtinFor("숨은 이름"))

        // 긴 문장·다른 단어는 여전히 내장 명령이 아닙니다(일반 화면 매칭으로 넘어감).
        for (phrase in listOf("버튼", "이름", "버튼 이름을 보여줘", "버튼 이름 보기 해줘", "button name please", "my button")) {
            assertNull("must not be builtin: $phrase", VoiceMatchPolicy.builtinFor(phrase))
        }
    }

    // ---- ③ 중간 인식에서는 INSPECT_BUTTONS 도 차단 ----

    @Test
    fun v12_inspectButtons_blockedOnPartialResult() {
        for (phrase in listOf("버튼 이름", "button name", "button", "show buttons")) {
            val fixed = VoiceMatchPolicy.resolveFixedCommand(listOf(phrase), emptyList(), emptyList())
            assertTrue("phrase=$phrase", fixed is VoiceMatchPolicy.FixedCommand.Builtin)
            val builtin = fixed as VoiceMatchPolicy.FixedCommand.Builtin
            assertEquals("phrase=$phrase", VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS, builtin.action)
            assertTrue(VoiceMatchPolicy.requiresFinalResult(builtin))
            assertFalse("phrase=$phrase", VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = false))
            assertTrue("phrase=$phrase", VoiceMatchPolicy.canExecuteFixedCommand(builtin, isFinal = true))
        }
    }

    // ---- ④ 소스 가드 ----

    @Test
    fun v12_handleNormal_sourceGuard_blocksPartialBeforeAnyTap() {
        val file = locateSource("src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")
        assertNotNull("VoiceActionEngine.kt 소스를 찾지 못했습니다", file)
        val src = file!!.readText()

        // 정상 모드: 일반 화면 매칭(resolve(cleaned, nodes))의 Match·Duplicate 모두 canExecuteResolution 가드가 있어야 합니다.
        val handleNormal = src.substringAfter("fun handleNormal(", "")
        assertTrue(handleNormal.isNotEmpty())
        val normalBody = handleNormal.substringBefore("fun onSessionFinished")
        val normalResolve = normalBody.substringAfter("when (val resolution = VoiceMatchPolicy.resolve(cleaned, nodes))", "")
        assertTrue(normalResolve.isNotEmpty())
        assertEquals(
            "일반 매칭 Match·Duplicate 두 분기 모두 최종 결과 가드가 필요합니다",
            2,
            Regex("canExecuteResolution\\(resolution, isFinal\\)").findAll(normalResolve).count()
        )
        val matchBranch = normalResolve.substringAfter("is VoiceMatchPolicy.Resolution.Match ->", "")
            .substringBefore("is VoiceMatchPolicy.Resolution.Duplicate ->")
        assertTrue(matchBranch.contains("canExecuteResolution(resolution, isFinal)"))
        val duplicateBranch = normalResolve.substringAfter("is VoiceMatchPolicy.Resolution.Duplicate ->", "")
        assertTrue(duplicateBranch.contains("canExecuteResolution(resolution, isFinal)"))

        // 테스트 모드도 같은 가드가 있어야 합니다.
        val testResolve = src.substringAfter("when (val resolution = VoiceMatchPolicy.resolve(cleaned, mockNodes))", "")
        assertTrue(testResolve.isNotEmpty())
        assertEquals(
            "테스트 모드 Match·Duplicate 두 분기 모두 최종 결과 가드가 필요합니다",
            2,
            Regex("canExecuteResolution\\(resolution, isFinal\\)").findAll(testResolve).count()
        )
    }

    // ---- ④-2 자사 앱에서도 내장 스와이프·전역 명령 허용 (`#38505`) ----

    @Test
    fun v12_builtinInOwnApp_swipesAndGlobalsAllowed_inspectBlocked() {
        for (action in listOf(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT,
            VoiceMatchPolicy.VoiceBuiltin.BACK,
            VoiceMatchPolicy.VoiceBuiltin.HOME,
            VoiceMatchPolicy.VoiceBuiltin.RECENTS,
            VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS
        )) {
            assertTrue("action=$action", VoiceMatchPolicy.isBuiltinAllowedInOwnApp(action))
        }
        assertFalse(
            VoiceMatchPolicy.isBuiltinAllowedInOwnApp(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS)
        )

        // 모든 내장 명령이 허용 8종 / 차단 1종으로 빠짐없이 분류됩니다.
        val allowed = VoiceMatchPolicy.VoiceBuiltin.values().filter { VoiceMatchPolicy.isBuiltinAllowedInOwnApp(it) }
        val blocked = VoiceMatchPolicy.VoiceBuiltin.values().filterNot { VoiceMatchPolicy.isBuiltinAllowedInOwnApp(it) }
        assertEquals(8, allowed.size)
        assertEquals(listOf(VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS), blocked)

        // 소스 가드: executeBuiltin 만 자사 앱 차단을 완화하고, 버튼 클릭·커스텀 좌표 차단은 그대로여야 합니다.
        val file = locateSource("src/main/java/com/jdene/riderremote/service/VoiceActionEngine.kt")!!
        val src = file.readText()
        val executeBuiltin = src.substringAfter("private fun executeBuiltin(", "")
            .substringBefore("private fun withDebug(")
        assertTrue(executeBuiltin.contains("isBuiltinAllowedInOwnApp(action)"))
        val execute = src.substringAfter("private fun execute(", "")
            .substringBefore("private fun executeCustom(")
        assertTrue(execute.contains("if (isOwnAppActive(service))"))
        val executeCustom = src.substringAfter("private fun executeCustom(", "")
            .substringBefore("private fun executeBuiltin(")
        assertTrue(executeCustom.contains("if (isOwnAppActive(service))"))
    }

    // ---- ⑤ v11 스샷 UI 2건 (`#38489`) ----

    @Test
    fun v12_ui_chipRowSingleLine_andMusicWordingFixed() {
        val voiceScreen = locateSource("src/main/java/com/jdene/riderremote/ui/VoiceScreen.kt")!!.readText()
        assertTrue(voiceScreen.contains("horizontalScroll(rememberScrollState())"))
        assertTrue(voiceScreen.contains("softWrap = false"))
        assertTrue(voiceScreen.contains("maxLines = 1"))
        // 잘못된 `음악은 덕킹` / `ducks music` 문구는 사라지고 실제 동작에 맞는 문구로 바뀌었습니다.
        val ko = locateSource("src/main/res/values-ko/strings_v1214.xml")!!.readText()
        val en = locateSource("src/main/res/values/strings_v1214.xml")!!.readText()
        assertFalse(ko.contains("음악은 덕킹"))
        assertFalse(en.contains("ducks music"))
        assertTrue(ko.contains("기기 음성인식 정책에 따라 일시정지될 수 있어요"))
        assertTrue(en.contains("device speech recognition policy"))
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
}
