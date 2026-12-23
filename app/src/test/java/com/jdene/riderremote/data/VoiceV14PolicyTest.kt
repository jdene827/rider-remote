package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.14 v14 순수 단위 테스트 — **내장 명령 반복 단어 중복 제거** (`#38687`·`#38696`)
 *
 *  S24 Ultra 실기기에서 `"위로 1번은 인식 안함. 두번은 인식함"` → 구글 음성인식이 `"위로 위로"` 로 받아적음.
 *
 *  ① 같은 단어를 두 번·세 번 반복하면 1개 단어로 축약해 내장 명령(`BUILTIN_ALIASES`)과 매칭
 *  ② 구어체 별칭 보강(`위로요`·`아래로요`·`올려요`·`내려요`·`왼쪽으로`·`오른쪽으로`)
 *  ③ 서로 다른 단어가 섞인 문장·다른 단어가 붙은 말은 절대 매칭하지 않음
 *  ④ 반복 축약은 내장 명령 전용 — 사용자 커스텀 명령·숨은 이름 별칭의 정확 일치(`normalize` 기준)는 그대로
 *  ⑤ `resolveFixedCommand` 경로에서도 반복 단어가 `Builtin` 으로 판정되고 최종 인식 결과(`isFinal`)에서만 실행
 */
class VoiceV14PolicyTest {

    // ---- ① 반복 단어 → 1개 단어로 축약해 내장 명령 매칭 ----

    @Test
    fun v14_repeatedBuiltinWordsCollapseToSingleCommand() {
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로 위로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.builtinFor("아래로 아래로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("올려 올려 올려")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.builtinFor("내려 내려")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.BACK,
            VoiceMatchPolicy.builtinFor("뒤로 뒤로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.HOME,
            VoiceMatchPolicy.builtinFor("홈 홈")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            VoiceMatchPolicy.builtinFor("왼쪽 왼쪽")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT,
            VoiceMatchPolicy.builtinFor("오른쪽 오른쪽")
        )

        // 공백 개수·앞뒤 공백·문장부호·대소문자 변형도 같은 단어로 봅니다.
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("  위로   위로! ")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로, 위로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로 위로 위로 위로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.HOME,
            VoiceMatchPolicy.builtinFor("home home")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.RECENTS,
            VoiceMatchPolicy.builtinFor("최근앱 최근앱")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.NOTIFICATIONS,
            VoiceMatchPolicy.builtinFor("알림창 알림창")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.INSPECT_BUTTONS,
            VoiceMatchPolicy.builtinFor("버튼이름 버튼이름")
        )

        // 한 번만 말한 기존 정확 일치도 그대로입니다.
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("위로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.BACK, VoiceMatchPolicy.builtinFor("뒤로"))
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, VoiceMatchPolicy.builtinFor("위로 올려"))
    }

    // ---- ② 구어체 별칭 보강 ----

