package com.jdene.riderremote.data

/**
 * 1.2.14 v19: 리모콘 `글자 찾기`(`ActionType.AUTO_TEXT`) 매크로의
 * `글자 찾은 뒤 동작 = 자동(밀어서면 밀기)` 판정 규칙.
 *
 * 글자를 찾은 뒤,
 *  1. 찾은 버튼 글자 자체 또는 주변 노드(부모 최대 4단계 · 같은 행 형제)에
 *     `"밀어서"` · `"슬라이드"` · `"밀기"` 문구가 있으면 → 오른쪽으로 밉니다
 *     (`AutoTextSwipe.path(bounds, SwipeDirection.RIGHT, …)` · 약 420ms).
 *  2. 그런 문구가 없으면 → 기존과 똑같이 그 글자를 누릅니다(탭).
 *
 * 문구 판정은 음성 인식과 같은 [VoiceMatchPolicy.hasSlideKeyword] 를 재사용해 규칙이 갈라지지 않게 합니다.
 * Android 클래스에 기대지 않는 순수 규칙이라 JVM 단위 테스트로 검증합니다.
 */
object AutoTextSlidePolicy {

    /** 주변 노드로 볼 최대 부모 단계 (자기 자신 제외) */
    const val MAX_PARENT_LEVELS = 4

    /** 같은 행 형제로 볼 세로 겹침 비율 — 두 노드 중 작은 높이의 절반 이상 겹치면 같은 행 */
    const val SAME_ROW_OVERLAP_RATIO = 0.5f

    /** 글자 하나가 밀기 안내 문구인지 (`밀어서` · `슬라이드` · `밀기`) */
    fun isSlideCue(text: String): Boolean = VoiceMatchPolicy.hasSlideKeyword(text)

    /**
     * 찾은 글자(own) · 부모 글자(parents) · 같은 행 형제 글자(siblings) 중 하나라도
     * 밀기 안내 문구를 담고 있으면 true → 오른쪽 드래그로 처리합니다.
     */
    fun shouldSwipeRight(
        ownTexts: List<String>,
        parentTexts: List<String>,
        siblingTexts: List<String>
    ): Boolean = (ownTexts + parentTexts + siblingTexts).any { isSlideCue(it) }

    /**
     * 두 노드가 같은 행(가로 줄)으로 볼 만큼 세로로 겹치는지.
     * 중심 좌표와 높이만으로 계산합니다.
     */
    fun isSameRow(
        anchorCenterY: Float,
        anchorHeight: Float,
        otherCenterY: Float,
        otherHeight: Float
    ): Boolean {
        if (anchorHeight <= 0f || otherHeight <= 0f) return false
        val anchorTop = anchorCenterY - anchorHeight / 2f
        val anchorBottom = anchorCenterY + anchorHeight / 2f
        val otherTop = otherCenterY - otherHeight / 2f
        val otherBottom = otherCenterY + otherHeight / 2f
        val overlap = minOf(anchorBottom, otherBottom) - maxOf(anchorTop, otherTop)
        if (overlap <= 0f) return false
        val limit = minOf(anchorHeight, otherHeight) * SAME_ROW_OVERLAP_RATIO
        return overlap >= limit
    }
}
