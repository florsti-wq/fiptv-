package com.arflix.tv.ui.screens.tv.live

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.exoplayer.ExoPlayer
import com.arflix.tv.data.model.IptvProgram

/*
 * fIPTV-Zusätze für Live TV (wie mtivi): Spielinfos im Player, Programmführer-Tag, Chromecast/DLNA,
 * Bildrate. Ausgelagert, weil die Live-TV-Funktion sonst die Größengrenze der JVM überschreitet.
 */

@Stable
internal class FiptvLiveExtras(val castManager: com.arflix.tv.cast.CastManager) {
    var matchPanel by mutableStateOf<Pair<String, Long>?>(null)
    var dayPickerOpen by mutableStateOf(false)
    var castPending by mutableStateOf<Pair<String, String>?>(null)
}

@Composable
internal fun rememberFiptvLiveExtras(): FiptvLiveExtras {
    val context = LocalContext.current
    val extras = remember(context) {
        FiptvLiveExtras(dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext,
            com.arflix.tv.cast.CastManagerEntryPoint::class.java).castManager())
    }
    LaunchedEffect(Unit) { com.arflix.tv.fiptv.live.FiptvGuideView.init(context) }
    return extras
}

@Composable
internal fun FiptvLiveExtrasEffects(extras: FiptvLiveExtras, exoPlayer: ExoPlayer, activity: Activity?) {
    val context = LocalContext.current
    // Bildrate des Fernsehers an den Sender anpassen
    DisposableEffect(exoPlayer, activity) {
        com.arflix.tv.fiptv.player.FiptvPicture.init(context)
        val cleanup = com.arflix.tv.fiptv.player.FiptvPicture.attachFrameRate(activity, exoPlayer)
        onDispose { cleanup() }
    }
    LaunchedEffect(com.arflix.tv.fiptv.player.FiptvPicture.matchFrameRate) {
        if (!com.arflix.tv.fiptv.player.FiptvPicture.matchFrameRate) activity?.let { runCatching { com.arflix.tv.util.FrameRateUtils.restoreOriginalMode(it) } }
    }
    // Chromecast: sobald verbunden, den Sender laden
    val castState by extras.castManager.castState.collectAsState()
    LaunchedEffect(castState, extras.castPending) {
        val pending = extras.castPending ?: return@LaunchedEffect
        if (castState is com.arflix.tv.cast.CastManager.CastState.Casting) {
            // Chromecast kann kein reines MPEG-TS: bei Xtream-Sendern die HLS-Variante nehmen
            val url = pending.first.replace(Regex("(/live/[^?]+?)\\.ts(\\?|$)"), "$1.m3u8$2")
            exoPlayer.pause()
            extras.castManager.loadMedia(url = url, title = pending.second, imageUrl = null,
                mimeType = if (url.contains(".m3u8")) "application/x-mpegURL" else "video/mp2t", positionMs = 0L)
            extras.castPending = null
        }
    }
}

/** Zusätzliche Zeilen im Ton-und-Bild-Menü. */
internal fun fiptvLiveExtraRows(
    extras: FiptvLiveExtras,
    context: Context,
    isTouch: Boolean,
    exoPlayer: ExoPlayer,
    streamUrl: String?,
    channelName: String,
    now: IptvProgram?,
    closePicker: () -> Unit,
): List<LiveFxRow> = buildList {
    if (isTouch && streamUrl != null) {
        add(LiveFxRow(label = { "Auf Fernseher streamen (DLNA)" }, active = { false }, onClick = {
            closePicker()
            exoPlayer.pause()
            com.arflix.tv.fiptv.FiptvDlna.request = Triple(streamUrl, channelName, "video/mp2t")
        }))
        add(LiveFxRow(label = { "Auf Chromecast streamen" }, active = { false }, onClick = {
            closePicker()
            extras.castPending = streamUrl to channelName
            runCatching {
                extras.castManager.initialize(isMobile = true)
                val dialog = androidx.mediarouter.app.MediaRouteChooserDialog(context)
                dialog.routeSelector = extras.castManager.getRouteSelector()
                dialog.show()
            }
        }))
    }
    if (now != null && com.arflix.tv.fiptv.sport.FiptvLiveMatchInfo.looksLikeSport(now.title, channelName)) {
        add(LiveFxRow(label = { "Spielinfos anzeigen (Stand, Ereignisse, Statistik)" }, active = { false }, onClick = {
            closePicker()
            extras.matchPanel = now.title to now.startUtcMillis
        }))
    }
}

@Composable
internal fun FiptvLiveExtrasOverlays(extras: FiptvLiveExtras, isFullScreen: Boolean, onClosed: () -> Unit) {
    extras.matchPanel?.let { (title, start) ->
        if (isFullScreen) com.arflix.tv.fiptv.sport.FiptvLiveMatchPanel(title, start, onClose = {
            extras.matchPanel = null
            onClosed()
        })
    }
    if (extras.dayPickerOpen) FiptvGuideDayPicker(onDismiss = { extras.dayPickerOpen = false })
}
