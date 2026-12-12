package com.arflix.tv.ui.screens.tv.live

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.arflix.tv.data.model.IptvChannel
import com.arflix.tv.data.model.IptvNowNext
import com.arflix.tv.data.model.IptvProgram
import com.arflix.tv.data.model.IptvSnapshot
import com.arflix.tv.fiptv.FiptvStartLive
import com.arflix.tv.fiptv.FiptvTheme
import com.arflix.tv.fiptv.live.FiptvChannelCleanup
import com.arflix.tv.fiptv.fiptvTap
import com.arflix.tv.ui.screens.tv.TvViewModel
import com.arflix.tv.util.LocalDeviceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * fIPTV: Startseite im TV-Reiter (Idee aus Haven) – laufende Sendung groß, „Startet gleich“,
 * Favoriten und „Was läuft, nach Art“. Von hier geht es in Programmführer und Senderliste.
 * Sport fehlt bewusst – dafür gibt es den Sports-Hub.
 */
internal data class TvNow(val channel: IptvChannel, val now: IptvProgram?, val next: IptvProgram?)
internal data class TvSoon(val channel: IptvChannel, val program: IptvProgram)
internal data class TvKind(val id: String, val label: String, val items: List<TvNow>, val image: String?)
internal data class TvStartData(val hero: TvNow?, val soon: List<TvSoon>, val favorites: List<TvNow>, val kinds: List<TvKind>, val liveCount: Int)

private val KIND_LABELS = listOf(
    Genre.Movies to "Filme", Genre.Series to "Serien", Genre.Kids to "Kinder", Genre.News to "Nachrichten",
    Genre.Docs to "Dokus", Genre.Music to "Musik", Genre.General to "Unterhaltung",
)

private fun nowOf(nn: IptvNowNext?, t: Long): IptvProgram? =
    nn?.now?.takeIf { it.isLive(t) } ?: nn?.upcoming?.firstOrNull { it.isLive(t) } ?: nn?.next?.takeIf { it.isLive(t) }

private fun nextOf(nn: IptvNowNext?, t: Long): IptvProgram? {
    nn ?: return null
    return (listOfNotNull(nn.next, nn.later) + nn.upcoming).filter { it.startUtcMillis > t }.minByOrNull { it.startUtcMillis }
}

private fun nameKey(name: String) = FiptvChannelCleanup.displayName(name).lowercase()
    .replace(Regex("""\b(uhd|fhd|hd|sd|4k|hevc|raw|backup|\+1)\b"""), " ").replace(Regex("""[^a-z0-9]+"""), " ").trim()

internal fun buildTvStart(snapshot: IptvSnapshot, t: Long): TvStartData {
    val hidden = snapshot.hiddenGroups.toSet()
    val usable = snapshot.channels.filter { it.group !in hidden && !isAdultGroup(it.group, it.name) }
    val byId = usable.associateBy { it.id }
    val favIds = snapshot.favoriteChannels.filter { it in byId }
    val favSet = favIds.toSet()
    fun tvNow(ch: IptvChannel) = snapshot.nowNext[ch.id].let { TvNow(ch, nowOf(it, t), nextOf(it, t)) }

    val favorites = favIds.mapNotNull { byId[it] }.map(::tvNow)
    val heroChannel = FiptvStartLive.lastChannelId?.let { byId[it] }
        ?: favorites.firstOrNull { it.now != null }?.channel
        ?: usable.firstOrNull { nowOf(snapshot.nowNext[it.id], t) != null }
    val hero = heroChannel?.let(::tvNow)

    // Startet gleich: Beginn in den nächsten 60 Minuten; Favoriten zuerst, gleiche Sendung auf Varianten nur einmal
    val soonAll = ArrayList<TvSoon>()
    for (ch in usable) {
        val nn = snapshot.nowNext[ch.id] ?: continue
        val p = nextOf(nn, t) ?: continue
        if (p.startUtcMillis - t in 1..3_600_000L) soonAll += TvSoon(ch, p)
    }
    val soon = soonAll
        .sortedWith(compareBy<TvSoon>({ it.channel.id !in favSet }, { it.program.startUtcMillis }))
        .distinctBy { "${it.program.title.lowercase()}|${it.program.startUtcMillis}|${nameKey(it.channel.name)}" }
        .distinctBy { "${it.program.title.lowercase()}|${it.program.startUtcMillis}" }
        .take(200)

    // Was läuft, nach Art (ohne Sport)
    val live = usable.mapNotNull { ch -> nowOf(snapshot.nowNext[ch.id], t)?.let { TvNow(ch, it, null) } }
        .distinctBy { nameKey(it.channel.name) }
    val byGenre = live.groupBy { genreFromText("${it.channel.group} ${it.channel.name}") }
    val kinds = KIND_LABELS.mapNotNull { (g, label) ->
        val list = byGenre[g].orEmpty()
        if (list.isEmpty()) null
        else TvKind(g.name, label, list.sortedWith(compareBy({ it.channel.id !in favSet }, { it.channel.name })),
            list.firstNotNullOfOrNull { it.now?.artworkUrl?.takeIf { a -> a.isNotBlank() } })
    }
    return TvStartData(hero, soon, favorites, kinds, live.size)
}

