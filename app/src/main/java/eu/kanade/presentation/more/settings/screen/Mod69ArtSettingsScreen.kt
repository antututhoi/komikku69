package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.BasePreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.util.Screen
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.MOD69_ART_BOTH
import tachiyomi.presentation.core.components.MOD69_ART_MODERN
import tachiyomi.presentation.core.components.MOD69_ART_REAL
import tachiyomi.presentation.core.components.Mod69ArtFiles
import tachiyomi.presentation.core.components.Mod69ArtItem
import tachiyomi.presentation.core.components.Mod69ArtLook
import tachiyomi.presentation.core.components.Mod69ArtPicture
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.core.common.preference.Preference as StoredPreference

// KMK -->
/** 69 mod: wallpapers, patterns and pictures of the Japanese look. */
object Mod69ArtSettingsScreen : SearchableSettings {
    @Suppress("unused")
    private fun readResolve(): Any = Mod69ArtSettingsScreen

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = KMR.strings.mod69_art

    @Composable
    override fun getPreferences(): List<Preference> {
        val prefs = remember { Injekt.get<UiPreferences>() }
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val isOn by prefs.mod69ArtOn().collectAsState()
        val hidden by prefs.mod69ArtHidden().collectAsState()
        val fade by prefs.mod69ArtFade().collectAsState()
        val blur by prefs.mod69ArtBlur().collectAsState()
        val all = remember { Mod69ArtFiles.all(context) }
        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.mod69ArtOn(),
                title = stringResource(KMR.strings.mod69_art_on),
                subtitle = stringResource(KMR.strings.mod69_art_on_summary),
            ),
            Preference.PreferenceGroup(
                title = stringResource(KMR.strings.mod69_art),
                enabled = isOn,
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(title = "") { Preview(prefs) },
                    Preference.PreferenceItem.CustomPreference(title = stringResource(KMR.strings.mod69_art_style)) {
                        Choice(
                            KMR.strings.mod69_art_style,
                            prefs.mod69ArtStyle(),
                            listOf(
                                Triple(MOD69_ART_MODERN, KMR.strings.mod69_art_modern, listOf("S01")),
                                Triple(MOD69_ART_REAL, KMR.strings.mod69_art_real, listOf("I05")),
                                Triple(MOD69_ART_BOTH, KMR.strings.mod69_art_both, listOf("S01", "I05")),
                            ),
                        )
                    },
                    Preference.PreferenceItem.CustomPreference(title = stringResource(KMR.strings.mod69_art_show)) {
                        Choice(
                            KMR.strings.mod69_art_show,
                            prefs.mod69ArtShow(),
                            listOf(
                                Triple("wall", KMR.strings.mod69_art_wall, listOf("L01")),
                                Triple("pattern", KMR.strings.mod69_art_pattern, listOf("P12")),
                                Triple("both", KMR.strings.mod69_art_both, listOf("L01", "P12")),
                            ),
                        )
                    },
                    Preference.PreferenceItem.ListPreference(
                        preference = prefs.mod69ArtChange(),
                        entries = persistentMapOf(
                            "screen" to stringResource(KMR.strings.mod69_art_change_screen),
                            "start" to stringResource(KMR.strings.mod69_art_change_start),
                            "day" to stringResource(KMR.strings.mod69_art_change_day),
                        ),
                        title = stringResource(KMR.strings.mod69_art_change),
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        value = fade,
                        valueRange = 0..95,
                        steps = 18,
                        title = stringResource(KMR.strings.mod69_art_fade),
                        valueString = if (fade == 0) stringResource(KMR.strings.mod69_art_fade_none) else "$fade %",
                        onValueChanged = { prefs.mod69ArtFade().set(it) },
                    ),
                    Preference.PreferenceItem.SliderPreference(
                        value = blur,
                        valueRange = 0..24,
                        steps = 23,
                        title = stringResource(KMR.strings.mod69_art_blur),
                        valueString = if (blur == 0) stringResource(KMR.strings.mod69_art_blur_off) else "$blur",
                        onValueChanged = { prefs.mod69ArtBlur().set(it) },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = prefs.mod69ArtNames(),
                        title = stringResource(KMR.strings.mod69_art_names),
                        subtitle = stringResource(KMR.strings.mod69_art_names_summary),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.mod69_art_choose),
                        subtitle = stringResource(
                            KMR.strings.mod69_art_choose_summary,
                            all.count { it.code !in hidden },
                            all.size,
                        ),
                        onClick = { navigator.push(Mod69ArtPickScreen()) },
                    ),
                ),
            ),
        )
    }

    /** A small phone with one of the pictures, exactly as strong as on the real screens. */
    @Composable
    private fun Preview(prefs: UiPreferences) {
        val context = LocalContext.current
        val style by prefs.mod69ArtStyle().collectAsState()
        val show by prefs.mod69ArtShow().collectAsState()
        val hidden by prefs.mod69ArtHidden().collectAsState()
        val fade by prefs.mod69ArtFade().collectAsState()
        val blur by prefs.mod69ArtBlur().collectAsState()
        var turn by remember { mutableIntStateOf(0) }
        val item = remember(style, show, hidden, turn) {
            val look = Mod69ArtLook(style, show, "screen", hidden, 0, 0)
            Mod69ArtFiles.pick(Mod69ArtFiles.backgrounds(context, look), "screen", "preview")
        }
        val scheme = MaterialTheme.colorScheme
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ) {
            val shape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .size(width = 180.dp, height = 320.dp)
                    .clip(shape)
                    .background(scheme.background)
                    .border(2.dp, scheme.outlineVariant, shape),
            ) {
                if (item == null) {
                    Text(
                        stringResource(KMR.strings.mod69_art_none_left),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    )
                } else {
                    Mod69ArtPicture(item, fade = fade, blur = (blur * 180 / 411f).toInt().coerceAtLeast(if (blur > 0) 1 else 0))
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp),
                ) {
                    // stands for a list, to see if text can still be read
                    repeat(3) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(width = 26.dp, height = 36.dp).background(scheme.surfaceContainerHighest, RoundedCornerShape(6.dp)))
                            Column {
                                Text(item?.title.orEmpty(), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item?.code.orEmpty(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            FilledTonalButton(onClick = { turn++ }) {
                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(KMR.strings.mod69_art_another))
            }
        }
    }

    /** Buttons that show what they stand for. */
    @Composable
    private fun Choice(
        title: StringResource,
        preference: StoredPreference<String>,
        options: List<Triple<String, StringResource, List<String>>>,
    ) {
        val context = LocalContext.current
        val value by preference.collectAsState()
        val scheme = MaterialTheme.colorScheme
        BasePreferenceWidget(
            title = stringResource(title),
            subcomponent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PrefsHorizontalPadding).padding(top = 8.dp),
                ) {
                    options.forEach { (key, name, codes) ->
                        val isChosen = key == value
                        val shape = RoundedCornerShape(if (isChosen) 20.dp else 12.dp)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).clip(shape).clickable { preference.set(key) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(shape)
                                    .background(scheme.background)
                                    .border(if (isChosen) 3.dp else 1.dp, if (isChosen) scheme.primary else scheme.outlineVariant, shape),
                            ) {
                                codes.forEach { code ->
                                    Mod69ArtFiles.find(context, code)?.let {
                                        Mod69ArtPicture(it, modifier = Modifier.weight(1f), isSmall = true)
                                    }
                                }
                            }
                            Text(
                                stringResource(name),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isChosen) scheme.primary else scheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}

