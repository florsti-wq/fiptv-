package com.arflix.tv.navigation

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import com.arflix.tv.ui.components.LocalBottomBarInset
import com.arflix.tv.ui.components.LocalBottomBarHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import com.arflix.tv.ui.components.KidsNavigation
import androidx.compose.runtime.SideEffect
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arflix.tv.data.model.Category
import com.arflix.tv.data.model.MediaItem
import com.arflix.tv.data.model.MediaType
import com.arflix.tv.data.model.Profile
import com.arflix.tv.data.repository.AuthState
import com.arflix.tv.ui.screens.details.DetailsScreen
import com.arflix.tv.ui.screens.home.CategoryViewAllScreen
import com.arflix.tv.ui.screens.home.HomeScreen
import com.arflix.tv.ui.screens.login.LoginScreen
import com.arflix.tv.ui.screens.player.PlayerScreen
import com.arflix.tv.ui.screens.collections.CollectionDetailsScreen
import com.arflix.tv.ui.screens.search.SearchScreen
import com.arflix.tv.ui.screens.settings.SettingsScreen
import com.arflix.tv.ui.screens.settings.telegram.TelegramSettingsScreen
import com.arflix.tv.ui.screens.tv.live.LiveTvScreen
import com.arflix.tv.ui.screens.watchlist.WatchlistScreen
import com.arflix.tv.ui.screens.watchlist.calendar.ReleaseCalendarViewModel
import com.arflix.tv.ui.screens.profile.ProfileSelectionScreen
import com.arflix.tv.util.LocalDeviceType
import kotlinx.coroutines.delay

@Composable
private fun CalendarIdlePreload(viewModel: ReleaseCalendarViewModel, profileId: String?, content: @Composable () -> Unit) {
    var lastInteraction by remember { mutableLongStateOf(0L) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(profileId, lifecycle, lastInteraction) {
        if (profileId != null && lifecycle == Lifecycle.State.RESUMED) {
            delay(6_000)
            viewModel.preloadIdle()
        }
    }
    Box(Modifier.fillMaxSize().onPreviewKeyEvent {
        lastInteraction = android.os.SystemClock.uptimeMillis()
        false
    }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                lastInteraction = android.os.SystemClock.uptimeMillis()
            }
        }
    }) { content() }
}

/**
 * Navigation destinations
 */
sealed class Screen(val route: String) {
    data object Login : Screen("login")
    data object Home : Screen("home")
    data object Search : Screen("search")
    data object Watchlist : Screen("watchlist")
    data object CollectionDetails : Screen("collections/{catalogId}") {
        fun createRoute(catalogId: String): String {
            return "collections/${android.net.Uri.encode(catalogId)}"
        }
    }
    data object CategoryViewAll : Screen("home_category/{categoryId}") {
        fun createRoute(categoryId: String): String {
            return "home_category/${android.net.Uri.encode(categoryId)}"
        }
    }
    data object Tv : Screen("tv?channelId={channelId}&streamUrl={streamUrl}") {
        fun createRoute(channelId: String? = null, streamUrl: String? = null): String {
            if (channelId == null) return "tv"
            val enc = android.net.Uri.encode(channelId)
            val streamEnc = streamUrl?.let { android.net.Uri.encode(it) }
            return if (streamEnc != null) "tv?channelId=$enc&streamUrl=$streamEnc" else "tv?channelId=$enc"
        }
    }
    data object Settings : Screen("settings") {
        fun createRoute(autoCloudAuth: Boolean = false, initialSection: String? = null): String {
            val base = "settings"
            val params = mutableListOf<String>()
            if (autoCloudAuth) params.add("autoCloudAuth=true")
            initialSection?.let { params.add("initialSection=$it") }
            return if (params.isNotEmpty()) "$base?${params.joinToString("&")}" else base
        }
    }
    data object TelegramSettings : Screen("telegram_settings")
    data object ProfileSelection : Screen("profile_selection")

    data object Details : Screen("details/{mediaType}/{mediaId}?initialSeason={initialSeason}&initialEpisode={initialEpisode}&autoPlay={autoPlay}") {
        fun createRoute(
            mediaType: MediaType,
            mediaId: Int,
            initialSeason: Int? = null,
            initialEpisode: Int? = null,
            autoPlay: Boolean = false
        ): String {
            val base = "details/${mediaType.name.lowercase()}/$mediaId"
            val params = mutableListOf<String>()
            initialSeason?.let { params.add("initialSeason=$it") }
            initialEpisode?.let { params.add("initialEpisode=$it") }
            if (autoPlay) params.add("autoPlay=true")
            return if (params.isNotEmpty()) "$base?${params.joinToString("&")}" else base
        }
    }

