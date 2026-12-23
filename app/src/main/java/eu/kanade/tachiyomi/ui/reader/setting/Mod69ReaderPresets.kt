package eu.kanade.tachiyomi.ui.reader.setting

import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.core.common.preference.Preference

// KMK -->
/** 69 mod P8: named sets of reader settings. */
class Mod69ReaderPresets(private val preferences: ReaderPreferences) {

    private fun all(): JSONObject =
        runCatching { JSONObject(preferences.mod69Presets().get()) }.getOrDefault(JSONObject())

    fun names(): List<String> = all().keys().asSequence().toList().sortedBy { it.lowercase() }

    fun save(name: String) {
        val values = JSONObject()
        preferences.mod69PresetSettings().forEach { setting ->
            values.put(
                setting.key(),
                when (val value = setting.get()) {
                    is Set<*> -> JSONArray(value.toList())
                    is Enum<*> -> value.name
                    is Float -> value.toDouble()
                    else -> value
                },
            )
        }
        preferences.mod69Presets().set(all().put(name, values).toString())
    }

    fun delete(name: String) {
        preferences.mod69Presets().set(all().apply { remove(name) }.toString())
    }

    fun load(name: String) {
        val values = all().optJSONObject(name) ?: return
        preferences.mod69PresetSettings().forEach { setting ->
            if (values.has(setting.key())) runCatching { restore(setting, values) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun restore(setting: Preference<*>, values: JSONObject) {
        val key = setting.key()
        val old = setting.get()
        val new: Any? = when (old) {
            is Boolean -> values.getBoolean(key)
            is Int -> values.getInt(key)
            is Long -> values.getLong(key)
            is Float -> values.getDouble(key).toFloat()
            is String -> values.getString(key)
            is Set<*> -> values.getJSONArray(key).let { list -> (0 until list.length()).map(list::getString).toSet() }
            is Enum<*> -> old.declaringJavaClass.enumConstants?.firstOrNull { (it as Enum<*>).name == values.getString(key) }
            else -> null
        }
        if (new != null && new != old) (setting as Preference<Any>).set(new)
    }
}
// KMK <--
