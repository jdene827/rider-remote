package com.jdene.riderremote

import android.app.Application

class RiderRemoteApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1.2.22: Google Mobile Ads SDK 초기화(MobileAds.initialize)는 Google UMP 동의가 확정된 뒤
        // `ads/ConsentManager.kt` 안에서만 호출합니다. 네트워크가 없거나 UMP 호출이 실패해도
        // 앱의 리모콘·매크로·보이스 터치 기능은 그대로 동작합니다.
    }
}
