package com.jdene.riderremote.data

import com.jdene.riderremote.data.VoiceMatchPolicy.IntRect
import kotlin.math.abs
import kotlin.math.roundToInt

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
 *
 * 1.2.18 (`#41382` 쿠팡 밀기 엉뚱 좌표 · `#41438` 밀기보다 아래에서 밀기됨):
 *  - 화면에 `"수락"` 이라는 글자가 여러 개(상단 안내문·하단 버튼 등) 있어도 **밀기 단서·슬라이더 트랙 모양이
 *    일치하는 후보를 최우선**으로 고르도록 [pickBestCandidate] 로 후보를 점수화합니다.
 *  - 고른 후보 주변에서 가로로 넓고 낮은 **슬라이더 트랙**(화면 폭 55% 이상 · 높이 11% 이하 · 글자 중심을 포함)을
 *    찾았을 때만 그 트랙의 좌/우 안쪽(왼쪽 12% → 오른쪽 10%)을 가로 드래그 경로로 씁니다.
 *  - 위치는 "아래일수록 높은 점수"가 아니라 **상단 안내문 구역(y < 0.35) 배제·하단 시스템 구역 감점** 정도로만 씁니다.
 *
 * 1.2.19 (쿠팡이츠 `픽업`/`완료` 슬라이더가 글자보다 **아래**에서 밀리던 문제):
 *  - 트랙 높이 상한을 `TRACK_MAX_HEIGHT_RATIO = 0.11` 로 낮춰, 하단 여백·안내까지 묶인 큰 컨테이너가
 *    트랙으로 잡히지 않게 했습니다.
 *  - 드래그 세로 좌표는 `트랙.centerY` 대신 **매칭된 글자 중심(`anchorY`)** 을 우선합니다
 *    ([trackPath] 의 `anchorY` · [ANCHOR_Y_MAX_HEIGHT_RATIO]). 글자 영역이 한 줄 높이(화면 12% 이하)이고
 *    트랙 세로 범위 안이면 그 높이에서 밉니다.
 */
object AutoTextSlidePolicy {

    /** 주변 노드로 볼 최대 부모 단계 (자기 자신 제외) */
    const val MAX_PARENT_LEVELS = 4

    /** 트랙·조상 영역을 찾을 때 올라갈 최대 부모 단계 */
    const val MAX_TRACK_ANCESTOR_LEVELS = 6

    /** 같은 행 형제로 볼 세로 겹침 비율 — 두 노드 중 작은 높이의 절반 이상 겹치면 같은 행 */
    const val SAME_ROW_OVERLAP_RATIO = 0.5f

    /** 1.2.18: 후보에서 제외(강한 감점)할 거대 컨테이너 노드의 최대 높이 비율 */
    const val HUGE_NODE_MAX_HEIGHT_RATIO = 0.28f

    /** 1.2.18: 부모·형제 글자를 밀기 단서로 볼 최대 높이 비율(행 컨테이너). 이보다 큰 조상의 글자는 다른 줄이다. */
    const val PARENT_CUE_MAX_HEIGHT_RATIO = 0.30f

    /** 1.2.18: 같은 행 형제 후보로 볼 형제 노드 최대 높이 비율 */
    const val SAME_ROW_SIBLING_MAX_HEIGHT_RATIO = 0.30f

    /** 1.2.19: 가로 슬라이더 트랙 모양 — 화면 폭 55% 이상 · 높이 11% 이하(1.2.18 은 18%) */
    const val TRACK_MIN_WIDTH_RATIO = 0.55f
    const val TRACK_MAX_HEIGHT_RATIO = 0.11f

    /**
     * 1.2.19: 드래그 세로 좌표를 매칭된 글자 중심으로 고정해도 되는 글자 영역 최대 높이 비율.
     * 이보다 큰 영역(여러 줄 컨테이너)은 글자 중심을 세로 기준으로 쓰지 않고 트랙.centerY 를 씁니다.
     */
    const val ANCHOR_Y_MAX_HEIGHT_RATIO = 0.12f

    /** 1.2.19: anchorY 가 트랙 세로 범위(top..bottom) 안으로 볼 여유(px) */
    const val ANCHOR_Y_EDGE_TOLERANCE_PX = 2f

    /** 1.2.19: 글자 중심과 트랙 중심이 사실상 같다(concentric)고 볼 허용 오차 — 트랙 높이의 8% 이내(1.2.18 은 12%) */
    const val TRACK_CONCENTRIC_TOLERANCE_RATIO = 0.08f

