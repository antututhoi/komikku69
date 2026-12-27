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
enum class Mod69AppIcon(val titleRes: StringResource, @DrawableRes val picture: Int) {
    M01(KMR.strings.mod69_icon_m01, R.drawable.mod69_icon_m01_art),
    M02(KMR.strings.mod69_icon_m02, R.drawable.mod69_icon_m02_art),
    M05(KMR.strings.mod69_icon_m05, R.drawable.mod69_icon_m05_art),
    M06(KMR.strings.mod69_icon_m06, R.drawable.mod69_icon_m06_art),
    M08(KMR.strings.mod69_icon_m08, R.drawable.mod69_icon_m08_art),
    M09(KMR.strings.mod69_icon_m09, R.drawable.mod69_icon_m09_art),
    M10(KMR.strings.mod69_icon_m10, R.drawable.mod69_icon_m10_art),
    M11(KMR.strings.mod69_icon_m11, R.drawable.mod69_icon_m11_art),
    N01(KMR.strings.mod69_icon_n01, R.drawable.mod69_icon_n01_art),
    N04(KMR.strings.mod69_icon_n04, R.drawable.mod69_icon_n04_art),
    N05(KMR.strings.mod69_icon_n05, R.drawable.mod69_icon_n05_art),
    N07(KMR.strings.mod69_icon_n07, R.drawable.mod69_icon_n07_art),
    N08(KMR.strings.mod69_icon_n08, R.drawable.mod69_icon_n08_art),
    B01(KMR.strings.mod69_icon_b01, R.drawable.mod69_icon_b01_art),
    B02(KMR.strings.mod69_icon_b02, R.drawable.mod69_icon_b02_art),
    B03(KMR.strings.mod69_icon_b03, R.drawable.mod69_icon_b03_art),
    B06(KMR.strings.mod69_icon_b06, R.drawable.mod69_icon_b06_art),
    B07(KMR.strings.mod69_icon_b07, R.drawable.mod69_icon_b07_art),
    K05(KMR.strings.mod69_icon_k05, R.drawable.mod69_icon_k05_art),
    A03(KMR.strings.mod69_icon_a03, R.drawable.mod69_icon_a03_art),
    A07(KMR.strings.mod69_icon_a07, R.drawable.mod69_icon_a07_art),
    A16(KMR.strings.mod69_icon_a16, R.drawable.mod69_icon_a16_art),
    ;

    private fun component(context: Context) =
        // the class names don't get the ".mod69" ending of the package name
        ComponentName(context.packageName, "eu.kanade.tachiyomi.Mod69Icon$name")

    companion object {
        fun current(context: Context): Mod69AppIcon = entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: M01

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
