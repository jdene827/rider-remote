package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.21 순수 단위 테스트 — 홈 상단 배너를 고정 320×50dp 에서 적응형 앵커 배너로 전환
 *
 *  ① 가로폭 계산 — 실제 측정 폭 우선 · 폴백(screenWidthDp → DisplayMetrics) · 최소 320dp 방어
 *  ② 높이 계산 — 로드 실패 시에만 0dp · 성공/로드 전 adaptive 높이 그대로 · 비정상 0 이하 방어
 *  ③ 소스 가드 — BannerAds.kt 적응형 API·디버그 단위 분기·destroy, ExitBannerAd 300×250 유지,
 *     MainActivity statusBarsPadding 배치, 버전 1.2.21 (47)
 */
class AdaptiveBannerPolicyTest {

    // ---- ① 가로폭 ----

    @Test
    fun width_usesMeasuredWidthFromBoxWithConstraints() {
        // 갤럭시 S24 울트라 세로: 1440px / 3.5 = 411.4dp → 411dp
        assertEquals(411, AdaptiveBannerPolicy.widthDp(availableWidthDp = 411, fallbackWidthDp = 411))
        // 가로(회전): 3120px / 3.5 = 891dp
        assertEquals(891, AdaptiveBannerPolicy.widthDp(availableWidthDp = 891, fallbackWidthDp = 411))
        // 측정 폭이 화면 폭보다 좁아도 실제 측정 폭을 그대로 씁니다(여백 없음)
        assertEquals(360, AdaptiveBannerPolicy.widthDp(availableWidthDp = 360, fallbackWidthDp = 411))
    }

    @Test
    fun width_fallsBackWhenMeasuredWidthIsMissing() {
        assertEquals(411, AdaptiveBannerPolicy.widthDp(availableWidthDp = 0, fallbackWidthDp = 411))
        assertEquals(411, AdaptiveBannerPolicy.widthDp(availableWidthDp = -1, fallbackWidthDp = 411))
    }

    @Test
    fun width_neverGoesBelowAdMobMinimum320dp() {
        assertEquals(320, AdaptiveBannerPolicy.widthDp(availableWidthDp = 0, fallbackWidthDp = 0))
        assertEquals(320, AdaptiveBannerPolicy.widthDp(availableWidthDp = 280, fallbackWidthDp = 411))
        assertEquals(320, AdaptiveBannerPolicy.widthDp(availableWidthDp = 320, fallbackWidthDp = 320))
    }

