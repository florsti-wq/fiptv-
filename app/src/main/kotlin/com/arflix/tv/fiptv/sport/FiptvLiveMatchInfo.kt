package com.arflix.tv.fiptv.sport

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.arflix.tv.fiptv.fiptvTap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy

/**
 * fIPTV (wie mtivi): Spielinfos im Player. Sucht zum laufenden Programm das passende Spiel
 * (ESPN) und zeigt Stand, Ereignisse und Statistik rechts neben dem Bild – der Sender läuft weiter.
 */
object FiptvLiveMatchInfo {
    private val sportWords = Regex(" (live|vs|gegen|bundesliga|liga|league|pokal|cup|nba|nhl|nfl|mlb|spieltag|derby|fussball|football|eishockey|basketball) ")

    /** Lohnt die Suche? (Sporttitel oder Sportsender) */
    fun looksLikeSport(title: String?, channel: String?): Boolean {
        val t = SportSourceFinder.norm("${title.orEmpty()} ")
        val c = SportSourceFinder.norm(channel.orEmpty())
        return sportWords.containsMatchIn(t) || t.contains(" - ") || title.orEmpty().contains(" - ") || title.orEmpty().contains(" – ") ||
            Regex(" (sport|sky|dazn|eurosport|sport1|magentasport|espn|bein|tnt) ").containsMatchIn(c)
    }

    /** Passendes Spiel zum Programmtitel finden (beide Teams im Titel bevorzugt). */
    suspend fun find(title: String, at: Long): SportMatch? = coroutineScope {
        val prefs = FiptvSportPrefs.state.value
        val leagues = SportLeague.entries.filter { prefs.enabled(it) || prefs.followsLeague(it) }
        val games = leagues.map { lg -> async { runCatching { SportRepository.currentScoreboard(lg) }.getOrDefault(emptyList()) } }.awaitAll().flatten()
        val t = SportSourceFinder.norm(title)
        fun hits(team: SportTeam) = SportSourceFinder.keywords(team).any { t.contains(" $it ") }
        games.filter { kotlin.math.abs(it.startMs - at) < 4 * 3600_000L || it.isLive }
            .map { g -> g to ((if (hits(g.home.team)) 1 else 0) + (if (hits(g.away.team)) 1 else 0)) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<SportMatch, Int>> { it.second }.thenByDescending { it.first.isLive })
            .firstOrNull()?.first
    }
}

@Composable
fun FiptvLiveMatchPanel(programTitle: String, programStart: Long, onClose: () -> Unit) {
    var match by remember { mutableStateOf<SportMatch?>(null) }
    var detail by remember { mutableStateOf<SportMatchDetail?>(null) }
    var searching by remember { mutableStateOf(true) }
    LaunchedEffect(programTitle) {
        searching = true
        match = runCatching { FiptvLiveMatchInfo.find(programTitle, programStart) }.getOrNull()
        searching = false
        val m = match ?: return@LaunchedEffect
        while (true) {
            detail = runCatching { SportRepository.matchDetail(m.league, m.id) }.getOrNull() ?: detail
            if (detail?.match?.isFinished == true) break
            delay(30_000)
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { onClose() }
    val list = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(Modifier.fillMaxSize().fiptvTap(onClose), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.fillMaxHeight().width(420.dp).background(Color(0xF0101318)).padding(20.dp)
                .focusRequester(focus).focusable()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { scope.launch { list.animateScrollBy(160f) }; true }
                        Key.DirectionUp -> { scope.launch { list.animateScrollBy(-160f) }; true }
                        Key.DirectionCenter, Key.Enter, Key.DirectionLeft -> { onClose(); true }
                        else -> false
                    }
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Spielinfos", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            val m = detail?.match ?: match
            when {
                m == null && searching -> Text("Suche das Spiel zu „$programTitle“ …", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                m == null -> Text("Zu „$programTitle“ wurde kein Spiel mit Ergebnissen gefunden.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                else -> {
                    Text(m.league.label + " · " + (if (m.isLive) SportRepository.statusText(m) else if (m.isFinished) "Beendet" else SportRepository.formatTime(m.startMs) + " Uhr"),
                        color = if (m.isLive) Color(0xFFFF6B60) else Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TeamCol(m.home.team, Modifier.weight(1f))
                        Text("${m.home.score ?: "-"} : ${m.away.score ?: "-"}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        TeamCol(m.away.team, Modifier.weight(1f))
                    }
                    val d = detail
                    LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        if (d != null && d.events.isNotEmpty()) {
                            item { Text("Ereignisse", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                            items(d.events.reversed()) { e ->
                                val home = e.teamId == m.home.team.id
                                Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(e.minute, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.width(48.dp))
                                    Text(when (e.type) { "goal" -> "⚽ "; "yellow" -> "🟨 "; "red" -> "🟥 "; "sub" -> "🔁 "; else -> "" } + e.text,
                                        color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        textAlign = if (home) TextAlign.Start else TextAlign.End, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        if (d != null && d.periods.isNotEmpty()) {
                            item { Text("Abschnitte", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                            items(d.periods) { (label, h, a) -> StatLine(label, h, a) }
                        }
                        if (d != null && d.stats.isNotEmpty()) {
                            item { Text("Statistik", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                            items(d.stats.take(10)) { s -> StatLine(s.label, s.home, s.away) }
                        }
                        if (d != null && d.leaders.isNotEmpty()) {
                            item { Text("Beste Spieler", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                            items(d.leaders) { l -> StatLine(l.category, l.player, l.value) }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                        item { Text("OK oder Zurück: schließen · ▲▼ blättern", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamCol(t: SportTeam, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (t.logo != null) AsyncImage(t.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.size(44.dp))
        Text(t.name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StatLine(label: String, h: String, a: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(h, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(70.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
        Text(a, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(110.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
