package com.jdene.riderremote

import android.app.Application
import com.google.android.gms.ads.MobileAds

class RiderRemoteApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1.1.0: 홈 화면 배너 광고용 Google Mobile Ads SDK 초기화.
        // 네트워크가 없거나 초기화에 실패해도 앱의 리모콘·매크로 기능은 그대로 동작해야 하므로
        // 예외를 밖으로 던지지 않습니다. (광고는 홈 화면 배너 한 곳에서만 부릅니다)
        runCatching { MobileAds.initialize(this) }
    }
}
