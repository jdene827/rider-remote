package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 1.2.1: 보드 슬롯 모양.
 *
 * 1.2.0까지는 매크로 목록이 3열 그리드 카드였습니다. 1.2.1부터는 **슬롯 틀 하나**를 두고
 * 앱(그룹)마다 그 슬롯에 다른 매크로를 매핑합니다.
 *
 * 1.2.2: 슬롯 하나가 **물리 버튼 하나**를 뜻하게 되었습니다. 한 슬롯에 그 버튼의
 * 한 번/두 번/세 번/길게 동작(매크로)이 함께 들어갑니다([BoardLayout.mapping] 참고).
 *
 * 1.2.3: 슬롯이 **담당 리모콘 키([keyCode])를 직접 들고** 있습니다. 키를 먼저 정하고 그 키의
 * 동작을 채우는 순서가 되어, 매크로마다 키를 다시 고르거나 잘못 바꿀 수 없습니다.
 *
 * 1.2.4: 가로 격자를 **24칸**으로 늘렸습니다([COLUMNS]). 3열(각 8칸)·2열(각 12칸)·4열(각 6칸)이
 * 모두 칸에 딱 떨어집니다. 기본 슬롯은 8×8칸, 최소 4×4칸입니다.
 */
enum class SlotShape {
    /** 둥근 사각형 (기본) */
    ROUNDED,

    /** 원형 */
    CIRCLE,

    /** 알약(양 끝이 둥근 긴 사각형) */
    PILL;

    val storageName: String
        get() = name

    companion object {
        fun fromStorage(raw: String?): SlotShape =
            entries.firstOrNull { it.name == raw } ?: ROUNDED
    }
}

/**
 * 보드 위 버튼 하나의 자리.
 *
 * 좌표·크기는 **보드 폭 [BoardLayout.COLUMNS]칸 기준 정수**입니다(px 를 저장하지 않습니다).
 * 기기 폭이 달라도 같은 배치가 되도록 화면에서는 `기기 폭 / BoardLayout.COLUMNS` 을 한 칸으로 환산합니다.
 */
