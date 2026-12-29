package com.jdene.riderremote.ads

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * 1.2.10: 설정 작업(백업 내보내기·가져오기, 새 앱별 그룹 추가, 키 등록 저장)이 끝난 뒤
 * 한 번씩 보여 주는 전면 광고(Google AdMob).
 *
 * - 매크로 실행·접근성 서비스·오버레이 흐름에서는 절대 부르지 않고, MainActivity 의 설정 작업이
 *   끝난 시점에서만 [showIfReady] 를 부릅니다.
 * - 너무 자주 뜨지 않도록 두 전면 광고 사이에 최소 [COOLDOWN_MS] (5분) 쿨타임을 둡니다.
 *   마지막 표시 시각을 기기에 저장해 앱을 다시 열어도 쿨타임이 이어집니다.
 * - 앱을 처음 실행하면 그 첫 시각을 기준으로 쿨타임(5분)을 세므로 실행 직후 바로 뜨지 않습니다.
 * - 미리 받아 둔 광고가 없으면 이번에는 띄우지 않고 다음을 위해 미리 받아 두기만 합니다.
 */
object InterstitialAdManager {

    private const val PREFS_NAME = "reward_entitlement_prefs"
    private const val KEY_LAST_SHOWN_AT = "interstitial_last_shown_at"

    /** 전면 광고 사이 최소 간격 (5분) */
    const val COOLDOWN_MS = 5 * 60 * 1000L

    private var cachedAd: InterstitialAd? = null
    private var isLoading = false
    private var isShowing = false
    private var applicationContext: Context? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 앱을 열 때 한 번 부르면 광고를 미리 받아 두고, 첫 실행이면 쿨타임 시작점을 지금으로 잡습니다. */
    fun preload(context: Context) {
        applicationContext = context.applicationContext
        val p = prefs(context)
        if (!p.contains(KEY_LAST_SHOWN_AT)) {
            // 첫 실행 직후에는 바로 뜨지 않도록 첫 실행 시각부터 5분 쿨타임을 셉니다.
            p.edit().putLong(KEY_LAST_SHOWN_AT, System.currentTimeMillis()).apply()
        }
        if (cachedAd == null && !isLoading && !isShowing) loadAd()
    }

    /**
     * 설정 작업이 끝난 시점에 호출합니다.
     *
     * 쿨타임 중이거나 미리 받아 둔 광고가 없으면 아무것도 보여 주지 않습니다.
     */
    fun showIfReady(activity: Activity) {
        val context = activity.applicationContext
        applicationContext = context
        // 1.2.22: UMP 동의 전(또는 유럽에서 거부한 경우)에는 전면 광고를 띄우지 않는다.
        if (!ConsentManager.canRequestAds.value) return
        if (isShowing) return
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val lastShownAt = p.getLong(KEY_LAST_SHOWN_AT, 0L)
        if (lastShownAt > 0L && now - lastShownAt < COOLDOWN_MS) return

        val ad = cachedAd
        if (ad == null) {
            if (!isLoading) loadAd()
            return
        }
        cachedAd = null
        isShowing = true
        p.edit().putLong(KEY_LAST_SHOWN_AT, now).apply()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                finish()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                finish()
            }
        }
        try {
            ad.show(activity)
        } catch (_: RuntimeException) {
            finish()
        }
    }

    private fun finish() {
        isShowing = false
        loadAd()
    }

    private fun loadAd() {
        val context = applicationContext ?: return
        // 1.2.22: UMP 동의가 확정(canRequestAds=true)된 뒤에만 전면 광고를 불러온다.
        if (!ConsentManager.canRequestAds.value) return
        if (isLoading || cachedAd != null) return
        isLoading = true
        InterstitialAd.load(
            context,
            AdUnits.INTERSTITIAL,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isLoading = false
                    cachedAd = ad
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isLoading = false
                }
            }
        )
    }
}
