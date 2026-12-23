package eu.kanade.tachiyomi.ui.reader.touch

import android.view.KeyEvent
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences

// KMK -->
/** 69 mod P3: hardware keys with a function of their own, saved as "keyCode=function;…". */
object Mod69Keys {
    fun parse(saved: String): Map<Int, Mod69ReaderFunction> = saved.split(";").mapNotNull {
        val code = it.substringBefore("=").toIntOrNull() ?: return@mapNotNull null
        code to (Mod69ReaderFunction.of(it.substringAfter("=")) ?: return@mapNotNull null)
    }.toMap()

    fun set(preferences: ReaderPreferences, code: Int, function: Mod69ReaderFunction?) {
        val keys = parse(preferences.mod69Keys().get()).toMutableMap()
        if (function == null) keys.remove(code) else keys[code] = function
        preferences.mod69Keys().set(keys.entries.joinToString(";") { "${it.key}=${it.value.id}" })
    }

    /** Back and Home stay what they are, or there would be no way out. */
    fun canUse(code: Int) = code != KeyEvent.KEYCODE_BACK && code != KeyEvent.KEYCODE_HOME &&
        code != KeyEvent.KEYCODE_POWER && code != KeyEvent.KEYCODE_UNKNOWN && code != KeyEvent.KEYCODE_ESCAPE

    fun name(code: Int): String = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
        .replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase)
}
// KMK <--
