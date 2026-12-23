package com.jdene.riderremote.data

/**
 * 1.2.14 v6: `VoiceToggleReceiver`(외부 브로드캐스트 토글)의 **발신자 허용 규칙**을 순수 함수로 뺀 것.
 *
 * 왜 `android:permission`(signature) 을 리시버에 걸지 않았나
 *  - `바로`(Baro)와 `리모콘 스위치`는 업로드 서명 키가 서로 다릅니다(`KEY0BARO` vs `Rider Remote Upload`).
 *  - 테스트 빌드도 `바로 (테스트)`(`app.baro.test`)와 `리모콘 (테스트)`(`com.jdene.riderremote.test`)의
 *    서명키가 다를 수 있습니다.
 *  - 그래서 리시버에 `signature` 권한을 걸면 정상적인 `바로` → `리모콘` 보이스 터치 토글이 깨집니다.
 *
 * 대신 리시버 안에서 안전하게 좁힙니다
 *  - 브로드캐스트 action 문자열을 정확히 확인합니다(`VoiceToggleReceiver`).
 *  - 기본은 `voiceEnabled` 만 토글하고, **상시 듣기 자동 재개**는 발신 앱이 `바로`(정식·테스트) 또는
 *    자기 자신일 때만 허용합니다. (허용되지 않은 발신자·발신자를 알 수 없는 경우에는 상시 듣기를 켜지 않습니다.)
 */
object VoiceTogglePolicy {

    /** 상시 듣기 자동 재개까지 허용하는 `바로` 앱 패키지들 (정식 · 테스트) */
    val BARO_PACKAGES: Set<String> = setOf("app.baro", "app.baro.test")

    /**
     * 이 발신 패키지가 상시 듣기 자동 재개를 허용할 만한 앱인지 봅니다.
     * 자기 자신의 패키지는 항상 허용하고, 그 밖에는 `바로`의 정식·테스트 패키지만 허용합니다.
     * 발신자를 알 수 없으면(빈 값) 허용하지 않습니다.
     */
    fun isTrustedAlwaysResumeCaller(callerPackage: String?, ownPackage: String): Boolean {
        val pkg = callerPackage?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        if (ownPackage.isNotEmpty() && pkg == ownPackage) return true
        return pkg in BARO_PACKAGES
    }

    /**
     * 토글로 보이스 터치를 켤 때 상시 듣기를 자동으로 다시 시작할지.
     * 발신자가 신뢰할 수 있고, 사용자가 저장해 둔 상시 듣기 설정값이 켜져 있을 때만 참입니다.
     */
    fun shouldResumeAlwaysOnEnable(isTrustedCaller: Boolean, storedAlwaysListen: Boolean): Boolean =
        isTrustedCaller && storedAlwaysListen

    /**
     * 1.2.14 v7: 토글로 보이스 터치를 켤 때 `MacroStore.voiceAlwaysAutoResumeAllowed` 에 저장할 값.
     *
     * 신뢰 발신자(바로 정식·테스트, 자기 자신)가 켰을 때만 `true` 이고,
     * 미신뢰 발신자가 `voiceEnabled`만 켰을 때는 `false` 입니다.
     */
    fun autoResumeFlagForToggle(isTrustedCaller: Boolean): Boolean = isTrustedCaller

    /**
     * 1.2.14 v7: 접근성 서비스가 연결(`onServiceConnected`)될 때 상시 듣기를 자동 시작해도 되는지.
     *
     * 미신뢰 발신의 토글로 `voiceEnabled`만 켜진 상태(`autoResumeAllowed == false`)에서는
     * 서비스 재연결을 빌미로 상시 듣기가 자동 시작되는 우회를 막습니다.
     */
    fun shouldAutoStartAlwaysOnServiceConnected(
        voiceEnabled: Boolean,
        storedAlwaysListen: Boolean,
        autoResumeAllowed: Boolean
    ): Boolean = voiceEnabled && storedAlwaysListen && autoResumeAllowed
}
