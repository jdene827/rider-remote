package com.jdene.riderremote.ads

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.jdene.riderremote.BuildConfig
import com.jdene.riderremote.data.AdaptiveBannerPolicy
import kotlin.math.floor

/**
 * 1.1.0: 홈 화면 맨 아래 배너 광고.
 *
 * 광고는 **홈 화면의 독립된 영역에서만** 부릅니다. 조준점 오버레이, 실행 시각화,
 * 접근성 서비스, 매크로 실행 흐름에서는 광고를 부르지 않습니다(SPEC 0항).
 * 광고를 못 받아 오면 이 영역의 높이가 0이 되어, 앱 기능과 화면 배치에 아무 영향이 없습니다.
 */
object AdUnits {

    /** Google 이 공개한 테스트 배너 단위 ID — 디버그 빌드에서 항상 테스트 광고가 나옵니다. */
    const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"

    /** 1.1.10: AdMob 콘솔에서 만든 실제 배너 단위 — `리모콘_하단배너`. */
    const val PRODUCTION_BANNER = "ca-app-pub-1638720085697677/9984682989"

    /** 1.2.10: Google 이 공개한 테스트 보상형 광고 단위 ID — 디버그 빌드에서 항상 테스트 광고가 나옵니다. */
    const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"

    /**
     * 1.2.10: AdMob 콘솔에서 만든 실제 보상형 광고 단위 — `리모콘_보상형`.
     *
     * 잠금 해제(버튼 +1개 · 두 번/세 번/길게 동작)를 광고로 여는 데 씁니다.
     */
    const val PRODUCTION_REWARDED = "ca-app-pub-1638720085697677/4134151581"

    /**
     * 지금 빌드에서 쓸 배너 단위 ID.
     *
     * - 디버그 빌드(직접 설치해 쓰는 APK): 테스트 단위. 내 기기에서 실제 광고를 눌러
     *   무효 트래픽이 되는 일을 막습니다.
     * - 릴리즈 빌드(Play 스토어 배포용): 실제 단위.
     */
    val BANNER: String = if (BuildConfig.DEBUG) TEST_BANNER else PRODUCTION_BANNER

    /** 1.2.10: 지금 빌드에서 쓸 보상형 광고 단위 ID (디버그는 테스트 단위). */
    val REWARDED: String = if (BuildConfig.DEBUG) TEST_REWARDED else PRODUCTION_REWARDED

    /**
     * 1.2.10: 종료 확인 창에 넣는 배너 광고 단위.
     *
     * AdMob 콘솔에 종료 전용 단위를 따로 만들지 않아 기존 하단 배너 단위를 그대로 씁니다.
     */
    const val PRODUCTION_EXIT_BANNER = PRODUCTION_BANNER

    /** 1.2.10: 지금 빌드에서 쓸 종료 확인 창 배너 단위 ID (디버그는 테스트 단위). */
    val EXIT_BANNER: String = if (BuildConfig.DEBUG) TEST_BANNER else PRODUCTION_EXIT_BANNER

    /** 1.2.10: Google 이 공개한 테스트 전면 광고 단위 ID — 디버그 빌드에서 항상 테스트 광고가 나옵니다. */
    const val TEST_INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"

    /**
     * 1.2.10: AdMob 콘솔에서 만든 실제 전면 광고 단위 — `리모콘_전면`.
     *
     * 설정 작업(백업 내보내기·가져오기, 앱별 그룹 추가, 키 등록 저장)이 끝난 뒤에만 씁니다.
     */
    const val PRODUCTION_INTERSTITIAL = "ca-app-pub-1638720085697677/3753355121"

    /** 1.2.10: 지금 빌드에서 쓸 전면 광고 단위 ID (디버그는 테스트 단위). */
    val INTERSTITIAL: String = if (BuildConfig.DEBUG) TEST_INTERSTITIAL else PRODUCTION_INTERSTITIAL
}

