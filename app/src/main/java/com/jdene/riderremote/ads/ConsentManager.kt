package com.jdene.riderremote.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.jdene.riderremote.data.ConsentPolicy
import com.jdene.riderremote.data.ConsentUiState
import com.jdene.riderremote.data.PrivacyOptionsRequirement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 1.2.22: Google UMP(User Messaging Platform) 개인정보 동의 관리자.
 *
 * - 앱 시작 때 [gatherConsent] 를 한 번 호출해 최신 동의 정보를 갱신하고,
 *   EEA·영국·스위스 등 동의가 필요한 지역에서만 공식 동의 양식을 띄운다.
 *   한국·미국 등 비대상 지역에서는 보여 줄 양식이 없어 팝업이 뜨지 않는다.
 * - 동의가 확정되어 `canRequestAds` 가 true 가 된 뒤에만 `MobileAds.initialize` 를 호출하고,
 *   광고 요청(상단 배너·종료 배너·전면·보상형)은 [canRequestAds] 가드 뒤에서만 한다.
 * - 네트워크 오류 등으로 실패하거나 SDK 호출이 예외를 던져도 앱 기능(리모콘 매크로·보이스 터치)은
 *   전혀 막지 않고, SDK 가 보관 중인 이전 세션 동의 상태만 따른다.
 * - 1.2.23: 갱신 실패 시 '광고 개인정보 설정' 항목 표시 여부는 직전 상태([state])를 그대로 유지한다.
 */
object ConsentManager {
    private const val TAG = "QuickTouchConsent"

    private val _canRequestAds = MutableStateFlow(false)

