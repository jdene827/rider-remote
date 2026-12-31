package com.jdene.riderremote.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.24 순수 단위 테스트 — 앱 이름 통일(퀵터치) + 리모콘·보이스 터치 안내 + ☕ 개발자 응원 광고
 *
 *  ① 버전 — 1.2.24 (50)
 *  ② 한국어 이름 통일 — app_name·accessibility_service_label·home_title = 퀵터치, 옛 이름 제거
 *  ③ 영문 이름 정리 — home_title = RemoteKey &amp; Voice, 옛 Remote Switch 문구 제거
 *  ④ 설정 탭 안내 카드 — '리모콘 · 보이스 터치 안내'(외부 기기 없이 보이스 터치 가능) 한·영 문구
 *  ⑤ 접근성 설명 — 보이스 터치가 외부 블루투스 기기 없이 동작한다고 적음
 *  ⑥ ☕ 응원 광고 — 문자열·기존 보상형 광고 단위(AdUnits.REWARDED) 재사용·새 광고 ID 없음·실패/완료 처리
 */
class SupportAndNamingPolicyTest {

    // ---- ① 버전 ----

    @Test
    fun version_is1224WithCode50() {
        val gradle = locateSource("app/build.gradle.kts")
        assertNotNull("app/build.gradle.kts 를 찾지 못했습니다", gradle)
        val text = gradle!!.readText()
        assertTrue(text.contains("versionCode = 50"))
        assertTrue(text.contains("versionName = \"1.2.24\""))
    }

    // ---- ② 한국어 이름 통일 ----

    @Test
    fun koStrings_unifyNameToQuickTouch() {
        val ko = readRes("values-ko/strings.xml")
        assertTrue(ko.contains("<string name=\"app_name\">퀵터치</string>"))
        assertTrue(ko.contains("<string name=\"accessibility_service_label\">퀵터치 · 리모콘 키 &amp; 보이스 터치</string>"))
        assertTrue(ko.contains("<string name=\"home_title\">퀵터치</string>"))
        assertFalse("옛 이름 블루투스 리모콘 스위치가 남으면 안 됩니다", ko.contains("블루투스 리모콘 스위치"))
        assertFalse("옛 서비스 라벨 리모콘·음성 터치가 남으면 안 됩니다", ko.contains("리모콘·음성 터치"))
    }

    // ---- ③ 영문 이름 정리 ----

