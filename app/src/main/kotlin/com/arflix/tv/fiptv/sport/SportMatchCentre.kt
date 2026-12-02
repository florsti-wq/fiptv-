package com.arflix.tv.fiptv.sport

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.arflix.tv.fiptv.FiptvIcons
import com.arflix.tv.fiptv.youtube.YtVideo
import com.arflix.tv.navigation.FiptvNav

/*
 * fIPTV Spielzentrale (Vorbild mtivi): Spielstand je Abschnitt, direkter Vergleich, Schiedsrichter,
 * Ort und Wetter, Trainer, beste Spieler, Tabelle, Highlights; dazu Golf-Rangliste, UFC-Kampfabende
 * und „Sport anpassen“.
 */

private fun day(ms: Long) = SportRepository.formatDay(ms)
private fun time(ms: Long) = SportRepository.formatTime(ms)

internal fun LazyListScope.matchCentreItems(
    d: SportMatchDetail,
    highlights: List<YtVideo>,
    context: Context,
    onTeam: (SportTeam) -> Unit,
    onWatch: () -> Unit,
) {
    val m = d.match
    // Aktionen: ansehen, anheften, Liga folgen
    item(key = "mc-actions") {
        val prefs by FiptvSportPrefs.state.collectAsState()
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            if (!m.isFinished) item { Pill("Ansehen – Sender suchen", false, onWatch, small = true, icon = FiptvIcons.OnTv) }
            if (!m.isFinished) item {
                val pinned = m.id in prefs.pins
                Pill(if (pinned) "Angeheftet" else "Spielstand anheften", pinned, { FiptvSportPrefs.togglePin(context, m) }, small = true, icon = FiptvIcons.Star)
            }
            item {
                val follows = prefs.followsLeague(m.league)
                Pill(if (follows) "Folge ${m.league.label}" else "${m.league.label} folgen", follows, { FiptvSportPrefs.toggleFollowLeague(context, m.league) }, small = true, icon = FiptvIcons.Trophy)
            }
            item { Pill(m.home.team.name, false, { onTeam(m.home.team) }, small = true) }
            item { Pill(m.away.team.name, false, { onTeam(m.away.team) }, small = true) }
        }
    }
    if (d.periods.isNotEmpty()) {
        item(key = "mc-per") { Section("Spielstand nach Abschnitten") }
        items(d.periods, key = { "mc-p" + it.first }) { (label, h, a) ->
            FocusCard(onClick = {}) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(h, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(80.dp))
                    Text(label, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text(a, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(80.dp))
                }
            }
        }
    }
    if (d.leaders.isNotEmpty()) {
        item(key = "mc-lead") { Section("Beste Spieler") }
        items(d.leaders.size) { i ->
            val l = d.leaders[i]
            val team = if (l.teamId == m.away.team.id) m.away.team else m.home.team
            FocusCard(onClick = {}) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(team.logo, 22); Spacer(Modifier.width(10.dp))
                    Text(l.category, color = Muted, fontSize = 13.sp, modifier = Modifier.width(110.dp))
                    Text(l.player, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(l.value, color = Color.White, fontSize = 14.sp)
                }
            }
        }
    }
    // Spielinfos: Ort, Wetter, Zuschauer, Schiedsrichter, Trainer
    val info = buildList {
        listOfNotNull(d.venue, d.city).joinToString(", ").takeIf { it.isNotBlank() }?.let { add("Stadion" to it) }
        d.weather?.let { add("Wetter" to it) }
        d.attendance?.let { add("Zuschauer" to it) }
        d.coaches[m.home.team.id]?.let { add("Trainer ${m.home.team.name}" to it) }
        d.coaches[m.away.team.id]?.let { add("Trainer ${m.away.team.name}" to it) }
        d.officials.take(5).forEach { add(it) }
    }
    if (info.isNotEmpty()) {
        item(key = "mc-info") { Section("Spielinfos") }
        items(info.size) { i ->
            val (k, v) = info[i]
            FocusCard(onClick = {}) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(k, color = Muted, fontSize = 14.sp, modifier = Modifier.width(220.dp))
                    Text(v, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (d.h2h.isNotEmpty()) {
        item(key = "mc-h2h") { Section("Direkter Vergleich – letzte Duelle") }
        items(d.h2h, key = { "mc-h" + it.id }) { g ->
            FocusCard(onClick = {}) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (g.startMs > 0) java.time.Instant.ofEpochMilli(g.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yy")) else "", color = Muted, fontSize = 13.sp, modifier = Modifier.width(76.dp))
                    Text(g.home.team.name, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${g.home.score ?: "–"} : ${g.away.score ?: "–"}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
                    Text(g.away.team.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(g.detail, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp).padding(start = 8.dp))
                }
            }
        }
    }
    if (d.table.size >= 3) {
        item(key = "mc-tab") { Section("Tabelle") }
        tableItems(d.table, highlightId = null, onTeam = onTeam)
    }
    if (highlights.isNotEmpty()) {
        item(key = "mc-hl") { Section("Highlights (YouTube)", FiptvIcons.PlayCircle) }
        items(highlights, key = { "mc-v" + it.id }) { v ->
            FocusCard(onClick = {
                com.arflix.tv.fiptv.search.FiptvSearchBridge.youtube = v
                FiptvNav.open(FiptvNav.YOUTUBE)
            }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = v.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(140.dp).height(79.dp).clip(RoundedCornerShape(6.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(v.channelTitle, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ---------- Golf ----------

internal fun LazyListScope.golfLeaderboardItems(t: GolfTournament?) {
    if (t == null) {
        item { Text("Gerade läuft kein Turnier.", color = Muted, fontSize = 15.sp) }
        return
    }
    item(key = "g-head") {
        Column(Modifier.padding(bottom = 4.dp)) {
            Text(t.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(t.venue.takeIf { it.isNotBlank() }, "${day(t.startMs)} – ${day(t.endMs)}", t.detail.takeIf { it.isNotBlank() }).joinToString(" · "),
                color = if (t.state == "in") LiveRed else Muted, fontSize = 13.sp)
        }
    }
    item(key = "g-cols") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Cell("Pl.", 50); Text("Spieler", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 34.dp))
            Cell("Gesamt", 70); Cell("Runde", 60); Cell("Loch", 70); Cell("R1–R4", 160)
        }
    }
    items(t.players.take(80), key = { "g-" + it.name + it.position }) { p ->
        FocusCard(onClick = {}) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Cell(p.position, 50, bold = true, color = Color.White)
                Logo(p.flag, 20); Spacer(Modifier.width(12.dp))
                Text(p.name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Cell(p.toPar, 70, bold = true, color = if (p.toPar.startsWith("-")) Color(0xFFFF6B60) else Color.White)
                Cell(p.today, 60); Cell(p.thru, 70); Cell(p.rounds.joinToString(" "), 160)
            }
        }
    }
}

internal fun LazyListScope.golfScheduleItems(list: List<GolfTournament>) {
    if (list.isEmpty()) { item { Text("Keine Turniere gefunden.", color = Muted, fontSize = 15.sp) }; return }
    item { Section("Turniere der Saison", FiptvIcons.Trophy) }
    val now = System.currentTimeMillis()
    items(list.filter { it.endMs == 0L || it.endMs > now - 7 * 24 * 3600_000L }, key = { "gs-" + it.id + it.startMs }) { t ->
        FocusCard(onClick = {}, highlighted = t.state == "in") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${day(t.startMs)} – ${day(t.endMs)}", color = Muted, fontSize = 13.sp, modifier = Modifier.width(190.dp))
                Text(t.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(when (t.state) { "in" -> "läuft"; "post" -> "beendet"; else -> "" }, color = if (t.state == "in") LiveRed else Muted, fontSize = 13.sp)
            }
        }
    }
}

// ---------- Kampfsport ----------

internal fun LazyListScope.fightItems(nights: List<FightNight>) {
    if (nights.isEmpty()) { item { Text("Keine Kampfabende gefunden.", color = Muted, fontSize = 15.sp) }; return }
    nights.forEach { n ->
        item(key = "f-" + n.id) {
            Column(Modifier.padding(top = 12.dp)) {
                Text(n.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(listOfNotNull("${day(n.startMs)} ${time(n.startMs)} Uhr", n.venue.takeIf { it.isNotBlank() },
                    when (n.state) { "in" -> "LÄUFT"; "post" -> "beendet"; else -> null }).joinToString(" · "),
                    color = if (n.state == "in") LiveRed else Muted, fontSize = 13.sp)
            }
        }
        items(n.bouts, key = { "fb-" + n.id + it.id }) { b ->
            FocusCard(onClick = {}) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(150.dp)) {
                        Text(b.weight, color = Muted, fontSize = 12.sp, maxLines = 1)
                        if (b.segment.isNotBlank()) Text(b.segment, color = Muted, fontSize = 11.sp, maxLines = 1)
                    }
                    FighterCell(b.f1, Modifier.weight(1f), end = true)
                    Text(if (b.state == "post") "–" else "vs", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
                    FighterCell(b.f2, Modifier.weight(1f), end = false)
                    Text(if (b.state == "in") "LIVE" else if (b.state == "post") b.detail else time(b.startMs),
                        color = if (b.state == "in") LiveRed else Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End, modifier = Modifier.width(140.dp))
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun FighterCell(f: Fighter, modifier: Modifier, end: Boolean) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (end) Arrangement.End else Arrangement.Start) {
        if (!end) { Logo(f.flag, 18); Spacer(Modifier.width(8.dp)) }
        Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            Text((if (f.winner) "🏆 " else "") + f.name, color = Color.White, fontSize = 15.sp,
                fontWeight = if (f.winner) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.record.isNotBlank()) Text(f.record, color = Muted, fontSize = 11.sp)
        }
        if (end) { Spacer(Modifier.width(8.dp)); Logo(f.flag, 18) }
    }
}

// ---------- Sport anpassen ----------

internal fun LazyListScope.sportSettingsItems(context: Context) {
    item(key = "set-hint") {
        Text("Wie bei mtivi: Sportarten ausblenden, Ligen ein- und ausschalten, Ligen folgen und festlegen, welche Sender zuerst kommen. " +
            "Ausgeschaltete Ligen werden im Sports-Hub nicht geladen (schneller).", color = Muted, fontSize = 13.sp)
    }
    item(key = "set-chan") { Section("Sender und Hinweise", FiptvIcons.OnTv) }
    item(key = "set-lang") {
        val prefs by FiptvSportPrefs.state.collectAsState()
        SettingRow("Sender-Sprache zuerst", FiptvSportPrefs.languageLabel(prefs.language)) { FiptvSportPrefs.cycleLanguage(context) }
    }
    item(key = "set-qual") {
        val prefs by FiptvSportPrefs.state.collectAsState()
        SettingRow("Beste Bildqualität zuerst (4K, FHD)", if (prefs.qualityFirst) "An" else "Aus") { FiptvSportPrefs.toggleQuality(context) }
    }
    item(key = "set-lead") {
        val prefs by FiptvSportPrefs.state.collectAsState()
        SettingRow("Erinnerung vor Anpfiff (gefolgte Teams, angeheftete Spiele)", if (prefs.kickoffLead == 0) "Aus" else "${prefs.kickoffLead} Min. vorher") {
            FiptvSportPrefs.cycleLead(context)
        }
    }
    item(key = "set-goal") {
        var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(FiptvGoalAlerts.enabled(context)) }
        SettingRow("Tor-Alarm, Anpfiff und Endstand", if (on) "An" else "Aus") { on = !on; FiptvGoalAlerts.setEnabled(context, on) }
    }
    item(key = "set-sports") { Section("Sportarten im Sports-Hub", FiptvIcons.Overview) }
    items(HubSport.entries.toList(), key = { "set-s-" + it.name }) { sp ->
        val prefs by FiptvSportPrefs.state.collectAsState()
        SettingRow(sp.label, if (prefs.visible(sp)) "Sichtbar" else "Ausgeblendet") { FiptvSportPrefs.toggleSport(context, sp) }
    }
    LeagueGroup.entries.forEach { g ->
        val leagues = SportLeague.entries.filter { it.group == g }
        if (leagues.isEmpty()) return@forEach
        item(key = "set-g-" + g.name) { Section("Ligen: ${g.label}", if (g.soccer) FiptvIcons.Football else FiptvIcons.Trophy) }
        items(leagues, key = { "set-l-" + it.code }) { lg ->
            val prefs by FiptvSportPrefs.state.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f)) {
                    SettingRow(lg.label, if (prefs.enabled(lg)) "Im Hub" else "Aus") { FiptvSportPrefs.toggleLeague(context, lg) }
                }
                Pill(if (prefs.followsLeague(lg)) "★ Gefolgt" else "☆ Folgen", prefs.followsLeague(lg), { FiptvSportPrefs.toggleFollowLeague(context, lg) }, small = true)
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    FocusCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = if (value in setOf("Aus", "Ausgeblendet")) Muted else Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
