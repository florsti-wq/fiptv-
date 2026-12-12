package com.arflix.tv.fiptv.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.arflix.tv.data.model.IptvChannel
import com.arflix.tv.data.model.MediaItem
import com.arflix.tv.data.model.MediaType
import com.arflix.tv.fiptv.fiptvTap
import com.arflix.tv.fiptv.mediathek.MediathekItem
import com.arflix.tv.fiptv.mediathek.MediathekRepository
import com.arflix.tv.fiptv.vod.VodMovie
import com.arflix.tv.fiptv.vod.VodSeries
import com.arflix.tv.fiptv.youtube.YtVideo
import java.text.Normalizer

/**
 * fIPTV (Idee aus Haven): der beste Treffer über alle Bereiche, groß oben in der Suche.
 */
internal sealed class BestHit(val score: Int) {
    class Catalog(val item: MediaItem, s: Int) : BestHit(s)
    class Channel(val channel: IptvChannel, s: Int) : BestHit(s)
    class Epg(val hit: EpgHit, s: Int) : BestHit(s)
    class Movie(val movie: VodMovie, s: Int) : BestHit(s)
    class Series(val series: VodSeries, s: Int) : BestHit(s)
    class Mediathek(val item: MediathekItem, s: Int) : BestHit(s)
    class Youtube(val video: YtVideo, s: Int) : BestHit(s)
}

private val PREFIX = Regex("""^\s*(\|?[A-Z]{2,4}\|?\s*[:|\-–]\s*)+""")
private val TAGS = Regex("""\b(uhd|fhd|hd|sd|4k|hevc|h265|raw|multi|ger|de|deu|german)\b""", RegexOption.IGNORE_CASE)

private val YEAR = Regex("""\(\d{4}\)""")
private val MN = Regex("""\p{Mn}+""")
private val NON_ALNUM = Regex("""[^a-z0-9]+""")

private fun norm(text: String): String {
    val noPrefix = PREFIX.replace(text, "")
    val noYear = noPrefix.replace(YEAR, " ").replace(TAGS, " ")
    val ascii = Normalizer.normalize(noYear.lowercase(), Normalizer.Form.NFD).replace(MN, "")
    return ascii.replace(NON_ALNUM, " ").trim()
}

/** 100 genau, 85 beginnt so, 70 ganzes Wort darin, sonst 0 */
private fun match(title: String, q: String): Int {
    val t = norm(title)
    if (t.isEmpty() || q.isEmpty()) return 0
    return when {
        t == q -> 100
        t.startsWith("$q ") || t.startsWith(q) && q.length >= 4 -> 85 - ((t.length - q.length) / 6).coerceAtMost(10)
        " $t ".contains(" $q ") -> 70
        else -> 0
    }
}

internal fun bestHit(state: FiptvSearchState): BestHit? {
    val q = norm(state.query)
    if (q.length < 2) return null
    val all = buildList<BestHit> {
        state.catalog.items.orEmpty().take(10).forEach { add(BestHit.Catalog(it, match(it.title, q) + 6)) }
        state.series.items.orEmpty().take(20).forEach { add(BestHit.Series(it, match(it.name, q) + 4)) }
        state.movies.items.orEmpty().take(20).forEach { add(BestHit.Movie(it, match(it.name, q) + 4)) }
        state.channels.items.orEmpty().take(20).forEach { add(BestHit.Channel(it, match(it.name, q) + 5)) }
        state.epg.items.orEmpty().take(20).forEach { add(BestHit.Epg(it, match(it.program.title, q) + if (it.live) 3 else 0)) }
        state.mediathek.items.orEmpty().take(10).forEach { add(BestHit.Mediathek(it, match(it.title, q))) }
        state.youtube.items.orEmpty().take(5).forEach { add(BestHit.Youtube(it, match(it.title, q) - 5)) }
    }
    return all.filter { it.score >= 70 }.maxByOrNull { it.score }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun BestHitCard(hit: BestHit, onClick: () -> Unit) {
    val image: String?
    val wide: Boolean
    val kind: String
    val title: String
    val line: String
    val action: String
    when (hit) {
        is BestHit.Catalog -> {
            image = hit.item.backdrop?.takeIf { it.isNotBlank() } ?: hit.item.image.ifBlank { null }; wide = !hit.item.backdrop.isNullOrBlank()
            kind = if (hit.item.mediaType == MediaType.TV) "Serie" else "Film"
            title = hit.item.title; line = listOf(hit.item.year, hit.item.overview).filter { it.isNotBlank() }.joinToString(" · "); action = "Details und Quellen"
        }
        is BestHit.Series -> { image = hit.series.poster; wide = false; kind = "Serie beim Anbieter"; title = hit.series.name; line = hit.series.plot.orEmpty(); action = "Öffnen" }
        is BestHit.Movie -> { image = hit.movie.poster; wide = false; kind = "Film beim Anbieter"; title = hit.movie.name; line = hit.movie.rating?.let { "★ $it" }.orEmpty(); action = "Abspielen" }
        is BestHit.Channel -> { image = hit.channel.logo; wide = false; kind = "Sender"; title = hit.channel.name; line = hit.channel.group; action = "Einschalten" }
        is BestHit.Epg -> {
            image = hit.hit.channel.logo; wide = false; kind = if (hit.hit.live) "Läuft gerade" else "Im TV-Programm"
            title = hit.hit.program.title; line = hit.hit.channel.name; action = if (hit.hit.live) "Ansehen" else "Merken"
        }
        is BestHit.Mediathek -> { image = null; wide = false; kind = "Mediathek · ${MediathekRepository.channelLabel(hit.item.channel)}"; title = hit.item.title; line = hit.item.description.orEmpty(); action = "Öffnen" }
        is BestHit.Youtube -> { image = hit.video.thumbnail; wide = true; kind = "YouTube · ${hit.video.channelTitle}"; title = hit.video.title; line = ""; action = "Ansehen" }
    }
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 40.dp).fillMaxWidth().height(200.dp).fiptvTap(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = com.arflix.tv.fiptv.FiptvTheme.panelHiOr(Color(0xFF1B1F2A)), contentColor = Color.White,
            focusedContainerColor = com.arflix.tv.fiptv.FiptvTheme.panelHiOr(Color(0xFF232838)), focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(3.dp, Color.White), shape = shape),
        ),
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxHeight().width(if (wide) 356.dp else 134.dp).clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                    .background(Color(0xFF262B36)),
                contentAlignment = Alignment.Center,
            ) {
                if (!image.isNullOrBlank()) AsyncImage(
                    model = image, contentDescription = null,
                    contentScale = if (hit is BestHit.Channel || hit is BestHit.Epg) ContentScale.Fit else ContentScale.Crop,
                    modifier = if (hit is BestHit.Channel || hit is BestHit.Epg) Modifier.padding(20.dp).fillMaxSize() else Modifier.fillMaxSize(),
                )
                else Text(title.take(2).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.5f))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("BESTER TREFFER · ${kind.uppercase()}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.arflix.tv.fiptv.FiptvTheme.accentOr(Color(0xFF7EF2FF)))
                Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line.isNotBlank()) Text(line, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(listOf(com.arflix.tv.fiptv.FiptvTheme.accentOr(Color(0xFF22D3EE)), com.arflix.tv.fiptv.FiptvTheme.accent2Or(Color(0xFF8B5CF6)))))
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) { Text("▶  $action", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }
        }
    }
}
