package tachiyomi.presentation.core.components

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// KMK -->
/** 69 mod FRK-10: the newest Android parts (wavy bars, loading shapes, floating tool bar) are on. */
val LocalMod69NewParts = staticCompositionLocalOf { false }

/**
 * A progress bar, wavy with the newest parts.
 *
 * @param isMoving false for something that only shows how far you are: a still wave draws nothing new and costs no
 * battery
 */
@Composable
fun Mod69Progress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = ProgressIndicatorDefaults.linearColor,
    isMoving: Boolean = true,
) {
    if (LocalMod69NewParts.current) {
        LinearWavyProgressIndicator(
            progress = { progress().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f },
            modifier = modifier,
            color = color,
            waveSpeed = if (isMoving) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
        )
    } else {
        LinearProgressIndicator(progress = progress, modifier = modifier, color = color)
    }
}

/** A bar for work of unknown length. */
@Composable
fun Mod69Progress(modifier: Modifier = Modifier) {
    if (LocalMod69NewParts.current) {
        LinearWavyProgressIndicator(modifier = modifier)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

/** The sign in the middle of a page that is loading: with the newest parts a shape that keeps changing. */
@Composable
fun Mod69Loading(modifier: Modifier = Modifier) {
    if (LocalMod69NewParts.current) LoadingIndicator(modifier = modifier) else CircularProgressIndicator(modifier = modifier)
}

/** The same for one page of the reader, of which it is known how much is loaded. */
@Composable
internal fun Mod69PageLoading(progress: () -> Float, modifier: Modifier = Modifier) {
    if (progress() == 0f) LoadingIndicator(modifier = modifier) else CircularWavyProgressIndicator(progress = progress, modifier = modifier)
}
// KMK <--
