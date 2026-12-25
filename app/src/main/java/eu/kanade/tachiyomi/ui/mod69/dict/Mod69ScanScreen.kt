package eu.kanade.tachiyomi.ui.mod69.dict

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.reader.Mod69LookUpOverlay
import eu.kanade.presentation.reader.Mod69LookUpState
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

// KMK -->
class Mod69Scan(val takePhoto: () -> Unit, val pickPicture: () -> Unit)

/** 69 mod 3e: a photo from the phone's own camera app (so no camera permission), or a picture you have. */
@Composable
fun rememberMod69Scan(onPicture: (String) -> Unit): Mod69Scan {
    val context = LocalContext.current
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { isTaken ->
        if (isTaken) photo?.let(onPicture)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicture(uri.toString())
    }
    return Mod69Scan(
        takePhoto = {
            val folder = File(context.cacheDir, "mod69_scan").apply { mkdirs() }
            // only the last photo is kept
            folder.listFiles()?.forEach { it.delete() }
            val uri: Uri = File(folder, "${System.currentTimeMillis()}.jpg").getUriCompat(context)
            photo = uri.toString()
            runCatching { camera.launch(uri) }.onFailure { context.toast(it.message) }
        },
        pickPicture = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

/** 69 mod 3e: tap the words on a photo, just like on a manga page. Two fingers make it bigger. */
class Mod69ScanScreen(private val picture: String) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val activity = LocalActivity.current as? ComponentActivity ?: return
        val lookUp = remember { Mod69LookUpState(activity) }
        var hasStarted by rememberSaveable { mutableStateOf(false) }
        var scale by remember { mutableFloatStateOf(1f) }
        var place by remember { mutableStateOf(Offset.Zero) }

        Box(modifier = Modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
            AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = {
                    if (!hasStarted) {
                        hasStarted = true
                        lookUp.open()
                    }
                },
                onError = { activity.toast(it.result.throwable.message) },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { centre, pan, zoom, _ ->
                            val new = (scale * zoom).coerceIn(1f, 6f)
                            // the point between the fingers stays under them
                            val from = centre - Offset(size.width / 2f, size.height / 2f)
                            val moved = (place - from) * (new / scale) + from + pan
                            val room = Offset(size.width * (new - 1) / 2, size.height * (new - 1) / 2)
                            place = Offset(moved.x.coerceIn(-room.x, room.x), moved.y.coerceIn(-room.y, room.y))
                            scale = new
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = place.x
                        translationY = place.y
                    },
            )
            if (!lookUp.isOpen && !lookUp.isWorking) {
                Box(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                    FilledTonalIconButton(onClick = navigator::pop, modifier = Modifier.align(Alignment.TopStart)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(MR.strings.action_bar_up_description))
                    }
                    ExtendedFloatingActionButton(
                        onClick = lookUp::open,
                        icon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                        text = { Text(stringResource(KMR.strings.mod69_scan_read)) },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
            Mod69LookUpOverlay(lookUp, title = stringResource(KMR.strings.mod69_scan_title))
        }
    }
}
// KMK <--
