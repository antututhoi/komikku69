package eu.kanade.presentation.more.settings.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.sync.lan.Mod69Lan
import eu.kanade.tachiyomi.ui.mod69.Mod69Dot
import eu.kanade.tachiyomi.ui.mod69.Mod69Heading
import eu.kanade.tachiyomi.ui.mod69.Mod69Line
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.Mod69Progress
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-23: pair phones and tablets with a QR code, and see which of them can be reached. */
class Mod69LanScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val devices by Mod69Lan.devices.collectAsState()
        val always by Mod69Lan.alwaysReachable.collectAsState()
        val port by Mod69Lan.port.collectAsStateWithLifecycle()
        val syncPreferences = remember { Injekt.get<SyncPreferences>() }
        var triggers by remember { mutableStateOf(syncPreferences.getSyncTriggerOptions()) }

        var isShown by rememberSaveable { mutableStateOf(false) }
        var isTyping by rememberSaveable { mutableStateOf(false) }
        var isLeaving by rememberSaveable { mutableStateOf(false) }
        var pairedWith by rememberSaveable { mutableStateOf<String?>(null) }
        var isPairing by remember { mutableStateOf(false) }
        var online by remember { mutableStateOf<Set<String>?>(null) }
        var resumed by remember { mutableIntStateOf(0) }

        LifecycleResumeEffect(Unit) {
            resumed++
            onPauseOrDispose {}
        }
        LaunchedEffect(devices.size) { triggers = syncPreferences.getSyncTriggerOptions() }
        // Again when a device is added, but not when one only gets a new address or time
        LaunchedEffect(resumed, devices.map { it.id }) {
            online = null
            online = if (devices.isEmpty()) emptySet() else Mod69Lan.findPeers(context).map { it.device.id }.toSet()
        }

        fun pair(text: String) {
            if (!Mod69Lan.isCode(text)) {
                context.toast(KMR.strings.mod69_lan_bad_code)
                return
            }
            scope.launch {
                isPairing = true
                val device = Mod69Lan.join(context, text)
                isPairing = false
                if (device == null) {
                    context.toast(KMR.strings.mod69_lan_unreachable)
                } else {
                    isShown = false
                    pairedWith = device.name
                }
            }
        }
        val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(::pair) }

        Scaffold(
            topBar = {
                AppBar(title = stringResource(KMR.strings.mod69_lan_devices), navigateUp = navigator::pop, scrollBehavior = it)
            },
        ) { contentPadding ->
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(contentPadding)) {
                if (isPairing) Mod69Progress(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                if (devices.isEmpty()) {
                    Mod69Line(
                        isFirst = true,
                        isLast = true,
                        title = stringResource(KMR.strings.mod69_lan_none),
                        start = { Mod69Dot(Icons.Outlined.Smartphone) },
                    )
                }
                devices.forEachIndexed { i, device ->
                    Mod69Line(
                        isFirst = i == 0,
                        isLast = i == devices.lastIndex,
                        title = device.name,
                        subtitle = when {
                            online == null -> stringResource(KMR.strings.mod69_lan_searching)
                            device.id in online.orEmpty() -> stringResource(KMR.strings.mod69_lan_online)
                            else -> stringResource(KMR.strings.mod69_lan_offline)
                        },
                        note = if (device.synced == 0L) {
                            stringResource(KMR.strings.mod69_lan_never)
                        } else {
                            stringResource(KMR.strings.mod69_lan_synced, relativeTimeSpanString(device.synced))
                        },
                        start = { Mod69Dot(Icons.Outlined.Smartphone, isStrong = device.id in online.orEmpty()) },
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    Text(
                        stringResource(KMR.strings.mod69_lan_how),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isPairing,
                            onClick = {
                                scanner.launch(
                                    ScanOptions().apply {
                                        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        setOrientationLocked(false)
                                        setBeepEnabled(false)
                                        setPrompt(context.stringResource(SYMR.strings.scan_qr_code))
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(stringResource(KMR.strings.mod69_lan_scan))
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!isShown) Mod69Lan.prepare()
                                isShown = !isShown
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(stringResource(if (isShown) KMR.strings.mod69_lan_hide else KMR.strings.mod69_lan_show))
                        }
                    }
                    if (isShown) {
                        val code = remember(port, resumed) { Mod69Lan.code(port) }
                        if (code == null) {
                            Text(stringResource(KMR.strings.mod69_lan_no_wifi), color = MaterialTheme.colorScheme.error)
                        } else {
                            QrCode(code, modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth())
                            Text(
                                stringResource(KMR.strings.mod69_lan_secret),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { context.copyToClipboard("69-Komikku", code) }) {
                                Text(stringResource(KMR.strings.mod69_lan_copy))
                            }
                        }
                    }
                    TextButton(enabled = !isPairing, onClick = { isTyping = true }) {
                        Text(stringResource(KMR.strings.mod69_lan_type))
                    }
                }

                if (devices.isNotEmpty()) {
                    Mod69Heading(stringResource(MR.strings.label_settings))
                    SwitchPreferenceWidget(
                        title = stringResource(KMR.strings.mod69_lan_on_open),
                        subtitle = stringResource(KMR.strings.mod69_lan_on_open_summary),
                        checked = triggers.syncOnAppStart && triggers.syncOnAppResume,
                        onCheckedChanged = {
                            triggers = triggers.copy(syncOnAppStart = it, syncOnAppResume = it)
                            syncPreferences.setSyncTriggerOptions(triggers)
                        },
                    )
                    SwitchPreferenceWidget(
                        title = stringResource(KMR.strings.mod69_lan_always),
                        subtitle = stringResource(KMR.strings.mod69_lan_always_summary),
                        checked = always,
                        onCheckedChanged = Mod69Lan.alwaysReachable::set,
                    )
                    TextButton(onClick = { isLeaving = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(KMR.strings.mod69_lan_leave), color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    stringResource(KMR.strings.mod69_lan_what),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        if (isTyping) {
            var text by rememberSaveable { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { isTyping = false },
                title = { Text(stringResource(KMR.strings.mod69_lan_type_hint)) },
                text = {
                    OutlinedTextField(value = text, onValueChange = { text = it }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                },
                confirmButton = {
                    TextButton(
                        enabled = text.isNotBlank(),
                        onClick = {
                            isTyping = false
                            pair(text)
                        },
                    ) { Text(stringResource(MR.strings.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { isTyping = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
        pairedWith?.let { name ->
            AlertDialog(
                onDismissRequest = { pairedWith = null },
                title = { Text(stringResource(KMR.strings.mod69_lan_paired, name)) },
                text = { Text(stringResource(KMR.strings.mod69_lan_first)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pairedWith = null
                            SyncDataJob.startNow(context, manual = true)
                        },
                    ) { Text(stringResource(SYMR.strings.pref_sync_now)) }
                },
                dismissButton = {
                    TextButton(onClick = { pairedWith = null }) { Text(stringResource(KMR.strings.mod69_lan_later)) }
                },
            )
        }
        if (isLeaving) {
            AlertDialog(
                onDismissRequest = { isLeaving = false },
                title = { Text(stringResource(KMR.strings.mod69_lan_leave)) },
                text = { Text(stringResource(KMR.strings.mod69_lan_leave_ask)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            isLeaving = false
                            isShown = false
                            Mod69Lan.leave()
                        },
                    ) { Text(stringResource(KMR.strings.mod69_lan_leave)) }
                },
                dismissButton = {
                    TextButton(onClick = { isLeaving = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }
}

/** Always black on white, also in dark themes: many cameras can't read it the other way round. */
@Composable
private fun QrCode(text: String, modifier: Modifier = Modifier) {
    val dots = remember(text) {
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    }
    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .background(Color.White, RoundedCornerShape(24.dp))
            .padding(24.dp),
    ) {
        val dot = size.width / dots.width
        for (y in 0 until dots.height) {
            for (x in 0 until dots.width) {
                // a little bigger, so no light lines show between the dots
                if (dots[x, y]) drawRect(Color.Black, Offset(x * dot, y * dot), Size(dot + 0.5f, dot + 0.5f))
            }
        }
    }
}
// KMK <--