    data object Player : Screen("player/{mediaType}/{mediaId}?seasonNumber={seasonNumber}&episodeNumber={episodeNumber}&tmdbSeasonNumber={tmdbSeasonNumber}&tmdbEpisodeNumber={tmdbEpisodeNumber}&kitsuId={kitsuId}&kitsuEpisodeNumber={kitsuEpisodeNumber}&imdbId={imdbId}&streamUrl={streamUrl}&preferredAddonId={preferredAddonId}&preferredSourceName={preferredSourceName}&preferredBingeGroup={preferredBingeGroup}&startPositionMs={startPositionMs}&isLiveStream={isLiveStream}&iptvSourceId={iptvSourceId}") {
        fun createRoute(
            mediaType: MediaType,
            mediaId: Int,
            seasonNumber: Int? = null,
            episodeNumber: Int? = null,
            tmdbSeasonNumber: Int? = seasonNumber,
            tmdbEpisodeNumber: Int? = episodeNumber,
            kitsuId: Int? = null,
            kitsuEpisodeNumber: Int? = null,
            imdbId: String? = null,
            streamUrl: String? = null,
            preferredAddonId: String? = null,
            preferredSourceName: String? = null,
            preferredBingeGroup: String? = null,
            startPositionMs: Long? = null,
            isLiveStream: Boolean = false,
            iptvSourceId: String? = null
        ): String {
            val base = "player/${mediaType.name.lowercase()}/$mediaId"
            val params = mutableListOf<String>()
            seasonNumber?.let { params.add("seasonNumber=$it") }
            episodeNumber?.let { params.add("episodeNumber=$it") }
            tmdbSeasonNumber?.let { params.add("tmdbSeasonNumber=$it") }
            tmdbEpisodeNumber?.let { params.add("tmdbEpisodeNumber=$it") }
            kitsuId?.let { params.add("kitsuId=$it") }
            kitsuEpisodeNumber?.let { params.add("kitsuEpisodeNumber=$it") }
            imdbId?.let { params.add("imdbId=${android.net.Uri.encode(it)}") }
            streamUrl?.let { params.add("streamUrl=${android.net.Uri.encode(it)}") }
            preferredAddonId?.let { params.add("preferredAddonId=${android.net.Uri.encode(it)}") }
            preferredSourceName?.let { params.add("preferredSourceName=${android.net.Uri.encode(it)}") }
            preferredBingeGroup?.let { params.add("preferredBingeGroup=${android.net.Uri.encode(it)}") }
            startPositionMs?.let { params.add("startPositionMs=$it") }
            if (isLiveStream) params.add("isLiveStream=true")
            iptvSourceId?.let { params.add("iptvSourceId=${android.net.Uri.encode(it)}") }
            return if (params.isNotEmpty()) "$base?${params.joinToString("&")}" else base
        }
    }
}

internal fun NavHostController.navigateToProfileSelection() {
    navigate(Screen.ProfileSelection.route) {
        // The start destination may already have been removed after profile selection.
        popUpTo(graph.id) { inclusive = false }
        launchSingleTop = true
    }
}

/** fIPTV: Player-Adresse für Anbieter-VOD und Mediathek (mit Startposition fürs Weiterschauen). */
private const val FIPTV_CATALOG_SEARCH = "fiptv_catalog_search"

private fun fiptvPlayerRoute(entry: com.arflix.tv.fiptv.FiptvResume.Entry, startPositionMs: Long?): String {
    val start = startPositionMs?.takeIf { it > 0 }
    val tmdb = entry.tmdbId
    return if (entry.kind == com.arflix.tv.fiptv.FiptvResume.Kind.EPISODE && tmdb != null) {
        Screen.Player.createRoute(
            mediaType = MediaType.TV,
            mediaId = tmdb,
            seasonNumber = entry.season,
            episodeNumber = entry.episode,
            streamUrl = entry.url,
            startPositionMs = start,
            isLiveStream = false,
        )
    } else {
        Screen.Player.createRoute(
            mediaType = MediaType.MOVIE,
            mediaId = if (entry.kind == com.arflix.tv.fiptv.FiptvResume.Kind.MOVIE) tmdb ?: 0 else 0,
            streamUrl = entry.url,
            startPositionMs = start,
            isLiveStream = false,
        )
    }
}

