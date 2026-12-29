package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.22 순수 단위 테스트 — Google UMP 개인정보 동의 팝업(EEA·영국·스위스 포함 정식 배포 준비)
 *
 *  ① 동의 상태 규칙 — 초기에는 광고 차단, 비대상 지역(한국·미국) 즉시 허용, EEA 첫 실행·동의·거부
 *  ② 실패 폴백 — 오프라인 등 갱신 실패 시 저장된 이전 세션 동의만 따르고 앱 기능은 막지 않는다
 *  ③ 개인정보 옵션 표시 — REQUIRED 일 때만, UNKNOWN·NOT_REQUIRED 에서는 숨김
 *  ④ 소스 가드 — UMP 4.0.0 의존성·proguard keep, 앱 시작 동의 수집, 배너·전면·보상형 광고 게이트,
 *     설정 화면 '광고 개인정보 설정' 항목(REQUIRED 전용), MobileAds.initialize 단일 경로, 버전 1.2.22 (48)
 */
class ConsentPolicyTest {

    // ---- ① 동의 상태 규칙 ----

    @Test
    fun initialStateBlocksAdsAndHidesPrivacyOptions() {
        val state = ConsentUiState()

        assertFalse(state.canRequestAds)
        assertFalse(state.privacyOptionsRequired)
        assertFalse(state.gatheringFinished)
        assertFalse(ConsentPolicy.shouldRequestAds(state))
        assertFalse(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun koreaLikeRegionAllowsAdsImmediatelyWithoutPrivacyOptions() {
        // 비대상 지역(한국·미국 등): 정보 갱신이 성공하면 canRequestAds=true, 개인정보 옵션 항목은 숨김.
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = true,
            requirement = PrivacyOptionsRequirement.NOT_REQUIRED
        )

        assertTrue(state.canRequestAds)
        assertTrue(state.gatheringFinished)
        assertFalse(state.privacyOptionsRequired)
        assertTrue(ConsentPolicy.shouldRequestAds(state))
        assertTrue(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun eeaFirstLaunchBlocksAdsUntilConsentIsDecided() {
        // EEA·영국·스위스 첫 실행: 양식이 뜨기 전에는 광고를 요청하지 않고, 개인정보 옵션 항목은 보인다.
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = false,
            requirement = PrivacyOptionsRequirement.REQUIRED
        )

        assertFalse(state.canRequestAds)
        assertTrue(state.gatheringFinished)
        assertTrue(state.privacyOptionsRequired)
        assertFalse(ConsentPolicy.shouldRequestAds(state))
        assertFalse(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun eeaConsentGrantedAllowsAdsAndShowsPrivacyOptions() {
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = true,
            requirement = PrivacyOptionsRequirement.REQUIRED
        )

        assertTrue(state.canRequestAds)
        assertTrue(state.privacyOptionsRequired)
        assertTrue(ConsentPolicy.shouldRequestAds(state))
        assertTrue(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun eeaConsentRefusedBlocksAdsButDoesNotBlockApp() {
        // 사용자가 거부해도 동의 절차는 끝난 상태 — 광고만 요청하지 않고 앱 기능은 그대로 동작한다.
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = false,
            requirement = PrivacyOptionsRequirement.REQUIRED
        )

        assertFalse(state.canRequestAds)
        assertTrue(state.gatheringFinished)
        assertTrue(state.privacyOptionsRequired)
        assertFalse(ConsentPolicy.shouldRequestAds(state))
        assertFalse(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun returningUserWithStoredConsentCanRequestAdsRightAfterUpdate() {
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = true,
            requirement = PrivacyOptionsRequirement.REQUIRED
        )

        assertTrue(ConsentPolicy.shouldRequestAds(state))
        assertTrue(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
        // 이미 초기화한 뒤에는 다시 initialize 하지 않는다.
        assertFalse(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = true))
    }

    @Test
    fun privacyOptionsRequirementUnknownHidesOptionsButAllowsAdsWhenGranted() {
        val state = ConsentPolicy.onConsentInfoUpdated(
            canRequestAds = true,
            requirement = PrivacyOptionsRequirement.UNKNOWN
        )

        assertTrue(state.canRequestAds)
        assertFalse(state.privacyOptionsRequired)
    }

    // ---- ② 실패 폴백 ----

    @Test
    fun networkFailureFirstLaunchFallsBackWithoutBlockingAndHidesPrivacyOptions() {
        // 갱신 실패 + 저장된 동의 없음: 이번 실행에서는 광고를 요청하지 않지만 앱은 그대로 동작한다.
        val state = ConsentPolicy.onConsentInfoUpdateFailed(storedCanRequestAds = false)

        assertFalse(state.canRequestAds)
        assertFalse(state.privacyOptionsRequired)
        assertTrue(state.gatheringFinished)
        assertFalse(ConsentPolicy.shouldRequestAds(state))
        assertFalse(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    @Test
    fun networkFailureKeepsPreviousSessionConsentWhenStored() {
        // 갱신 실패해도 SDK가 보관한 이전 세션 동의가 있으면 그 상태를 따른다.
        val state = ConsentPolicy.onConsentInfoUpdateFailed(storedCanRequestAds = true)

        assertTrue(state.canRequestAds)
        assertFalse(state.privacyOptionsRequired)
        assertTrue(state.gatheringFinished)
        assertTrue(ConsentPolicy.shouldRequestAds(state))
        assertTrue(ConsentPolicy.shouldInitializeAds(state, alreadyInitialized = false))
    }

    // ---- ③ 개인정보 옵션 표시 ----

    @Test
    fun privacyOptionsAreShownOnlyWhenRequirementIsRequired() {
        assertTrue(ConsentPolicy.shouldShowPrivacyOptions(PrivacyOptionsRequirement.REQUIRED))
        assertFalse(ConsentPolicy.shouldShowPrivacyOptions(PrivacyOptionsRequirement.NOT_REQUIRED))
        assertFalse(ConsentPolicy.shouldShowPrivacyOptions(PrivacyOptionsRequirement.UNKNOWN))
    }

    @Test
    fun consentUiStateDefaultsAreSafe() {
        val state = ConsentUiState()
        assertEquals(false, state.canRequestAds)
        assertEquals(false, state.privacyOptionsRequired)
        assertEquals(false, state.gatheringFinished)
    }

    // ---- ④ 소스 가드 ----

    @Test
    fun source_guard_gradleHasUmpDependencyAndVersion48() {
        val gradle = locateSource("app/build.gradle.kts")
        assertNotNull("app/build.gradle.kts 를 찾지 못했습니다", gradle)
        val text = gradle!!.readText()
        assertTrue(text.contains("versionCode = 48"))
        assertTrue(text.contains("versionName = \"1.2.22\""))
        assertTrue(
            "Google UMP 4.0.0 의존성이 있어야 합니다",
            text.contains("com.google.android.ump:user-messaging-platform:4.0.0")
        )
    }

    @Test
    fun source_guard_proguardKeepsUmpPackage() {
        val proguard = locateSource("app/proguard-rules.pro")
        assertNotNull("app/proguard-rules.pro 를 찾지 못했습니다", proguard)
        val text = proguard!!.readText()
        assertTrue(text.contains("-keep class com.google.android.ump.** { *; }"))
    }

    @Test
    fun source_guard_applicationNoLongerInitializesAdsDirectly() {
        val app = locateSource("src/main/java/com/jdene/riderremote/RiderRemoteApp.kt")
        assertNotNull("RiderRemoteApp.kt 를 찾지 못했습니다", app)
        val text = app!!.readText()
        assertFalse(
            "MobileAds.initialize 는 UMP 동의 확정 뒤 ConsentManager 에서만 불러야 합니다",
            text.contains("MobileAds.initialize(this)")
        )
        assertFalse(text.contains("runCatching { MobileAds.initialize"))
        assertFalse(text.contains("import com.google.android.gms.ads.MobileAds"))
    }

    @Test
    fun source_guard_consentManagerUsesUmpAndCallsAdsInitOnlyAfterConsent() {
        val manager = locateSource("src/main/java/com/jdene/riderremote/ads/ConsentManager.kt")
        assertNotNull("ConsentManager.kt 를 찾지 못했습니다", manager)
        val text = manager!!.readText()
        assertTrue(text.contains("info.requestConsentInfoUpdate("))
        assertTrue(text.contains("UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity)"))
        assertTrue(text.contains("UserMessagingPlatform.showPrivacyOptionsForm(activity)"))
        assertTrue(text.contains("MobileAds.initialize(context)"))
        assertTrue(text.contains("ConsentPolicy.shouldInitializeAds"))
        assertTrue(text.contains("ConsentPolicy.shouldRequestAds(newState)"))
        assertTrue(text.contains("privacyOptionsRequirementStatus"))
        assertTrue(text.contains("ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED"))
        // 실패·오프라인·예외에도 앱 핵심 기능이 막히지 않게 try/catch 로 감싼다.
        assertTrue(text.contains("catch (t: Throwable)"))
        assertTrue(text.contains("ConsentPolicy.onConsentInfoUpdateFailed"))
        assertTrue(text.contains("fun gatherConsent(activity: Activity)"))
        assertTrue(text.contains("fun showPrivacyOptionsForm(activity: Activity"))
    }

    @Test
    fun source_guard_mainActivityGathersConsentAndPreloadsAfterConsent() {
        val main = locateSource("src/main/java/com/jdene/riderremote/MainActivity.kt")
        assertNotNull("MainActivity.kt 를 찾지 못했습니다", main)
        val text = main!!.readText()
        assertTrue(text.contains("ConsentManager.gatherConsent(this)"))
        val onCreate = text.substringAfter("override fun onCreate(savedInstanceState: Bundle?)")
            .substringBefore("setContent {")
        val gatherIndex = onCreate.indexOf("ConsentManager.gatherConsent(this)")
        val preloadIndex = onCreate.indexOf("RewardedAdManager.preload(this)")
        assertTrue(gatherIndex >= 0 && preloadIndex > gatherIndex)
        assertTrue(text.contains("val canRequestAds by ConsentManager.canRequestAds.collectAsState()"))
        assertTrue(text.contains("LaunchedEffect(canRequestAds)"))
    }

    @Test
    fun source_guard_bannerComposablesAreGatedByConsent() {
        val banner = locateSource("src/main/java/com/jdene/riderremote/ads/BannerAds.kt")
        assertNotNull("BannerAds.kt 를 찾지 못했습니다", banner)
        val src = banner!!.readText()
        val home = src.substringAfter("fun HomeBannerAd(", "").substringBefore("BoxWithConstraints(")
        assertTrue(home.contains("ConsentManager.canRequestAds.collectAsState()"))
        assertTrue(home.contains("if (!canRequestAds) return"))
        val exit = src.substringAfter("fun ExitBannerAd(", "").substringBefore("var adFailed")
        assertTrue(exit.contains("ConsentManager.canRequestAds.collectAsState()"))
        assertTrue(exit.contains("if (!canRequestAds) return"))
    }

    @Test
    fun source_guard_interstitialIsGatedByConsent() {
        val interstitial = locateSource("src/main/java/com/jdene/riderremote/ads/InterstitialAds.kt")
        assertNotNull("InterstitialAds.kt 를 찾지 못했습니다", interstitial)
        val src = interstitial!!.readText()
        val show = src.substringAfter("fun showIfReady(", "").substringBefore("private fun finish()")
        assertTrue(show.contains("if (!ConsentManager.canRequestAds.value) return"))
        val load = src.substringAfter("private fun loadAd()", "")
        assertTrue(load.contains("if (!ConsentManager.canRequestAds.value) return"))
    }

    @Test
    fun source_guard_rewardedIsGatedByConsent() {
        val rewarded = locateSource("src/main/java/com/jdene/riderremote/ads/RewardedAds.kt")
        assertNotNull("RewardedAds.kt 를 찾지 못했습니다", rewarded)
        val src = rewarded!!.readText()
        val show = src.substringAfter("fun show(", "").substringBefore("private fun loadAd()")
        assertTrue(show.contains("if (!ConsentManager.canRequestAds.value)"))
        val load = src.substringAfter("private fun loadAd()", "").substringBefore("private fun present(")
        assertTrue(load.contains("if (!ConsentManager.canRequestAds.value)"))
    }

    @Test
    fun source_guard_settingsShowsPrivacyOptionsOnlyWhenRequired() {
        val home = locateSource("src/main/java/com/jdene/riderremote/ui/HomeScreen.kt")
        assertNotNull("HomeScreen.kt 를 찾지 못했습니다", home)
        val src = home!!.readText()
        assertTrue(src.contains("val privacyOptionsRequired by ConsentManager.privacyOptionsRequired.collectAsState()"))
        assertTrue(src.contains("if (privacyOptionsRequired) {"))
        assertTrue(src.contains("ConsentManager.showPrivacyOptionsForm(activity)"))
        assertTrue(src.contains("R.string.privacy_options_title"))
        assertTrue(src.contains("R.string.privacy_options_desc"))
        assertTrue(src.contains("R.string.privacy_options_open_failed"))
    }

    @Test
    fun source_guard_privacyOptionsStringsExistInKoreanAndEnglish() {
        val ko = locateSource("src/main/res/values-ko/strings_v1222.xml")
        val en = locateSource("src/main/res/values/strings_v1222.xml")
        assertNotNull("한국어 strings_v1222.xml 를 찾지 못했습니다", ko)
        assertNotNull("영어 strings_v1222.xml 를 찾지 못했습니다", en)
        val koText = ko!!.readText()
        val enText = en!!.readText()
        assertTrue(koText.contains("name=\"privacy_options_title\">광고 개인정보 설정<"))
        assertTrue(koText.contains("name=\"privacy_options_open_failed\""))
        assertTrue(enText.contains("name=\"privacy_options_title\">Ad privacy settings<"))
        assertTrue(enText.contains("name=\"privacy_options_open_failed\""))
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