private val timeFmt = SimpleDateFormat("HH:mm", Locale.GERMANY)
private fun hm(ms: Long) = timeFmt.format(java.util.Date(ms))

@Composable
internal fun FiptvTvStartScreen(
    onTune: (channelId: String) -> Unit,
    onOpenGuide: (category: String?) -> Unit,
    onBack: () -> Unit,
    viewModel: TvViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val touch = LocalDeviceType.current.isTouchDevice()
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000L); clock = System.currentTimeMillis() } }
    var data by remember { mutableStateOf<TvStartData?>(null) }
    LaunchedEffect(state.snapshot, clock / 60_000L) {
        val snap = state.snapshot
        if (snap.channels.isEmpty()) return@LaunchedEffect
        data = withContext(Dispatchers.Default) { runCatching { buildTvStart(snap, System.currentTimeMillis()) }.getOrNull() }
    }
    var openKind by rememberSaveable { mutableStateOf<String?>(null) }
    var showAllSoon by rememberSaveable { mutableStateOf(false) }
    var recordFor by remember { mutableStateOf<IptvChannel?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = openKind != null || showAllSoon) { openKind = null; showAllSoon = false }
    BackHandler(enabled = openKind == null && !showAllSoon && !touch) { onBack() }

    val bg = com.arflix.tv.ui.theme.BackgroundDark
    val accent = FiptvTheme.accentOr(Color(0xFF5CE1E6))
    val accent2 = FiptvTheme.accent2Or(Color(0xFF8B5CF6))
    val panel = FiptvTheme.panelOr(Color(0xFF14161C))
    val pad = if (touch) 16.dp else 48.dp
    val first = remember { FocusRequester() }
    LaunchedEffect(data != null, openKind, showAllSoon) { if (data != null && !touch) runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().background(bg)) {
        val d = data
        if (d == null) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (state.isConfigured) "Programm wird geladen …" else "Noch kein IPTV-Anbieter eingerichtet", color = Color.White, fontSize = 18.sp)
                Pill("Zum Programmführer", true, accent, Modifier.focusRequester(first)) { onOpenGuide(null) }
            }
            return@Box
        }
        val kind = d.kinds.firstOrNull { it.id == openKind }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = pad, end = pad, top = if (touch) 12.dp else 28.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "tabs") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("Startseite", true, accent, if (kind == null && !showAllSoon && d.hero == null) Modifier.focusRequester(first) else Modifier) { openKind = null; showAllSoon = false }
                    Pill("Programmführer", false, accent) { onOpenGuide(null) }
                    Pill("Alle Sender", false, accent) { onOpenGuide("all") }
                    if (d.favorites.isNotEmpty()) Pill("Favoriten", false, accent) { onOpenGuide("fav") }
                }
            }
            when {
                kind != null -> {
                    item(key = "kh") { SectionTitle("${kind.label} · läuft gerade", "${kind.items.size} Sender") }
                    items(kind.items, key = { "k" + it.channel.id }) { n ->
                        NowRow(n, clock, accent, panel, if (n == kind.items.first()) Modifier.focusRequester(first) else Modifier) { onTune(n.channel.id) }
                    }
                }
                showAllSoon -> {
                    item(key = "sh") { SectionTitle("Startet gleich", "${d.soon.size} in der nächsten Stunde") }
                    items(d.soon, key = { "sa" + it.channel.id + it.program.startUtcMillis }) { s ->
                        SoonRow(s, clock, accent, panel, if (s == d.soon.first()) Modifier.focusRequester(first) else Modifier) { onTune(s.channel.id) }
                    }
                }
                else -> {
                    d.hero?.let { h ->
                        item(key = "hero") {
                            Hero(h, clock, accent, accent2, panel, d.favorites.any { it.channel.id == h.channel.id }, Modifier.focusRequester(first),
                                onWatch = { onTune(h.channel.id) },
                                onRecord = { recordFor = h.channel },
                                onFavorite = { viewModel.toggleFavoriteChannel(h.channel.id) })
                        }
                    }
                    if (d.soon.isNotEmpty()) {
                        item(key = "soonh") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionTitle("Startet gleich", "${minOf(4, d.soon.size)} von ${d.soon.size}", Modifier.weight(1f))
                                if (d.soon.size > 4) Pill("Alle anzeigen ›", false, accent) { showAllSoon = true }
                            }
                        }
                        items(d.soon.take(4), key = { "s" + it.channel.id + it.program.startUtcMillis }) { s ->
                            SoonRow(s, clock, accent, panel, Modifier) { onTune(s.channel.id) }
                        }
                    }
                    item(key = "favh") { SectionTitle("Favoriten", if (d.favorites.isEmpty()) "" else "${d.favorites.size}") }
                    item(key = "favs") {
                        if (d.favorites.isEmpty()) {
                            Box(
                                Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp)).padding(16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text("☆  Sender zu Favoriten hinzufügen: oben „Favorit hinzufügen“ oder im Programmführer über das Sendermenü.",
                                    color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(d.favorites, key = { "f" + it.channel.id }) { f -> FavCard(f, clock, accent, panel) { onTune(f.channel.id) } }
                            }
                        }
                    }
                    if (d.kinds.isNotEmpty()) {
                        item(key = "kindh") { SectionTitle("Was läuft, nach Art", "${d.liveCount} laufen gerade") }
                        item(key = "kinds") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(d.kinds, key = { "g" + it.id }) { k -> KindTile(k, accent, accent2, panel) { openKind = k.id } }
                            }
                        }
                    }
                }
            }
        }
        recordFor?.let { ch ->
            val enriched = remember(ch) { ch.enrich(0) }
            FiptvRecordPicker(
                channel = enriched,
                nowNext = state.snapshot.nowNext[ch.id],
                onStart = { endsAt, title ->
                    recordFor = null
                    scope.launch {
                        val target = runCatching { viewModel.resolvePlayableStreamUrl(ch, null, catchupAttempt = 0) }.getOrNull()
                        if (target == null) {
                            android.widget.Toast.makeText(context, "Aufnahme nicht möglich: Stream nicht erreichbar", android.widget.Toast.LENGTH_LONG).show()
                        } else {
                            com.arflix.tv.fiptv.rec.FiptvRecordService.start(context, title, target.url, target.isHls, ch.requestHeaders, endsAt)
                            android.widget.Toast.makeText(context, "Aufnahme gestartet: $title", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenLibrary = { recordFor = null; com.arflix.tv.fiptv.rec.FiptvLibraryActivity.open(context) },
                onDismiss = { recordFor = null },
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, sub: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (sub.isNotBlank()) Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Card(modifier: Modifier, width: Dp?, height: Dp, container: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).height(height).fiptvTap(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = container, contentColor = Color.White,
            focusedContainerColor = container, focusedContentColor = Color.White),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), shape = shape),
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape),
        ),
    ) { content() }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Pill(label: String, primary: Boolean, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.fiptvTap(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(24.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f),
            contentColor = if (primary) com.arflix.tv.ui.theme.contrastingContentColor(accent) else Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)) }
}

