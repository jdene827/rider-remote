package com.jdene.riderremote.ads

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.jdene.riderremote.BuildConfig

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

/** 배너 광고 영역의 높이 (AdSize.BANNER = 320x50dp) */
private val BannerHeight = 50.dp

/**
 * 홈 화면 맨 위에 붙이는 배너 광고.
 *
 * 1.2.10: 로드 전에 높이를 0dp 로 잡아 두면 AdMob SDK 가 "광고를 띄울 공간이 없다"고
 * 판단해 로드를 거부할 수 있습니다(실기기에서 배너가 안 나오던 원인). 그래서 처음부터
 * 가로 전체 × [BannerHeight] (50dp) 크기를 실제로 확보해 두고 `loadAd()` 를 부릅니다.
 * - 광고를 못 받아 온 `onAdFailedToLoad` 일 때만 0dp 로 접힙니다.
 * - 다시 `onAdLoaded` 가 오면 [BannerHeight] 로 펼칩니다.
 * - 컴포지션에서 벗어날 때 `destroy()` 로 정리합니다.
 */
@Composable
fun HomeBannerAd(modifier: Modifier = Modifier) {
    var adFailed by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(if (adFailed) 0.dp else BannerHeight),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = AdUnits.BANNER
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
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