package com.arflix.tv.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