@Composable
private fun Progress(p: IptvProgram, clock: Long, accent: Color, accent2: Color, modifier: Modifier) {
    val f = ((clock - p.startUtcMillis).toFloat() / (p.endUtcMillis - p.startUtcMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)
    Box(modifier.height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Brush.horizontalGradient(listOf(accent, accent2))))
    }
}

@Composable
private fun Logo(url: String?, name: String, size: Dp) {
    Box(Modifier.size(width = size * 1.4f, height = size).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
        if (!url.isNullOrBlank()) AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = Modifier.padding(6.dp).fillMaxSize())
        else Text(FiptvChannelCleanup.displayName(name).take(12), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 2)
    }
}

@Composable
private fun Hero(
    h: TvNow, clock: Long, accent: Color, accent2: Color, panel: Color, isFav: Boolean, firstModifier: Modifier,
    onWatch: () -> Unit, onRecord: () -> Unit, onFavorite: () -> Unit,
) {
    val now = h.now
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(now?.title ?: FiptvChannelCleanup.displayName(h.channel.name), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        FiptvChannelCleanup.displayName(h.channel.name) + (now?.let { " · ${hm(it.startUtcMillis)} bis ${hm(it.endUtcMillis)}" } ?: ""),
                        color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp,
                    )
                    if (now != null) {
                        Progress(now, clock, accent, accent2, Modifier.width(140.dp))
                        Text("noch ${((now.endUtcMillis - clock) / 60_000L).coerceAtLeast(0)} Min.", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                now?.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                h.next?.let { Text("Als Nächstes ${hm(it.startUtcMillis)} ${it.title}", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, maxLines = 1) }
            }
            Box(Modifier.width(260.dp).height(146.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                val art = now?.artworkUrl
                if (!art.isNullOrBlank()) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Logo(h.channel.logo, h.channel.name, 70.dp)
                Row(Modifier.align(Alignment.BottomStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(accent))
                    Spacer(Modifier.width(6.dp))
                    Text("Live · " + FiptvChannelCleanup.displayName(h.channel.name), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("▶  Ansehen", true, accent, firstModifier, onWatch)
            Pill("◉  Aufnehmen", false, accent, onClick = onRecord)
            Pill(if (isFav) "★  Favorit entfernen" else "☆  Favorit hinzufügen", false, accent, onClick = onFavorite)
        }
    }
}

@Composable
private fun SoonRow(s: TvSoon, clock: Long, accent: Color, panel: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier, null, 76.dp, panel, onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(4.dp).height(48.dp).background(Color(0xFFF59E0B), RoundedCornerShape(2.dp)))
            Logo(s.program.artworkUrl?.takeIf { it.isNotBlank() } ?: s.channel.logo, s.channel.name, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(s.program.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row {
                    Text(hm(s.program.startUtcMillis), color = Color(0xFFF59E0B), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(" · " + FiptvChannelCleanup.displayName(s.channel.name), color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, maxLines = 1)
                }
            }
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Text("in ${((s.program.startUtcMillis - clock) / 60_000L).coerceAtLeast(0)} Min.", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun NowRow(n: TvNow, clock: Long, accent: Color, panel: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier, null, 76.dp, panel, onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Logo(n.channel.logo, n.channel.name, 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(n.now?.title ?: "–", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(FiptvChannelCleanup.displayName(n.channel.name), color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, maxLines = 1)
            }
            n.now?.let { Progress(it, clock, accent, accent, Modifier.width(120.dp)) }
        }
    }
}

@Composable
private fun FavCard(f: TvNow, clock: Long, accent: Color, panel: Color, onClick: () -> Unit) {
    Card(Modifier, 220.dp, 132.dp, panel, onClick) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Logo(f.channel.logo, f.channel.name, 40.dp)
            Text(f.now?.title ?: FiptvChannelCleanup.displayName(f.channel.name), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            f.now?.let { Progress(it, clock, accent, accent, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun KindTile(k: TvKind, accent: Color, accent2: Color, panel: Color, onClick: () -> Unit) {
    Card(Modifier, 170.dp, 200.dp, panel, onClick) {
        Box(Modifier.fillMaxSize()) {
            if (!k.image.isNullOrBlank()) AsyncImage(k.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), accent2.copy(alpha = 0.25f)))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.8f)))))
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(k.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                k.items.firstOrNull()?.now?.let { Text(it.title, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text("${k.items.size} Sender", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }
    }
}
