package com.arflix.tv.ui.screens.tv.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.arflix.tv.data.model.IptvNowNext
import com.arflix.tv.data.model.IptvProgram
import com.arflix.tv.fiptv.live.FiptvEpgOffset
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * fIPTV: Merkt sich das zusammengeführte Programm je Sender. Es ändert sich nur, wenn neue Daten kommen
 * oder eine Sendung beginnt oder endet – vorher wurde es für alle 128 geladenen Sender (rund 60 Stunden
 * Programm je Sender) alle 30 Sekunden und für jede Zeile noch einmal neu gebaut, mitten im Blättern.
 */
internal class GuideMergeCache(private val limit: Int = 1_000) {
    private class Entry(
        val primary: IptvNowNext?,
        val secondary: IptvNowNext?,
        val from: Long,
        val until: Long,
        val result: IptvNowNext?,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /** Gleiches Ergebnis wie [mergeGuideSlices]; unverändert ist es sogar dasselbe Objekt. */
    fun merge(channelId: String, primary: IptvNowNext?, secondary: IptvNowNext?, nowMs: Long): IptvNowNext? {
        if (primary == null && secondary == null) return null
        entries[channelId]?.let {
            if (it.primary === primary && it.secondary === secondary && nowMs >= it.from && nowMs < it.until) return it.result
        }
        var from = Long.MIN_VALUE
        var until = Long.MAX_VALUE
        fun edge(at: Long) { if (at <= nowMs) { if (at > from) from = at } else if (at < until) until = at }
        fun edges(program: IptvProgram?) { if (program != null) { edge(program.startUtcMillis); edge(program.endUtcMillis) } }
        fun edges(guide: IptvNowNext?) {
            if (guide == null) return
            guide.recent.forEach { edges(it) }
            edges(guide.now); edges(guide.next); edges(guide.later)
            guide.upcoming.forEach { edges(it) }
        }
        edges(primary); edges(secondary)
        val result = mergeGuideSlices(primary, secondary, nowMs)
        if (entries.size >= limit) entries.clear()
        entries[channelId] = Entry(primary, secondary, from, until, result)
        return result
    }

    fun clear() = entries.clear()
}

internal object FiptvGuideSmooth {
    val screen = GuideMergeCache()
    val rows = GuideMergeCache()

    /** Nimmt frisch gelesenes Programm auf und bereitet es im Hintergrund vor, damit die Anzeige es nur noch abholt. */
    suspend fun prepare(
        previous: Map<String, IptvNowNext>,
        fresh: Map<String, IptvNowNext>,
        ids: Set<String>,
        snapshot: Map<String, IptvNowNext>,
    ): Map<String, IptvNowNext> = withContext(Dispatchers.Default) {
        val next = retainGuideWindows(previous, fresh, ids)
        // Mit Zeitversatz entstehen beim Anzeigen neue Objekte, dann wäre die Vorarbeit umsonst.
        if (FiptvEpgOffset.isEmpty()) {
            val now = System.currentTimeMillis()
            ids.forEach { id ->
                ensureActive()
                rows.merge(id, screen.merge(id, snapshot[id], next[id], now), next[id], now)
            }
        }
        next
    }
}

/** Das Programm aller geladenen Sender. Bleibt dasselbe Objekt, solange sich an keinem Sender etwas ändert. */
@Composable
internal fun rememberEffectiveGuide(
    snapshot: Map<String, IptvNowNext>,
    indexed: Map<String, IptvNowNext>,
    ids: Set<String>,
    clockMillis: Long,
): Map<String, IptvNowNext> {
    DisposableEffect(Unit) {
        onDispose {
            FiptvGuideSmooth.screen.clear()
            FiptvGuideSmooth.rows.clear()
        }
    }
    val last = remember { arrayOfNulls<Map<String, IptvNowNext>>(1) }
    return remember(snapshot, indexed, ids, clockMillis) {
        val guide = HashMap(indexed)
        ids.forEach { id -> FiptvGuideSmooth.screen.merge(id, snapshot[id], indexed[id], clockMillis)?.let { guide[id] = it } }
        val before = last[0]
        if (before != null && before.size == guide.size && guide.all { (id, value) -> before[id] === value }) before
        else guide.also { last[0] = it }
    }
}

/**
 * Nach ARVIO 2.7 (#1298): Ein Sender mit 25 oder 30 Bildern bittet Android, den ganzen Bildschirm so langsam
 * laufen zu lassen. Im Vollbild passt das; als kleines Vorschaubild halbiert es die Flüssigkeit des Programmführers.
 */
@Composable
internal fun FiptvGuideRefreshRate(player: ExoPlayer, fullScreen: Boolean) {
    LaunchedEffect(player, fullScreen) {
        player.videoChangeFrameRateStrategy =
            if (fullScreen) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
    }
}
