package com.arflix.tv.fiptv.sport

import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.arflix.tv.data.model.IptvChannel
import com.arflix.tv.fiptv.fiptvTap
import com.arflix.tv.fiptv.reminders.FiptvReminder
import com.arflix.tv.fiptv.reminders.FiptvReminders
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * fIPTV Sports-Hub im Stil von ARVIO 2.5 (Apache 2.0, ProdigyV21/ARVIO): Leiste links mit Tag und
 * Sportarten (Anzahl, live), Sprung-Chips, großes Spiel oben, Reihen mit Teamfarben-Karten.
 * fIPTV-Besonderheiten bleiben: ESPN-Ergebnisse, Meine Teams, Quellen-Suche (Sender + Stremio),
 * Spieldetails, Erinnerungen und alle Sport-Sendungen aus dem eigenen TV-Programm.
 */

private val PanelBg: Color get() = com.arflix.tv.fiptv.FiptvTheme.panelOr(Color(0xFF15171E))
private val FgDim = Color(0xFFB4B8C4)
private val FgMute = Color(0xFF7C8191)
private val HubLive = Color(0xFFFF3B30)
private const val SOON_MS = 3 * 3600_000L

// ---------------------------------------------------------------------------------------
// Einträge: ESPN-Spiel oder Sendung aus dem TV-Programm
// ---------------------------------------------------------------------------------------

internal class HubEntry(val game: SportMatch? = null, val event: SportGuideEvent? = null) {
    val id: String = game?.let { "g" + it.id } ?: ("e" + event!!.id)
    val sport: HubSport get() = game?.league?.hub ?: event!!.sport
    val startMs: Long get() = game?.startMs ?: event!!.startMs
    val home: String? get() = game?.home?.team?.name ?: event?.home
    val away: String? get() = game?.away?.team?.name ?: event?.away
    val homeLogo: String? get() = game?.home?.team?.logo
    val awayLogo: String? get() = game?.away?.team?.logo
    val competition: String get() = game?.league?.label ?: event!!.sport.label
    val title: String get() = if (game != null) "${game.home.team.name} – ${game.away.team.name}" else event!!.title
    fun live(now: Long) = game?.isLive ?: event!!.isLive(now)
    fun finished(now: Long) = game?.isFinished ?: (event!!.endMs <= now)
    fun upcoming(now: Long) = !live(now) && !finished(now)
    fun score(): String? = game?.takeIf { it.state != "pre" }?.let { "${it.home.score ?: "0"} : ${it.away.score ?: "0"}" }
    /** Gruppe für die Reihen: Liga beim Fußball, sonst die Sportart */
    val rowKey: String get() = game?.league?.label ?: event!!.sport.label
}

private enum class HubDayPick(val label: String) { YESTERDAY("Gestern"), TODAY("Heute"), TOMORROW("Morgen"), LATER("Weitere Tage") }

private fun dayOff(ms: Long): Long {
    val zone = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    return java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(zone), d)
}

private fun clock(ms: Long) = SportRepository.formatTime(ms)

private fun countdown(start: Long, now: Long): String? {
    val min = (start - now) / 60_000L
    if (start <= now || start - now > SOON_MS) return null
    return if (min < 60) "in ${min.coerceAtLeast(1)} Min" else "in ${min / 60} Std ${(min % 60).toString().padStart(2, '0')}"
}

private class HubRow(val id: String, val title: String, val entries: List<HubEntry>, val live: Boolean = false)

// ---------------------------------------------------------------------------------------
// Seite
// ---------------------------------------------------------------------------------------

/**
 * Der Sports-Hub. [onOpenGame] öffnet die Quellen eines Spiels, [onDetails] die Spieldetails,
 * [onOpenEvent] alle Sender einer Sendung.
 */