    /** 광고 요청 허용 여부. 동의 확정 전에는 false. */
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)

    /** 설정 화면의 '광고 개인정보 설정' 항목 표시 여부. UMP 가 REQUIRED 일 때만 true. */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val _state = MutableStateFlow(ConsentUiState())
    val state: StateFlow<ConsentUiState> = _state.asStateFlow()

    private val initLock = Any()

    @Volatile
    private var adsInitialized = false

    @Volatile
    private var inFlight = false

    @Volatile
    private var gatheringAttempted = false

    private var appContext: Context? = null
    private var consentInformation: ConsentInformation? = null

    private fun consentInformation(context: Context): ConsentInformation {
        consentInformation?.let { return it }
        val info = UserMessagingPlatform.getConsentInformation(context.applicationContext)
        consentInformation = info
        return info
    }

    /**
     * 앱 시작 때 호출한다.
     * 1) 최신 동의 정보 갱신 → 2) 필요한 지역에서만 UMP 공식 동의 양식 표시.
     * 같은 프로세스에서 이미 시도했으면 다시 호출해도 아무 일도 하지 않는다(화면 회전 등 재생성 대비).
     */
    fun gatherConsent(activity: Activity) {
        appContext = activity.applicationContext
        if (inFlight || gatheringAttempted) return
        inFlight = true
        gatheringAttempted = true

        val info = try {
            consentInformation(activity)
        } catch (t: Throwable) {
            // SDK 를 불러오지 못해도 앱 기능은 그대로 동작해야 한다.
            inFlight = false
            gatheringAttempted = false
            Log.w(TAG, "ConsentInformation unavailable", t)
            return
        }
        val params = ConsentRequestParameters.Builder().build()

        try {
            info.requestConsentInfoUpdate(
                activity,
                params,
                {
                    // 이전 세션 동의가 남아 있거나 비대상 지역이면 여기서 이미 true 일 수 있어 먼저 반영한다.
                    applyState(
                        ConsentPolicy.onConsentInfoUpdated(
                            canRequestAds = storedCanRequestAds(info),
                            requirement = info.privacyRequirement()
                        )
                    )
                    try {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            inFlight = false
                            if (formError != null) {
                                Log.w(TAG, "Consent form failed: ${formError.errorCode} ${formError.message}")
                            }
                            // 양식이 닫힌 뒤 최종 상태(동의·거부·비대상 지역)를 다시 읽는다.
                            applyState(
                                ConsentPolicy.onConsentInfoUpdated(
                                    canRequestAds = storedCanRequestAds(info),
                                    requirement = info.privacyRequirement()
                                )
                            )
                        }
                    } catch (t: Throwable) {
                        // 양식 표시가 예외로 끝나도 앱 기능은 막지 않는다. 위에서 반영한 상태를 유지한다.
                        inFlight = false
                        Log.w(TAG, "Consent form threw", t)
                    }
                },
                { requestError ->
                    inFlight = false
                    // 실패(네트워크 오류 등)는 다음 실행·재생성 때 다시 시도할 수 있게 남겨 둔다.
                    gatheringAttempted = false
                    Log.w(TAG, "Consent info update failed: ${requestError.errorCode} ${requestError.message}")
                    // 실패해도 앱 기능은 막지 않는다. SDK 가 보관한 이전 세션 상태만 따르고,
                    // '광고 개인정보 설정' 항목 표시 여부는 직전 상태를 유지한다(1.2.23).
                    applyState(
                        ConsentPolicy.onConsentInfoUpdateFailed(
                            storedCanRequestAds = storedCanRequestAds(info),
                            previous = _state.value
                        )
                    )
                }
            )
        } catch (t: Throwable) {
            inFlight = false
            gatheringAttempted = false
            Log.w(TAG, "Consent info update threw", t)
            applyState(
                ConsentPolicy.onConsentInfoUpdateFailed(
                    storedCanRequestAds = storedCanRequestAds(info),
                    previous = _state.value
                )
            )
        }
    }

    /**
     * 설정의 '광고 개인정보 설정' — `privacyOptionsRequired == true` 일 때만 호출한다.
     * 양식이 닫히면 동의 상태를 다시 읽어 광고 허용 여부와 항목 표시를 갱신한다.
     * [onDismissed] 에는 실패 시 오류 메시지, 성공 시 null 이 온다.
     */
    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (String?) -> Unit = {}) {
        appContext = activity.applicationContext
        try {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                val info = consentInformation(activity)
                applyState(
                    ConsentPolicy.onConsentInfoUpdated(
                        canRequestAds = storedCanRequestAds(info),
                        requirement = info.privacyRequirement()
                    )
                )
                onDismissed(formError?.message)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Privacy options form threw", t)
            onDismissed(t.message ?: "privacy options form failed")
        }
    }

    private fun storedCanRequestAds(info: ConsentInformation): Boolean =
        try {
            info.canRequestAds()
        } catch (_: Throwable) {
            false
        }

    private fun applyState(newState: ConsentUiState) {
        _state.value = newState
        // 동의가 확정된 순간 MobileAds.initialize 를 먼저 끝내 두고, 그 다음에 화면·광고 요청에 허용을 알린다.
        maybeInitializeAds()
        _canRequestAds.value = ConsentPolicy.shouldRequestAds(newState)
        _privacyOptionsRequired.value = newState.privacyOptionsRequired
    }

    private fun maybeInitializeAds() {
        val context = appContext ?: return
        if (!ConsentPolicy.shouldInitializeAds(_state.value, adsInitialized)) return
        synchronized(initLock) {
            if (adsInitialized) return
            if (!ConsentPolicy.shouldInitializeAds(_state.value, alreadyInitialized = false)) return
            try {
                MobileAds.initialize(context)
                adsInitialized = true
            } catch (t: Throwable) {
                // 초기화 실패는 다음 상태 갱신 때 다시 시도한다. 앱 기능에는 영향 없다.
                Log.w(TAG, "MobileAds.initialize failed", t)
            }
        }
    }

    private fun ConsentInformation.privacyRequirement(): PrivacyOptionsRequirement = when (privacyOptionsRequirementStatus) {
        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED -> PrivacyOptionsRequirement.REQUIRED
        ConsentInformation.PrivacyOptionsRequirementStatus.NOT_REQUIRED -> PrivacyOptionsRequirement.NOT_REQUIRED
        else -> PrivacyOptionsRequirement.UNKNOWN
    }
}

/** Compose 의 LocalContext(Activity 가 아닐 수 있는 ContextWrapper)에서 현재 Activity 를 찾는다. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
