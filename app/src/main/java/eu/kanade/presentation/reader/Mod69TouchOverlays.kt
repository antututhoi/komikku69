package eu.kanade.presentation.reader

import android.app.WallpaperManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.touch.Mod69TouchHelper
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
/** 69 mod P3 / P6: touch dot, text while sliding along an edge, enlarged speech balloon. */
@Composable
fun Mod69TouchOverlays(helper: Mod69TouchHelper) {
    Box(modifier = Modifier.fillMaxSize()) {
        helper.balloon?.let { picture ->
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = picture.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.75f).clip(RoundedCornerShape(12.dp)),
                )
            }
        }
        helper.message?.let {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    it,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        }
        helper.dot?.let { place ->
            val colour = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(colour.copy(alpha = 0.45f), radius = 22.dp.toPx(), center = place)
            }
        }
    }
}

/** 69 mod P8: where the wallpaper goes. */
@Composable
fun Mod69WallpaperDialog(onPick: (Int) -> Unit, onDismissRequest: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(KMR.strings.mod69_fn_wallpaper)) },
        text = {
            Column {
                listOf(
                    KMR.strings.mod69_wall_home to WallpaperManager.FLAG_SYSTEM,
                    KMR.strings.mod69_wall_lock to WallpaperManager.FLAG_LOCK,
                    KMR.strings.mod69_wall_both to (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
                ).forEach { (title, place) ->
                    TextButton(onClick = { onPick(place) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(title))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}
// KMK <--
