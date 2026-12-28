package com.jdene.riderremote.data

import kotlin.math.floor

/**
 * 1.2.21: 홈 상단 배너 광고를 `AdSize.BANNER (320×50dp)` 고정에서
 * `AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)` 적응형 앵커 배너로
 * 바꾸면서 쓰는 **순수 계산 규칙**.
 *
 *  - 가로폭: 실제 배너에 쓸 수 있는 폭(`BoxWithConstraints.maxWidth`)을 우선 쓰고, 제약이 없으면
 *    `LocalConfiguration.screenWidthDp` → `DisplayMetrics.widthPixels / density` 순으로 대체합니다.
 *    AdMob 적응형 배너는 폭이 **최소 320dp** 여야 하므로 그 아래로는 내려가지 않습니다.
 *  - 높이: 광고를 받기 전·성공했을 때는 AdMob 이 계산해 준 `adSize.height` dp 를 그대로 확보해
 *    넓은 화면의 양옆 여백과 3줄 광고 문구의 위아래 잘림을 없앱니다.
 *    `onAdFailedToLoad` 로 실패했을 때만 0dp 로 접힙니다.
 *
 * Android API 를 쓰지 않아 JVM 단위 테스트로 확인합니다.
 * (실제 AdSize 계산과 AdView 생성은 `BannerAds.kt` 가 맡습니다.)
 */
object AdaptiveBannerPolicy {

    /** AdMob 적응형 앵커 배너가 허용하는 최소 가로폭(dp) */
    const val MIN_WIDTH_DP = 320

    /** AdMob 이 높이를 돌려주지 못한 예외 상황에서 예전 고정 배너와 같은 높이로 확보하는 값(dp) */
    const val FALLBACK_HEIGHT_DP = 50

    /**
     * 1.2.21: `BoxWithConstraints` 가 폭을 주지 못했을 때(0 이하·무한 제약) 쓸 화면 가로폭(dp).
     *
     *  - `screenWidthDp` 가 양수면 그대로 씁니다.
     *  - 아니면 `displayWidthPx / density` 를 내림해서 씁니다.
     *  - 둘 다 쓸 수 없으면 최소 폭([MIN_WIDTH_DP])으로 방어합니다.
     */
    fun fallbackWidthDp(screenWidthDp: Int, displayWidthPx: Int, density: Float): Int {
        if (screenWidthDp > 0) return screenWidthDp
        if (displayWidthPx > 0 && density > 0f) {
            return floor(displayWidthPx / density).toInt().coerceAtLeast(MIN_WIDTH_DP)
        }
        return MIN_WIDTH_DP
    }

    /**
     * 1.2.21: AdMob 에 넘길 적응형 배너 가로폭(dp).
     *
     * 실제 측정 폭([availableWidthDp])이 양수면 그것을, 아니면 [fallbackWidthDp] 을 쓰고
     * AdMob 요구 최소치 [MIN_WIDTH_DP] 아래로는 내려가지 않습니다.
     */
    fun widthDp(availableWidthDp: Int, fallbackWidthDp: Int): Int {
        val measured = if (availableWidthDp > 0) availableWidthDp else fallbackWidthDp
        return measured.coerceAtLeast(MIN_WIDTH_DP)
    }

    /**
     * 1.2.21: 배너 영역의 높이(dp).
     *
     *  - 로드 실패([failed] = true): 0dp 로 접습니다.
     *  - 성공·로드 전: AdMob 이 계산해 준 [adaptiveHeightDp] 를 그대로 확보합니다.
     *  - 높이가 0 이하로 비정상이면 [FALLBACK_HEIGHT_DP] 로 방어합니다.
     */
    fun heightDp(adaptiveHeightDp: Int, failed: Boolean): Int = when {
        failed -> 0
        adaptiveHeightDp > 0 -> adaptiveHeightDp
        else -> FALLBACK_HEIGHT_DP
    }
}
