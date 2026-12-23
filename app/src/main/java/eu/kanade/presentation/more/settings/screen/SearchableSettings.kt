package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import cafe.adriel.voyager.core.screen.Screen
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceScaffold
import eu.kanade.presentation.util.LocalBackPress
import tachiyomi.presentation.core.components.LocalMod69Expressive

interface SearchableSettings : Screen {

    @Composable
    @ReadOnlyComposable
    fun getTitleRes(): StringResource

    @Composable
    fun getPreferences(): List<Preference>

    @Composable
    fun RowScope.AppBarAction() {
    }

    @Composable
    override fun Content() {
        val handleBack = LocalBackPress.current
        // KMK -->
        CompositionLocalProvider(LocalMod69Expressive provides mod69Expressive) {
            // KMK <--
            PreferenceScaffold(
                titleRes = getTitleRes(),
                onBackPressed = if (handleBack != null) handleBack::invoke else null,
                actions = { AppBarAction() },
                itemsProvider = { getPreferences() },
            )
        }
    }

    // KMK -->
    /** 69 mod: the newer look with rounded groups, short buttons and thick sliders. */
    val mod69Expressive: Boolean get() = false
    // KMK <--

    // SY -->
    fun isEnabled(): Boolean = true
    // SY <--

    companion object {
        // HACK: for the background blipping thingy.
        // The title of the target PreferenceItem
        // Set before showing the destination screen and reset after
        // See BasePreferenceWidget.highlightBackground
        var highlightKey: String? = null
    }
}
