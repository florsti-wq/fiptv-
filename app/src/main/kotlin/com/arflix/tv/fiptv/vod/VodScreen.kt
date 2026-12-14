package com.arflix.tv.fiptv.vod

import com.arflix.tv.fiptv.fiptvTap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.arflix.tv.fiptv.FiptvResume
import com.arflix.tv.fiptv.ProgressBar
import com.arflix.tv.fiptv.ResumeRow
import com.arflix.tv.util.LocalDeviceType

private val Bg: Color get() = com.arflix.tv.ui.theme.BackgroundDark
private val Panel: Color get() = com.arflix.tv.fiptv.FiptvTheme.panelOr(Color(0xFF14161C))
private val Muted = Color(0xFFA0A6B4)
private val Accent: Color get() = com.arflix.tv.fiptv.FiptvTheme.accentOr(Color(0xFF4F7CFF))

/**
 * fIPTV: Filme und Serien des IPTV-Anbieters, getrennt von TMDB/Addons.
 * Links Kategorien des Anbieters, rechts Plakate. Serien öffnen Staffeln und Folgen.
 */
@Composable
fun VodScreen(
    /** Abspielen; zweiter Wert = Startposition (Weiterschauen) */
    onPlay: (entry: FiptvResume.Entry, startPositionMs: Long?) -> Unit,
    /** Detailseite (Beschreibung + Quellenwahl, Anbieter zuerst) – nur mit TMDB-Nummer vom Anbieter */
    onOpenDetails: (com.arflix.tv.data.model.MediaType, Int) -> Unit = { _, _ -> },
    viewModel: VodViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resumeChanges by FiptvResume.changes.collectAsStateWithLifecycle()
    val resume = remember(resumeChanges, state.accountIndex) { viewModel.resumeEntries() }
    val isTouch = LocalDeviceType.current.isTouchDevice()
    val context = androidx.compose.ui.platform.LocalContext.current
    // fIPTV: aus der „Suche über alles“ gewählte Serie öffnen, sobald der Anbieter geladen ist
    LaunchedEffect(state.categories.isNotEmpty()) {
        if (state.categories.isNotEmpty()) com.arflix.tv.fiptv.search.FiptvSearchBridge.takeSeries()?.let { viewModel.openSeries(it) }
    }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    BackHandler(enabled = state.openSeries != null) { viewModel.closeSeries() }
    // fIPTV: Zurück leert zuerst die VOD-Suche
    BackHandler(enabled = state.openSeries == null && state.query.isNotEmpty()) { viewModel.setQuery("") }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(start = 32.dp, end = 24.dp, top = 20.dp)
    ) {
        // ---------- links: Umschalter und Kategorien ----------
        Column(modifier = Modifier.width(230.dp).fillMaxHeight()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Filme", !state.series, { viewModel.setSeries(false) }, Modifier.focusRequester(firstFocus))
                Pill("Serien", state.series, { viewModel.setSeries(true) })
            }
            Spacer(Modifier.height(8.dp))
            // fIPTV: Suche nur im VOD-Bereich (Filme bzw. Serien des Anbieters, alle Kategorien)
            VodSearchField(state.query, if (state.series) "Serien suchen" else "Filme suchen", { viewModel.setQuery(it) }, { viewModel.setQuery(state.query, immediate = true) })
            Spacer(Modifier.height(8.dp))
            // fIPTV (wie mtivi): Trailer nach Stimmung
            Pill("🎬 Trailer-Mix", false, { com.arflix.tv.fiptv.FiptvTrailerMixBus.open = true })
            if (state.accounts.size > 1) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(state.accounts) { i, a ->
                        Pill(a.name.ifBlank { "Anbieter ${i + 1}" }, i == state.accountIndex, { viewModel.selectAccount(i) })
                    }
                }
            } else state.account?.let {
                Text(it.name, color = Muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(state.categories, key = { i, c -> "${c.id}#$i" }) { _, c ->
                    CategoryRow(c.name, c.id == state.categoryId) { viewModel.selectCategory(c.id) }
                }
            }
        }
        Spacer(Modifier.width(20.dp))

        // ---------- rechts: Weiterschauen, Plakate oder Folgen ----------
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
        if (state.openSeries == null) {
            ResumeRow(
                entries = resume,
                onPlay = { e -> onPlay(e, e.positionMs) },
                onRemove = { e -> viewModel.removeResume(e) },
                isTouch = isTouch,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val open = state.openSeries
            when {
                open != null -> EpisodesPanel(
                    // fIPTV (wie mtivi): ganze Staffel herunterladen (Handy)
                    onDownloadSeason = if (isTouch) ({
                        val ctx = context
                        var ok = 0
                        state.seasonEpisodes.forEach { ep ->
                            val url = viewModel.episodeUrl(ep) ?: return@forEach
                            val title = open.name + " S" + ep.season.toString().padStart(2, '0') + "E" + ep.episode.toString().padStart(2, '0') +
                                (ep.title.takeIf { it.isNotBlank() }?.let { " – $it" } ?: "")
                            if (com.arflix.tv.fiptv.rec.FiptvLibrary.startDownload(ctx, title, url, emptyMap())) ok++
                        }
                        android.widget.Toast.makeText(ctx, if (ok > 0) "$ok Folgen werden heruntergeladen (siehe Aufnahmen und Downloads)" else "Download nicht möglich", android.widget.Toast.LENGTH_LONG).show()
                    }) else null,
                    state = state,
                    series = open,
                    onBack = { viewModel.closeSeries() },
                    onSeason = { viewModel.selectSeason(it) },
                    onPlay = { ep -> viewModel.prepareEpisode(open, ep)?.let { (e, start) -> onPlay(e, start) } },
                    progressOf = { ep -> viewModel.episodeProgress(ep) },
                    resumeChanges = resumeChanges,
                )
                state.searchActive && state.searching -> Message("Suche läuft …")
                state.searchActive && state.series && state.foundSeries.isEmpty() -> Message("Keine Serie gefunden für „${state.query.trim()}“.")
                state.searchActive && !state.series && state.foundMovies.isEmpty() -> Message("Kein Film gefunden für „${state.query.trim()}“.")
                state.searchActive && state.series -> PosterGrid(state.foundSeries.map { PosterData(it.id, it.name, it.poster, it.rating) }) { idx ->
                    val s = state.foundSeries[idx]
                    val tmdb = s.tmdbId
                    if (tmdb != null && tmdb > 0) { com.arflix.tv.fiptv.vod.FiptvVodPrefer.mark(tmdb); onOpenDetails(com.arflix.tv.data.model.MediaType.TV, tmdb) } else viewModel.openSeries(s)
                }
                state.searchActive -> PosterGrid(state.foundMovies.map { PosterData(it.id, it.name, it.poster, it.rating) }) { idx ->
                    val m = state.foundMovies[idx]
                    val tmdb = m.tmdbId
                    if (tmdb != null && tmdb > 0) { com.arflix.tv.fiptv.vod.FiptvVodPrefer.mark(tmdb); onOpenDetails(com.arflix.tv.data.model.MediaType.MOVIE, tmdb) }
                    else viewModel.prepareMovie(m)?.let { (e, start) -> onPlay(e, start) }
                }
                state.error != null -> Message("${state.error}")
                state.loading -> Message("Wird geladen …")
                state.series && state.seriesList.isEmpty() -> Message("Keine Serien in dieser Kategorie.")
                !state.series && state.movies.isEmpty() -> Message("Keine Filme in dieser Kategorie.")
                state.series -> PosterGrid(state.seriesList.map { PosterData(it.id, it.name, it.poster, it.rating) }) { idx ->
                    val s = state.seriesList[idx]
                    val tmdb = s.tmdbId
                    if (tmdb != null && tmdb > 0) { com.arflix.tv.fiptv.vod.FiptvVodPrefer.mark(tmdb); onOpenDetails(com.arflix.tv.data.model.MediaType.TV, tmdb) } else viewModel.openSeries(s)
                }
                else -> PosterGrid(state.movies.map { PosterData(it.id, it.name, it.poster, it.rating) }) { idx ->
                    val m = state.movies[idx]
                    val tmdb = m.tmdbId
                    if (tmdb != null && tmdb > 0) { com.arflix.tv.fiptv.vod.FiptvVodPrefer.mark(tmdb); onOpenDetails(com.arflix.tv.data.model.MediaType.MOVIE, tmdb) }
                    else viewModel.prepareMovie(m)?.let { (e, start) -> onPlay(e, start) }
                }
            }
        }
        }
    }
}

