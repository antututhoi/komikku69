package eu.kanade.tachiyomi.util.system

import kotlin.math.roundToInt
import java.util.Locale
import eu.kanade.tachiyomi.R
import androidx.core.graphics.ColorUtils
import androidx.annotation.DrawableRes
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import dev.icerock.moko.resources.StringResource
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/**
 * 69 mod CMP-UI-8: the home screen icon. Each picture in each colour is an activity-alias in the manifest, and exactly
 * one of them is switched on.
 */
enum class Mod69AppIcon(val titleRes: StringResource, @DrawableRes private val small: Int) {
    M01(KMR.strings.mod69_icon_m01, R.drawable.mod69_notif_m01),
    M02(KMR.strings.mod69_icon_m02, R.drawable.mod69_notif_m02),
    M05(KMR.strings.mod69_icon_m05, R.drawable.mod69_notif_m05),
    M06(KMR.strings.mod69_icon_m06, R.drawable.mod69_notif_m06),
    M08(KMR.strings.mod69_icon_m08, R.drawable.mod69_notif_m08),
    M09(KMR.strings.mod69_icon_m09, R.drawable.mod69_notif_m09),
    M10(KMR.strings.mod69_icon_m10, R.drawable.mod69_notif_m10),
    M11(KMR.strings.mod69_icon_m11, R.drawable.mod69_notif_m11),
    N01(KMR.strings.mod69_icon_n01, R.drawable.mod69_notif_n01),
    N04(KMR.strings.mod69_icon_n04, R.drawable.mod69_notif_n04),
    N05(KMR.strings.mod69_icon_n05, R.drawable.mod69_notif_n05),
    N07(KMR.strings.mod69_icon_n07, R.drawable.mod69_notif_n07),
    N08(KMR.strings.mod69_icon_n08, R.drawable.mod69_notif_n08),
    B01(KMR.strings.mod69_icon_b01, R.drawable.mod69_notif_b01),
    B02(KMR.strings.mod69_icon_b02, R.drawable.mod69_notif_b02),
    B03(KMR.strings.mod69_icon_b03, R.drawable.mod69_notif_b03),
    B06(KMR.strings.mod69_icon_b06, R.drawable.mod69_notif_b06),
    B07(KMR.strings.mod69_icon_b07, R.drawable.mod69_notif_b07),
    K05(KMR.strings.mod69_icon_k05, R.drawable.mod69_notif_k05),
    A03(KMR.strings.mod69_icon_a03, R.drawable.mod69_notif_a03),
    A07(KMR.strings.mod69_icon_a07, R.drawable.mod69_notif_a07),
    A16(KMR.strings.mod69_icon_a16, R.drawable.mod69_notif_a16),
    ;

    enum class Style(val titleRes: StringResource) {
        Coloured(KMR.strings.mod69_icon_style_coloured),
        Black(KMR.strings.mod69_icon_style_black),
        White(KMR.strings.mod69_icon_style_white),
        Theme(KMR.strings.mod69_icon_style_theme),
    }

    enum class Colour(val titleRes: StringResource, val sample: Long, val style: Style = Style.Coloured) {
        Normal(KMR.strings.mod69_icon_colour_normal, 0xFF16171D),
        Indigo(KMR.strings.mod69_icon_colour_indigo, 0xFF1E3A5F),
        Teal(KMR.strings.mod69_icon_colour_teal, 0xFF2B7F8C),
        Matcha(KMR.strings.mod69_icon_colour_matcha, 0xFF56703F),
        Sakura(KMR.strings.mod69_icon_colour_sakura, 0xFFF6CFD6),
        Vermilion(KMR.strings.mod69_icon_colour_vermilion, 0xFFCF4630),
        Wisteria(KMR.strings.mod69_icon_colour_wisteria, 0xFF6B589C),
        Gold(KMR.strings.mod69_icon_colour_gold, 0xFFEFB234),
        Black(KMR.strings.mod69_icon_style_black, 0xFF000000, Style.Black),
        White(KMR.strings.mod69_icon_style_white, 0xFFFFFFFF, Style.White),

        // the theme can have any colour, an icon only those that are in the app: the nearest one is used
        T000(KMR.strings.mod69_icon_style_theme, 0xFF8B4B4B, Style.Theme),
        T030(KMR.strings.mod69_icon_style_theme, 0xFF8B6B4B, Style.Theme),
        T060(KMR.strings.mod69_icon_style_theme, 0xFF8B8B4B, Style.Theme),
        T090(KMR.strings.mod69_icon_style_theme, 0xFF6B8B4B, Style.Theme),
        T120(KMR.strings.mod69_icon_style_theme, 0xFF4B8B4B, Style.Theme),
        T150(KMR.strings.mod69_icon_style_theme, 0xFF4B8B6B, Style.Theme),
        T180(KMR.strings.mod69_icon_style_theme, 0xFF4B8B8B, Style.Theme),
        T210(KMR.strings.mod69_icon_style_theme, 0xFF4B6B8B, Style.Theme),
        T240(KMR.strings.mod69_icon_style_theme, 0xFF4B4B8B, Style.Theme),
        T270(KMR.strings.mod69_icon_style_theme, 0xFF6B4B8B, Style.Theme),
        T300(KMR.strings.mod69_icon_style_theme, 0xFF8B4B8B, Style.Theme),
        T330(KMR.strings.mod69_icon_style_theme, 0xFF8B4B6B, Style.Theme),
        Tgrey(KMR.strings.mod69_icon_style_theme, 0xFF3A3B40, Style.Theme),
    }