    @Test
    fun v14_colloquialAliasesMatch() {
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("올려요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.builtinFor("아래로요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.builtinFor("내려요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            VoiceMatchPolicy.builtinFor("왼쪽으로")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_RIGHT,
            VoiceMatchPolicy.builtinFor("오른쪽으로")
        )
        // 구어체 별칭을 반복해 말한 경우도 중복 제거로 매칭됩니다.
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로요 위로요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_DOWN,
            VoiceMatchPolicy.builtinFor("내려요 내려요")
        )
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SWIPE_LEFT,
            VoiceMatchPolicy.builtinFor("왼쪽으로 왼쪽으로")
        )
    }

    // ---- ③ 비매칭 가드 — 서로 다른 단어가 섞이면 절대 매칭하지 않음 ----

    @Test
    fun v14_mixedOrLongerUtterancesNeverMatch() {
        val notBuiltin = listOf(
            "위로 가는 길",
            "위로 아래로",
            "올려다봐",
            "내려놓을게",
            "뒤로 걸어",
            "위로 올려 내려",
            "위로 위로 아래로",
            "위로 올려 올려",
            "내려 내려 위로",
            "홈 홈 화면",
            "홈 화면 홈 화면",
            "위 로 위 로",
            "위로요 아래로요",
            "왼쪽 오른쪽",
            "위로 위로 가는 길",
            "수락 수락",
            "", "  ", "   "
        )
        for (phrase in notBuiltin) {
            assertNull("must not be builtin: $phrase", VoiceMatchPolicy.builtinFor(phrase))
        }
    }

    // ---- ④ 반복 축약은 내장 명령 전용 — 커스텀 명령·숨은 이름 별칭은 기존 정확 일치 그대로 ----

    @Test
    fun v14_customCommandAndHiddenAliasKeepExactMatch() {
        // 사용자 커스텀 명령: `위로`라는 호출 단어를 등록해도 `위로 위로`는 정확 일치가 아니므로 매칭되지 않습니다.
        val custom = VoiceCustomCommand(
            id = "custom-up",
            phrase = "위로",
            kind = VoiceCommandKind.TAP,
            start = ScreenPoint(500f, 500f),
            end = ScreenPoint(500f, 500f)
        )
        assertNull(VoiceMatchPolicy.matchCustomCommand("위로 위로", listOf(custom)))
        assertNull(VoiceMatchPolicy.matchCustomCommand("올려 올려", listOf(custom)))
        assertEquals(custom, VoiceMatchPolicy.matchCustomCommand("위로", listOf(custom)))

        // 숨은 이름 별칭: `위로` 별칭은 `위로 위로`와 정확히 같지 않으므로 매칭되지 않습니다.
        val alias = VoiceHiddenAlias(
            id = "alias-up",
            packageName = "com.woowahan.bros",
            targetHiddenName = "button-up",
            spokenPhrase = "위로",
            enabled = true
        )
        assertNull(
            VoiceMatchPolicy.matchHiddenAlias("위로 위로", listOf(alias), "com.woowahan.bros")
        )
        val aliasRepeated = alias.copy(id = "alias-up-repeat", spokenPhrase = "위로 위로")
        assertNull(
            VoiceMatchPolicy.matchHiddenAlias("위로", listOf(aliasRepeated), "com.woowahan.bros")
        )
        assertEquals(
            aliasRepeated,
            VoiceMatchPolicy.matchHiddenAlias("위로 위로", listOf(aliasRepeated), "com.woowahan.bros")
        )
        // 별칭이 아니라 내장 명령 반복이 잡혀야 합니다.
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            VoiceMatchPolicy.builtinFor("위로 위로")
        )
    }

    // ---- ⑤ resolveFixedCommand 경로 · 최종 결과(isFinal) 가드 ----

    @Test
    fun v14_resolveFixedCommandRepeatedWordIsBuiltin() {
        val fixed = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로 위로"), emptyList(), emptyList(), emptyList(), ""
        )
        assertTrue(fixed is VoiceMatchPolicy.FixedCommand.Builtin)
        fixed as VoiceMatchPolicy.FixedCommand.Builtin
        assertEquals(VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP, fixed.action)
        assertEquals("위로 위로", fixed.heard)
        assertTrue(VoiceMatchPolicy.requiresFinalResult(fixed))
        assertTrue(VoiceMatchPolicy.canExecuteFixedCommand(fixed, isFinal = true))

        // 후보 목록 중 첫 후보가 반복 단어여도 내장 명령으로 잡힙니다.
        val fromCandidates = VoiceMatchPolicy.resolveFixedCommand(
            listOf("위로 위로", "위로"), emptyList(), emptyList(), emptyList(), ""
        )
        assertTrue(fromCandidates is VoiceMatchPolicy.FixedCommand.Builtin)
        assertEquals(
            VoiceMatchPolicy.VoiceBuiltin.SCROLL_UP,
            (fromCandidates as VoiceMatchPolicy.FixedCommand.Builtin).action
        )

        // 섞인 문장은 어떤 내장·커스텀·별칭에도 해당하지 않아 null → 일반 화면 매칭으로 넘어갑니다.
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("위로 가는 길"), emptyList(), emptyList(), emptyList(), ""
            )
        )
        assertNull(
            VoiceMatchPolicy.resolveFixedCommand(
                listOf("위로 아래로"), emptyList(), emptyList(), emptyList(), ""
            )
        )
    }

    @Test
    fun v14_sourceGuard_repeatedWordCollapseIsBuiltinOnly() {
        val src = java.io.File(
            (System.getProperty("user.dir") ?: ".") + "/src/main/java/com/jdene/riderremote/data/VoiceMatchPolicy.kt"
        ).let { direct ->
            if (direct.isFile) direct else java.io.File(
                (System.getProperty("user.dir") ?: ".") + "/app/src/main/java/com/jdene/riderremote/data/VoiceMatchPolicy.kt"
            )
        }
        assertTrue("VoiceMatchPolicy.kt 소스를 찾지 못했습니다", src.isFile)
        val text = src.readText()
        // builtinFor 에서 반복 단어 축약을 쓰고, 커스텀 명령·숨은 별칭 매칭 함수는 그대로 정확 일치만 씁니다.
        val builtinFor = text.substringAfter("fun builtinFor(", "").substringBefore("private fun repeatedWordCollapse")
        assertTrue(builtinFor.contains("repeatedWordCollapse(heard)"))
        assertTrue(text.contains("private fun repeatedWordCollapse(heard: String): String"))
        val matchCustom = text.substringAfter("fun matchCustomCommand(", "").substringBefore("fun exactClickableMatches")
        assertTrue(matchCustom.contains("cmd.normalizedPhrase == n"))
        assertTrue(!matchCustom.contains("repeatedWordCollapse"))
        val matchAliases = text.substringAfter("fun matchHiddenAliases(", "").substringBefore("fun matchHiddenAlias(")
        assertTrue(matchAliases.contains("alias.normalizedPhrase == n"))
        assertTrue(!matchAliases.contains("repeatedWordCollapse"))
    }
}