private data class PosterData(val id: Int, val name: String, val image: String?, val rating: String?)

@Composable
private fun Message(text: String) {
    Text(text, color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PosterGrid(items: List<PosterData>, onClick: (Int) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 118.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 32.dp, top = 4.dp, end = 4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items.size, key = { "${items[it].id}#$it" }) { i -> // fIPTV: Anbieter liefern manche IDs doppelt
            val p = items[i]
            Column {
                Surface(
                    onClick = { onClick(i) },
                    modifier = (Modifier.fillMaxWidth().aspectRatio(2f / 3f)).then(Modifier.fiptvTap({ onClick(i) })),
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Panel, focusedContainerColor = Panel),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(
                            border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
                            shape = RoundedCornerShape(8.dp),
                        )
                    ),
                ) {
                    if (p.image != null) {
                        AsyncImage(
                            model = p.image,
                            contentDescription = p.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                        )
                    } else {
                        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                            Text(p.name, color = Muted, fontSize = 12.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text(
                    p.name,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                p.rating?.let { Text("★ $it", color = Muted, fontSize = 11.sp, maxLines = 1) }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodesPanel(
    state: VodUiState,
    series: VodSeries,
    onBack: () -> Unit,
    onSeason: (Int) -> Unit,
    onPlay: (VodEpisode) -> Unit,
    progressOf: (VodEpisode) -> FiptvResume.Entry? = { null },
    resumeChanges: Long = 0L,
    onDownloadSeason: (() -> Unit)? = null,
) {
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(series.id) { runCatching { backFocus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill("‹ Zurück", false, onBack, Modifier.focusRequester(backFocus))
            Spacer(Modifier.width(14.dp))
            Text(series.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        series.plot?.let {
            Text(it, color = Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        if (state.seasons.size > 1 || onDownloadSeason != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.seasons.size > 1) items(state.seasons) { s -> Pill("Staffel $s", s == state.season, { onSeason(s) }) }
                if (onDownloadSeason != null && state.seasonEpisodes.isNotEmpty()) item {
                    Pill("⬇ Staffel herunterladen (${state.seasonEpisodes.size})", false, onDownloadSeason)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        when {
            state.episodesLoading -> Message("Folgen werden geladen …")
            state.episodes.isEmpty() -> Message("Keine Folgen gefunden.")
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                itemsIndexed(state.seasonEpisodes, key = { i, ep -> "${ep.id}#$i" }) { _, ep ->
                    val progress = remember(ep.id, resumeChanges) { progressOf(ep) }
                    Surface(
                        onClick = { onPlay(ep) },
                        modifier = (Modifier.fillMaxWidth()).then(Modifier.fiptvTap({ onPlay(ep) })),
                        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Panel,
                            contentColor = Color.White,
                            focusedContainerColor = com.arflix.tv.fiptv.FiptvTheme.panelHiOr(Color(0xFF232838)),
                            focusedContentColor = Color.White,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(
                                border = androidx.compose.foundation.BorderStroke(2.dp, Accent),
                                shape = RoundedCornerShape(10.dp),
                            )
                        ),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("S${ep.season} E${ep.episode}", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ep.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ep.plot?.let { Text(it, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                            when {
                                progress?.finished == true -> Text("✓ gesehen", color = Color(0xFF81C784), fontSize = 12.sp)
                                progress?.resumable == true -> Text("noch ${progress.remainingMin} Min.", color = Color(0xFFFFB74D), fontSize = 12.sp)
                                ep.durationSec > 0 -> Text("${(ep.durationSec + 30) / 60} Min.", color = Muted, fontSize = 12.sp)
                            }
                        }
                        if (progress?.resumable == true) ProgressBar(progress.progress, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CategoryRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = (Modifier.fillMaxWidth()).then(Modifier.fiptvTap(onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Accent.copy(alpha = 0.3f) else Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Pill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = (modifier).then(Modifier.fiptvTap(onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Accent.copy(alpha = 0.35f) else Panel,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}


@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VodSearchField(query: String, hint: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    // fIPTV: Die Tastatur öffnet erst nach OK – sonst bleibt man beim Nach-unten-Gehen im Feld hängen.
    var editing by remember { mutableStateOf(false) }
    var wasEditing by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val buttonFocus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val stopEditing = {
        keyboard?.hide()
        editing = false
    }
    if (editing) {
        val gotFocus = remember { booleanArrayOf(false) }
        LaunchedEffect(Unit) {
            runCatching { fieldFocus.requestFocus() }
            keyboard?.show()
        }
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp))
                .background(Color.White.copy(alpha = 0.18f))
                .border(2.dp, Color.White, RoundedCornerShape(21.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) Text("⌕  $hint", color = Muted, fontSize = 14.sp)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch(); stopEditing() }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(fieldFocus)
                    .onFocusChanged { if (it.isFocused) gotFocus[0] = true else if (gotFocus[0] && editing) editing = false }
                    .onPreviewKeyEvent { e ->
                        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key in listOf(
                                androidx.compose.ui.input.key.Key.DirectionDown,
                                androidx.compose.ui.input.key.Key.DirectionUp,
                                androidx.compose.ui.input.key.Key.Back,
                            )) { stopEditing(); true } else false
                    },
            )
        }
    } else {
        LaunchedEffect(Unit) { if (wasEditing) runCatching { buttonFocus.requestFocus() } }
        val open = { wasEditing = true; editing = true }
        Surface(
            onClick = open,
            modifier = Modifier.fillMaxWidth().height(42.dp).focusRequester(buttonFocus).then(Modifier.fiptvTap(open)),
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(21.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.08f),
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text(if (query.isEmpty()) "⌕  $hint" else "⌕  $query", fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