    data class Choice(val icon: Mod69AppIcon, val colour: Colour)

    companion object {
        // belongs to this phone, so it stays out of backups
        private val preference by lazy {
            Injekt.get<PreferenceStore>().getString(Preference.appStateKey("mod69_app_icon"), "")
        }

        private fun component(context: Context, choice: Choice): ComponentName {
            val colour = if (choice.colour == Colour.Normal) "" else choice.colour.name
            // the class names don't get the ".mod69" ending of the package name
            return ComponentName(context.packageName, "eu.kanade.tachiyomi.Mod69Icon${choice.icon.name}$colour")
        }

        fun current(): Choice {
            val (icon, colour) = preference.get().split('.').let { it.first() to it.getOrNull(1) }
            return Choice(
                entries.find { it.name == icon } ?: M01,
                Colour.entries.find { it.name == colour } ?: Colour.Normal,
            )
        }

        fun use(context: Context, choice: Choice) {
            val manager = context.packageManager
            fun switch(which: Choice, state: Int) =
                manager.setComponentEnabledSetting(component(context, which), state, PackageManager.DONT_KILL_APP)
            // asks Android, so an icon from before the app's data was cleared doesn't stay as a second one
            val old = entries.flatMap { icon -> Colour.entries.map { Choice(icon, it) } }.filter {
                val state = manager.getComponentEnabledSetting(component(context, it))
                val isFirst = it.icon == M01 && it.colour == Colour.Normal
                it != choice && (
                    state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                        (isFirst && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                    )
            }
            // the new one first, so the app is never without an icon
            switch(choice, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            preference.set("${choice.icon.name}.${choice.colour.name}")
            old.forEach { switch(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
        }

        /** The first choice of a style; the theme's one fits [primary]. */
        fun colourOf(style: Style, primary: Int): Colour {
            if (style != Style.Theme) return Colour.entries.first { it.style == style }
            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(primary, it) }
            if (hsl[1] < 0.12f) return Colour.Tgrey
            val step = (hsl[0] / 30f).roundToInt() % 12
            return Colour.entries.first { it.name == "T%03d".format(Locale.ROOT, step * 30) }
        }

        private var themeColour: Int? = null

        /** Remembers the theme of the app, see [followTheme]. */
        fun onTheme(primary: Int) {
            themeColour = primary
        }

        /** Gives an icon in the theme's colour the new colour. Only while the app is closed: changing it closes the app. */
        fun followTheme(context: Context) {
            val now = current()
            val primary = themeColour ?: return
            if (now.colour.style != Style.Theme) return
            val wanted = colourOf(Style.Theme, primary)
            if (wanted != now.colour) use(context, now.copy(colour = wanted))
        }

        /** The entry of the icon in use; windows started with it have its picture in the recent apps. */
        fun component(context: Context) = component(context, current())

        /** The picture for the status bar. */
        @DrawableRes
        fun notification(): Int = current().icon.small

        /** The colour behind that picture in the list of notifications. */
        fun notificationColour(): Int = when (val colour = current().colour) {
            Colour.Normal, Colour.Black, Colour.White -> 0xFFD9674F.toInt()
            else -> colour.sample.toInt()
        }

        /** The icon as a resource, for shortcuts. */
        fun resource(context: Context): Int = runCatching {
            context.packageManager.getActivityInfo(component(context), PackageManager.MATCH_DISABLED_COMPONENTS).iconResource
        }.getOrDefault(R.mipmap.ic_launcher)

        /** The whole square picture; the home screen cuts off the outer part of it. */
        fun picture(context: Context, choice: Choice, size: Int): Bitmap? = runCatching {
            val info = context.packageManager
                .getActivityInfo(component(context, choice), PackageManager.MATCH_DISABLED_COMPONENTS)
            val icon = context.getDrawable(info.icon)!!
            val layers = if (icon is AdaptiveIconDrawable) listOfNotNull(icon.background, icon.foreground) else listOf(icon)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            layers.forEach {
                it.setBounds(0, 0, size, size)
                it.draw(Canvas(bitmap))
            }
            bitmap
        }.getOrNull()
    }
}
// KMK <--
