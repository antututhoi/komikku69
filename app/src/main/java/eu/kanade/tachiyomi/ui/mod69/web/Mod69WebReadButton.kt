package eu.kanade.tachiyomi.ui.mod69.web

import android.webkit.WebView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.coroutines.resume

// KMK -->
@Serializable
private data class Found(val title: String = "", val cover: String? = null, val images: List<String> = emptyList())

/**
 * Finds the pictures of a chapter: the part of the page that holds most of the big pictures.
 * Pictures that only load while scrolling keep their address in a data attribute.
 */
private const val FIND_IMAGES = """
(function () {
  var lazy = ['data-src', 'data-lazy-src', 'data-original', 'data-url', 'data-cfsrc', 'data-srcset'];
  function address(img) {
    for (var i = 0; i < lazy.length; i++) {
      var v = (img.getAttribute(lazy[i]) || '').trim().split(/\s+/)[0];
      if (v && v.indexOf('data:') !== 0) { try { return new URL(v, location.href).href; } catch (e) {} }
    }
    var s = img.currentSrc || img.src || '';
    return s.indexOf('http') === 0 ? s : '';
  }
  var all = Array.prototype.slice.call(document.images).filter(function (img) {
    if (!address(img)) return false;
    var isLazy = lazy.some(function (a) { return img.hasAttribute(a); });
    var big = img.naturalWidth >= 300 && img.naturalHeight >= 300;
    return big || (isLazy && img.naturalWidth < 50);
  });
  var best = null, bestCount = 0;
  var seen = new Map();
  all.forEach(function (img) {
    var p = img.parentElement;
    for (var d = 0; p && d < 5; d++, p = p.parentElement) seen.set(p, (seen.get(p) || 0) + 1);
  });
  seen.forEach(function (count, el) {
    if (count > bestCount || (count === bestCount && best && best.contains(el))) { best = el; bestCount = count; }
  });
  var out = [];
  all.forEach(function (img) {
    if (best && !best.contains(img)) return;
    var a = address(img);
    if (out.indexOf(a) < 0) out.push(a);
  });
  var og = document.querySelector('meta[property="og:image"]');
  return JSON.stringify({ title: document.title || '', cover: og ? og.content : null, images: out });
})()
"""

private val json = Json { ignoreUnknownKeys = true }

private suspend fun WebView.find(): Found? = suspendCancellableCoroutine { next ->
    evaluateJavascript(FIND_IMAGES) { raw ->
        next.resume(
            // the answer is a text inside a text
            runCatching { json.decodeFromString<Found>(json.decodeFromString<String>(raw)) }.getOrNull(),
        )
    }
}

private val chapterPart = Regex("""\b(?:chapter|chap|ch|episode|ep)\b\.?\s*[-:#]?\s*\d+(?:\.\d+)?""", RegexOption.IGNORE_CASE)

/** 69 mod CMP-SR-6: "Read here (24)" over the web page, once enough pictures of a chapter are found. */
@Composable
fun Mod69WebReadButton(webView: () -> WebView?, url: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentView by rememberUpdatedState(webView)
    var found by remember { mutableStateOf<Found?>(null) }
    var asking by remember { mutableStateOf(false) }

    LaunchedEffect(url) {
        found = null
        while (true) {
            delay(1500)
            if (!asking) found = currentView()?.find()
        }
    }

    val now = found?.takeIf { it.images.size >= MIN_IMAGES } ?: return
    ExtendedFloatingActionButton(
        text = { Text(stringResource(KMR.strings.mod69_web_read, now.images.size)) },
        icon = { Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null) },
        onClick = { asking = true },
    )

    if (!asking) return
    val guess = remember(now) {
        val part = chapterPart.find(now.title)
        val title = (if (part != null && part.range.first > 0) now.title.substring(0, part.range.first) else now.title)
            .trim(' ', '-', '–', '|', ':', '«', '»')
        title.ifEmpty { now.title } to (part?.value ?: now.title)
    }
    var title by remember { mutableStateOf(guess.first) }
    var chapter by remember { mutableStateOf(guess.second) }
    val known = remember { Mod69WebStore.entriesOf(Mod69WebStore.host(url)) }
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(KMR.strings.mod69_web_read_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(KMR.strings.mod69_web_entry)) },
                )
                OutlinedTextField(
                    value = chapter,
                    onValueChange = { chapter = it },
                    label = { Text(stringResource(KMR.strings.mod69_web_chapter)) },
                )
                if (known.isNotEmpty()) {
                    Text(stringResource(KMR.strings.mod69_web_known), style = MaterialTheme.typography.labelLarge)
                    known.take(6).forEach { entry ->
                        Text(
                            entry.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { title = entry.title }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    asking = false
                    scope.launch {
                        val opened = runCatching {
                            Mod69WebSource.open(context, url, title, chapter, now.cover, now.images)
                        }.getOrDefault(false)
                        if (!opened) context.toast(KMR.strings.mod69_web_failed)
                    }
                },
            ) { Text(stringResource(MR.strings.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = { asking = false }) { Text(stringResource(MR.strings.action_cancel)) }
        },
    )
}

private const val MIN_IMAGES = 3
// KMK <--
