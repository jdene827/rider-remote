package com.jdene.riderremote.data

/**
 * 1.2.22: Google UMP(`ConsentInformation.PrivacyOptionsRequirementStatus`)를 앱이 쓰는 3가지 값으로 옮긴 것.
 */
enum class PrivacyOptionsRequirement { UNKNOWN, NOT_REQUIRED, REQUIRED }

/**
 * 1.2.22: UMP 동의 상태 — 화면과 단위 테스트가 읽는 값.
 *
 * @param canRequestAds 동의가 확정되어 광고를 요청해도 되는가
 * @param privacyOptionsRequired 설정 화면에 '광고 개인정보 설정' 항목을 보여야 하는가 (REQUIRED일 때만)
 * @param gatheringFinished 이번 실행에서 동의 정보 갱신이 끝났는가 (성공·실패 모두 포함)
 */
data class ConsentUiState(
    val canRequestAds: Boolean = false,
    val privacyOptionsRequired: Boolean = false,
    val gatheringFinished: Boolean = false
)

/**
 * 1.2.22: UMP 결과를 [ConsentUiState] 로 바꾸는 순수 규칙 모음.
 *
 * Android 프레임워크를 쓰지 않아 JVM 단위 테스트로 검증합니다.
 * (실제 SDK 호출은 `ads/ConsentManager.kt` 가 맡습니다.)
 *
 *  - 동의가 확정되기 전에는 광고를 요청하지 않습니다(`canRequestAds = false`).
 *  - 개인정보 옵션 진입점은 UMP 가 REQUIRED 라고 답한 지역(EEA·영국·스위스 등)에서만 보여 줍니다.
 *  - 정보 갱신이 실패(오프라인 등)해도 리모콘 매크로·보이스 터치 기능은 아무것도 막지 않고,
 *    SDK 가 보관 중인 이전 세션 동의 상태만 그대로 따릅니다.
 *  - 1.2.23: 갱신 실패 때 개인정보 옵션 항목 표시 여부를 `false` 로 덮어쓰지 않고 직전 상태를 유지합니다.
 */
object ConsentPolicy {

    /** 개인정보 옵션 진입점은 UMP 가 REQUIRED 라고 답했을 때만 노출한다. UNKNOWN·NOT_REQUIRED 에서는 숨긴다. */
    fun shouldShowPrivacyOptions(requirement: PrivacyOptionsRequirement): Boolean =
        requirement == PrivacyOptionsRequirement.REQUIRED

    /**
     * requestConsentInfoUpdate 성공 직후(또는 동의 양식이 닫힌 뒤) 상태.
     * 비대상 지역(한국·미국 등)이거나 이전 세션에서 이미 동의·거부가 끝났으면 [canRequestAds] 가 바로 정해진다.
     */
    fun onConsentInfoUpdated(
        canRequestAds: Boolean,
        requirement: PrivacyOptionsRequirement
    ): ConsentUiState = ConsentUiState(
        canRequestAds = canRequestAds,
        privacyOptionsRequired = shouldShowPrivacyOptions(requirement),
        gatheringFinished = true
    )

    /**
     * 정보 갱신 실패(네트워크 오류 등) 폴백.
     *
     * UMP SDK 가 보관 중인 이전 세션 동의 상태([storedCanRequestAds])만 광고 허용 판단에 따르고,
     * 개인정보 옵션 항목 표시 여부는 직전 상태([previous])를 그대로 유지한다. 앱 기능은 아무것도 막지 않는다.
     *
     * 1.2.23: 예전에는 실패할 때마다 `privacyOptionsRequired = false` 로 덮어써서, 일시적인 네트워크
     * 오류만 나도 EEA·영국·스위스에서 설정의 '광고 개인정보 설정'(동의 다시 열기) 항목이 사라졌다.
     * 이제는 이미 보이던 항목을 실패 때문에 숨기지 않는다(처음부터 숨김 상태였으면 그대로 숨김).
     */
    fun onConsentInfoUpdateFailed(
        storedCanRequestAds: Boolean,
        previous: ConsentUiState = ConsentUiState()
    ): ConsentUiState = ConsentUiState(
        canRequestAds = storedCanRequestAds,
        privacyOptionsRequired = previous.privacyOptionsRequired,
        gatheringFinished = true
    )

    /** MobileAds.initialize() 는 광고 요청이 허용됐고 아직 초기화 전일 때 한 번만 호출한다. */
    fun shouldInitializeAds(state: ConsentUiState, alreadyInitialized: Boolean): Boolean =
        shouldRequestAds(state) && !alreadyInitialized

    /** 배너·전면·보상형 등 실제 광고 요청은 canRequestAds 가 true 일 때만 한다. */
    fun shouldRequestAds(state: ConsentUiState): Boolean = state.canRequestAds
}
