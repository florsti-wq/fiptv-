package com.arflix.tv.fiptv.sport

import com.arflix.tv.R
import com.arflix.tv.data.model.IptvChannel
import com.arflix.tv.data.model.IptvProgram

/**
 * fIPTV Sports-Hub (Optik nach ARVIO 2.5): Sportarten, nach denen das TV-Programm des eigenen
 * Anbieters durchsucht wird. Fußball kommt zusätzlich mit Ergebnissen von ESPN.
 * Die Suchwörter stehen in normalisierter Form (klein, ohne Umlaute, Leerzeichen an den Rändern).
 */
enum class HubSport(val label: String, val card: Int, val terms: Regex, val teams: Boolean) {
    FOOTBALL("Fußball", R.drawable.sports_card_football, Regex(" (fussball|football|soccer|bundesliga|2 bundesliga|3 liga|champions league|europa league|conference league|premier league|la liga|serie a|ligue 1|eredivisie|dfb pokal|uefa|fifa|em qualifikation|wm qualifikation|nations league|frauen bundesliga) "), true),
    ICE_HOCKEY("Eishockey", R.drawable.sports_card_hockey, Regex(" (eishockey|ice hockey|nhl|penny del|del2|ice hockey league|hockey) "), true),
    HANDBALL("Handball", R.drawable.sports_card_other, Regex(" (handball|hbl|ehf) "), true),
    BASKETBALL("Basketball", R.drawable.sports_card_basketball, Regex(" (basketball|nba|wnba|bbl|euroleague|eurocup basketball) "), true),
    AMERICAN_FOOTBALL("American Football", R.drawable.sports_card_american_football, Regex(" (american football|nfl|ncaa football|super bowl|elf european league|gfl) "), true),
    F1("Formel 1", R.drawable.sports_card_motor_sports, Regex(" (formel 1|formula 1|formula one|f1) "), false),
    MOTORSPORT("Motorsport", R.drawable.sports_card_motor_sports, Regex(" (motorsport|motogp|moto gp|moto2|moto3|dtm|nascar|indycar|superbike|formel e|formula e|rallye|rally|wec|le mans|nurburgring|speedway|motocross|formel 2|formula 2) "), false),
    AUSSIE_RULES("Australian Football", R.drawable.sports_card_afl, Regex(" (australian football|afl|aussie rules) "), true),
    TENNIS("Tennis", R.drawable.sports_card_tennis, Regex(" (tennis|atp|wta|davis cup|billie jean king|wimbledon|roland garros|french open|us open|australian open|laver cup|united cup) "), true),
    WINTER("Wintersport", R.drawable.sports_card_other, Regex(" (biathlon|ski alpin|alpine ski|ski alpine|skispringen|ski jumping|langlauf|cross country skiing|nordische kombination|nordic combined|rodeln|rennrodeln|luge|bobsport|bob weltcup|skeleton|eisschnelllauf|speed skating|snowboard|freestyle ski|eiskunstlauf|figure skating|vierschanzentournee|skiflug) "), false),
    DARTS("Darts", R.drawable.sports_card_darts, Regex(" (darts|pdc|premier league darts) "), true),
    FIGHT("Kampfsport", R.drawable.sports_card_fight, Regex(" (boxen|boxing|boxkampf|ufc|mma|bellator|pfl|kickboxen|kickboxing|glory|oktagon|ksw) "), true),
    WRESTLING("Wrestling", R.drawable.sports_card_fight, Regex(" (wwe|aew|wrestling|smackdown|wwe raw|nxt|dynamite|collision|rampage|royal rumble|wrestlemania|summerslam|survivor series) "), false),
    VOLLEYBALL("Volleyball", R.drawable.sports_card_other, Regex(" (volleyball|beachvolleyball|beach volleyball) "), true),
    CYCLING("Radsport", R.drawable.sports_card_other, Regex(" (radsport|cycling|tour de france|giro d italia|vuelta|bahnrad|radrennen|paris roubaix|tour de suisse) "), false),
    ATHLETICS("Leichtathletik", R.drawable.sports_card_other, Regex(" (leichtathletik|athletics|diamond league|marathon|track and field) "), false),
    GOLF("Golf", R.drawable.sports_card_golf, Regex(" (golf|pga|lpga|ryder cup|solheim cup|dp world tour|liv golf) "), false),
    SNOOKER("Snooker", R.drawable.sports_card_billiards, Regex(" (snooker|billard|billiards|pool billard) "), true),
    TABLE_TENNIS("Tischtennis", R.drawable.sports_card_other, Regex(" (tischtennis|table tennis|ttbl|wtt) "), true),
    RUGBY("Rugby", R.drawable.sports_card_rugby, Regex(" (rugby|six nations) "), true),
    BASEBALL("Baseball", R.drawable.sports_card_baseball, Regex(" (baseball|mlb|world series) "), true),
    CRICKET("Cricket", R.drawable.sports_card_cricket, Regex(" (cricket|t20|ipl|the ashes) "), true),
    OTHER("Weitere Sportarten", R.drawable.sports_card_other, Regex("$^"), false);