/** Per-destination clearance keeps the NavHost and outgoing screens at a stable width. */
@Composable
internal fun NavigationRailScreen(
    startInset: Dp,
    showRail: Boolean = true,
    bottomInset: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val inset by animateDpAsState(
        targetValue = if (showRail) startInset else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(220,
            easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "destination_rail_inset",
    )
    CompositionLocalProvider(
        LocalBottomBarInset provides if (startInset > 0.dp) bottomInset else LocalBottomBarInset.current,
        LocalBottomBarHeight provides if (startInset > 0.dp) bottomInset else LocalBottomBarHeight.current,
    ) {
        Box(Modifier.fillMaxSize().padding(start = inset)) { content() }
    }
}

/**
 * Main navigation graph
 */
@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.Login.route,
    navigationRailInset: Dp = 0.dp,
    navigationRailBottomInset: Dp = 0.dp,
    preloadedCategories: List<Category> = emptyList(),
    preloadedHeroItem: MediaItem? = null,
    preloadedHeroLogoUrl: String? = null,
    preloadedLogoCache: Map<String, String> = emptyMap(),
    currentProfile: Profile? = null,
    isCloudConnected: Boolean = false,
    onSwitchProfile: () -> Unit = {},
    onProfileSelected: (String) -> Unit = {},
    onTvFullscreenChanged: (Boolean) -> Unit = {},
    onOverlayFullscreenChanged: (Boolean) -> Unit = {},
    onSettingsSubPageChanged: (Boolean) -> Unit = {},
    onTvSubScreenChanged: (Boolean) -> Unit = {},
    onExitApp: () -> Unit = {}
) {
    // Activity-scoped results survive Home/Library navigation and remain profile-scoped internally.
    val calendarViewModel: ReleaseCalendarViewModel = hiltViewModel()
    // Live TV carries no age ratings: a kids profile loses the tab and every way into it.
    val isKidsProfile = currentProfile?.isKidsProfile == true
    SideEffect { KidsNavigation.hideLiveTv = isKidsProfile }
    val navigateTopLevel: (String) -> Unit = navigate@{ route ->
        if (isKidsProfile && route.substringBefore('?') == "tv") return@navigate
        navController.navigate(route) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // fIPTV: nächste Folge ersetzt den laufenden Player
    SideEffect {
        com.arflix.tv.fiptv.FiptvNextUp.playNext = { entry, start ->
            navController.navigate(fiptvPlayerRoute(entry, start)) {
                popUpTo(Screen.Player.route) { inclusive = true }
            }
        }
    }

    // fIPTV: zusätzliche Bereiche (Mediathek …) aus allen Bildschirmen erreichbar machen
    SideEffect {
        FiptvNav.navigator = { route ->
            if (!(isKidsProfile && (route == FiptvNav.VOD || route == FiptvNav.YOUTUBE || route == FiptvNav.SPORT))) navigateTopLevel(route)
        }
    }

    val navigateHome: () -> Unit = {
        // Pop back to the EXISTING Home entry rather than replacing it.
        //
        // navigateTopLevel uses popUpTo(Home) with inclusive = false, so Home is still on the back
        // stack while the user is on Watchlist/TV/Search. Re-navigating with inclusive = true
        // destroyed that entry, and with it the HomeViewModel that hiltViewModel() scopes to it —
        // so every return to Home rebuilt the whole screen from scratch (~550 requests, ~5s).
        //
        // popBackStack also clears everything stacked above Home, which is what the previous
        // comment here wanted (no stale Details pages); the fallback covers the case it worried
        // about, Home not being on the stack at all.
        if (!navController.popBackStack(Screen.Home.route, inclusive = false, saveState = true)) {
            navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Home.route) { inclusive = true; saveState = false }
                launchSingleTop = true
                restoreState = false
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        // Premium screen transitions — subtle fade + slight depth push.
        // Netflix TV uses ~250ms fade; this is tuned for Android TV's 60fps.
        // Pure crossfade — no horizontal slides (those feel mobile, not TV).
        // Netflix TV uses ~250ms crossfade for all screen transitions.
        enterTransition = { fadeIn(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) },
        exitTransition = { fadeOut(androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) },
        popEnterTransition = { fadeIn(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) },
        popExitTransition = { fadeOut(androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    ) {
        // Login screen
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        // fIPTV: Filme und Serien des IPTV-Anbieters
        composable(FiptvNav.VOD) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                com.arflix.tv.fiptv.vod.VodScreen(
                    onPlay = { entry, start -> navController.navigate(fiptvPlayerRoute(entry, start)) },
                    onOpenDetails = { type, id -> navController.navigate(Screen.Details.createRoute(type, id)) },
                )
            }
        }

        // fIPTV: Sport (Bundesliga, Champions League)
        composable(FiptvNav.SPORT) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                com.arflix.tv.fiptv.sport.SportScreen(
                    onPlayChannel = { ch ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                mediaType = MediaType.MOVIE,
                                mediaId = 0,
                                streamUrl = ch.streamUrl,
                                preferredSourceName = ch.name,
                                isLiveStream = true,
                                iptvSourceId = com.arflix.tv.ui.screens.tv.live.channelPlaylistId(ch.id),
                            )
                        )
                    },
                    onPlayStream = { title, url ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                mediaType = MediaType.MOVIE,
                                mediaId = 0,
                                streamUrl = url,
                                preferredSourceName = title,
                                isLiveStream = true,
                            )
                        )
                    },
                )
            }
        }

        // fIPTV: YouTube (offizieller Player)
        composable(FiptvNav.YOUTUBE) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                com.arflix.tv.fiptv.youtube.YouTubeScreen(onFullscreenChanged = onOverlayFullscreenChanged)
            }
        }

        // fIPTV: Mediatheken
        composable(FiptvNav.MEDIATHEK) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                com.arflix.tv.fiptv.mediathek.MediathekScreen(
                    onPlay = { entry, start -> navController.navigate(fiptvPlayerRoute(entry, start)) },
                    // fIPTV: Kinder-Sender live (nur im Kinderprofil sichtbar)
                    onPlayChannel = { ch ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                mediaType = MediaType.MOVIE,
                                mediaId = 0,
                                streamUrl = ch.streamUrl,
                                preferredSourceName = ch.name,
                                isLiveStream = true,
                                iptvSourceId = com.arflix.tv.ui.screens.tv.live.channelPlaylistId(ch.id),
                            )
                        )
                    },
                )
            }
        }

        // Home screen
        composable(Screen.Home.route) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
              CalendarIdlePreload(calendarViewModel, currentProfile?.id) {
                HomeScreen(
                    preloadedCategories = preloadedCategories,
                    preloadedHeroItem = preloadedHeroItem,
                    preloadedHeroLogoUrl = preloadedHeroLogoUrl,
                    preloadedLogoCache = preloadedLogoCache,
                    currentProfile = currentProfile,
                    onNavigateToDetails = { mediaType, mediaId, initialSeason, initialEpisode, autoPlay ->
                        navController.navigate(Screen.Details.createRoute(mediaType, mediaId, initialSeason, initialEpisode, autoPlay))
                    },
                    onNavigateToCollection = { catalogId ->
                        navController.navigate(Screen.CollectionDetails.createRoute(catalogId))
                    },
                    onNavigateToCategory = { categoryId ->
                        if (categoryId == com.arflix.tv.ui.screens.home.HOME_WATCHLIST_ROW_ID) {
                            // "View all" means this watchlist, not a previously restored server/calendar tab.
                            navController.navigate(Screen.Watchlist.route) {
                                popUpTo(Screen.Home.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = false
                            }
                        } else navController.navigate(Screen.CategoryViewAll.createRoute(categoryId))
                    },
                    onNavigateToSearch = {
                        navigateTopLevel(Screen.Search.route)
                    },
                    onNavigateToWatchlist = {
                        navigateTopLevel(Screen.Watchlist.route)
                    },
                    onNavigateToTv = { channelId, streamUrl ->
                        navigateTopLevel(Screen.Tv.createRoute(channelId, streamUrl))
                    },
                    onNavigateToPlayer = { mediaType, mediaId, streamUrl, preferredAddonId, preferredSourceName ->
                        navController.navigate(
                            Screen.Player.createRoute(
                                mediaType = mediaType,
                                mediaId = mediaId,
                                streamUrl = streamUrl,
                                preferredAddonId = preferredAddonId,
                                preferredSourceName = preferredSourceName,
                                isLiveStream = true
                            )
                        )
                    },
                    onNavigateToSettings = {
                        navigateTopLevel(Screen.Settings.route)
                    },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onExitApp = onExitApp
                )
              }
            }
        }

        // Search screen
        composable(Screen.Search.route) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                if (isKidsProfile) {
                    SearchScreen(
                        currentProfile = currentProfile,
                        onNavigateToDetails = { mediaType, mediaId ->
                            navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                        },
                        onNavigateToHome = { navigateHome() },
                        onNavigateToWatchlist = { navigateTopLevel(Screen.Watchlist.route) },
                        onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                        onNavigateToSettings = { navigateTopLevel(Screen.Settings.route) },
                        onSwitchProfile = {
                            onSwitchProfile()
                            navController.navigateToProfileSelection()
                        },
                        onBack = { navigateHome() }
                    )
                } else {
                    // fIPTV: Suche über alles (TV-Programm, Sender, Anbieter-VOD, Mediathek, YouTube)
                    com.arflix.tv.fiptv.search.FiptvSearchScreen(
                        onTuneChannel = { channelId ->
                            navController.navigate(Screen.Tv.createRoute(channelId)) {
                                popUpTo(Screen.Home.route) { saveState = false }
                                launchSingleTop = true
                                restoreState = false
                            }
                        },
                        onPlay = { entry, start -> navController.navigate(fiptvPlayerRoute(entry, start)) },
                        onOpenCatalogSearch = { navController.navigate(FIPTV_CATALOG_SEARCH) },
                        onOpenDetails = { mediaType, mediaId -> navController.navigate(Screen.Details.createRoute(mediaType, mediaId)) },
                    )
                }
            }
        }

        // fIPTV: bisherige Katalogsuche (Filme & Serien über Streaming-Kataloge)
        composable(FIPTV_CATALOG_SEARCH) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                SearchScreen(
                    currentProfile = currentProfile,
                    onNavigateToDetails = { mediaType, mediaId ->
                        navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                    },
                    onNavigateToHome = { navigateHome() },
                    onNavigateToWatchlist = { navigateTopLevel(Screen.Watchlist.route) },
                    onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                    onNavigateToSettings = { navigateTopLevel(Screen.Settings.route) },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onBack = { navigateHome() }
                )
            }
        }

        // Watchlist screen
        composable(Screen.Watchlist.route) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                DisposableEffect(calendarViewModel) {
                    calendarViewModel.onVisible()
                    onDispose { calendarViewModel.onHidden() }
                }
                WatchlistScreen(
                    calendarViewModel = calendarViewModel,
                    onCalendarOpenRelease = { release ->
                        navController.navigate(Screen.Details.createRoute(release.media.mediaType, release.media.id,
                            release.seasonNumber, release.episodeNumber))
                    },
                    currentProfile = currentProfile,
                    onNavigateToDetails = { mediaType, mediaId ->
                        navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                    },
                    onNavigateToHome = { navigateHome() },
                    onNavigateToSearch = { navigateTopLevel(Screen.Search.route) },
                    onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                    onNavigateToSettings = { section ->
                        navigateTopLevel(Screen.Settings.createRoute(initialSection = section))
                    },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onBack = { navigateHome() }
                )
            }
        }

        // fIPTV: Meine Filme (Heimserver)
        composable(FiptvNav.MYFILMS) {
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
                DisposableEffect(calendarViewModel) {
                    calendarViewModel.onVisible()
                    onDispose { calendarViewModel.onHidden() }
                }
                WatchlistScreen(
                    calendarViewModel = calendarViewModel,
                    onCalendarOpenRelease = { release ->
                        navController.navigate(Screen.Details.createRoute(release.media.mediaType, release.media.id,
                            release.seasonNumber, release.episodeNumber))
                    },
                    currentProfile = currentProfile,
                    onNavigateToDetails = { mediaType, mediaId ->
                        navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                    },
                    onNavigateToHome = { navigateHome() },
                    onNavigateToSearch = { navigateTopLevel(Screen.Search.route) },
                    onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                    onNavigateToSettings = { section ->
                        navigateTopLevel(Screen.Settings.createRoute(initialSection = section))
                    },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onBack = { navigateHome() },
                    fiptvMyFilms = true
                )
            }
        }

        // TV screen
        composable(
            route = Screen.Tv.route,
            arguments = listOf(
                navArgument("channelId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("streamUrl") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            var tvHasSubScreen by remember { mutableStateOf(false) }
            var tvFullscreen by remember { mutableStateOf(false) }
            NavigationRailScreen(navigationRailInset, showRail = !tvHasSubScreen && !tvFullscreen, bottomInset = navigationRailBottomInset) {
                val initialChannelId = backStackEntry.arguments?.getString("channelId")
                val initialStreamUrl = backStackEntry.arguments?.getString("streamUrl")
                if (isKidsProfile) {
                    LaunchedEffect(Unit) { navigateHome() }
                    return@NavigationRailScreen
                }
                // fIPTV: TV-Startseite (wie Haven) vor Programmführer und Senderliste
                val fiptvFromStart = initialChannelId == null && initialStreamUrl == null && com.arflix.tv.fiptv.FiptvStartLive.startPage
                var fiptvShowStart by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(fiptvFromStart) }
                if (fiptvShowStart) {
                    com.arflix.tv.ui.screens.tv.live.FiptvTvStartScreen(
                        onTune = { channelId -> navController.navigate(Screen.Tv.createRoute(channelId)) },
                        onOpenGuide = { category ->
                            com.arflix.tv.fiptv.FiptvStartLive.oneShotCategory = category
                            fiptvShowStart = false
                        },
                        onBack = { navigateHome() },
                    )
                    return@NavigationRailScreen
                }
                LiveTvScreen(
                    currentProfile = currentProfile,
                    initialChannelId = initialChannelId,
                    initialStreamUrl = initialStreamUrl,
                    onFullscreenChanged = { tvFullscreen = it; onTvFullscreenChanged(it) },
                    onSubScreenChanged = { tvHasSubScreen = it; onTvSubScreenChanged(it) },
                    onNavigateToHome = { navigateHome() },
                    onNavigateToSearch = { navigateTopLevel(Screen.Search.route) },
                    onNavigateToWatchlist = { navigateTopLevel(Screen.Watchlist.route) },
                    onNavigateToSettings = { navigateTopLevel(Screen.Settings.route) },
                    onNavigateToIptvSettings = { navigateTopLevel(Screen.Settings.createRoute(initialSection = "iptv")) },
                    onNavigateToDetails = { mediaType, mediaId ->
                        navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                    },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onBack = { if (fiptvFromStart) fiptvShowStart = true else navController.popBackStack() }
                )
            }
        }

        // Settings screen
        composable(
            route = "settings?autoCloudAuth={autoCloudAuth}&initialSection={initialSection}&installPackUrl={installPackUrl}&installAddonUrl={installAddonUrl}",
            arguments = listOf(
                navArgument("autoCloudAuth") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("initialSection") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("installPackUrl") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("installAddonUrl") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            var settingsHasSubPage by remember { mutableStateOf(false) }
            NavigationRailScreen(navigationRailInset, showRail = !settingsHasSubPage, bottomInset = navigationRailBottomInset) {
                val autoCloudAuth = backStackEntry.arguments?.getBoolean("autoCloudAuth") ?: false
                val initialSection = backStackEntry.arguments?.getString("initialSection")
                val installPackUrl = backStackEntry.arguments?.getString("installPackUrl")
                val installAddonUrl = backStackEntry.arguments?.getString("installAddonUrl")
                SettingsScreen(
                    currentProfile = currentProfile,
                    autoStartCloudAuth = autoCloudAuth,
                    initialSection = initialSection,
                    installPackUrl = installPackUrl,
                    installAddonUrl = installAddonUrl,
                    onNavigateToHome = { navigateHome() },
                    onNavigateToSearch = { navigateTopLevel(Screen.Search.route) },
                    onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                    onNavigateToWatchlist = { navigateTopLevel(Screen.Watchlist.route) },
                    onNavigateToTelegramSettings = { navController.navigate(Screen.TelegramSettings.route) },
                    onSwitchProfile = {
                        onSwitchProfile()
                        navController.navigateToProfileSelection()
                    },
                    onBack = {
                        if (currentProfile == null) {
                            navController.navigateToProfileSelection()
                        } else {
                            navController.popBackStack()
                        }
                    },
                    onSubPageChanged = { settingsHasSubPage = it; onSettingsSubPageChanged(it) }
                )
            }
        }

        // Telegram settings screen
        composable(Screen.TelegramSettings.route) {
            TelegramSettingsScreen(onBack = { navController.popBackStack() })
        }

        // Profile selection screen
        composable(Screen.ProfileSelection.route) {
            ProfileSelectionScreen(
                onProfileSelected = { profileId ->
                    onProfileSelected(profileId)
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.ProfileSelection.route) { inclusive = true }
                    }
                    // fIPTV: Start direkt mit dem zuletzt gesehenen Sender (Einstellung)
                    com.arflix.tv.fiptv.FiptvStartLive.channelForStartup()?.let { last ->
                        navController.navigate(Screen.Tv.createRoute(last)) { launchSingleTop = true }
                    }
                },
                onShowAddProfile = { /* Handled internally by ProfileSelectionScreen */ },
                isCloudConnected = isCloudConnected
            )
        }

        // Details screen
        composable(
            route = Screen.CollectionDetails.route,
            arguments = listOf(navArgument("catalogId") { type = NavType.StringType })
        ) { backStackEntry ->
            val catalogId = backStackEntry.arguments?.getString("catalogId").orEmpty()
            if (catalogId.isBlank()) {
                navigateHome()
                return@composable
            }
            CollectionDetailsScreen(
                catalogId = catalogId,
                currentProfile = currentProfile,
                onNavigateToDetails = { mediaType, mediaId ->
                    navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                },
                onNavigateToPlayer = { mediaType, mediaId, streamUrl, preferredAddonId, preferredSourceName ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            mediaType = mediaType,
                            mediaId = mediaId,
                            streamUrl = streamUrl,
                            preferredAddonId = preferredAddonId,
                            preferredSourceName = preferredSourceName,
                            isLiveStream = true
                        )
                    )
                },
                onNavigateToHome = { navigateHome() },
                onNavigateToSearch = { navigateTopLevel(Screen.Search.route) },
                onNavigateToWatchlist = { navigateTopLevel(Screen.Watchlist.route) },
                onNavigateToTv = { navigateTopLevel(Screen.Tv.createRoute()) },
                onNavigateToSettings = { navigateTopLevel(Screen.Settings.route) },
                onBack = { navController.popBackStack() }
            )
        }

        // Home row "View all" grid. Shares Home's ViewModel so the row's pages and
        // pagination state live in one place (Home stays on the back stack underneath).
        composable(
            route = Screen.CategoryViewAll.route,
            arguments = listOf(navArgument("categoryId") { type = NavType.StringType })
        ) { backStackEntry ->
            val categoryId = backStackEntry.arguments?.getString("categoryId").orEmpty()
            val homeEntry = remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(Screen.Home.route) }.getOrNull()
            }
            if (categoryId.isBlank() || homeEntry == null) {
                LaunchedEffect(Unit) { navController.popBackStack() }
                return@composable
            }
            CategoryViewAllScreen(
                categoryId = categoryId,
                viewModel = hiltViewModel(homeEntry),
                onNavigateToDetails = { mediaType, mediaId ->
                    navController.navigate(Screen.Details.createRoute(mediaType, mediaId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        // Details screen
        composable(
            route = Screen.Details.route,
            arguments = listOf(
                navArgument("mediaType") { type = NavType.StringType },
                navArgument("mediaId") { type = NavType.IntType },
                navArgument("initialSeason") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("initialEpisode") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("autoPlay") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val mediaTypeStr = backStackEntry.arguments?.getString("mediaType") ?: "movie"
            val mediaId = backStackEntry.arguments?.getInt("mediaId") ?: 0
            // Negative ids are native addon items (see AddonNativeCatalog).
            if (mediaId == 0) {
                navigateHome()
                return@composable
            }
            val initialSeason = backStackEntry.arguments?.getInt("initialSeason")?.takeIf { it >= 0 }
            val initialEpisode = backStackEntry.arguments?.getInt("initialEpisode")?.takeIf { it >= 0 }
            val autoPlayArg = backStackEntry.arguments?.getBoolean("autoPlay") ?: false
            val autoPlayHandled = backStackEntry.savedStateHandle.get<Boolean>("autoPlayHandled") ?: false
            val autoPlay = autoPlayArg && !autoPlayHandled
            val mediaType = if (mediaTypeStr == "tv") MediaType.TV else MediaType.MOVIE

            // fIPTV: Platz für die Leiste links, sonst liegt sie über Titel und Kacheln
            NavigationRailScreen(navigationRailInset, bottomInset = navigationRailBottomInset) {
            DetailsScreen(
                onFullscreenChanged = onOverlayFullscreenChanged,
                mediaType = mediaType,
                mediaId = mediaId,
                initialSeason = initialSeason,
                initialEpisode = initialEpisode,
                autoPlay = autoPlay,
                onAutoPlayHandled = {
                    backStackEntry.savedStateHandle["autoPlayHandled"] = true
                },
                currentProfile = currentProfile,
                onNavigateToPlayer = { type, id, identity, imdbId, url, preferredAddonId, preferredSourceName, startPositionMs, iptvSourceId ->
                    navController.navigate(
                        Screen.Player.createRoute(
                            mediaType = type,
                            mediaId = id,
                            seasonNumber = identity?.displaySeason,
                            episodeNumber = identity?.displayEpisode,
                            tmdbSeasonNumber = identity?.tmdbSeason,
                            tmdbEpisodeNumber = identity?.tmdbEpisode,
                            kitsuId = identity?.kitsuId,
                            kitsuEpisodeNumber = identity?.kitsuEpisode,
                            imdbId = imdbId,
                            streamUrl = url,
                            preferredAddonId = preferredAddonId,
                            preferredSourceName = preferredSourceName,
                            startPositionMs = startPositionMs,
                            iptvSourceId = iptvSourceId
                        )
                    ) {
                        if (autoPlayArg) {
                            popUpTo(Screen.Details.route) { inclusive = true }
                        }
                    }
                },
                onNavigateToDetails = { type, id ->
                    navController.navigate(Screen.Details.createRoute(type, id))
                },
                onNavigateToCollection = { catalogId ->
                    navController.navigate(Screen.CollectionDetails.createRoute(catalogId))
                },
                onNavigateToHome = {
                    navigateHome()
                },
                onNavigateToSearch = {
                    navigateTopLevel(Screen.Search.route)
                },
                onNavigateToTv = {
                    navigateTopLevel(Screen.Tv.createRoute())
                },
                onNavigateToWatchlist = {
                    navigateTopLevel(Screen.Watchlist.route)
                },
                onNavigateToSettings = {
                    navigateTopLevel(Screen.Settings.route)
                },
                onSwitchProfile = {
                    onSwitchProfile()
                    navController.navigate(Screen.ProfileSelection.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
            }
        }

        // Player screen
        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument("mediaType") { type = NavType.StringType },
                navArgument("mediaId") { type = NavType.IntType },
                navArgument("seasonNumber") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("episodeNumber") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("tmdbSeasonNumber") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("tmdbEpisodeNumber") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("kitsuId") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("kitsuEpisodeNumber") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("imdbId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("streamUrl") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("preferredAddonId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("preferredSourceName") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("preferredBingeGroup") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("startPositionMs") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("isLiveStream") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("iptvSourceId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            ),
            exitTransition = { ExitTransition.None },
            popExitTransition = { ExitTransition.None }
        ) { backStackEntry ->
            val mediaTypeStr = backStackEntry.arguments?.getString("mediaType") ?: "movie"
            val mediaId = backStackEntry.arguments?.getInt("mediaId") ?: 0
            val seasonNumber = backStackEntry.arguments?.getInt("seasonNumber")?.takeIf { it >= 0 }
            val episodeNumber = backStackEntry.arguments?.getInt("episodeNumber")?.takeIf { it >= 0 }
            val tmdbSeasonNumber = backStackEntry.arguments?.getInt("tmdbSeasonNumber")?.takeIf { it >= 0 }
                ?: seasonNumber
            val tmdbEpisodeNumber = backStackEntry.arguments?.getInt("tmdbEpisodeNumber")?.takeIf { it >= 0 }
                ?: episodeNumber
            val kitsuId = backStackEntry.arguments?.getInt("kitsuId")?.takeIf { it > 0 }
            val kitsuEpisodeNumber = backStackEntry.arguments?.getInt("kitsuEpisodeNumber")?.takeIf { it > 0 }
            val imdbId = backStackEntry.arguments?.getString("imdbId")?.takeIf { it.isNotBlank() }
            val streamUrl = backStackEntry.arguments?.getString("streamUrl")?.takeIf { it.isNotEmpty() }
            val preferredAddonId = backStackEntry.arguments?.getString("preferredAddonId")?.takeIf { it.isNotBlank() }
            val preferredSourceName = backStackEntry.arguments?.getString("preferredSourceName")?.takeIf { it.isNotBlank() }
            val preferredBingeGroup = backStackEntry.arguments?.getString("preferredBingeGroup")?.takeIf { it.isNotBlank() }
            val startPositionMs = backStackEntry.arguments?.getLong("startPositionMs")?.takeIf { it >= 0L }
            val isLiveStream = backStackEntry.arguments?.getBoolean("isLiveStream") ?: false
            val iptvSourceId = backStackEntry.arguments?.getString("iptvSourceId")?.takeIf { it.isNotBlank() }
            val mediaType = if (mediaTypeStr == "tv") MediaType.TV else MediaType.MOVIE

            PlayerScreen(
                mediaType = mediaType,
                mediaId = mediaId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                tmdbSeasonNumber = tmdbSeasonNumber,
                tmdbEpisodeNumber = tmdbEpisodeNumber,
                kitsuId = kitsuId,
                kitsuEpisodeNumber = kitsuEpisodeNumber,
                imdbId = imdbId,
                streamUrl = streamUrl,
                preferredAddonId = preferredAddonId,
                preferredSourceName = preferredSourceName,
                preferredBingeGroup = preferredBingeGroup,
                startPositionMs = startPositionMs,
                isLiveStream = isLiveStream,
                iptvSourceId = iptvSourceId,
                onBack = { navController.popBackStack() },
                onPlayNext = { nextIdentity, nextPreferredAddonId, nextPreferredSourceName, nextPreferredBingeGroup ->
                    // Navigate to next episode
                    navController.navigate(
                        Screen.Player.createRoute(
                            mediaType = mediaType,
                            mediaId = mediaId,
                            seasonNumber = nextIdentity.displaySeason,
                            episodeNumber = nextIdentity.displayEpisode,
                            tmdbSeasonNumber = nextIdentity.tmdbSeason,
                            tmdbEpisodeNumber = nextIdentity.tmdbEpisode,
                            kitsuId = nextIdentity.kitsuId,
                            kitsuEpisodeNumber = nextIdentity.kitsuEpisode,
                            preferredAddonId = nextPreferredAddonId,
                            preferredSourceName = nextPreferredSourceName,
                            preferredBingeGroup = nextPreferredBingeGroup
                        )
                    ) {
                        popUpTo(Screen.Player.route) { inclusive = true }
                    }
                }
            )
        }
    }

    // fIPTV: Tor-Hinweise für gefolgte Teams (nicht im Kinderprofil)
    com.arflix.tv.fiptv.sport.FiptvGoalAlertHost(enabled = !isKidsProfile)
    com.arflix.tv.fiptv.FiptvSleepWarning()
    // fIPTV: aktuelle Seite fürs Beenden-Protokoll
    androidx.compose.runtime.DisposableEffect(navController) {
        val l = androidx.navigation.NavController.OnDestinationChangedListener { _, d, _ ->
            com.arflix.tv.fiptv.FiptvExitLog.screen(d.route?.substringBefore('/')?.substringBefore('?') ?: "?")
        }
        navController.addOnDestinationChangedListener(l)
        onDispose { navController.removeOnDestinationChangedListener(l) }
    }
    com.arflix.tv.fiptv.FiptvTitleWordsDialog()
    com.arflix.tv.fiptv.FiptvThemePickerDialog()
    com.arflix.tv.fiptv.FiptvDlnaDialog()
    com.arflix.tv.fiptv.FiptvTrailerMixHost(onOpenDetails = { type, id -> navController.navigate(Screen.Details.createRoute(type, id)) })

    // fIPTV: Hinweis kurz vor gemerkten Sendungen (nicht im Kinderprofil)
    com.arflix.tv.fiptv.reminders.FiptvReminderHost(enabled = !isKidsProfile) { channelId ->
        val onTv = navController.currentDestination?.route?.substringBefore('?') == "tv"
        if (onTv) {
            com.arflix.tv.fiptv.reminders.FiptvReminders.requestTune(channelId)
        } else {
            navController.navigate(Screen.Tv.createRoute(channelId)) {
                popUpTo(Screen.Home.route) { saveState = false }
                launchSingleTop = true
                restoreState = false
            }
        }
    }
}