    @Test
    fun enStrings_alignNameAndRemoveOldRemoteSwitch() {
        val en = readRes("values/strings.xml")
        assertTrue(en.contains("<string name=\"home_title\">RemoteKey &amp; Voice</string>"))
        assertTrue(en.contains("<string name=\"accessibility_service_label\">RemoteKey &amp; Voice · Remote keys &amp; Voice Touch</string>"))
        assertFalse(en.contains("Remote Switch"))

        // 사용자에게 보이는 모든 리소스 문자열에서 옛 이름 Remote Switch 제거
        val resDirs = listOf("values", "values-ko")
        resDirs.forEach { dir ->
            val folder = resDir(dir)
            assertNotNull(folder)
            folder!!.listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }!!
                .forEach { file ->
                    val text = file.readText()
                    assertFalse("${file.name} 에 옛 이름 Remote Switch 가 남으면 안 됩니다", text.contains("Remote Switch"))
                }
        }
    }

    // ---- ④ 설정 탭 리모콘·보이스 터치 안내 카드 ----

    @Test
    fun guideCard_copyMatchesVoiceTouchReality_ko() {
        val ko = readRes("values-ko/strings_home.xml")
        assertTrue(ko.contains("<string name=\"home_required_remote_title\">리모콘 · 보이스 터치 안내</string>"))
        assertTrue(
            ko.contains(
                "<string name=\"home_required_remote_message\">블루투스 리모콘/스위치를 연결해 버튼 매크로를 쓰거나, " +
                    "외부 기기 없이도 보이스 터치(상시 듣기·플로팅 버튼)로 말해서 화면을 조작할 수 있습니다.</string>"
            )
        )
        assertTrue(
            ko.contains(
                "<string name=\"home_required_remote_hint\">리모콘을 쓸 때는 블루투스 설정에서 페어링한 뒤 아래에서 기기를 골라 주세요.</string>"
            )
        )
        assertFalse("옛 경고 제목이 남으면 안 됩니다", ko.contains("외부 블루투스 리모콘 필요"))
        assertFalse("옛 경고 본문이 남으면 안 됩니다", ko.contains("연결해야 작동합니다"))
    }

    @Test
    fun guideCard_copyMatchesVoiceTouchReality_en() {
        val en = readRes("values/strings_home.xml")
        assertTrue(en.contains("<string name=\"home_required_remote_title\">Remote &amp; Voice Touch Guide</string>"))
        assertTrue(
            en.contains(
                "<string name=\"home_required_remote_message\">Pair a Bluetooth remote/switch for button macros, " +
                    "or use Voice Touch (Always listen / floating mic) to control your screen by voice with no external device required.</string>"
            )
        )
        assertTrue(
            en.contains(
                "<string name=\"home_required_remote_hint\">When using a remote, pair it in Bluetooth settings and select it below.</string>"
            )
        )
        assertFalse(en.contains("External Bluetooth remote required"))
        assertFalse(en.contains("is required for this app to work"))
    }

    // ---- ⑤ 접근성 설명 ----

    @Test
    fun accessibilityDescription_doesNotClaimBluetoothRequiredForVoiceTouch() {
        val ko = readRes("values-ko/strings.xml")
        val koDesc = ko.substringAfter("<string name=\"accessibility_description\">")
            .substringBefore("</string>")
        assertTrue("한국어 접근성 설명에 보이스 터치가 들어가야 합니다", koDesc.contains("보이스 터치"))
        assertTrue("외부 블루투스 기기 없이 동작한다고 적어야 합니다", koDesc.contains("외부 블루투스 기기 없이"))

        val en = readRes("values/strings.xml")
        val enDesc = en.substringAfter("<string name=\"accessibility_description\">")
            .substringBefore("</string>")
        assertTrue(enDesc.contains("Voice Touch"))
        assertTrue(enDesc.contains("no external Bluetooth device required"))
    }

    // ---- ⑥ ☕ 광고 1회 보고 개발자 응원하기 ----

    @Test
    fun supportAd_stringsExistInBothLocales() {
        val ko = readRes("values-ko/strings_v1224.xml")
        listOf(
            "support_ad_button", "support_ad_subtitle", "support_ad_loading",
            "support_ad_done", "support_ad_not_watched", "support_ad_unavailable"
        ).forEach { key ->
            assertTrue("한국어 $key 문자열이 있어야 합니다", ko.contains("<string name=\"$key\">"))
        }
        assertTrue(ko.contains("☕ 광고 1회 보고 개발자 응원하기"))
        assertTrue(ko.contains("보상이나 기능 해제는 없지만 개발에 큰 힘이 돼요"))

        val en = readRes("values/strings_v1224.xml")
        listOf(
            "support_ad_button", "support_ad_subtitle", "support_ad_loading",
            "support_ad_done", "support_ad_not_watched", "support_ad_unavailable"
        ).forEach { key ->
            assertTrue("영문 $key 문자열이 있어야 합니다", en.contains("<string name=\"$key\">"))
        }
        assertTrue(en.contains("☕ Watch an ad to support the developer"))
        assertTrue(en.contains("No reward or unlock — just a big help to the developer"))
    }

    @Test
    fun supportAdCard_isWiredInSettingsTab() {
        val home = locateSource("src/main/java/com/jdene/riderremote/ui/HomeScreen.kt")
        assertNotNull("HomeScreen.kt 를 찾지 못했습니다", home)
        val src = home!!.readText()

        // 설정 탭: 안내 배너 아래 카드가 있고, 옛 필수 경고 배너 이름은 사라짐
        assertTrue(src.contains("RemoteVoiceGuideBanner()"))
        assertFalse(src.contains("RequiredRemoteBanner()"))
        assertTrue(src.contains("SupportAdCard()"))

        val card = src.substringAfter("private fun SupportAdCard()", "")
        assertTrue(card.isNotEmpty())
        assertTrue(card.contains("stringResource(R.string.support_ad_button)"))
        assertTrue(card.contains("stringResource(R.string.support_ad_subtitle)"))
        assertTrue(card.contains("RewardedAdManager.show("))
        assertTrue(card.contains("onRewardEarned"))
        assertTrue(card.contains("R.string.support_ad_done"))
        assertTrue(card.contains("onDismissedWithoutReward"))
        assertTrue(card.contains("R.string.support_ad_not_watched"))
        assertTrue(card.contains("onLoading"))
        assertTrue(card.contains("R.string.support_ad_loading"))
        assertTrue(card.contains("loadFailMessageRes = R.string.support_ad_unavailable"))
        assertTrue(card.contains("showFailMessageRes = R.string.support_ad_unavailable"))
        assertFalse("새 광고 단위 ID 를 만들면 안 됩니다", src.contains("ca-app-pub-"))
        assertFalse("보상·기능 해제를 하면 안 됩니다", card.contains("RewardStore"))
    }

    @Test
    fun rewardedAd_reusesExistingAdUnitAndHandlesDismissal() {
        val rewarded = locateSource("src/main/java/com/jdene/riderremote/ads/RewardedAds.kt")
        assertNotNull("RewardedAds.kt 를 찾지 못했습니다", rewarded)
        val src = rewarded!!.readText()
        assertTrue("기존 보상형 광고 단위(AdUnits.REWARDED)를 그대로 써야 합니다", src.contains("AdUnits.REWARDED"))
        assertFalse("새 광고 단위 ID 를 만들면 안 됩니다", src.contains("ca-app-pub-"))
        assertTrue(src.contains("onDismissedWithoutReward"))
        assertTrue(src.contains("loadFailMessageRes"))
        assertTrue(src.contains("showFailMessageRes"))
        assertTrue(src.contains("if (!rewarded) request.onDismissedWithoutReward?.invoke()"))

        val banner = locateSource("src/main/java/com/jdene/riderremote/ads/BannerAds.kt")
        assertNotNull("BannerAds.kt 를 찾지 못했습니다", banner)
        val units = banner!!.readText()
        assertTrue(units.contains("PRODUCTION_REWARDED = \"ca-app-pub-1638720085697677/4134151581\""))
        assertTrue(units.contains("if (BuildConfig.DEBUG) TEST_REWARDED else PRODUCTION_REWARDED"))
    }

    private fun resDir(name: String): File? = locateDir("src/main/res/$name")

    private fun readRes(relative: String): String {
        val file = locateSource("src/main/res/$relative")
        assertNotNull("리소스 $relative 를 찾지 못했습니다", file)
        return file!!.readText()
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

    /** 같은 방식으로 디렉터리를 찾습니다(리소스 폴더 순회용). */
    private fun locateDir(relative: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var hops = 0
        while (dir != null && hops < 8) {
            val direct = File(dir, relative)
            if (direct.isDirectory) return direct
            val underApp = File(dir, "app/$relative")
            if (underApp.isDirectory) return underApp
            dir = dir.parentFile
            hops++
        }
        return null
    }
}
