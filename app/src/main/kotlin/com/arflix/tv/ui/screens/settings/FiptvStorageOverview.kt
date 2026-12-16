package com.arflix.tv.ui.screens.settings

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.arflix.tv.fiptv.fiptvTap
import com.arflix.tv.player.cache.PlaybackCache
import com.arflix.tv.ui.theme.BackgroundElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * fIPTV (nach ARVIO 2.6 „Storage overview“): Größe von TV-Programm & Senderlisten, Aufnahmen,
 * Wiedergabe-Cache, Bild-Cache, anderem Cache und sonstigen Daten. Die Caches lassen sich je Teil
 * leeren; TV-Programm und Aufnahmen werden nur angezeigt (Aufnahmen löscht man in „Aufnahmen“).
 */
private enum class FiptvStoragePart(val label: String, val clearable: Boolean) {
    GUIDE("TV-Programm & Senderlisten", false),
    RECORDINGS("Aufnahmen", false),
    PLAYBACK_CACHE("Wiedergabe-Cache", true),
    IMAGE_CACHE("Bilder-Cache", true),
    OTHER_CACHE("Anderer Cache", true),
    OTHER_DATA("Sonstige App-Daten", false),
}

private fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun measure(context: Context): Map<FiptvStoragePart, Long> {
    val cache = context.cacheDir
    val playback = File(cache, "media3_playback_cache")
    val images = cache.listFiles().orEmpty().filter { it.isDirectory && (it.name.contains("image", true) || it.name.contains("coil", true)) }
    val cacheTotal = dirSize(cache)
    val playbackSize = dirSize(playback)
    val imageSize = images.sumOf { dirSize(it) }
    val dataDir = File(context.applicationInfo.dataDir)
    val databases = File(dataDir, "databases")
    val guideFiles = context.filesDir.listFiles().orEmpty()
        .filter { it.name.contains("iptv", true) || it.name.contains("epg", true) || it.name.contains("guide", true) }
    val guide = dirSize(databases) + guideFiles.sumOf { dirSize(it) }
    val recordings = runCatching { dirSize(com.arflix.tv.fiptv.rec.FiptvLibrary.storageDir(context, "recordings")) }.getOrDefault(0L)
    val allData = dirSize(context.filesDir) + dirSize(databases) + dirSize(File(dataDir, "shared_prefs"))
    return mapOf(
        FiptvStoragePart.GUIDE to guide,
        FiptvStoragePart.RECORDINGS to recordings,
        FiptvStoragePart.PLAYBACK_CACHE to playbackSize,
        FiptvStoragePart.IMAGE_CACHE to imageSize,
        FiptvStoragePart.OTHER_CACHE to (cacheTotal - playbackSize - imageSize).coerceAtLeast(0L),
        FiptvStoragePart.OTHER_DATA to (allData - guide).coerceAtLeast(0L),
    )
}

private fun clear(context: Context, part: FiptvStoragePart) {
    val cache = context.cacheDir
    when (part) {
        FiptvStoragePart.PLAYBACK_CACHE -> PlaybackCache.clear(context)
        FiptvStoragePart.IMAGE_CACHE -> {
            cache.listFiles().orEmpty()
                .filter { it.isDirectory && (it.name.contains("image", true) || it.name.contains("coil", true)) }
                .forEach { dir -> dir.listFiles().orEmpty().forEach { it.deleteRecursively() } }
            runCatching { coil.Coil.imageLoader(context).memoryCache?.clear() }
        }
        FiptvStoragePart.OTHER_CACHE -> cache.listFiles().orEmpty()
            .filterNot { it.name == "media3_playback_cache" || it.name.contains("image", true) || it.name.contains("coil", true) }
            .forEach { it.deleteRecursively() }
        else -> Unit
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FiptvStorageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf<Map<FiptvStoragePart, Long>?>(null) }
    var busy by remember { mutableStateOf<FiptvStoragePart?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        usage = withContext(Dispatchers.IO) { runCatching { measure(context) }.getOrNull() }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(usage != null) { if (usage != null) runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(620.dp).clip(RoundedCornerShape(18.dp)).background(BackgroundElevated).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Speicher", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Was fIPTV auf diesem Gerät belegt. Caches kannst du gefahrlos leeren – sie füllen sich beim Benutzen wieder.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            val current = usage
            if (current == null) {
                Text("Wird gemessen …", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
            } else {
                var firstAssigned = false
                FiptvStoragePart.entries.forEach { part ->
                    val size = current[part] ?: 0L
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(part.label, color = Color.White, fontSize = 16.sp)
                            Text(Formatter.formatShortFileSize(context, size), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                        if (part.clearable) {
                            val onClick = {
                                if (busy == null) {
                                    busy = part
                                    scope.launch {
                                        withContext(Dispatchers.IO) { runCatching { clear(context, part) } }
                                        busy = null
                                        refresh++
                                    }
                                }
                            }
                            val mod = if (!firstAssigned) { firstAssigned = true; Modifier.focusRequester(first) } else Modifier
                            Surface(
                                onClick = onClick,
                                modifier = mod.fiptvTap(onClick),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.12f),
                                    contentColor = Color.White,
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                            ) {
                                Text(if (busy == part) "Wird geleert …" else "Leeren", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(1.dp))
            Text("Zurück schließt das Fenster.", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
        }
    }
}