/**
 * 홈 화면 맨 위에 붙이는 배너 광고.
 *
 * 1.2.10: 로드 전에 높이를 0dp 로 잡아 두면 AdMob SDK 가 "광고를 띄울 공간이 없다"고
 * 판단해 로드를 거부할 수 있습니다(실기기에서 배너가 안 나오던 원인). 그래서 로드 전부터
 * 실제 크기를 확보해 두고 `loadAd()` 를 부릅니다.
 *
 * 1.2.21: 고정 `AdSize.BANNER (320×50dp)` 를 화면 가로폭에 맞춘 **적응형 앵커 배너**로 바꿉니다.
 * - 가로폭은 `BoxWithConstraints.maxWidth`(실제 배너에 쓸 수 있는 폭) → `screenWidthDp` →
 *   `DisplayMetrics` 순으로 구해 [AdaptiveBannerPolicy.widthDp] 로 최소 320dp 를 보장합니다.
 * - `AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)` 로 AdSize 를
 *   계산해, 넓은 화면의 양옆 여백과 3줄 광고 문구의 위아래 잘림을 없앱니다.
 * - 로드 전·`onAdLoaded` 에서는 `adaptiveSize.height.dp` 를 정확히 확보하고,
 *   `onAdFailedToLoad` 일 때만 0dp 로 접힙니다.
 * - 화면 회전 등으로 폭이 바뀌면 새 폭의 AdView 를 다시 만듭니다(`key(adWidthDp, orientation)`).
 * - 컴포지션에서 벗어날 때 `destroy()` 로 정리합니다.
 */
@Composable
fun HomeBannerAd(modifier: Modifier = Modifier) {
    // 1.2.22: UMP 동의가 확정(canRequestAds=true)된 뒤에만 배너 뷰를 만들고 광고를 요청한다.
    val canRequestAds by ConsentManager.canRequestAds.collectAsState()
    if (!canRequestAds) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val orientation = configuration.orientation
        val metrics = context.resources.displayMetrics
        val fallbackWidthDp = remember(configuration.screenWidthDp, metrics.widthPixels, metrics.density) {
            AdaptiveBannerPolicy.fallbackWidthDp(
                screenWidthDp = configuration.screenWidthDp,
                displayWidthPx = metrics.widthPixels,
                density = metrics.density
            )
        }
        val availableWidthDp = if (constraints.hasBoundedWidth && maxWidth.value > 0f) {
            floor(maxWidth.value).toInt()
        } else {
            0
        }
        val adWidthDp = AdaptiveBannerPolicy.widthDp(availableWidthDp, fallbackWidthDp)
        val adaptiveSize = remember(context, adWidthDp, orientation) {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)
        }
        var adFailed by remember(adWidthDp, orientation) { mutableStateOf(false) }
        val bannerHeightDp = AdaptiveBannerPolicy.heightDp(adaptiveSize.height, adFailed)

        key(adWidthDp, orientation) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp.dp),
                factory = { viewContext ->
                    AdView(viewContext).apply {
                        setAdSize(adaptiveSize)
                        adUnitId = AdUnits.BANNER
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                // 성공하면 adaptiveSize.height.dp 를 그대로 확보합니다.
                                adFailed = false
                            }

                            override fun onAdFailedToLoad(adError: LoadAdError) {
                                adFailed = true
                            }
                        }
                        // 디버그 빌드는 테스트 단위 ID 라 기기 지정 없이도 테스트 광고가 나옵니다.
                        loadAd(AdRequest.Builder().build())
                    }
                },
                onRelease = { view ->
                    view.destroy()
                }
            )
        }
    }
}

/** 종료 확인 창 배너 크기 (AdSize.MEDIUM_RECTANGLE = 300x250dp) */
private val ExitBannerWidth = 300.dp
private val ExitBannerHeight = 250.dp

/**
 * 1.2.10: `앱을 종료할까요?` 확인 창 안에 넣는 중간 사각형 배너 광고.
 *
 * - 배너와 마찬가지로 로드 전부터 300×250dp 크기를 확보한 상태에서 `loadAd()` 를 부릅니다.
 * - 광고를 못 받아 온 `onAdFailedToLoad` 일 때만 높이가 0dp 로 접힙니다.
 * - 컴포지션에서 벗어날 때 `destroy()` 로 정리합니다.
 */
@Composable
fun ExitBannerAd(modifier: Modifier = Modifier) {
    // 1.2.22: UMP 동의가 확정된 뒤에만 종료 확인 창 배너를 만든다.
    val canRequestAds by ConsentManager.canRequestAds.collectAsState()
    if (!canRequestAds) return
    var adFailed by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier.size(
            width = ExitBannerWidth,
            height = if (adFailed) 0.dp else ExitBannerHeight
        ),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.MEDIUM_RECTANGLE)
                adUnitId = AdUnits.EXIT_BANNER
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        adFailed = false
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        adFailed = true
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { view ->
            view.destroy()
        }
    )
}