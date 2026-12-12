package com.jdene.riderremote.ads

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/**
 * 1.1.0: 홈 화면 맨 아래 배너 광고.
 *
 * 광고는 **홈 화면의 독립된 영역에서만** 부릅니다. 조준점 오버레이, 실행 시각화,
 * 접근성 서비스, 매크로 실행 흐름에서는 광고를 부르지 않습니다(SPEC 0항).
 * 광고를 못 받아 오면 이 영역의 높이가 0이 되어, 앱 기능과 화면 배치에 아무 영향이 없습니다.
 */
object AdUnits {

    /** Google 이 공개한 테스트 배너 단위 ID — 개발·검증용으로 항상 테스트 광고가 나옵니다. */
    const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"

    /**
     * 지금 쓰는 배너 단위 ID.
     *
     * 출시용 실제 광고 단위는 AdMob 콘솔에서 앱 등록 후 새로 만들어야 합니다. 그전까지는
     * 테스트 단위를 그대로 씁니다(테스트 광고는 수익이 없고, 정책 위반도 아닙니다).
     */
    const val BANNER = TEST_BANNER
}

/** 배너 광고 영역의 높이 (AdSize.BANNER = 320x50dp) */
private val BannerHeight = 50.dp

/**
 * 홈 화면 최하단에 붙이는 배너 광고.
 *
 * - 광고를 받으면 [BannerHeight] 만큼 자리를 차지하고, 못 받으면 0dp 로 접힙니다.
 * - 컴포지션에서 벗어날 때 `destroy()` 로 정리합니다.
 */
@Composable
fun HomeBannerAd(modifier: Modifier = Modifier) {
    var loaded by remember { mutableStateOf(false) }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(if (loaded) BannerHeight else 0.dp),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = AdUnits.BANNER
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        loaded = true
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        loaded = false
                    }
                }
                // 테스트 단위 ID 라 기기 지정 없이도 테스트 광고가 나옵니다.
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { view ->
            view.adListener = null
            view.destroy()
        }
    )
}
