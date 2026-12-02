package com.arflix.tv.fiptv.sport

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * fIPTV Sport-Einstellungen (Vorbild mtivi): Ligen ein/aus, Sportarten ausblenden, Ligen folgen,
 * angeheftete Spiele, Erinnerung vor Anpfiff, Sender nach Sprache/Qualität sortieren.
 */
object FiptvSportPrefs {
    private const val PREFS = "fiptv_sport_prefs"

    data class State(
        /** Ligen, deren Standard (an/aus) umgedreht wurde */
        val toggled: Set<String> = emptySet(),
        val hiddenSports: Set<String> = emptySet(),
        val followedLeagues: Set<String> = emptySet(),
        /** Angeheftete Spiele: Spiel-ID → Liga-Kürzel */
        val pins: Map<String, String> = emptyMap(),
        /** Minuten vor Anpfiff (0 = aus) */
        val kickoffLead: Int = 15,
        /** Bevorzugte Sprache der Sender (z. B. „de“), leer = egal */
        val language: String = "de",
        /** 0 = beste Qualität zuerst, 1 = egal */
        val qualityFirst: Boolean = true,
    ) {
        fun enabled(l: SportLeague) = l.on != (l.code in toggled)
        fun visible(s: HubSport) = s.name !in hiddenSports
        fun followsLeague(l: SportLeague) = l.code in followedLeagues
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var loaded = false

    fun load(context: Context): State {
        if (loaded) return _state.value
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun set(k: String) = p.getStringSet(k, emptySet())!!.toSet()
        val pins = runCatching {
            val o = JSONObject(p.getString("pins", "{}")!!)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        _state.value = State(
            toggled = set("toggled"), hiddenSports = set("hidden"), followedLeagues = set("leagues"), pins = pins,
            kickoffLead = p.getInt("lead", 15), language = p.getString("lang", "de")!!, qualityFirst = p.getBoolean("quality", true),
        )
        loaded = true
        return _state.value
    }

    private fun save(context: Context, s: State) {
        _state.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet("toggled", s.toggled).putStringSet("hidden", s.hiddenSports).putStringSet("leagues", s.followedLeagues)
            .putString("pins", JSONObject(s.pins as Map<*, *>).toString()).putInt("lead", s.kickoffLead)
            .putString("lang", s.language).putBoolean("quality", s.qualityFirst).apply()
    }

    private fun edit(context: Context, f: (State) -> State) = save(context, f(load(context)))

    fun toggleLeague(context: Context, l: SportLeague) = edit(context) { it.copy(toggled = it.toggled.flip(l.code)) }
    fun toggleSport(context: Context, s: HubSport) = edit(context) { it.copy(hiddenSports = it.hiddenSports.flip(s.name)) }
    fun toggleFollowLeague(context: Context, l: SportLeague) = edit(context) {
        // Wer einer Liga folgt, will sie auch im Hub sehen
        val st = it.copy(followedLeagues = it.followedLeagues.flip(l.code))
        if (st.followsLeague(l) && !st.enabled(l)) st.copy(toggled = st.toggled.flip(l.code)) else st
    }
    fun togglePin(context: Context, m: SportMatch) = edit(context) {
        it.copy(pins = if (m.id in it.pins) it.pins - m.id else (it.pins + (m.id to m.league.code)).entries.toList().takeLast(4).associate { e -> e.key to e.value })
    }
    fun unpin(context: Context, id: String) = edit(context) { it.copy(pins = it.pins - id) }
    fun cycleLead(context: Context) = edit(context) {
        val steps = listOf(0, 5, 15, 30, 60)
        it.copy(kickoffLead = steps[(steps.indexOf(it.kickoffLead).coerceAtLeast(0) + 1) % steps.size])
    }
    fun cycleLanguage(context: Context) = edit(context) {
        val langs = listOf("de", "en", "fr", "")
        it.copy(language = langs[(langs.indexOf(it.language).coerceAtLeast(0) + 1) % langs.size])
    }
    fun toggleQuality(context: Context) = edit(context) { it.copy(qualityFirst = !it.qualityFirst) }

    fun languageLabel(code: String) = when (code) { "de" -> "Deutsch"; "en" -> "Englisch"; "fr" -> "Französisch"; else -> "Egal" }

    private fun Set<String>.flip(v: String) = if (v in this) this - v else this + v

    /** Für die Übertragung auf andere Geräte. */
    fun exportJson(context: Context): String {
        val s = load(context)
        return JSONObject().put("toggled", JSONArray(s.toggled.toList())).put("hidden", JSONArray(s.hiddenSports.toList()))
            .put("leagues", JSONArray(s.followedLeagues.toList())).toString()
    }
}

/** Sprache eines Senders aus Name/Gruppe (für die Reihenfolge der Sender eines Spiels). */
internal fun channelLanguage(nameAndGroup: String): String? {
    val n = " " + nameAndGroup.uppercase().replace(Regex("[^A-Z0-9]+"), " ") + " "
    return when {
        Regex(" (DE|GER|DEU|GERMANY|DEUTSCH|AT|AUT|CH|SKY DE|DAZN DE) ").containsMatchIn(n) -> "de"
        Regex(" (UK|GB|EN|ENG|US|USA|CA|AU) ").containsMatchIn(n) -> "en"
        Regex(" (FR|FRA|FRANCE|BE FR) ").containsMatchIn(n) -> "fr"
        Regex(" (IT|ITA|ES|ESP|PT|POR|NL|PL|TR|AR|ARAB|RO|HU|CZ|GR|RU|EX YU|EXYU|ALB|BG) ").containsMatchIn(n) -> "xx"
        else -> null
    }
}
