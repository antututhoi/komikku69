package eu.kanade.tachiyomi.util.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.kmk.KMR

// KMK -->
/** 69 mod CMP-UI-8: the home screen icon. Each one is an activity-alias in the manifest. */
enum class Mod69AppIcon(val titleRes: StringResource, @DrawableRes val background: Int, @DrawableRes val foreground: Int) {
    Default(KMR.strings.mod69_icon_default, R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground),
    Dark(KMR.strings.mod69_icon_dark, R.drawable.mod69_icon_dark_bg, R.drawable.mod69_icon_dark_fg),
    Ink(KMR.strings.mod69_icon_ink, R.drawable.mod69_icon_ink_bg, R.drawable.mod69_icon_ink_fg),
    Blue(KMR.strings.mod69_icon_blue, R.drawable.mod69_icon_blue_bg, R.drawable.mod69_icon_blue_fg),
    Green(KMR.strings.mod69_icon_green, R.drawable.mod69_icon_green_bg, R.drawable.mod69_icon_green_fg),
    Purple(KMR.strings.mod69_icon_purple, R.drawable.mod69_icon_purple_bg, R.drawable.mod69_icon_purple_fg),
    Sakura(KMR.strings.mod69_icon_sakura, R.drawable.mod69_icon_sakura_bg, R.drawable.mod69_icon_sakura_fg),
    Gold(KMR.strings.mod69_icon_gold, R.drawable.mod69_icon_gold_bg, R.drawable.mod69_icon_gold_fg),
    ;

    private fun component(context: Context) =
        // the class names don't get the ".mod69" ending of the package name
        ComponentName(context.packageName, "eu.kanade.tachiyomi.Mod69Icon$name")

    companion object {
        fun current(context: Context): Mod69AppIcon = entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: Default

        fun use(context: Context, icon: Mod69AppIcon) {
            val manager = context.packageManager
            // switch the new one on first, so the app is never without an icon
            (listOf(icon) + (entries - icon)).forEach {
                manager.setComponentEnabledSetting(
                    it.component(context),
                    if (it == icon) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
// KMK <--