    companion object {
        /** Spezielle Begriffe vor allgemeinen: „Handball-Bundesliga“ ist Handball, nicht Fußball. */
        private val priority = listOf(WRESTLING, AUSSIE_RULES, AMERICAN_FOOTBALL, F1, MOTORSPORT, WINTER, ICE_HOCKEY, HANDBALL, BASKETBALL,
            VOLLEYBALL, TABLE_TENNIS, TENNIS, DARTS, FIGHT, CYCLING, ATHLETICS, GOLF, SNOOKER, RUGBY, BASEBALL, CRICKET, FOOTBALL)

        /** [text] in normalisierter Form (siehe [SportSourceFinder.norm]). */
        fun of(text: String): HubSport? = priority.firstOrNull { it.terms.containsMatchIn(text) }
    }
}

/** Eine Sport-Sendung aus dem TV-Programm, auf allen Sendern zusammengefasst. */
data class SportGuideEvent(
    val id: String,
    val sport: HubSport,
    val title: String,
    val programme: IptvProgram,
    val channels: List<IptvChannel>,
    /** Heim/Gast, wenn der Titel eine Paarung ist („Kiel - Magdeburg“) */
    val home: String? = null,
    val away: String? = null,
) {
    val startMs: Long get() = programme.startUtcMillis
    val endMs: Long get() = programme.endUtcMillis
    fun isLive(now: Long) = programme.isLive(now)
}

/** Keine eigentlichen Übertragungen: Zusammenfassungen, Magazine, Wiederholungen. */
internal val hubNonEvent = Regex(
    " (highlights?|zusammenfassung|zusammenfassungen|magazin|magazine|news|nachrichten|aktuell|talk|doppelpass|sportschau|sportstudio|" +
        "replay|re live|wiederholung|classic|klassiker|review|vorschau|preview|rueckblick|ruckblick|best of|dokumentation|documentary|" +
        "teleshopping|sendepause|off air|no signal|abgesagt|cancelled|canceled|postponed|tor des monats|die tore|alle tore|spieltagsanalyse) "
)
private val liveCue = Regex(" (live|live ab|direkt|ubertragung|uebertragung|event|ppv) ")
private val sportsChannelName = Regex(
    " (sport|sports|dazn|eurosport|sport1|sportdigital|magentasport|magenta sport|bein|espn|tnt sports|arena sport|sportdeutschland|red bull tv|redbull tv|laola|laola1|dyn|orf sport|sky sport news) "
)
private val matchupSplit = Regex("\\s+(?:vs\\.?|v|gegen|–|—|-)\\s+", RegexOption.IGNORE_CASE)
private val titlePrefix = Regex("^(?:\\s*(?:live|live:|re-live|sport|sport live)\\s*[:|-]\\s*)+", RegexOption.IGNORE_CASE)
private val titleSuffix = Regex("\\s*[(\\[][^)\\]]*[)\\]]\\s*$")

/** Paarung aus dem Titel: „Handball-Bundesliga: THW Kiel - SC Magdeburg“ → THW Kiel / SC Magdeburg. */
internal fun hubMatchup(title: String): Pair<String, String>? {
    var t = titlePrefix.replace(title, "").replace(titleSuffix, "").trim()
    if (t.contains(':')) t = t.substringAfterLast(':').trim()
    val parts = t.split(matchupSplit)
    if (parts.size != 2) return null
    val a = parts[0].trim().trimEnd(',', '.')
    val b = parts[1].trim().substringBefore(',').trimEnd('.')
    if (a.length !in 2..30 || b.length !in 2..30) return null
    if (a.split(' ').size > 4 || b.split(' ').size > 4) return null
    if (a.any { it.isDigit() } && a.length < 4) return null
    return a to b
}