/** Every picture with a tick: switched off ones never come up. */
class Mod69ArtPickScreen : Screen() {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val preference = remember { Injekt.get<UiPreferences>().mod69ArtHidden() }
        val hidden by preference.collectAsState()
        val groups = remember {
            val all = Mod69ArtFiles.all(context)
            "SLIPCE".map { kind -> mod69ArtGroup(kind) to all.filter { it.kind == kind } }
        }
        Scaffold(
            mod69Art = false,
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_art_choose),
                    subtitle = stringResource(KMR.strings.mod69_art_choose_note),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { padding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            ) {
                groups.forEach { (name, items) ->
                    val codes = items.map { it.code }.toSet()
                    item(key = codes.first() + "head", span = { GridItemSpan(maxLineSpan) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                            Text(
                                stringResource(name) + "  ${codes.count { it !in hidden }}/${codes.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { preference.set(hidden - codes) }) { Text(stringResource(KMR.strings.mod69_art_all)) }
                            TextButton(onClick = { preference.set(hidden + codes) }) { Text(stringResource(KMR.strings.mod69_art_none)) }
                        }
                    }
                    items(items, key = { it.code }) { item ->
                        Tile(item, isOn = item.code !in hidden) {
                            preference.set(if (item.code in hidden) hidden - item.code else hidden + item.code)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Tile(item: Mod69ArtItem, isOn: Boolean, onClick: () -> Unit) {
        val scheme = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(14.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(shape).clickable(onClick = onClick)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (item.isWallpaper) 0.62f else 1f)
                    .clip(shape)
                    .background(scheme.background)
                    .border(if (isOn) 2.dp else 1.dp, if (isOn) scheme.primary else scheme.outlineVariant, shape),
            ) {
                Mod69ArtPicture(item, modifier = Modifier.alpha(if (isOn) 1f else 0.25f), isSmall = true)
                if (isOn) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(20.dp)
                            .background(scheme.primary, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                    )
                }
            }
            Text(
                "${item.title} (${item.code})",
                style = MaterialTheme.typography.labelSmall,
                color = if (isOn) scheme.onSurface else scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
            )
        }
    }
}

/** Opened by a tap on the name of a picture, on any screen. */
@Composable
fun Mod69ArtNameDialog(item: Mod69ArtItem, onClose: () -> Unit) {
    val prefs = remember { Injekt.get<UiPreferences>() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(mod69ArtGroup(item.kind)) + " · " + item.code)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 150.dp, height = if (item.isWallpaper) 240.dp else 150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background),
                ) { Mod69ArtPicture(item, isSmall = true) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    prefs.mod69ArtHidden().set(prefs.mod69ArtHidden().get() + item.code)
                    onClose()
                },
            ) { Text(stringResource(KMR.strings.mod69_art_never)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(MR.strings.action_close)) }
        },
    )
}

private fun mod69ArtGroup(kind: Char): StringResource = when (kind) {
    'S' -> KMR.strings.mod69_art_group_s
    'L' -> KMR.strings.mod69_art_group_l
    'I' -> KMR.strings.mod69_art_group_i
    'P' -> KMR.strings.mod69_art_group_p
    'C' -> KMR.strings.mod69_art_group_c
    else -> KMR.strings.mod69_art_group_e
}
// KMK <--
