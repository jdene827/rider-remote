package com.jdene.riderremote.data

import android.content.Context
import org.json.JSONArray

/**
 * 매크로 설정 저장소. SharedPreferences 에 JSON 문자열로 보관합니다.
 * (서버·DB 없이 폰 안에서만 도는 개인용 앱이라 이 정도면 충분합니다.)
 */
class MacroStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 리모콘 키 감지 전체 켜기/끄기 */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /** 사용자가 고른 리모콘 이름 (비어 있으면 외부 기기 전체를 받습니다) */
    var remoteDeviceName: String
        get() = prefs.getString(KEY_REMOTE_NAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_REMOTE_NAME, value).apply()

    /** 조준점으로 마지막에 찍은 시작 좌표 */
    var draftStart: ScreenPoint?
        get() = readPoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y)
        set(value) = writePoint(KEY_DRAFT_START_X, KEY_DRAFT_START_Y, value)

    /** 조준점으로 마지막에 찍은 도착 좌표 (스와이프용) */
    var draftEnd: ScreenPoint?
        get() = readPoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y)
        set(value) = writePoint(KEY_DRAFT_END_X, KEY_DRAFT_END_Y, value)

    fun bindings(): List<MacroBinding> {
        val raw = prefs.getString(KEY_BINDINGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { MacroBinding.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBindings(list: List<MacroBinding>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_BINDINGS, array.toString()).apply()
    }

    fun upsert(binding: MacroBinding) {
        val list = bindings().toMutableList()
        val index = list.indexOfFirst { it.id == binding.id }
        if (index >= 0) list[index] = binding else list.add(binding)
        saveBindings(list)
    }

    fun remove(id: String) {
        saveBindings(bindings().filterNot { it.id == id })
    }

    /**
     * 해당 키코드로 지금 화면 앞의 앱(또는 모든 앱)에서 실행될 매크로가 있는지 확인합니다.
     * 없으면 리모콘 키를 소비하지 않고 그대로 통과시킵니다.
     */
    fun hasBindingFor(keyCode: Int, foregroundPackage: String?): Boolean =
        bindings().any {
            it.enabled &&
                it.button.keyCode == keyCode &&
                (it.targetPackage == null || it.targetPackage == foregroundPackage)
        }

    /**
     * 지금 눌린 키코드·누른 방식·화면 앞의 앱에 맞는 매크로를 찾습니다.
     * 앱을 지정한 매크로가 있으면 그쪽을 먼저 쓰고, 없으면 "모든 앱" 매크로를 씁니다.
     */
    fun find(keyCode: Int, pressType: PressType, foregroundPackage: String?): MacroBinding? {
        val candidates = bindings().filter {
            it.enabled && it.button.keyCode == keyCode && it.pressType == pressType
        }
        return candidates.firstOrNull { it.targetPackage != null && it.targetPackage == foregroundPackage }
            ?: candidates.firstOrNull { it.targetPackage == null }
    }

    private fun readPoint(xKey: String, yKey: String): ScreenPoint? {
        if (!prefs.contains(xKey) || !prefs.contains(yKey)) return null
        return ScreenPoint(prefs.getFloat(xKey, 0f), prefs.getFloat(yKey, 0f))
    }

    private fun writePoint(xKey: String, yKey: String, point: ScreenPoint?) {
        val editor = prefs.edit()
        if (point == null) {
            editor.remove(xKey).remove(yKey)
        } else {
            editor.putFloat(xKey, point.x).putFloat(yKey, point.y)
        }
        editor.apply()
    }

    private companion object {
        const val PREFS_NAME = "rider_remote"
        const val KEY_ENABLED = "enabled"
        const val KEY_REMOTE_NAME = "remote_device_name"
        const val KEY_BINDINGS = "bindings"
        const val KEY_DRAFT_START_X = "draft_start_x"
        const val KEY_DRAFT_START_Y = "draft_start_y"
        const val KEY_DRAFT_END_X = "draft_end_x"
        const val KEY_DRAFT_END_Y = "draft_end_y"
    }
}