@Composable
internal fun SportHubPage(
    state: SportUiState,
    isTouch: Boolean,
    onOpenGame: (SportMatch) -> Unit,
    onDetails: (SportMatch) -> Unit,
    onFollow: (SportTeam) -> Unit,
    onOpenEvent: (SportGuideEvent) -> Unit,
    onPlayChannel: (IptvChannel) -> Unit,
) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    var day by rememberSaveable { mutableStateOf(HubDayPick.TODAY) }
    var filter by rememberSaveable { mutableStateOf("all") }
    var focusedId by rememberSaveable { mutableStateOf<String?>(null) }
    val reminders by FiptvReminders.keys.collectAsState()
    val sportPrefs by FiptvSportPrefs.state.collectAsState()

    val all = remember(state.hubGames, state.hubEvents, now / 60_000L, sportPrefs.hiddenSports) {
        (state.hubGames.map { HubEntry(game = it) } +
            state.hubEvents.filter { it.endMs > now || dayOff(it.startMs) < 0 }.map { HubEntry(event = it) })
            .filter { sportPrefs.visible(it.sport) }
    }
    val followedKeys = remember(state.followed) { state.followed.flatMap { SportSourceFinder.keywords(it) }.toSet() }
    fun mine(e: HubEntry): Boolean = e.game?.let { g -> state.isFollowed(g.home.team.id) || state.isFollowed(g.away.team.id) || sportPrefs.followsLeague(g.league) || g.id in sportPrefs.pins }
        ?: e.event?.let { ev -> val t = SportSourceFinder.norm(ev.title); followedKeys.any { t.contains(" $it ") } } ?: false
    val ofDay = all.filter { e ->
        val off = dayOff(e.startMs)
        val live = e.live(now)
        when (day) {
            HubDayPick.YESTERDAY -> off == -1L && !live
            HubDayPick.TODAY -> off == 0L || live
            HubDayPick.TOMORROW -> off == 1L && !live
            HubDayPick.LATER -> off >= 2L && !live
        } && (day == HubDayPick.YESTERDAY || e.game != null || !e.finished(now))
    }
    val shown = ofDay.filter { e ->
        when (filter) {
            "all" -> true
            "mine" -> mine(e)
            else -> e.sport.name == filter
        }
    }.sortedWith(compareByDescending<HubEntry> { it.live(now) }.thenBy { it.startMs })

    // Reihen
    val rows = buildList {
        val live = shown.filter { it.live(now) }
        val soon = shown.filter { it.upcoming(now) && it.startMs - now <= SOON_MS }
        if (live.isNotEmpty()) add(HubRow("live", "Live jetzt", live, live = true))
        if (soon.isNotEmpty()) add(HubRow("soon", "Gleich", soon))
        val rest = shown.filter { it.upcoming(now) && it.startMs - now > SOON_MS }
        rest.groupBy { it.rowKey }.entries.sortedBy { (_, v) -> v.minOf { it.startMs } }
            .forEach { (k, v) -> add(HubRow("r:$k", k, v)) }
        val done = shown.filter { it.finished(now) && it.game != null }
        if (done.isNotEmpty()) add(HubRow("done", "Ergebnisse", done.sortedByDescending { it.startMs }))
    }
    val hero = shown.firstOrNull { it.id == focusedId } ?: rows.firstOrNull()?.entries?.firstOrNull()

    // Filter mit Anzahl und Live-Zahl
    data class Filter(val key: String, val label: String, val count: Int, val live: Int, val sport: HubSport?, val icon: ImageVector?)
    val filters = buildList {
        add(Filter("all", "Alle", ofDay.size, ofDay.count { it.live(now) }, null, com.arflix.tv.fiptv.FiptvIcons.Overview))
        val mineList = ofDay.filter { mine(it) }
        add(Filter("mine", "Meine", mineList.size, mineList.count { it.live(now) }, null, Icons.Filled.Star))
        ofDay.groupBy { it.sport }.entries.sortedWith(compareByDescending<Map.Entry<HubSport, List<HubEntry>>> { it.key == HubSport.FOOTBALL }
            .thenByDescending { it.value.size })
            .forEach { (s, v) -> add(Filter(s.name, s.label, v.size, v.count { it.live(now) }, s, null)) }
        if (filter !in map { it.key }) add(Filter(filter, HubSport.entries.firstOrNull { it.name == filter }?.label ?: "Filter", 0, 0,
            HubSport.entries.firstOrNull { it.name == filter }, null))
    }

    fun open(e: HubEntry) {
        e.game?.let { g -> if (g.isFinished) onDetails(g) else onOpenGame(g) }
        e.event?.let { ev -> if (ev.isLive(now) && ev.channels.isNotEmpty()) onPlayChannel(ev.channels.first()) else onOpenEvent(ev) }
    }

    fun actions(e: HubEntry): List<HeroAction> = buildList {
        val g = e.game
        val ev = e.event
        if (g != null) {
            if (!g.isFinished) {
                val src = state.sources[g.id]
                add(HeroAction("watch", if (src != null && src.count > 0) "Ansehen · ${src.count}" else "Ansehen", Icons.Filled.PlayArrow, primary = true) { onOpenGame(g) })
            }
            add(HeroAction("details", "Spieldetails", Icons.Filled.Info, primary = g.isFinished) { onDetails(g) })
            if (!g.isFinished) {
                val pinned = g.id in sportPrefs.pins
                add(HeroAction("pin", if (pinned) "Angeheftet" else "Anheften", Icons.Filled.PushPin, active = pinned) { FiptvSportPrefs.togglePin(context, g) })
            }
            listOf(g.home.team, g.away.team).forEach { t ->
                val on = state.isFollowed(t.id)
                add(HeroAction("follow-${t.id}", hubTeamCode(t.name), if (on) Icons.Filled.Star else Icons.Filled.StarBorder, active = on) { onFollow(t) })
            }
        } else if (ev != null) {
            val ch = ev.channels.firstOrNull()
            if (ev.isLive(now) && ch != null) add(HeroAction("watch", "Ansehen", Icons.Filled.PlayArrow, primary = true) { onPlayChannel(ch) })
            else if (ch != null) {
                val set = FiptvReminder.keyOf(ev.programme.title, ev.startMs) in reminders
                add(HeroAction("remind", if (set) "Erinnerung an" else "Erinnern", if (set) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
                    primary = true, active = set) {
                    val on = FiptvReminders.toggle(context, FiptvReminder(ch.id, ch.name, ev.programme.title, ev.startMs, ev.endMs))
                    Toast.makeText(context, if (on) "Gemerkt: ${ev.title} – Hinweis kommt kurz vorher" else "Erinnerung entfernt", Toast.LENGTH_SHORT).show()
                })
            }
            add(HeroAction("channels", "Alle Sender · ${ev.channels.size}", Icons.Filled.Tv) { onOpenEvent(ev) })
        }
    }

    val status = { e: HubEntry ->
        when {
            e.live(now) -> e.game?.let { SportRepository.statusText(it) }?.let { "LIVE · $it" } ?: "LIVE"
            e.finished(now) -> "Beendet"
            else -> countdown(e.startMs, now)?.replaceFirstChar { it.uppercase() } ?: (SportRepository.formatDay(e.startMs) + " · " + clock(e.startMs))
        }
    }
    val timeLine = { e: HubEntry ->
        e.event?.let { "${SportRepository.formatDay(it.startMs)} · ${clock(it.startMs)}–${clock(it.endMs)}" }
            ?: e.game?.let { g -> "${SportRepository.formatDay(g.startMs)} · ${clock(g.startMs)} Uhr" + (state.sources[g.id]?.let { s ->
                listOfNotNull(s.tv.size.takeIf { it > 0 }?.let { " · $it Sender" }, s.addons.size.takeIf { it > 0 }?.let { " · $it Stremio" }).joinToString("")
            } ?: if (state.sourcesLoading && !g.isFinished) " · suche Sender …" else "") }
    }
    val channelNames = { e: HubEntry ->
        e.event?.channels?.map { hubChannelBadge(it.name) }
            ?: e.game?.let { g -> state.sources[g.id]?.tv?.map { hubChannelBadge(it.channel.name) } }.orEmpty()
    }
    val progress = { e: HubEntry ->
        e.event?.takeIf { it.isLive(now) }?.let { ((now - it.startMs).toFloat() / (it.endMs - it.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f) }
            ?: e.game?.takeIf { it.isLive }?.let { ((now - it.startMs).toFloat() / (115 * 60_000f)).coerceIn(0.02f, 1f) } ?: 0f
    }
    val loadingNote = when {
        state.loading && all.isEmpty() -> "Spiele werden geladen …"
        state.hubEventsLoading -> "Durchsuche dein TV-Programm nach Sport …"
        else -> null
    }
    val empty = if (filter == "mine") "Keine Spiele deiner Teams an diesem Tag." else "Nichts gefunden an diesem Tag."
    val scope = rememberCoroutineScope()

    if (isTouch) {
        // ---------- Handy ----------
        val list = rememberLazyListState()
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 40.dp), modifier = Modifier.fillMaxSize()) {
            item(key = "days") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HubDayPick.entries.forEach { d -> HubChip(d.label, active = d == day, onClick = { day = d }) }
                }
            }
            item(key = "filters") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEach { f ->
                        HubChip(f.label, active = f.key == filter, count = f.count, live = f.live > 0, sport = f.sport, icon = f.icon) { filter = f.key }
                    }
                }
            }
            loadingNote?.let { n -> item(key = "note") { Text(n, color = FgMute, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) } }
            if (hero != null) item(key = "hero") {
                HubHeroCompact(hero, status(hero), hero.live(now), timeLine(hero), progress(hero), actions(hero)) { open(hero) }
            } else if (loadingNote == null) item(key = "empty") { Text(empty, color = FgMute, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp)) }
            rows.forEach { row ->
                item(key = "row:" + row.id) {
                    HubRowView(row, now, cardWidth = 228.dp, state = state, reminders = reminders, onFocus = {}, onClick = ::open)
                }
            }
        }
    } else {
        // ---------- Fernseher ----------
        val list = rememberLazyListState()
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(206.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 10.dp, bottom = 24.dp)) {
                RailLabel("Tag")
                HubDayPick.entries.forEach { d ->
                    RailItem(d.label, selected = d == day, icon = com.arflix.tv.fiptv.FiptvIcons.Calendar) { day = d; focusedId = null }
                }
                RailLabel("Sportarten")
                filters.forEach { f ->
                    RailItem(f.label, selected = f.key == filter, sport = f.sport, icon = f.icon,
                        detail = if (f.count > 0) "${f.count} ${if (f.count == 1) "Eintrag" else "Einträge"}" else null,
                        liveDetail = if (f.live > 0) "${f.live} live" else null) { filter = f.key; focusedId = null }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (rows.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 6.dp, top = 2.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SPRINGEN ZU", color = FgMute, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 2.dp))
                    rows.forEachIndexed { i, r ->
                        HubChip(r.title, active = false, count = r.entries.size, live = r.live, small = true) {
                            scope.launch { runCatching { list.animateScrollToItem(i) } }
                        }
                    }
                }
                loadingNote?.let { Text(it, color = FgMute, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)) }
                if (hero != null) HubHero(hero, status(hero), hero.live(now), timeLine(hero), channelNames(hero), progress(hero), actions(hero))
                else if (loadingNote == null) Text(empty, color = FgMute, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, top = 16.dp))
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = 40.dp), modifier = Modifier.weight(1f)) {
                    rows.forEach { row ->
                        item(key = "row:" + row.id) {
                            HubRowView(row, now, cardWidth = 250.dp, state = state, reminders = reminders,
                                onFocus = { focusedId = it.id }, onClick = ::open)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Reihe und Karte
// ---------------------------------------------------------------------------------------

@Composable
private fun HubRowView(row: HubRow, now: Long, cardWidth: Dp, state: SportUiState, reminders: Set<String>,
    onFocus: (HubEntry) -> Unit, onClick: (HubEntry) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
            if (row.live) Box(Modifier.padding(end = 7.dp).size(8.dp).background(HubLive, CircleShape))
            Text(row.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("  ${row.entries.size}", color = FgMute, fontSize = 13.sp)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
            items(row.entries, key = { row.id + it.id }) { e ->
                HubCard(e, now, cardWidth, state, reminded = e.event?.let { FiptvReminder.keyOf(it.programme.title, it.startMs) in reminders } == true,
                    onFocus = { onFocus(e) }, onClick = { onClick(e) })
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HubCard(e: HubEntry, now: Long, width: Dp, state: SportUiState, reminded: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val followed = e.game?.let { state.isFollowed(it.home.team.id) || state.isFollowed(it.away.team.id) } == true
    Surface(
        onClick = onClick,
        modifier = Modifier.width(width).onFocusChanged { if (it.isFocused) onFocus() }.then(Modifier.fiptvTap(onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = PanelBg, contentColor = Color.White,
            focusedContainerColor = Color(0xFF242833), focusedContentColor = Color.White),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(12.dp))),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))) {
                HubArt(e, Modifier.fillMaxSize(), large = false)
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        e.live(now) -> LivePill(e.game?.let { SportRepository.statusText(it) }?.takeIf { it.isNotBlank() }?.let { "LIVE · $it" } ?: "LIVE")
                        e.finished(now) -> SmallPill("ENDE")
                        else -> SmallPill((countdown(e.startMs, now) ?: clock(e.startMs)).uppercase(Locale.GERMANY))
                    }
                    if (reminded) Icon(Icons.Filled.NotificationsActive, null, tint = Color.White, modifier = Modifier.padding(start = 4.dp).size(13.dp))
                    if (followed) Icon(Icons.Filled.Star, null, tint = Color(0xFFFFC107), modifier = Modifier.padding(start = 4.dp).size(13.dp))
                    Spacer(Modifier.weight(1f))
                    val badge = e.event?.channels?.firstOrNull()?.name?.let(::hubChannelBadge)
                        ?: e.game?.let { g -> state.sources[g.id]?.let { s ->
                            s.tv.firstOrNull()?.channel?.name?.let(::hubChannelBadge) ?: s.addons.firstOrNull()?.let { "Stremio" } } }
                    badge?.let { SmallPill(it, upper = false, modifier = Modifier.widthIn(max = width * 0.5f)) }
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(e.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildString {
                    append(e.competition)
                    if (!e.live(now) && !e.finished(now)) append(" · ").append(SportRepository.formatDay(e.startMs)).append(" ").append(clock(e.startMs))
                    e.event?.channels?.size?.takeIf { it > 1 }?.let { append(" · $it Sender") }
                }
                Text(sub, color = FgDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LivePill(text: String) {
    Row(Modifier.clip(RoundedCornerShape(5.dp)).background(HubLive).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).background(Color.White, CircleShape))
        Text(" $text", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun SmallPill(text: String, modifier: Modifier = Modifier, upper: Boolean = true) {
    Text(text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = if (upper) .5.sp else 0.sp, maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = .72f))
            .border(1.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
}

// ---------------------------------------------------------------------------------------
// Großes Spiel oben
// ---------------------------------------------------------------------------------------

internal class HeroAction(val key: String, val label: String, val icon: ImageVector, val primary: Boolean = false,
    val active: Boolean = false, val onClick: () -> Unit)

@Composable
private fun HubHero(e: HubEntry, status: String, live: Boolean, timeLine: String?, channels: List<String>, progress: Float, actions: List<HeroAction>) {
    Row(Modifier.fillMaxWidth().height(172.dp).padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(PanelBg),
        verticalAlignment = Alignment.CenterVertically) {
        Crossfade(e, animationSpec = tween(220), label = "hub-hero-art",
            modifier = Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))) { shown ->
            Box(Modifier.fillMaxSize()) {
                HubArt(shown, Modifier.fillMaxSize(), large = true)
                if (live && shown.id == e.id) Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) { LivePill(status) }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.competition.uppercase(Locale.GERMANY), color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = .12f)).padding(horizontal = 6.dp, vertical = 3.dp))
                    Text(status, color = if (live) Color(0xFFFF6B60) else FgDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.padding(start = 10.dp))
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    e.score()?.let { Text(it, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp)) }
                }
                timeLine?.let { Text(it, color = FgDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
                if (channels.isNotEmpty()) Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Auf", color = FgMute, fontSize = 11.sp)
                    channels.take(3).forEach { n ->
                        Text(n, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp).widthIn(max = 150.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = .10f)).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    if (channels.size > 3) Text("+${channels.size - 3}", color = FgDim, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    actions.forEach { HeroButton(it) }
                }
                if (progress > 0f) Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .14f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Brush.horizontalGradient(listOf(HubLive, Color(0xFFFF8A65)))))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HubHeroCompact(e: HubEntry, status: String, live: Boolean, timeLine: String?, progress: Float, actions: List<HeroAction>, onArt: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp)).background(PanelBg)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f).fiptvTap(onArt)) {
            HubArt(e, Modifier.fillMaxSize(), large = true)
            if (live) Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) { LivePill(status) }
            if (progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp)
                .background(Brush.horizontalGradient(listOf(HubLive, Color(0xFFFF8A65)))))
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.competition.uppercase(Locale.GERMANY), color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = .12f)).padding(horizontal = 6.dp, vertical = 3.dp))
                if (!live) Text(status, color = FgDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                e.score()?.let { Text(it, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp)) }
            }
            timeLine?.let { Text(it, color = FgDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { HeroButton(it) }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HeroButton(a: HeroAction) {
    Surface(
        onClick = a.onClick,
        modifier = Modifier.height(38.dp).then(Modifier.fiptvTap(a.onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when { a.primary -> HubLive; a.active -> Color.White.copy(alpha = .20f); else -> Color.White.copy(alpha = .08f) },
            contentColor = Color.White, focusedContainerColor = Color.White, focusedContentColor = com.arflix.tv.fiptv.FiptvTheme.bgOr(Color(0xFF0B0B0D))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = if (a.primary) 18.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(a.icon, null, modifier = Modifier.size(18.dp))
            Text(a.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 7.dp).widthIn(max = 200.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------
// Leiste, Chips
// ---------------------------------------------------------------------------------------

@Composable
private fun RailLabel(text: String) {
    Text(text.uppercase(Locale.GERMANY), color = FgMute, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp))
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RailItem(label: String, selected: Boolean, sport: HubSport? = null, icon: ImageVector? = null,
    detail: String? = null, liveDetail: String? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier.padding(vertical = 2.dp).fillMaxWidth().heightIn(min = if (detail != null) 48.dp else 40.dp)
            .onFocusChanged { focused = it.isFocused }.then(Modifier.fiptvTap(onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = if (selected) Color.White.copy(alpha = .11f) else Color.Transparent,
            contentColor = Color.White, focusedContainerColor = Color.White, focusedContentColor = com.arflix.tv.fiptv.FiptvTheme.bgOr(Color(0xFF0B0B0D))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(if (selected && !focused) Color.White else Color.Transparent))
            Spacer(Modifier.width(7.dp))
            when {
                sport != null -> SportThumb(sport, 24.dp)
                icon != null -> Icon(icon, null, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(label, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium)
                if (detail != null || liveDetail != null) Row {
                    detail?.let { Text(it, color = if (focused) Color(0xFF45454C) else FgDim, fontSize = 11.sp, maxLines = 1) }
                    liveDetail?.let { Text((if (detail != null) " · " else "") + it, color = if (focused) Color(0xFFC62828) else Color(0xFFFF6B60),
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HubChip(label: String, active: Boolean, count: Int = 0, live: Boolean = false, sport: HubSport? = null,
    icon: ImageVector? = null, small: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(if (small) 30.dp else 36.dp).then(Modifier.fiptvTap(onClick)),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(containerColor = if (active) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .07f),
            contentColor = Color.White, focusedContainerColor = Color.White, focusedContentColor = com.arflix.tv.fiptv.FiptvTheme.bgOr(Color(0xFF0B0B0D))),
        border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, if (active) Color.White.copy(alpha = .35f) else Color.Transparent), shape = RoundedCornerShape(50))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                sport != null -> Box(Modifier.padding(end = 6.dp)) { SportThumb(sport, if (small) 18.dp else 22.dp) }
                icon != null -> Icon(icon, null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
            }
            if (live) Box(Modifier.padding(end = 6.dp).size(7.dp).background(HubLive, CircleShape))
            Text(label, fontSize = if (small) 12.sp else 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            if (count > 0) Text("  $count", color = FgMute, fontSize = if (small) 11.sp else 12.sp)
        }
    }
}

@Composable
private fun SportThumb(sport: HubSport, size: Dp) {
    Image(painterResource(sport.card), null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
}

// ---------------------------------------------------------------------------------------
// Bild einer Karte: Teamfarben mit schrägem Schnitt, sonst das Sportart-Bild
// ---------------------------------------------------------------------------------------

@Composable
private fun HubArt(e: HubEntry, modifier: Modifier, large: Boolean) {
    val home = e.home
    val away = e.away
    if (home != null && away != null) {
        HubSplitArt(home, away, e.homeLogo, e.awayLogo, modifier, large, e.score())
    } else {
        Box(modifier) {
            Image(painterResource(e.sport.card), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .15f), .55f to Color.Transparent, 1f to Color.Black.copy(alpha = .70f))))
            val logo = e.event?.channels?.firstOrNull { !it.logo.isNullOrBlank() }?.logo
            if (logo != null) AsyncImage(logo, null, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(if (large) 56.dp else 34.dp)
                    .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .45f)).padding(4.dp))
            Text(e.sport.label.uppercase(Locale.GERMANY), color = Color.White, fontSize = if (large) 12.sp else 9.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = .55f)).padding(horizontal = 5.dp, vertical = 2.dp))
        }
    }
}

private val hubTeamPalette = listOf(0xFFC8102E, 0xFF0B3D91, 0xFF00843D, 0xFF6A1B9A, 0xFFE65100, 0xFF00838F,
    0xFF1565C0, 0xFFAD1457, 0xFF2E7D32, 0xFF283593, 0xFF8E0000, 0xFF4E342E).map { Color(it) }

private fun fallbackColor(name: String, avoid: Color? = null): Color {
    val i = Math.floorMod(name.trim().lowercase(Locale.ROOT).hashCode(), hubTeamPalette.size)
    val c = hubTeamPalette[i]
    return if (c == avoid) hubTeamPalette[(i + 5) % hubTeamPalette.size] else c
}

private val ignoredWords = setOf("fc", "cf", "afc", "sc", "ac", "as", "sv", "ssc", "club", "de", "the", "cd", "fk", "sk", "bk", "if", "sl",
    "vfl", "vfb", "tsg", "fsv", "1", "rb", "hc", "ehc", "thw", "ec")
private val knownCodes = mapOf("bayern münchen" to "FCB", "fc bayern münchen" to "FCB", "bayern" to "FCB", "borussia dortmund" to "BVB", "dortmund" to "BVB",
    "bayer leverkusen" to "B04", "leverkusen" to "B04", "rb leipzig" to "RBL", "leipzig" to "RBL", "eintracht frankfurt" to "SGE", "frankfurt" to "SGE",
    "vfb stuttgart" to "VFB", "stuttgart" to "VFB", "borussia mönchengladbach" to "BMG", "gladbach" to "BMG", "mönchengladbach" to "BMG",
    "1. fc köln" to "KOE", "köln" to "KOE", "hamburger sv" to "HSV", "hsv" to "HSV", "werder bremen" to "SVW", "bremen" to "SVW",
    "thw kiel" to "THW", "sc magdeburg" to "SCM", "paris saint-germain" to "PSG", "manchester city" to "MCI", "manchester united" to "MUN",
    "real madrid" to "RMA", "barcelona" to "BAR", "fc barcelona" to "BAR", "inter" to "INT", "juventus" to "JUV")

/** Kürzel eines Teams: „Borussia Dortmund“ → BVB, „Manchester City“ → MCI, „Füchse Berlin“ → FÜC. */
internal fun hubTeamCode(name: String): String {
    val plain = name.trim()
    knownCodes[plain.lowercase(Locale.GERMANY)]?.let { return it }
    val words = plain.split(' ', '-', '.', '/').map { it.trim() }
        .filter { it.isNotBlank() && it.first().isLetter() && it.lowercase(Locale.ROOT) !in ignoredWords }
    val code = when {
        words.isEmpty() -> plain.filter { it.isLetterOrDigit() }.take(3)
        words.size == 1 -> words[0].take(3)
        words.size >= 3 -> words.take(3).joinToString("") { it.take(1) }
        words[1].lowercase(Locale.ROOT) in setOf("city", "united", "utd", "town", "county") -> words[0].take(1) + words[1].take(2)
        else -> words[0].take(3)
    }
    return code.uppercase(Locale.GERMANY).ifBlank { "?" }
}

/** Gefundene Wappenfarben je Bild-Adresse (0 = keine brauchbare Farbe). */
private object HubTeamColors {
    val cache = java.util.concurrent.ConcurrentHashMap<String, Int>()
    suspend fun load(context: android.content.Context, url: String): Color? {
        cache[url]?.let { return if (it == 0) null else Color(it) }
        val request = ImageRequest.Builder(context).data(url).size(64, 64).allowHardware(false).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
        val argb = withContext(Dispatchers.Default) {
            val p = androidx.palette.graphics.Palette.from(bitmap).maximumColorCount(12).generate()
            (p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch)?.rgb ?: 0
        }
        cache[url] = argb
        return if (argb == 0) null else Color(argb)
    }
}

@Composable
private fun rememberTeamColor(name: String, logo: String?, avoid: Color? = null): State<Color> {
    val context = LocalContext.current
    val fallback = remember(name, avoid) { fallbackColor(name, avoid) }
    var found by remember(logo) { mutableStateOf(logo?.let { HubTeamColors.cache[it] }?.takeIf { it != 0 }?.let { Color(it) }) }
    LaunchedEffect(logo) {
        if (logo == null || HubTeamColors.cache.containsKey(logo)) return@LaunchedEffect
        found = try { HubTeamColors.load(context, logo) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }
    val target = found?.takeIf { it.luminance() in 0.025f..0.8f } ?: fallback
    return animateColorAsState(target, tween(320), label = "hub-team-colour")
}

private fun Color.readable(): Color = if (luminance() > 0.5f) com.arflix.tv.fiptv.FiptvTheme.bgOr(Color(0xFF0B0B0D)) else Color.White

@Composable
private fun HubSplitArt(home: String, away: String, homeLogo: String?, awayLogo: String?, modifier: Modifier, large: Boolean, score: String?) {
    val homeColor = rememberTeamColor(home, homeLogo)
    val avoid = remember(home) { fallbackColor(home) }
    val awayColor = rememberTeamColor(away, awayLogo, avoid)
    BoxWithConstraints(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val slant = w * 0.07f
        val mid = w * 0.5f
        val left = Path().apply { moveTo(0f, 0f); lineTo(mid + slant, 0f); lineTo(mid - slant, h); lineTo(0f, h); close() }
        val right = Path().apply { moveTo(mid + slant, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(mid - slant, h); close() }
        val shade = Brush.verticalGradient(0f to Color.White.copy(alpha = .16f), .38f to Color.Transparent, 1f to Color.Black.copy(alpha = .62f))
        val edges = Brush.horizontalGradient(0f to Color.Black.copy(alpha = .30f), .22f to Color.Transparent, .78f to Color.Transparent, 1f to Color.Black.copy(alpha = .30f))
        val homeGlow = Brush.radialGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), center = Offset(w * .25f, h * .42f), radius = h * .52f)
        val awayGlow = Brush.radialGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), center = Offset(w * .75f, h * .42f), radius = h * .52f)
        val seam = 1.5.dp.toPx()
        onDrawBehind {
            drawPath(left, homeColor.value)
            drawPath(right, awayColor.value)
            drawRect(homeGlow)
            drawRect(awayGlow)
            drawRect(edges)
            drawRect(shade)
            drawLine(Color.White.copy(alpha = .55f), Offset(mid + slant, 0f), Offset(mid - slant, h), strokeWidth = seam)
        }
    }) {
        val h = maxHeight
        val w = maxWidth
        val mark = minOf(h * (if (large) .46f else .50f), w * .27f)
        val bottom = h * (if (large) .12f else .17f)
        Row(Modifier.fillMaxSize().padding(bottom = bottom, top = h * .03f), verticalAlignment = Alignment.CenterVertically) {
            TeamSide(home, homeLogo, homeColor.value.readable(), mark, large, Modifier.weight(1f))
            Spacer(Modifier.width(w * .10f))
            TeamSide(away, awayLogo, awayColor.value.readable(), mark, large, Modifier.weight(1f))
        }
        val centre = Modifier.align(Alignment.Center).padding(bottom = bottom - h * .03f)
        if (score != null) Text(score, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
            fontSize = if (large) 24.sp else 15.sp,
            modifier = centre.clip(RoundedCornerShape(if (large) 10.dp else 7.dp))
                .background(Brush.verticalGradient(listOf(Color(0xE6202024), Color(0xF00B0B0D))))
                .border(1.dp, Color.White.copy(alpha = .18f), RoundedCornerShape(if (large) 10.dp else 7.dp))
                .padding(horizontal = if (large) 12.dp else 8.dp, vertical = if (large) 4.dp else 2.dp))
        else Box(centre.size(if (large) 30.dp else 20.dp).clip(CircleShape).background(Color(0xCC0B0B0D))
            .border(1.dp, Color.White.copy(alpha = .28f), CircleShape), contentAlignment = Alignment.Center) {
            Text("VS", color = Color.White.copy(alpha = .92f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                fontSize = if (large) 10.sp else 7.sp, lineHeight = if (large) 12.sp else 8.sp)
        }
    }
}

@Composable
private fun TeamSide(name: String, logo: String?, textColor: Color, mark: Dp, large: Boolean, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (logo != null) {
            Box(Modifier.size(mark).drawWithCache {
                val shadow = Brush.radialGradient(listOf(Color.Black.copy(alpha = .38f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * .62f), radius = size.minDimension * .58f)
                onDrawBehind { drawRect(shadow) }
            }, contentAlignment = Alignment.Center) {
                AsyncImage(logo, name, contentScale = ContentScale.Fit, modifier = Modifier.size(mark * .92f))
            }
        } else {
            val code = remember(name) { hubTeamCode(name) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(code, color = textColor, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, letterSpacing = (-0.5).sp,
                    fontSize = if (large) 30.sp else 21.sp)
                Box(Modifier.padding(top = if (large) 4.dp else 2.dp).width(if (large) 26.dp else 14.dp).height(if (large) 3.dp else 2.dp)
                    .background(textColor.copy(alpha = .85f), RoundedCornerShape(2.dp)))
                Text(name, color = textColor.copy(alpha = .92f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, fontSize = if (large) 14.sp else 10.sp, modifier = Modifier.padding(top = if (large) 4.dp else 2.dp))
            }
        }
    }
}