    /** 1.2.18: 트랙 안쪽 시작·끝 비율 — 왼쪽 +12% 폭 → 오른쪽 −10% 폭 */
    const val TRACK_START_INSET_RATIO = 0.12f
    const val TRACK_END_INSET_RATIO = 0.10f

    /** 1.2.18: 화면 상단 안내문·배너 구역(이 위는 감점) */
    const val TOP_INSTRUCTION_ZONE_RATIO = 0.35f

    /** 1.2.18: 슬라이더가 놓이는 화면 하단 영역 시작 비율(소폭 가점) */
    const val LOWER_ZONE_START_RATIO = 0.50f

    /** 1.2.18: 내비게이션 바·시스템 구역 감점 기준 */
    const val BOTTOM_SYSTEM_ZONE_RATIO = 0.92f

    /** 1.2.18: 후보 글자가 이보다 길면 안내 문장으로 보고 감점 */
    const val LONG_TEXT_START = 12

    /** 1.2.18: 진단 최근 기록(`보이스` 탭 · 최근 기록)에 남기는 동작 이름 */
    const val SWIPE_LOG_ACTION = "글자 밀기"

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

    // ------------------------------------------------------------------ 1.2.18: 후보 수집·점수화

    /**
     * 키워드가 들어간 보이는 노드 하나의 판정 재료(순수 Kotlin).
     *
     * @param ownSlideCue 자기 자신 글자에 밀기 문구가 있는지 (`밀어서 수락`)
     * @param parentSlideCue 행 크기 부모(최대 4단계 · 높이 30% 이하) 글자에 밀기 문구가 있는지
     * @param sameRowSlideCue 같은 행 형제 글자에 밀기 문구가 있는지
     * @param trackShapeHint 자기 자신·조상이 가로 슬라이더 트랙 모양(폭 55%↑ · 높이 11%↓ · 중심 포함)인지
     * @param exactKeyword 키워드와 정확히 일치하는 글자인지
     * @param instructional `수락하세요` 같은 안내 문구인지
     */
    data class Candidate(
        val texts: List<String>,
        val bounds: IntRect,
        val buttonLike: Boolean = false,
        val ownSlideCue: Boolean = false,
        val parentSlideCue: Boolean = false,
        val sameRowSlideCue: Boolean = false,
        val trackShapeHint: Boolean = false,
        val exactKeyword: Boolean = false,
        val instructional: Boolean = false,
        /** 수집된 순서(동점일 때 앞선 후보 유지용) */
        val anchorOrder: Int = 0
    ) {
        val hasSlideCue: Boolean get() = ownSlideCue || parentSlideCue || sameRowSlideCue
        val primaryText: String get() = texts.firstOrNull().orEmpty()
        val longestTextLength: Int get() = texts.maxOfOrNull { it.trim().length } ?: 0
    }

    data class ScoredCandidate(
        val candidate: Candidate,
        val score: Double,
        val reasons: List<String>
    )

    /**
     * 후보 하나의 점수. **밀기 단서(자체·부모·같은 행)와 트랙 모양 일치가 최우선**이고,
     * 위치(하단)는 상단 안내문 구역 배제와 내비게이션 구역 감점에만 씁니다.
     */
    fun scoreCandidate(
        candidate: Candidate,
        screenWidth: Float,
        screenHeight: Float
    ): ScoredCandidate {
        val w = if (screenWidth > 1f) screenWidth else 1f
        val h = if (screenHeight > 1f) screenHeight else 1f
        val b = candidate.bounds
        val reasons = ArrayList<String>()
        if (b.isEmpty) {
            return ScoredCandidate(candidate, -10_000.0, listOf("빈영역"))
        }
        var score = 0.0

        // ① 밀기 단서·트랙 모양 — 최우선
        if (candidate.ownSlideCue) {
            score += 500.0
            reasons += "자체밀기문구"
        }
        if (candidate.parentSlideCue) {
            score += 350.0
            reasons += "부모밀기문구"
        }
        if (candidate.sameRowSlideCue) {
            score += 300.0
            reasons += "같은행밀기문구"
        }
        if (candidate.trackShapeHint) {
            score += 250.0
            reasons += "트랙모양"
        }

        // ② 제외·감점 — 거대 컨테이너 · 안내 문구 · 긴 문장
        val heightRatio = b.height / h
        if (heightRatio > HUGE_NODE_MAX_HEIGHT_RATIO) {
            score -= 1000.0
            reasons += "거대컨테이너"
        }
        val longest = candidate.longestTextLength
        if (candidate.instructional) {
            score -= 400.0
            reasons += "안내문구"
        }
        if (longest > LONG_TEXT_START) {
            score -= 60.0 + (longest - LONG_TEXT_START) * 8.0
            reasons += "긴문장"
        }

        // ③ 키워드 정확 일치·짧은 문구
        if (candidate.exactKeyword) {
            score += 120.0
            reasons += "정확일치"
        }
        if (longest in 1..8) {
            score += 30.0
            reasons += "짧은문구"
        }

        // ④ 적절한 버튼·슬라이더 높이
        if (heightRatio in 0.02f..TRACK_MAX_HEIGHT_RATIO) {
            score += 40.0
            reasons += "적정높이"
        }

        // ⑤ 위치 — 상단 안내문 구역은 강하게 배제, 하단은 소폭 가점만(아래일수록 높은 점수 금지)
        val cyRatio = b.centerY / h
        when {
            cyRatio < TOP_INSTRUCTION_ZONE_RATIO -> {
                score -= 250.0
                reasons += "상단구역"
            }
            cyRatio > BOTTOM_SYSTEM_ZONE_RATIO -> {
                score -= 120.0
                reasons += "하단시스템구역"
            }
            cyRatio >= LOWER_ZONE_START_RATIO -> {
                score += 60.0
                reasons += "하단영역"
            }
        }

        if (candidate.buttonLike) {
            score += 10.0
            reasons += "버튼모양"
        }
        return ScoredCandidate(candidate, score, reasons)
    }

