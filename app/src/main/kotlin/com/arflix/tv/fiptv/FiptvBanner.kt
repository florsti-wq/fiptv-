package com.arflix.tv.fiptv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arflix.tv.data.model.Category
import com.arflix.tv.data.model.MediaItem
import com.arflix.tv.fiptv.sport.SportMatch
import com.arflix.tv.fiptv.sport.SportRepository
import com.arflix.tv.fiptv.sport.SportViewModel
import com.arflix.tv.util.settingsDataStore
import kotlinx.coroutines.flow.first

/**
 * fIPTV (nach ARVIO 2.6 „For you“-Banner): Das Banner oben auf der Karten-Startseite blättert mit
 * ◀ ▶ durch mehrere Seiten – Weiterschauen, ein Spiel deines Teams, Neu bei deinem Anbieter,
 * ein Titel aus der Merkliste und heute Beliebtes. Welche Arten gezeigt werden, wählt man in den
 * Einstellungen (Oberfläche → Banner „Für dich“).
 */
object FiptvBanner {
    enum class Kind(val id: String, val label: String) {
        CONTINUE("continue", "Weiterschauen"),
        TEAM_GAME("team", "Spiel deines Teams"),
        PROVIDER_NEW("provider_new", "Neu bei deinem Anbieter"),
        WATCHLIST("watchlist", "Aus deiner Merkliste"),
        POPULAR("popular", "Heute beliebt"),
    }

    data class Slide(val kind: Kind, val item: MediaItem)

    const val MAX_SLIDES = 6
    private const val PREFS = "fiptv_banner"
    private const val KEY_OFF = "off"
    const val GAME_PREFIX = "fiptv_game:"

    /** Ausgeschaltete Arten (Compose-State, damit Einstellungen sofort wirken). */
    var disabled by mutableStateOf<Set<String>>(emptySet())
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        disabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_OFF, emptySet()).orEmpty().toSet()
    }

    fun isOn(kind: Kind) = kind.id !in disabled

    fun toggle(context: Context, kind: Kind) {
        load(context)
        disabled = if (kind.id in disabled) disabled - kind.id else disabled + kind.id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_OFF, disabled).apply()
    }

    fun summary(): String {
        val on = Kind.entries.filter { isOn(it) }
        return when {
            on.isEmpty() -> "Nur Beliebtes"
            on.size == Kind.entries.size -> "Alle Arten"
            else -> "${on.size} von ${Kind.entries.size}"
        }
    }

    fun isGame(item: MediaItem?): Boolean = item?.status?.startsWith(GAME_PREFIX) == true

    // ── Spiel deines Teams ──
    @Volatile private var gamesAt = 0L
    @Volatile private var gamesKey = ""
    @Volatile private var games: List<SportMatch> = emptyList()

    /** Live-Spiel oder nächstes Spiel innerhalb von 24 h der gefolgten Teams (30 Min. Zwischenspeicher). */
    suspend fun teamGame(context: Context, profileKey: androidx.datastore.preferences.core.Preferences.Key<String>): MediaItem? {
        val raw = runCatching { context.settingsDataStore.data.first()[profileKey] }.getOrNull()
        val teams = runCatching { SportViewModel.decode(raw) }.getOrDefault(emptyList())
        if (teams.isEmpty()) return null
        val now = System.currentTimeMillis()
        val key = teams.map { it.id }.sorted().joinToString(",")
        if (key != gamesKey || now - gamesAt > 30 * 60_000L) {
            games = teams.flatMap { t -> runCatching { SportRepository.teamMatches(t) }.getOrDefault(emptyList()) }
                .distinctBy { it.id }
            gamesAt = now
            gamesKey = key
        }
        val game = games.firstOrNull { it.isLive }
            ?: games.filter { it.state == "pre" && it.startMs in now..(now + 24 * 3600_000L) }.minByOrNull { it.startMs }
            ?: return null
        val home = game.home.team
        val away = game.away.team
        val line = if (game.isLive) {
            "LIVE ${game.detail} · ${game.home.score ?: "0"}:${game.away.score ?: "0"} · ${game.league.label}"
        } else {
            "${SportRepository.formatDay(game.startMs)}, ${SportRepository.formatTime(game.startMs)} Uhr · ${game.league.label}"
        }
        return MediaItem(
            id = -(game.id.hashCode().let { if (it == Int.MIN_VALUE) 1 else kotlin.math.abs(it) } % 900_000_000 + 1),
            title = "${home.name} – ${away.name}",
            subtitle = line,
            overview = line,
            image = home.logo.orEmpty(),
            backdrop = null,
            status = GAME_PREFIX + game.id + "|" + (home.logo.orEmpty()) + "|" + (away.logo.orEmpty()),
        )
    }

    fun gameLogos(item: MediaItem): Pair<String?, String?> {
        val parts = item.status.orEmpty().removePrefix(GAME_PREFIX).split('|')
        return parts.getOrNull(1)?.takeIf { it.isNotBlank() } to parts.getOrNull(2)?.takeIf { it.isNotBlank() }
    }

    /** Baut die Seiten aus den Reihen der Startseite. [popular] ist der bisherige Zufallstitel. */
    fun build(
        categories: List<Category>,
        watchlist: List<MediaItem>,
        teamGame: MediaItem?,
        popular: MediaItem?,
        popularMore: List<MediaItem>,
    ): List<Slide> {
        fun ok(item: MediaItem?) = item != null && !item.isPlaceholder
        val out = mutableListOf<Slide>()
        val used = mutableSetOf<String>()
        fun add(kind: Kind, item: MediaItem?) {
            if (!isOn(kind) && kind != Kind.POPULAR || !ok(item) || out.size >= MAX_SLIDES) return
            val key = "${item!!.mediaType}_${item.id}"
            if (!used.add(key)) return
            out += Slide(kind, item)
        }
        add(Kind.CONTINUE, categories.firstOrNull { it.id == "continue_watching" }?.items?.firstOrNull { ok(it) && it.hasOpenableId })
        add(Kind.TEAM_GAME, teamGame)
        add(Kind.PROVIDER_NEW, categories.firstOrNull { it.id.endsWith("provider_new") }?.items?.firstOrNull { ok(it) && it.hasOpenableId })
        add(Kind.WATCHLIST, watchlist.filter { ok(it) && it.hasOpenableId && !it.isWatched }.shuffled().firstOrNull())
        if (isOn(Kind.POPULAR) || out.isEmpty()) {
            add(Kind.POPULAR, popular)
            popularMore.forEach { if (out.count { s -> s.kind == Kind.POPULAR } < 2) add(Kind.POPULAR, it) }
        }
        return out
    }
}