    @Test
    fun fallbackWidth_prefersScreenWidthDp() {
        assertEquals(411, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 411, displayWidthPx = 1440, density = 3.5f))
    }

    @Test
    fun fallbackWidth_usesDisplayMetricsWhenScreenWidthIsUnavailable() {
        // 1440px / 3.5 = 411.43 → 내림 411dp
        assertEquals(411, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 0, displayWidthPx = 1440, density = 3.5f))
        // 1080px / 2.75 = 392.7 → 392dp
        assertEquals(392, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = -1, displayWidthPx = 1080, density = 2.75f))
        // 너무 좁게 계산되면 최소 320dp 로 방어
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 0, displayWidthPx = 600, density = 3.0f))
    }

    @Test
    fun fallbackWidth_defendsAgainstInvalidMetrics() {
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 0, displayWidthPx = 0, density = 0f))
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 0, displayWidthPx = 1440, density = 0f))
        assertEquals(320, AdaptiveBannerPolicy.fallbackWidthDp(screenWidthDp = 0, displayWidthPx = 0, density = 3.5f))
    }

    // ---- ② 높이 ----

    @Test
    fun height_reservesAdaptiveHeightBeforeAndAfterLoad() {
        // 적응형 배너가 계산한 높이(예: 3줄 문구가 다 들어가는 60dp)를 로드 전부터 그대로 확보합니다.
        assertEquals(60, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 60, failed = false))
        assertEquals(50, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 50, failed = false))
        assertEquals(90, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 90, failed = false))
    }

    @Test
    fun height_collapsesToZeroOnlyWhenFailed() {
        assertEquals(0, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 60, failed = true))
        assertEquals(0, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 0, failed = true))
    }

    @Test
    fun height_defendsAgainstInvalidAdaptiveHeight() {
        assertEquals(50, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = 0, failed = false))
        assertEquals(50, AdaptiveBannerPolicy.heightDp(adaptiveHeightDp = -10, failed = false))
    }

    // ---- ③ 소스 가드 ----

    @Test
    fun source_guard_homeBannerUsesAdaptiveAnchoredSize() {
        val banner = locateSource("src/main/java/com/jdene/riderremote/ads/BannerAds.kt")
        assertNotNull("BannerAds.kt 를 찾지 못했습니다", banner)
        val src = banner!!.readText()
        val home = src.substringAfter("fun HomeBannerAd(", "").substringBefore("/** 종료 확인 창 배너 크기")

        assertTrue(home.isNotEmpty())
        assertTrue(home.contains("BoxWithConstraints("))
        assertTrue(home.contains("getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)"))
        assertTrue(home.contains("AdaptiveBannerPolicy.widthDp(availableWidthDp, fallbackWidthDp)"))
        assertTrue(home.contains("AdaptiveBannerPolicy.heightDp(adaptiveSize.height, adFailed)"))
        assertTrue(home.contains("setAdSize(adaptiveSize)"))
        assertTrue(home.contains(".fillMaxWidth()"))
        assertTrue(home.contains(".height(bannerHeightDp.dp)"))
        assertFalse("HomeBannerAd 에 고정 AdSize.BANNER 가 남으면 안 됩니다", home.contains("AdSize.BANNER"))
        assertFalse("고정 50dp BannerHeight 가 남으면 안 됩니다", src.contains("private val BannerHeight = 50.dp"))

        // 운영/테스트 단위 분기와 생명주기 정리는 그대로 유지
        assertTrue(src.contains("if (BuildConfig.DEBUG) TEST_BANNER else PRODUCTION_BANNER"))
        assertTrue(home.contains("adUnitId = AdUnits.BANNER"))
        assertTrue(home.contains("onRelease = { view ->"))
        assertTrue(home.contains("view.destroy()"))
        assertTrue(home.contains("onAdFailedToLoad"))
        assertTrue(home.contains("onAdLoaded"))
    }

    @Test
    fun source_guard_exitBannerKeepsMediumRectangle() {
        val banner = locateSource("src/main/java/com/jdene/riderremote/ads/BannerAds.kt")
        assertNotNull(banner)
        val src = banner!!.readText()
        val exit = src.substringAfter("fun ExitBannerAd(", "")

        assertTrue(exit.contains("setAdSize(AdSize.MEDIUM_RECTANGLE)"))
        assertTrue(exit.contains("adUnitId = AdUnits.EXIT_BANNER"))
        assertTrue(exit.contains("view.destroy()"))
        assertTrue(src.contains("private val ExitBannerWidth = 300.dp"))
        assertTrue(src.contains("private val ExitBannerHeight = 250.dp"))
    }

    @Test
    fun source_guard_homeBannerStaysBelowStatusBar() {
        val main = locateSource("src/main/java/com/jdene/riderremote/MainActivity.kt")
        assertNotNull("MainActivity.kt 를 찾지 못했습니다", main)
        val src = main!!.readText()
        val bannerIndex = src.indexOf("HomeBannerAd()")
        assertTrue("HomeBannerAd() 호출이 있어야 합니다", bannerIndex > 0)
        val before = src.substring((bannerIndex - 600).coerceAtLeast(0), bannerIndex)
        assertTrue("배너는 statusBarsPadding() 이 적용된 Column 안에 있어야 합니다", before.contains(".statusBarsPadding()"))
    }

    @Test
    fun source_guard_versionIs1221() {
        val gradle = locateSource("app/build.gradle.kts")
        assertNotNull(gradle)
        val text = gradle!!.readText()
        assertTrue(text.contains("versionCode = 47"))
        assertTrue(text.contains("versionName = \"1.2.21\""))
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