    /**
     * 1.2.18: 모든 후보를 점수화해 가장 좋은 1개를 고릅니다.
     * 동점이면 밀기 단서 있는 후보 → 트랙 모양 후보 → 먼저 수집된 순서.
     */
    fun pickBestCandidate(
        candidates: List<Candidate>,
        screenWidth: Float,
        screenHeight: Float
    ): Candidate? {
        if (candidates.isEmpty()) return null
        return candidates
            .map { scoreCandidate(it, screenWidth, screenHeight) }
            .sortedWith(
                compareByDescending<ScoredCandidate> { it.score }
                    .thenByDescending { if (it.candidate.hasSlideCue) 1 else 0 }
                    .thenByDescending { if (it.candidate.trackShapeHint) 1 else 0 }
                    .thenBy { it.candidate.anchorOrder }
            )
            .first()
            .candidate
    }

    // ------------------------------------------------------------------ 1.2.18: 슬라이더 트랙 선택·경로

    /** 가로로 넓고 낮은 슬라이더 트랙 모양인지 (화면 폭 55% 이상 · 높이 11% 이하) */
    fun isSliderTrackShape(bounds: IntRect, screenWidth: Float, screenHeight: Float): Boolean {
        if (screenWidth <= 1f || screenHeight <= 1f || bounds.isEmpty) return false
        val maxHeight = (screenHeight * TRACK_MAX_HEIGHT_RATIO).toInt().coerceAtLeast(1)
        return bounds.width >= screenWidth * TRACK_MIN_WIDTH_RATIO &&
            bounds.height in 1..maxHeight
    }

    /**
     * 1.2.18: 매칭된 글자의 영역([nodeBounds])과 조상 영역 목록([ancestors], 가까운 조상부터) 중에서
     * 실제 **가로 슬라이더 트랙**을 고릅니다.
     *
     * - 트랙 모양: 폭 ≥ 화면 55% · 높이 ≤ 화면 11% (높이 제한이 없으면 아래쪽 내용까지 포함한
     *   큰 컨테이너가 잡혀 `centerY` 가 실제 트랙보다 아래로 처집니다 — `#41438`).
     * - 글자의 세로 중심을 포함해야 합니다(글자와 다른 줄의 컨테이너를 트랙으로 보지 않음).
     * - 글자 중심과 세로로 거의 같은 중심(트랙 높이의 8% 이내, 글자 높이의 절반을 넘지 않음)을
     *   가진 것 중 **가장 넓은** 것을 고릅니다.
     */
    fun pickSliderTrack(
        nodeBounds: IntRect,
        ancestors: List<IntRect>,
        screenWidth: Float,
        screenHeight: Float
    ): IntRect? {
        if (screenWidth <= 1f || screenHeight <= 1f || nodeBounds.isEmpty) return null
        val cy = nodeBounds.centerY
        val shapes = ArrayList<Pair<Int, IntRect>>()
        val all = listOf(nodeBounds) + ancestors
        all.forEachIndexed { index, rect ->
            if (isSliderTrackShape(rect, screenWidth, screenHeight) &&
                cy >= rect.top - 2f && cy <= rect.bottom + 2f
            ) {
                shapes.add(index to rect)
            }
        }
        if (shapes.isEmpty()) return null
        val concentric = shapes.filter { (_, rect) ->
            val tolerance = maxOf(
                4f,
                minOf(rect.height * TRACK_CONCENTRIC_TOLERANCE_RATIO, nodeBounds.height * 0.5f)
            )
            abs(rect.centerY - cy) <= tolerance
        }
        if (concentric.isNotEmpty()) {
            return concentric.maxWithOrNull(
                compareBy({ it.second.width }, { -it.second.height }, { -it.first })
            )?.second
        }
        // 중심이 조금 어긋나도 포함하는 트랙이 있으면 그중 중심이 가장 가깝고 넓은 것
        return shapes.sortedWith(
            compareBy({ abs(it.second.centerY - cy) / it.second.height }, { -it.second.width })
        ).first().second
    }

