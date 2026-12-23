package eu.kanade.presentation.util

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.kanade.domain.ui.UiPreferences
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod CMP-UI-6: set in the library when a tap on a title should open the reader. */
val LocalMod69TitleReads = staticCompositionLocalOf<((LibraryManga) -> Unit)?> { null }

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/** 69 mod CMP-UI-6: the "Vibration" setting for everything inside [content]. */
@Composable
fun Mod69Haptics(content: @Composable () -> Unit) {
    val mode by remember { Injekt.get<UiPreferences>().mod69Haptics() }.collectAsState()
    val haptics = if (mode == "off") NoHaptics else LocalHapticFeedback.current
    CompositionLocalProvider(LocalHapticFeedback provides haptics, content = content)
}

/** A light tick for switches and tabs, only with the "more" setting. */
@Composable
fun rememberMod69Tick(): () -> Unit {
    val mode by remember { Injekt.get<UiPreferences>().mod69Haptics() }.collectAsState()
    val haptic = LocalHapticFeedback.current
    return { if (mode == "more") haptic.performHapticFeedback(HapticFeedbackType.ContextClick) }
}

/** 69 mod CMP-UI-7: hold action for things that only know a tap; the tap doesn't fire after a hold. */
fun Modifier.mod69OnHold(onHold: () -> Unit): Modifier = composed {
    val action by rememberUpdatedState(onHold)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val held = try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.none { it.pressed }) break
                        val change = event.changes.first()
                        if (change.position.x < 0 || change.position.y < 0 ||
                            change.position.x > size.width || change.position.y > size.height
                        ) {
                            break
                        }
                    }
                }
                false
            } catch (_: PointerEventTimeoutCancellationException) {
                true
            }
            if (held) {
                action()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}
// KMK <--
