package com.jdene.riderremote.ads

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.jdene.riderremote.R
import java.lang.ref.WeakReference

/**
 * 1.2.10: 보상형 광고(Google AdMob) 한 개를 미리 불러 두고 보여 줍니다.
 *
 * 바로(`baro`) 앱의 `RewardedAdManager` 와 같은 방식입니다.
 * - [show] 를 부르면 미리 받아 둔 광고가 있으면 바로 보여 주고, 없으면 불러와서 보여 줍니다.
 * - 광고를 끝까지 봐서 보상을 받으면 [onRewardEarned] 를 한 번 부릅니다.
 * - 광고가 닫히면(보상 여부와 무관하게) 다음 광고를 미리 다시 불러 둡니다.
 * - 불러오기·표시에 실패하면 안내 토스트만 보여 주고, 잠금 해제는 일어나지 않습니다.
 */
object RewardedAdManager {

    private data class Request(
        val activityReference: WeakReference<Activity>,
        val onRewardEarned: () -> Unit,
        val onFinished: () -> Unit,
        val onDismissedWithoutReward: (() -> Unit)? = null,
        val loadFailMessageRes: Int = R.string.rewarded_ad_load_fail,
        val showFailMessageRes: Int = R.string.rewarded_ad_show_fail
    )

    private var cachedAd: RewardedAd? = null
    private var isLoading = false
    private var isShowing = false
    private var pendingRequest: Request? = null
    private var applicationContext: Context? = null

    /** 앱을 열 때 한 번 미리 받아 둡니다. 이미 받아 둔 광고가 있으면 아무것도 하지 않습니다. */
    fun preload(context: Context) {
        applicationContext = context.applicationContext
        if (cachedAd == null && !isLoading && !isShowing) {
            loadAd()
        }
    }

    /**
     * 보상형 광고를 보여 줍니다.
     *
     * @param onRewardEarned 광고를 끝까지 봐서 보상을 받았을 때 한 번 부릅니다.
     * @param onFinished 광고가 닫혔거나(보상 여부와 무관) 보여 주지 못했을 때 부릅니다.
     * @param onDismissedWithoutReward 1.2.24: 광고가 열렸지만 끝까지 보지 않고 닫았을 때만 부릅니다.
     *   (불러오기·표시 실패 때는 대신 실패 토스트가 뜨고 이 콜백은 불리지 않습니다.)
     * @param onLoading 1.2.24: 미리 받아 둔 광고가 없어 지금 불러오기 시작할 때 부릅니다.
     * @param loadFailMessageRes 불러오기 실패·동의 전에 띄울 토스트 문구(기본: 보상형 안내)
     * @param showFailMessageRes 표시 실패 때 띄울 토스트 문구(기본: 보상형 안내)
     */
    fun show(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onFinished: () -> Unit = {},
        onDismissedWithoutReward: (() -> Unit)? = null,
        onLoading: (() -> Unit)? = null,
        loadFailMessageRes: Int = R.string.rewarded_ad_load_fail,
        showFailMessageRes: Int = R.string.rewarded_ad_show_fail
    ) {
        if (isShowing || pendingRequest != null) {
            onFinished()
            return
        }
        applicationContext = activity.applicationContext
        // 1.2.22: UMP 동의가 확정되기 전(또는 유럽에서 거부한 경우)에는 보상형 광고를 요청하지 않는다.
        if (!ConsentManager.canRequestAds.value) {
            Toast.makeText(
                activity,
                activity.getString(loadFailMessageRes),
                Toast.LENGTH_SHORT
            ).show()
            onFinished()
            return
        }
        val request = Request(
            WeakReference(activity),
            onRewardEarned,
            onFinished,
            onDismissedWithoutReward,
            loadFailMessageRes,
            showFailMessageRes
        )
        val ad = cachedAd
        if (ad != null) {
            cachedAd = null
            present(ad, request)
        } else {
            pendingRequest = request
            onLoading?.invoke()
            loadAd()
        }
    }

    private fun loadAd() {
        val context = applicationContext ?: return
        // 1.2.22: UMP 동의 전에는 보상형 광고를 불러오지 않는다.
        if (!ConsentManager.canRequestAds.value) {
            val request = pendingRequest
            pendingRequest = null
            if (request != null) {
                Toast.makeText(
                    context,
                    context.getString(request.loadFailMessageRes),
                    Toast.LENGTH_SHORT
                ).show()
                request.onFinished()
            }
            return
        }
        if (isLoading || cachedAd != null) return
        isLoading = true
        RewardedAd.load(
            context,
            AdUnits.REWARDED,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isLoading = false
                    val request = pendingRequest
                    if (request != null) {
                        pendingRequest = null
                        present(ad, request)
                    } else {
                        cachedAd = ad
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoading = false
                    val request = pendingRequest
                    if (request != null) {
                        pendingRequest = null
                        Toast.makeText(
                            context,
                            context.getString(request.loadFailMessageRes),
                            Toast.LENGTH_SHORT
                        ).show()
                        request.onFinished()
                    }
                }
            }
        )
    }

    private fun present(ad: RewardedAd, request: Request) {
        val activity = request.activityReference.get()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            request.onFinished()
            return
        }
        isShowing = true
        var finished = false
        var rewarded = false

        fun finish(reloadNextAd: Boolean) {
            if (finished) return
            finished = true
            isShowing = false
            request.onFinished()
            if (reloadNextAd) loadAd()
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (!rewarded) request.onDismissedWithoutReward?.invoke()
                finish(reloadNextAd = true)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Toast.makeText(
                    activity,
                    activity.getString(request.showFailMessageRes),
                    Toast.LENGTH_SHORT
                ).show()
                finish(reloadNextAd = true)
            }
        }

        try {
            ad.show(activity) {
                if (!rewarded) {
                    rewarded = true
                    request.onRewardEarned()
                }
            }
        } catch (_: RuntimeException) {
            Toast.makeText(
                activity,
                activity.getString(request.showFailMessageRes),
                Toast.LENGTH_SHORT
            ).show()
            finish(reloadNextAd = true)
        }
    }
}