    /**
     * 1.2.19: 밀기 세로 좌표 — 매칭된 글자 중심([anchorY])이 트랙 세로 범위(`top..bottom`, ±2px 여유) 안이면
     * **글자 중심**을, 아니면(또는 anchorY 가 없으면) `track.centerY` 를 씁니다.
     *
     * 아래쪽 여백·안내까지 포함한 트랙이라도 글자가 있는 높이에서 밀기 위한 기준입니다.
     */
    fun resolveTrackY(track: IntRect, anchorY: Float?): Float {
        if (anchorY != null && !anchorY.isNaN() &&
            anchorY >= track.top - ANCHOR_Y_EDGE_TOLERANCE_PX &&
            anchorY <= track.bottom + ANCHOR_Y_EDGE_TOLERANCE_PX
        ) {
            return anchorY
        }
        return track.centerY
    }

    /**
     * 1.2.18: 고른 트랙 위의 가로 밀기 경로.
     * 오른쪽: 트랙 왼쪽 +12% 폭 → 오른쪽 −10% 폭, 높이는 [resolveTrackY] (anchorY 우선, 없으면 `track.centerY`).
     * 왼쪽: 그 반대. 위/아래 방향은 트랙 경로를 쓰지 않습니다(null).
     *
     * @param anchorY 1.2.19: 매칭된 글자 영역의 세로 중심. 트랙 안(±2px)이면 이 높이로 밉니다.
     */
    fun trackPath(
        track: IntRect,
        direction: SwipeDirection,
        screenWidth: Float,
        screenHeight: Float,
        anchorY: Float? = null
    ): Pair<ScreenPoint, ScreenPoint>? {
        if (screenWidth <= 1f || screenHeight <= 1f || track.isEmpty) return null
        val maxX = screenWidth - 1f
        val maxY = screenHeight - 1f
        val y = resolveTrackY(track, anchorY).coerceIn(1f, maxY)
        val leftInset = track.width * TRACK_START_INSET_RATIO
        val rightInset = track.width * TRACK_END_INSET_RATIO
        return when (direction) {
            SwipeDirection.RIGHT -> {
                val fromX = (track.left + leftInset).coerceIn(1f, maxX)
                val toX = (track.right - rightInset).coerceIn(1f, maxX)
                if (toX <= fromX + 1f) null else ScreenPoint(fromX, y) to ScreenPoint(toX, y)
            }
            SwipeDirection.LEFT -> {
                val fromX = (track.right - rightInset).coerceIn(1f, maxX)
                val toX = (track.left + leftInset).coerceIn(1f, maxX)
                if (fromX <= toX + 1f) null else ScreenPoint(fromX, y) to ScreenPoint(toX, y)
            }
            SwipeDirection.UP, SwipeDirection.DOWN -> null
        }
    }

    /**
     * 1.2.18: 실기기 확인용 짧은 진단 한 줄 —
     * 매칭 글자(`nodeText`) · 글자 영역(`nodeBounds`) · 고른 트랙(`chosenTrackBounds`) · 실제 좌표 `(x,y) → (x,y)`.
     */
    fun swipeLogNote(
        matchedText: String,
        matchedBounds: IntRect,
        trackBounds: IntRect?,
        from: ScreenPoint,
        to: ScreenPoint
    ): String {
        val label = matchedText.trim().replace('\n', ' ').take(24).ifEmpty { "(빈 글자)" }
        val node = "[${matchedBounds.left},${matchedBounds.top},${matchedBounds.right},${matchedBounds.bottom}]"
        val track = trackBounds
            ?.let { "[${it.left},${it.top},${it.right},${it.bottom}]" }
            ?: "없음(글자중심)"
        return "'$label' $node · 트랙 $track · " +
            "(${from.x.roundToInt()},${from.y.roundToInt()})→(${to.x.roundToInt()},${to.y.roundToInt()})"
    }
}
