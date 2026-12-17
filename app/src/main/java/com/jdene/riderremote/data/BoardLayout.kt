package com.jdene.riderremote.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 1.2.1: 보드 슬롯 모양.
 *
 * 1.2.0까지는 매크로 목록이 3열 그리드 카드였습니다. 1.2.1부터는 **슬롯 틀 하나**를 두고
 * 앱(그룹)마다 그 슬롯에 다른 매크로를 매핑합니다.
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
 * 좌표·크기는 **보드 폭 26칸 기준 정수**입니다(px 를 저장하지 않습니다).
 * 기기 폭이 달라도 같은 배치가 되도록 화면에서는 `기기 폭 / 26` 을 한 칸으로 환산합니다.
 */
data class BoardSlot(
    val slotId: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val shape: SlotShape = SlotShape.ROUNDED
) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h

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
                shape = SlotShape.fromStorage(json.optString("shape"))
            )
        }
    }
}

/**
 * 1.2.1: 보드 레이아웃(`board_layout_v2`).
 *
 * - `slots`: 버튼 자리(위치·크기·모양) 목록 — 모든 앱이 같은 틀을 씁니다.
 * - `mapping`: `그룹 id → (슬롯 id → 매크로 id)` — 앱 칩마다 슬롯에 다른 매크로를 붙입니다.
 *
 * 매크로 자체(`MacroBinding`)와 그룹(`MacroGroup`)은 기존 저장소를 그대로 쓰고,
 * 이 객체는 "어느 자리에 무엇을 보여 줄지"만 담습니다.
 */
data class BoardLayout(
    val version: Int = VERSION,
    val slots: List<BoardSlot> = emptyList(),
    val mapping: Map<String, Map<String, String>> = emptyMap()
) {

    fun slot(slotId: String?): BoardSlot? {
        val id = slotId ?: return null
        return slots.firstOrNull { it.slotId == id }
    }

    fun macroIdFor(groupId: String, slotId: String): String? = mapping[groupId]?.get(slotId)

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

    /** `macroId` 가 null 이면 그 앱에서 이 슬롯을 비웁니다(공통 매핑으로 넘어감). */
    fun withMapping(groupId: String, slotId: String, macroId: String?): BoardLayout {
        val perSlot = mapping[groupId].orEmpty().toMutableMap()
        if (macroId.isNullOrBlank()) {
            perSlot.remove(slotId)
        } else {
            perSlot[slotId] = macroId
        }
        val nextMapping = mapping.toMutableMap()
        if (perSlot.isEmpty()) nextMapping.remove(groupId) else nextMapping[groupId] = perSlot
        return copy(mapping = nextMapping)
    }

    /** 그룹(앱 칩)을 지울 때 그 그룹의 매핑도 같이 버립니다. */
    fun withoutGroup(groupId: String): BoardLayout =
        copy(mapping = mapping.filterKeys { it != groupId })

    /** 매크로를 지울 때 어떤 앱의 어떤 슬롯에서도 다시 나오지 않게 합니다. */
    fun withoutMacro(macroId: String): BoardLayout {
        val nextMapping = mapping.mapValues { (_, perSlot) ->
            perSlot.filterValues { it != macroId }
        }.filterValues { it.isNotEmpty() }
        return copy(mapping = nextMapping)
    }

    /** 매크로 id 집합에 없는 매핑을 버립니다(복원·삭제 뒤 정리). */
    fun retainingMacros(validIds: Set<String>): BoardLayout {
        val nextMapping = mapping.mapValues { (_, perSlot) ->
            perSlot.filterValues { it in validIds }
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
            val h = slot.h.coerceAtLeast(MIN_CELLS)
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

    /** 새 슬롯을 놓을 빈자리(26칸 기준). 자리가 모자라면 맨 아래 줄을 씁니다. */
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
            perSlot.forEach { (slotId, macroId) -> perSlotObject.put(slotId, macroId) }
            mappingObject.put(groupId, perSlotObject)
        }
        put("mapping", mappingObject)
    }

    companion object {
        /** 보드 가로 칸 수 (모든 기기 공통) */
        const val COLUMNS = 26

        /** 슬롯 최소 크기(칸). 360dp 기기에서 약 68dp 입니다. */
        const val MIN_CELLS = 5

        /** 기본 타일 크기(칸) — 1.2.0 카드 3열과 같은 느낌 */
        const val DEFAULT_TILE = 8

        /** 타일 사이 간격(칸) */
        const val GAP = 1

        const val VERSION = 2

        fun empty(): BoardLayout = BoardLayout()

        fun fromJson(raw: String?): BoardLayout? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            return runCatching {
                val root = JSONObject(text)
                val slotArray = root.optJSONArray("slots") ?: JSONArray()
                val slots = (0 until slotArray.length()).mapNotNull { index ->
                    slotArray.optJSONObject(index)?.let { BoardSlot.fromJson(it) }
                }.distinctBy { it.slotId }

                val mapping = LinkedHashMap<String, Map<String, String>>()
                val mappingObject = root.optJSONObject("mapping")
                if (mappingObject != null) {
                    mappingObject.keys().forEach { groupId ->
                        val perSlotObject = mappingObject.optJSONObject(groupId) ?: return@forEach
                        val perSlot = LinkedHashMap<String, String>()
                        perSlotObject.keys().forEach { slotId ->
                            val macroId = perSlotObject.optString(slotId).trim()
                            if (macroId.isNotEmpty() && macroId != "null") perSlot[slotId] = macroId
                        }
                        if (perSlot.isNotEmpty()) mapping[groupId] = perSlot
                    }
                }
                BoardLayout(version = VERSION, slots = slots, mapping = mapping).sanitized()
            }.getOrNull()
        }

        /**
         * 1.2.0 → 1.2.1 최초 변환.
         *
         * 1.2.0의 3열 카드 배치를 26칸 기준(타일 8칸 + 간격 1칸)으로 옮겨 슬롯을 만들고,
         * 그룹마다 순서대로 매크로를 붙입니다. 매크로가 하나도 없어도 빈 슬롯 6개(2줄)는
         * 만들어 두어, 첫 화면에서 바로 자리를 눌러 매크로를 지정할 수 있게 합니다.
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
            val tileCount = maxOf(needed, 6)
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

            val mapping = LinkedHashMap<String, Map<String, String>>()
            byGroup.forEach { (groupId, list) ->
                if (list.isEmpty()) return@forEach
                val perSlot = LinkedHashMap<String, String>()
                list.forEachIndexed { index, binding ->
                    val slot = slots.getOrNull(index) ?: return@forEachIndexed
                    perSlot[slot.slotId] = binding.id
                }
                if (perSlot.isNotEmpty()) mapping[groupId] = perSlot
            }

            return BoardLayout(version = VERSION, slots = slots, mapping = mapping).sanitized()
        }
    }
}