data class BoardSlot(
    val slotId: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val shape: SlotShape = SlotShape.ROUNDED,
    /** 1.2.3: 이 슬롯이 담당하는 리모콘 물리 키. null 이면 아직 키를 정하지 않은 빈 슬롯입니다. */
    val keyCode: Int? = null,
    /** 1.2.3: 사용자가 붙인 키 이름(프리셋 키는 비어 있어도 됩니다). */
    val keyLabel: String? = null
) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h

    /** 이 슬롯에 리모콘 키가 정해져 있는지 */
    val hasKey: Boolean get() = keyCode != null

    /** 두 슬롯이 같은 칸을 차지하는지 (맞닿은 것은 겹침이 아님) */
    fun overlaps(other: BoardSlot): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom

    fun toJson(): JSONObject = JSONObject().apply {
        put("slotId", slotId)
        put("x", x)
        put("y", y)
        put("w", w)
        put("h", h)
        put("shape", shape.storageName)
        put("keyCode", keyCode ?: JSONObject.NULL)
        put("keyLabel", keyLabel ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(json: JSONObject): BoardSlot? {
            val id = json.optString("slotId").trim().takeIf { it.isNotEmpty() && it != "null" }
                ?: return null
            return BoardSlot(
                slotId = id,
                x = json.optInt("x", 0),
                y = json.optInt("y", 0),
                w = json.optInt("w", BoardLayout.DEFAULT_TILE),
                h = json.optInt("h", BoardLayout.DEFAULT_TILE),
                shape = SlotShape.fromStorage(json.optString("shape")),
                keyCode = json.optInt("keyCode", 0).takeIf { it > 0 },
                keyLabel = json.optString("keyLabel")
                    .takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }
}

/**
 * 1.2.1: 보드 레이아웃(`board_layout_v2`).
 *
 * - `slots`: 버튼 자리(위치·크기·모양) 목록 — 모든 앱이 같은 틀을 씁니다.
 * - `mapping`: `그룹 id → (슬롯 id → 매크로 id 목록)` — 앱 칩마다 슬롯에 다른 매크로를 붙입니다.
 *
 * 1.2.2: 매크로 id 목록은 **그 슬롯(물리 버튼 하나)의 동작들**입니다. 누름 방식(한 번·두 번·세 번·길게)이
 * 다른 매크로들이 같은 슬롯에 함께 들어가고, 예전에 저장된 한 개짜리 매핑(문자열)도 그대로 읽습니다.
 *
 * 매크로 자체(`MacroBinding`)와 그룹(`MacroGroup`)은 기존 저장소를 그대로 쓰고,
 * 이 객체는 "어느 자리에 무엇을 보여 줄지"만 담습니다. 매크로 하나 = 누름 방식 하나이므로
 * `MacroStore`·`RiderAccessibilityService` 쪽 구조는 1.2.1과 같습니다.
 */
data class BoardLayout(
    val version: Int = VERSION,
    val slots: List<BoardSlot> = emptyList(),
    val mapping: Map<String, Map<String, List<String>>> = emptyMap()
) {

    fun slot(slotId: String?): BoardSlot? {
        val id = slotId ?: return null
        return slots.firstOrNull { it.slotId == id }
    }

    /** 그 앱에서 이 슬롯(버튼)에 붙은 매크로 id 목록. 없으면 빈 목록. */
    fun macroIdsFor(groupId: String, slotId: String): List<String> =
        mapping[groupId]?.get(slotId).orEmpty()

    /** 1.2.3: 그 슬롯에 **모든 앱에서** 붙어 있는 매크로 id (키를 바꿀 때 함께 동기화할 대상). */
    fun macroIdsForSlot(slotId: String): Set<String> =
        mapping.values.flatMap { it[slotId].orEmpty() }.toSet()

    /** 1.2.3: 이 키를 이미 쓰고 있는 **다른** 슬롯. 없으면 null. */
    fun slotUsingKey(keyCode: Int, exceptSlotId: String? = null): BoardSlot? =
        slots.firstOrNull { it.slotId != exceptSlotId && it.keyCode == keyCode }

    /**
     * 1.2.3: 슬롯에 리모콘 키를 붙입니다.
     *
     * 같은 키를 들고 있던 다른 슬롯은 키만 떼어 둡니다(한 보드에 같은 키가 두 번 등록되지 않게).
     */
    fun withSlotKey(slotId: String, keyCode: Int, keyLabel: String?): BoardLayout {
        val cleanedLabel = keyLabel?.trim()?.takeIf { it.isNotEmpty() }
        val nextSlots = slots.map { slot ->
            when {
                slot.slotId == slotId -> slot.copy(keyCode = keyCode, keyLabel = cleanedLabel)
                slot.keyCode == keyCode -> slot.copy(keyCode = null, keyLabel = null)
                else -> slot
            }
        }
        return copy(slots = nextSlots)
    }

    fun withSlot(slot: BoardSlot): BoardLayout {
        val index = slots.indexOfFirst { it.slotId == slot.slotId }
        val nextSlots = if (index >= 0) {
            slots.toMutableList().also { it[index] = slot }
        } else {
            slots + slot
        }
        return copy(slots = nextSlots)
    }

    /** 슬롯 하나를 없앱니다. 그 슬롯을 가리키던 모든 앱의 매핑도 함께 정리합니다. */
    fun withoutSlot(slotId: String): BoardLayout {
        val nextMapping = mapping.mapValues { (_, perSlot) -> perSlot - slotId }
            .filterValues { it.isNotEmpty() }
        return copy(slots = slots.filterNot { it.slotId == slotId }, mapping = nextMapping)
    }

    /** `macroIds` 가 비면 그 앱에서 이 슬롯을 비웁니다(공통 매핑으로 넘어감). */
    fun withMapping(groupId: String, slotId: String, macroIds: List<String>): BoardLayout {
        val perSlot = mapping[groupId].orEmpty().toMutableMap()
        val cleaned = macroIds.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) {
            perSlot.remove(slotId)
        } else {
            perSlot[slotId] = cleaned
        }
        val nextMapping = mapping.toMutableMap()
        if (perSlot.isEmpty()) nextMapping.remove(groupId) else nextMapping[groupId] = perSlot
        return copy(mapping = nextMapping)
    }

    /** 그 슬롯(버튼)에 동작 하나를 더합니다. 같은 매크로가 이미 있으면 그대로 둡니다. */
    fun withMacro(groupId: String, slotId: String, macroId: String): BoardLayout {
        val current = macroIdsFor(groupId, slotId)
        if (macroId in current) return this
        return withMapping(groupId, slotId, current + macroId)
    }

    /** 그 슬롯에서 동작 하나만 뺍니다(매크로 자체는 남습니다). */
    fun withoutMacroAt(groupId: String, slotId: String, macroId: String): BoardLayout {
        val current = macroIdsFor(groupId, slotId)
        if (macroId !in current) return this
        return withMapping(groupId, slotId, current - macroId)
    }

    /** 그룹(앱 칩)을 지울 때 그 그룹의 매핑도 같이 버립니다. */
    fun withoutGroup(groupId: String): BoardLayout =
        copy(mapping = mapping.filterKeys { it != groupId })

    /** 매크로를 지울 때 어떤 앱의 어떤 슬롯에서도 다시 나오지 않게 합니다. */
    fun withoutMacro(macroId: String): BoardLayout {
        val nextMapping = mapping.mapValues { (_, perSlot) ->
            perSlot.mapValues { (_, ids) -> ids.filterNot { it == macroId } }
                .filterValues { it.isNotEmpty() }
        }.filterValues { it.isNotEmpty() }
        return copy(mapping = nextMapping)
    }

    /** 매크로 id 집합에 없는 매핑을 버립니다(복원·삭제 뒤 정리). */
    fun retainingMacros(validIds: Set<String>): BoardLayout {
        val nextMapping = mapping.mapValues { (_, perSlot) ->
            perSlot.mapValues { (_, ids) -> ids.filter { it in validIds } }
                .filterValues { it.isNotEmpty() }
        }.filterValues { it.isNotEmpty() }
        return copy(mapping = nextMapping)
    }

    /**
     * 저장된 값이 깨졌거나 기기 밖에서 만든 파일을 읽었을 때도 화면이 무너지지 않도록
     * 좌표·크기를 보정하고, 겹치는 슬롯은 아래로 밀어 자리를 만듭니다.
     */
    fun sanitized(): BoardLayout {
        val clamped = slots.map { slot ->
            val w = slot.w.coerceIn(MIN_CELLS, COLUMNS)
            val h = slot.h.coerceIn(MIN_CELLS, MAX_SLOT_CELLS)
            val x = slot.x.coerceIn(0, COLUMNS - w)
            val y = slot.y.coerceAtLeast(0)
            slot.copy(x = x, y = y, w = w, h = h)
        }
        val placed = ArrayList<BoardSlot>(clamped.size)
        clamped.forEach { slot ->
            var candidate = slot
            var guard = 0
            while (placed.any { it.overlaps(candidate) } && guard < 400) {
                candidate = candidate.copy(y = candidate.y + 1)
                guard++
            }
            placed.add(candidate)
        }
        return copy(slots = placed)
    }

    /**
     * 1.2.2: `정렬` — 슬롯을 읽는 순서(위→아래, 왼→오른)대로 3열에 겹침 없이 다시 놓습니다.
     *
     * 가로는 3열(8칸 + 간격 1칸 = 26칸)로 맞추고, 세로는 슬롯마다 정해 둔 높이를 그대로 살립니다.
     * 줄 높이는 그 줄에서 가장 큰 슬롯에 맞춰, 크기가 섞여 있어도 절대 겹치지 않습니다.
     */
    fun autoArranged(): BoardLayout {
        if (slots.isEmpty()) return this
        val ordered = slots.sortedWith(compareBy({ it.y }, { it.x }))
        val tileW = (COLUMNS - (COLUMNS_PER_ROW - 1) * GAP) / COLUMNS_PER_ROW
        val positioned = ArrayList<BoardSlot>(ordered.size)
        var rowTop = 0
        var rowHeight = 0
        ordered.forEachIndexed { index, slot ->
            val col = index % COLUMNS_PER_ROW
            if (col == 0 && index > 0) {
                rowTop += rowHeight + ROW_GAP
                rowHeight = 0
            }
            val h = slot.h.coerceIn(MIN_CELLS, MAX_SLOT_CELLS)
            positioned.add(
                slot.copy(x = col * (tileW + GAP), y = rowTop, w = tileW, h = h)
            )
            rowHeight = maxOf(rowHeight, h)
        }
        return copy(slots = positioned)
    }

    /**
     * 1.2.3: 26칸·12칸 시절 보드를 지금 격자([COLUMNS])로 비례 변환합니다.
     *
     * 칸 수가 바뀌었기 때문에 좌표·크기를 그 비율로 줄이고, 반올림으로
     * 잠기거나 겹치는 슬롯은 [sanitized] 가 아래로 밀어 자리를 비켜 줍니다.
     * (사용자가 잡아 둔 대략적인 배치는 그대로 살립니다.)
     */
    fun rescaledFrom(legacyColumns: Int): BoardLayout {
        if (legacyColumns <= 0 || legacyColumns == COLUMNS || slots.isEmpty()) return this
        val factor = COLUMNS.toFloat() / legacyColumns
        val scaled = slots.map { slot ->
            val w = maxOf(MIN_CELLS, (slot.w * factor).roundToInt()).coerceAtMost(COLUMNS)
            val h = maxOf(MIN_CELLS, (slot.h * factor).roundToInt()).coerceAtMost(MAX_SLOT_CELLS)
            val x = (slot.x * factor).roundToInt().coerceIn(0, COLUMNS - w)
            val y = (slot.y * factor).roundToInt().coerceAtLeast(0)
            slot.copy(x = x, y = y, w = w, h = h)
        }
        return copy(slots = scaled).sanitized()
    }

    /**
     * 1.2.3: 슬롯 키 승격·중복 정리 (1.2.2 보드 마이그레이션).
     *
     * 슬롯에 키가 없으면 그 슬롯에 매린 매크로의 키코드를 슬롯 키로 올립니다.
     * 같은 키가 여러 슬롯에 나오면 읽는 순서상 첫 슬롯만 키를 가지고, 나머지 슬롯의 동작은
     * 그 첫 슬롯으로 합칩니다(동작을 잃지 않게).
     */
    fun promoteKeys(bindings: List<MacroBinding>): BoardLayout {
        if (slots.isEmpty()) return this
        val byId = bindings.associateBy { it.id }
        val keyOfSlot = HashMap<String, Int>()
        val labelOfSlot = HashMap<String, String?>()
        val winnerFor = HashMap<Int, String>()
        val remap = HashMap<String, String>()

        val ordered = slots.sortedWith(compareBy({ it.y }, { it.x }))
        for (slot in ordered) {
            val fromMacro = macroIdsForSlot(slot.slotId)
                .firstNotNullOfOrNull { id -> byId[id]?.button?.keyCode }
            val code = slot.keyCode ?: fromMacro ?: continue
            val label = slot.keyLabel
                ?: macroIdsForSlot(slot.slotId).firstNotNullOfOrNull { id -> byId[id]?.button?.label }
            val winner = winnerFor[code]
            if (winner == null) {
                winnerFor[code] = slot.slotId
                keyOfSlot[slot.slotId] = code
                labelOfSlot[slot.slotId] = label
            } else {
                remap[slot.slotId] = winner
            }
        }

        val nextSlots = slots.map { slot ->
            val code = keyOfSlot[slot.slotId]
            if (code == null) slot.copy(keyCode = null, keyLabel = null)
            else slot.copy(keyCode = code, keyLabel = labelOfSlot[slot.slotId])
        }

        val nextMapping = if (remap.isEmpty()) {
            mapping
        } else {
            mapping.mapValues { (_, perSlot) ->
                val merged = LinkedHashMap<String, MutableList<String>>()
                perSlot.forEach { (slotId, ids) ->
                    val target = remap[slotId] ?: slotId
                    val list = merged.getOrPut(target) { mutableListOf() }
                    ids.forEach { id -> if (id !in list) list.add(id) }
                }
                merged.mapValues { (_, ids) -> ids.toList() }
            }.filterValues { it.isNotEmpty() }
        }

        return if (nextSlots == slots && nextMapping == mapping) {
            this
        } else {
            copy(slots = nextSlots, mapping = nextMapping)
        }
    }

    /**
     * 1.2.2: **버튼 하나 = 슬롯 하나**로 합칩니다.
     *
     * 1.2.1까지는 같은 물리 버튼(예: 다음)의 한 번/두 번/세 번 동작이 서로 다른 슬롯에 흩어져
     * 있었습니다. 같은 키코드를 가진 매크로들이 읽는 순서상 처음 나오는 슬롯 하나로 모이도록
     * 매핑을 다시 만들고, 그 결과 아무 동작도 남지 않은 슬롯은 없앱니다.
     *
     * 원래 비어 있던 슬롯(사용자가 자리를 잡아 둔 빈 칸)은 그대로 남깁니다.
     */
    fun consolidated(bindings: List<MacroBinding>): BoardLayout {
        if (mapping.isEmpty()) return this
        val byId = bindings.associateBy { it.id }
        val orderedSlots = slots.sortedWith(compareBy({ it.y }, { it.x }))

        // 키코드별 대표 슬롯 — 읽는 순서상 그 버튼이 처음 나오는 슬롯
        val targetFor = HashMap<Int, String>()
        for (slot in orderedSlots) {
            for (perSlot in mapping.values) {
                for (id in perSlot[slot.slotId].orEmpty()) {
                    val keyCode = byId[id]?.button?.keyCode ?: continue
                    if (keyCode !in targetFor) targetFor[keyCode] = slot.slotId
                }
            }
        }

        val nextMapping = LinkedHashMap<String, MutableMap<String, MutableList<String>>>()
        mapping.forEach { (groupId, perSlot) ->
            perSlot.forEach { (slotId, ids) ->
                ids.forEach { id ->
                    val target = byId[id]?.button?.keyCode?.let { targetFor[it] } ?: slotId
                    val perTarget = nextMapping.getOrPut(groupId) { LinkedHashMap() }
                    val list = perTarget.getOrPut(target) { mutableListOf() }
                    if (id !in list) list.add(id)
                }
            }
        }

        val previouslyUsed = mapping.values.flatMap { it.keys }.toSet()
        val stillUsed = nextMapping.values.flatMap { it.keys }.toSet()
        // 다른 슬롯으로 합쳐져 비게 된 슬롯만 지웁니다(원래 빈 슬롯은 유지).
        // 1.2.3: 합쳐진 슬롯에는 그 버튼의 키코드를 슬롯 키로 적어 둡니다.
        val keyOfTarget = HashMap<String, Int>()
        targetFor.forEach { (code, slotId) -> keyOfTarget[slotId] = code }
        val nextSlots = slots
            .filterNot { it.slotId in previouslyUsed && it.slotId !in stillUsed }
            .map { slot ->
                val code = keyOfTarget[slot.slotId] ?: return@map slot
                val label = slot.keyLabel
                    ?: nextMapping.values.firstNotNullOfOrNull { perSlot ->
                        perSlot[slot.slotId].orEmpty().firstNotNullOfOrNull { byId[it]?.button?.label }
                    }
                slot.copy(keyCode = code, keyLabel = label)
            }
        val cleanedMapping = nextMapping
            .mapValues { (_, perSlot) -> perSlot.mapValues { (_, ids) -> ids.toList() } }
            .filterValues { it.isNotEmpty() }
        return copy(slots = nextSlots, mapping = cleanedMapping)
    }

    /** 새 슬롯을 놓을 빈자리(지금 격자 기준). 자리가 모자라면 맨 아래 줄을 씁니다. */
    fun freePosition(w: Int = DEFAULT_TILE, h: Int = DEFAULT_TILE): Pair<Int, Int> {
        val width = w.coerceIn(MIN_CELLS, COLUMNS)
        val height = h.coerceAtLeast(MIN_CELLS)
        var y = 0
        while (y < 400) {
            var x = 0
            while (x + width <= COLUMNS) {
                val probe = BoardSlot("probe", x, y, width, height)
                if (slots.none { it.overlaps(probe) }) return x to y
                x++
            }
            y++
        }
        val bottom = slots.maxOfOrNull { it.bottom } ?: 0
        return 0 to bottom
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", VERSION)
        val slotArray = JSONArray()
        slots.forEach { slotArray.put(it.toJson()) }
        put("slots", slotArray)
        val mappingObject = JSONObject()
        mapping.forEach { (groupId, perSlot) ->
            val perSlotObject = JSONObject()
            perSlot.forEach { (slotId, macroIds) ->
                perSlotObject.put(slotId, JSONArray(macroIds))
            }
            mappingObject.put(groupId, perSlotObject)
        }
        put("mapping", mappingObject)
    }

    companion object {
        /** 보드 가로 칸 수 (모든 기기 공통) — 1.2.4부터 24칸. 눈에 보이는 격자선과 스냅 단위가 같습니다. */
        const val COLUMNS = 24

        /** 1.2.3까지 쓰던 가로 칸 수 — 저장된 옛 보드를 비례 변환할 때 씁니다. */
        const val LEGACY_COLUMNS_12 = 12

        /** 1.2.2까지 쓰던 가로 칸 수(26칸) */
        const val LEGACY_COLUMNS_26 = 26

        /** `재정렬`이 한 줄에 놓는 슬롯 수 */
        const val COLUMNS_PER_ROW = 3

        /** 슬롯 최소 크기(칸). 24칸 격자에서 화면 폭의 1/6(4칸)입니다. */
        const val MIN_CELLS = 4

        /** 슬롯 높이 상한(칸) — 저장 값이 깨져도 한 슬롯이 화면을 다 먹지 않게 */
        const val MAX_SLOT_CELLS = 24

        /** 기본 타일 크기(칸) — 3열이면 한 슬롯이 정확히 8칸 폭입니다. */
        const val DEFAULT_TILE = 8

        /** 1.2.10: 새 보드에 처음 만들어 두는 빈 슬롯 수 (= 광고 없이 쓰는 무료 버튼 수) */
        const val DEFAULT_BOARD_SLOTS = RewardStore.FREE_SLOT_LIMIT

        /** 타일 사이 가로 간격(칸) — 3열이 칸에 딱 맞도록 0 */
        const val GAP = 0

        /** `재정렬`에서 줄 사이를 띄우는 칸 */
        const val ROW_GAP = 2

        /**
         * 5 = 1.2.4(24칸 격자)
         * 4 = 1.2.3(12칸 격자) — 읽을 때 [LEGACY_COLUMNS_12] 기준으로 비례 변환합니다.
         * 3 이하 = 1.2.2까지(26칸 격자) — 읽을 때 [LEGACY_COLUMNS_26] 기준으로 비례 변환합니다.
         */
        const val VERSION = 5

        fun empty(): BoardLayout = BoardLayout()

        /** 저장된 보드가 몇 칸 격자로 그려졌는지. */
        fun columnsOf(storedVersion: Int): Int = when {
            storedVersion >= VERSION -> COLUMNS
            storedVersion == 4 -> LEGACY_COLUMNS_12
            else -> LEGACY_COLUMNS_26
        }

        fun fromJson(raw: String?): BoardLayout? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            return runCatching {
                val root = JSONObject(text)
                val storedVersion = root.optInt("version", VERSION)
                val slotArray = root.optJSONArray("slots") ?: JSONArray()
                val slots = (0 until slotArray.length()).mapNotNull { index ->
                    slotArray.optJSONObject(index)?.let { BoardSlot.fromJson(it) }
                }.distinctBy { it.slotId }

                val mapping = LinkedHashMap<String, Map<String, List<String>>>()
                val mappingObject = root.optJSONObject("mapping")
                if (mappingObject != null) {
                    mappingObject.keys().forEach { groupId ->
                        val perSlotObject = mappingObject.optJSONObject(groupId) ?: return@forEach
                        val perSlot = LinkedHashMap<String, List<String>>()
                        perSlotObject.keys().forEach { slotId ->
                            val ids = readMacroIds(perSlotObject, slotId)
                            if (ids.isNotEmpty()) perSlot[slotId] = ids
                        }
                        if (perSlot.isNotEmpty()) mapping[groupId] = perSlot
                    }
                }
                BoardLayout(version = VERSION, slots = slots, mapping = mapping)
                    .sanitized()
                    // 1.2.4: 옛 격자(26칸 · 12칸) 좌표를 지금 24칸 격자로 비례 변환합니다.
                    .let { layout ->
                        val source = columnsOf(storedVersion)
                        if (source == COLUMNS) layout else layout.rescaledFrom(source)
                    }
            }.getOrNull()
        }

        /**
         * 1.2.2: 한 슬롯의 매크로 id 를 읽습니다.
         *
         * 1.2.1까지는 `"슬롯 id": "매크로 id"` 한 개짜리 문자열이었고, 1.2.2부터는
         * `"슬롯 id": ["매크로 id", …]` 배열입니다. 둘 다 읽습니다.
         */
        private fun readMacroIds(perSlotObject: JSONObject, slotId: String): List<String> {
            val array = perSlotObject.optJSONArray(slotId)
            if (array != null) {
                return (0 until array.length()).mapNotNull { index ->
                    array.optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }
                }.distinct()
            }
            val single = perSlotObject.optString(slotId).trim()
            return if (single.isNotEmpty() && single != "null") listOf(single) else emptyList()
        }

        /**
         * 1.2.0 → 1.2.1 최초 변환.
         *
         * 1.2.0의 3열 카드 배치를 지금 격자 기준(타일 8칸 + 간격 0칸)으로 옮겨 슬롯을 만들고,
         * 그룹마다 순서대로 매크로를 붙입니다. 매크로가 하나도 없어도 빈 슬롯
         * [DEFAULT_BOARD_SLOTS]개는 만들어 두어, 첫 화면에서 바로 자리를 눌러 매크로를
         * 지정할 수 있게 합니다.
         *
         * 1.2.10: 보상형 광고 없이 쓸 수 있는 버튼이 5개라, 새 보드의 기본 빈 슬롯을
         * 6개에서 5개로 줄였습니다. (이미 보드가 있는 기존 설치는 그대로 유지됩니다.)
         *
         * 1.2.2: 만든 뒤 [consolidated] 로 같은 버튼의 동작들을 한 슬롯에 모읍니다.
         */
        fun fromLegacy(bindings: List<MacroBinding>, groups: List<MacroGroup>): BoardLayout {
            val knownGroupIds = groups.map { it.id }.toSet().ifEmpty { setOf(MacroGroup.DEFAULT_ID) }
            val byGroup = LinkedHashMap<String, MutableList<MacroBinding>>()
            knownGroupIds.forEach { byGroup[it] = mutableListOf() }
            bindings.forEach { binding ->
                val groupId = if (binding.groupId in knownGroupIds) binding.groupId else MacroGroup.DEFAULT_ID
                byGroup.getOrPut(groupId) { mutableListOf() }.add(binding)
            }

            val needed = byGroup.values.maxOfOrNull { it.size } ?: 0
            val tileCount = maxOf(needed, DEFAULT_BOARD_SLOTS)
            val step = DEFAULT_TILE + GAP
            val slots = (0 until tileCount).map { index ->
                val col = index % 3
                val row = index / 3
                BoardSlot(
                    slotId = UUID.randomUUID().toString(),
                    x = col * step,
                    y = row * step,
                    w = DEFAULT_TILE,
                    h = DEFAULT_TILE,
                    shape = SlotShape.ROUNDED
                )
            }

            val mapping = LinkedHashMap<String, Map<String, List<String>>>()
            byGroup.forEach { (groupId, list) ->
                if (list.isEmpty()) return@forEach
                val perSlot = LinkedHashMap<String, List<String>>()
                list.forEachIndexed { index, binding ->
                    val slot = slots.getOrNull(index) ?: return@forEachIndexed
                    perSlot[slot.slotId] = listOf(binding.id)
                }
                if (perSlot.isNotEmpty()) mapping[groupId] = perSlot
            }

            return BoardLayout(version = VERSION, slots = slots, mapping = mapping)
                .sanitized()
                .consolidated(bindings)
        }
    }
}
