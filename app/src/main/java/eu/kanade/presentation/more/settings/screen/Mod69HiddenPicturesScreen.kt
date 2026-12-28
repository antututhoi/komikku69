package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.reader.Mod69SamePicture
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-03: the pictures that are hidden in all chapters, each can be shown again. */
class Mod69HiddenPicturesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val pref = remember { Injekt.get<ReaderPreferences>().mod69HiddenPictures() }
        val saved by remember { pref.changes() }.collectAsState(pref.get())
        val pictures = remember(saved) { Mod69SamePicture.parse(saved).sortedByDescending { it.at } }
        val counts = remember(saved) { Mod69SamePicture.counts() }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.mod69_hidden_pictures),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            if (pictures.isEmpty()) {
                EmptyScreen(KMR.strings.mod69_hidden_pictures_empty, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(140.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 12.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(KMR.strings.mod69_hidden_pictures_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(pictures, key = { it.id }) { picture ->
                    val scheme = MaterialTheme.colorScheme
                    Column(
                        modifier = Modifier
                            .animateItem()
                            .clip(RoundedCornerShape(20.dp))
                            .background(scheme.surfaceContainerHigh),
                    ) {
                        AsyncImage(
                            model = Mod69SamePicture.thumb(picture.id),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().aspectRatio(0.8f).background(scheme.surfaceContainerLowest),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(
                                    picture.from,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    stringResource(KMR.strings.mod69_hidden_pictures_found, counts[picture.id] ?: 0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { Mod69SamePicture.forget(picture.id) }) {
                                Icon(
                                    Icons.Outlined.Visibility,
                                    contentDescription = stringResource(KMR.strings.mod69_hidden_pictures_show),
                                    tint = scheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
// KMK <--
