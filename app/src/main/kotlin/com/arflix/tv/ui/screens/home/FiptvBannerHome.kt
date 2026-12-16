package com.arflix.tv.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.repeatOnLifecycle
import com.arflix.tv.data.model.Category
import com.arflix.tv.data.model.MediaItem
import com.arflix.tv.fiptv.FiptvBanner

/** fIPTV: die Seiten des Banners „Für dich“ auf der Karten-Startseite (eigene Funktion, damit HomeScreen klein bleibt). */
@Composable
internal fun rememberFiptvBannerSlides(
    enabled: Boolean,
    categories: List<Category>,
    popular: MediaItem?,
    viewModel: HomeViewModel,
    profileId: String?,
): List<FiptvBanner.Slide> {
    val context = LocalContext.current
    LaunchedEffect(Unit) { FiptvBanner.load(context) }
    var teamGame by remember(profileId) { mutableStateOf<MediaItem?>(null) }
    val teamOn = FiptvBanner.isOn(FiptvBanner.Kind.TEAM_GAME)
    LaunchedEffect(enabled, profileId, teamOn) {
        if (!enabled || !teamOn) { teamGame = null; return@LaunchedEffect }
        while (true) {
            teamGame = runCatching { FiptvBanner.teamGame(context, viewModel.fiptvSportTeamsKey()) }.getOrNull()
            kotlinx.coroutines.delay(5 * 60_000L)
        }
    }
    val watchlist by viewModel.fiptvBannerWatchlist.collectAsState()
    val disabled = FiptvBanner.disabled
    return remember(enabled, categories, watchlist, teamGame, popular, disabled) {
        if (!enabled) emptyList() else FiptvBanner.build(categories, watchlist, teamGame, popular, emptyList())
    }
}

/**
 * ARVIO 2.6: Kommt man nach langer Pause zurück (TV über Nacht aus, 10 Minuten ohne Taste), springt
 * die Startseite an den Anfang und lädt neu. Solange sie offen ist und niemand blättert, werden
 * Weiterschauen und Merkliste alle 10 Minuten aufgefrischt.
 */
@Composable
internal fun FiptvHomeAutoRefresh(
    viewModel: HomeViewModel,
    focusState: HomeFocusState,
    categories: () -> List<Category>,
    hasBillboard: () -> Boolean,
    profileId: String?,
) {
    val longPauseReturns by viewModel.longPauseReturns.collectAsState()
    var applied by androidx.compose.runtime.saveable.rememberSaveable(profileId) { mutableStateOf(longPauseReturns) }
    var resetWhileIdle by remember { mutableStateOf(false) }
    val latestCategories by androidx.compose.runtime.rememberUpdatedState(categories)
    val latestHasBillboard by androidx.compose.runtime.rememberUpdatedState(hasBillboard)
    val backToStart = {
        focusState.billboardSlide = 0
        focusState.returnToStart(latestCategories(), android.os.SystemClock.elapsedRealtime(), latestHasBillboard())
    }
    LaunchedEffect(longPauseReturns) {
        if (longPauseReturns == applied) return@LaunchedEffect
        applied = longPauseReturns
        if (resetWhileIdle) resetWhileIdle = false else backToStart()
        viewModel.refreshAfterLongPause()
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                if (viewModel.deviceIdleForMs() >= com.arflix.tv.data.repository.IdleReturnCoordinator.LONG_PAUSE_MS) {
                    if (!resetWhileIdle) {
                        resetWhileIdle = true
                        backToStart()
                        viewModel.refreshAfterLongPause()
                    }
                } else if (android.os.SystemClock.elapsedRealtime() - focusState.lastNavEventTime > 5_000L) {
                    viewModel.refreshWhileVisible()
                }
            }
        }
    }
}