/** Sendername ohne Qualität und Länderkürzel, damit „Sky Sport 1 HD“ und „DE: Sky Sport 1 FHD“ ein Sender sind. */
internal fun hubChannelKey(name: String): String =
    SportSourceFinder.norm(name.substringAfter('|').substringAfter(": ", name))
        .replace(Regex(" (hd|fhd|uhd|4k|sd|hevc|h265|raw|de|ger|at|ch|backup|plus|1080p?|720p?) "), " ")
        .replace(Regex(" +"), " ").trim()

/** Kurzer Name für die Sender-Plakette auf einer Karte. */
fun hubChannelBadge(name: String): String {
    val clean = name.substringAfter('|').let { if (Regex("^[A-Z]{2,3}\\s*[:|]").containsMatchIn(it)) it.substringAfter(':').substringAfter('|') else it }
        .replace(Regex("(?i)\\s+(hd|fhd|uhd|4k|sd|hevc|raw|backup|1080p?|720p?)\\b"), "").trim()
    return clean.ifBlank { name }.take(22)
}

/**
 * Durchsucht den gespeicherten Programmführer nach Sport-Übertragungen zwischen [from] und [to].
 * [skip] verwirft Sendungen, die schon als Fußballspiel von ESPN im Hub stehen.
 */
internal fun collectSportGuideEvents(
    visitLabels: ((String, String, String) -> Unit) -> Unit,
    visitGuide: (Set<String>, Long, Long, (String, IptvProgram) -> Unit) -> Unit,
    channelsByIds: (Collection<String>) -> List<IptvChannel>,
    guideChannelIds: Set<String>,
    from: Long,
    to: Long,
    skip: (HubSport, IptvProgram) -> Boolean,
): List<SportGuideEvent> {
    val names = HashMap<String, String>()
    visitLabels { id, name, group -> if (id in guideChannelIds) names[id] = "$name|$group" }
    if (names.isEmpty()) return emptyList()
    class Hit(val sport: HubSport, val programme: IptvProgram, val channels: LinkedHashSet<String>)
    val hits = LinkedHashMap<String, Hit>()
    for (chunk in names.keys.chunked(2000)) {
        visitGuide(chunk.toSet(), from, to) visit@{ id, p ->
            val minutes = (p.endUtcMillis - p.startUtcMillis) / 60_000L
            if (minutes < 20 || minutes > 12 * 60) return@visit
            val title = SportSourceFinder.norm(p.title)
            if (hubNonEvent.containsMatchIn(title)) return@visit
            val label = names[id] ?: return@visit
            val chan = SportSourceFinder.norm(label)
            val sportsChannel = sportsChannelName.containsMatchIn(chan)
            val category = SportSourceFinder.norm(p.category.orEmpty())
            val sportCategory = category.contains(" sport")
            val live = liveCue.containsMatchIn(title)
            val sport = HubSport.of(title)
                ?: HubSport.of(category).takeIf { sportCategory || sportsChannel }
                ?: if (sportsChannel && live) (HubSport.of(chan) ?: HubSport.OTHER) else null
            if (sport == null) return@visit
            // Auf allgemeinen Sendern nur, was sich eindeutig als Sport-Übertragung ausweist
            if (!sportsChannel && !sportCategory && !live && sport.teams && hubMatchup(p.title) == null) return@visit
            if (skip(sport, p)) return@visit
            val key = "${sport.name}|${title.trim()}|${p.startUtcMillis / 300_000L}"
            hits.getOrPut(key) { Hit(sport, p, LinkedHashSet()) }.channels.add(id)
        }
    }
    if (hits.isEmpty()) return emptyList()
    val channels = hits.values.flatMap { it.channels }.distinct().chunked(400).flatMap { channelsByIds(it) }.associateBy { it.id }
    return hits.map { (key, h) ->
        val list = h.channels.mapNotNull { channels[it] }.distinctBy { hubChannelKey(it.name) }
            .sortedWith(compareByDescending<IptvChannel> { Regex("(?i)\\b(uhd|4k|fhd|hd)\\b").containsMatchIn(it.name) }.thenBy { it.name.length })
        val teams = if (h.sport.teams) hubMatchup(h.programme.title) else null
        SportGuideEvent(
            id = "epg:" + key.hashCode().toUInt().toString(16),
            sport = h.sport,
            title = h.programme.title.replace(titlePrefix, "").trim().ifBlank { h.programme.title },
            programme = h.programme,
            channels = list,
            home = teams?.first,
            away = teams?.second,
        )
    }.filter { it.channels.isNotEmpty() }
        .sortedBy { it.startMs }
        .take(400)
}
