package com.arflix.tv.fiptv.player

import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.arflix.tv.data.model.MediaType
import com.arflix.tv.data.repository.SkipInterval
import org.json.JSONArray
import org.json.JSONObject

/**
 * fIPTV: Intro überspringen, das dazulernt.
 *
 * Wer bei einer Serie das Intro zweimal von Hand überspringt (Knopf „Intro überspringen“
 * oder ein Sprung nach vorn um 30 s bis 4 Min. in den ersten 15 Minuten, zweimal an ähnlicher
 * Stelle), dem überspringt fIPTV es bei dieser Serie ab dann automatisch.
 * Spult man direkt nach dem automatischen Sprung zurück, vergisst fIPTV das wieder.
 * Gespeichert pro Gerät und Serie.
 */
object FiptvIntroLearn {
    private const val PREFS = "fiptv_intro_learn"
    private const val MAX_START_MS = 15 * 60_000L
    private const val MIN_JUMP_MS = 30_000L
    private const val MAX_JUMP_MS = 240_000L
    private const val TOLERANCE_MS = 30_000L
    private val INTRO_TYPES = setOf("intro", "op", "mixed-op", "recap")

    private var prefs: SharedPreferences? = null
    private val cache = HashMap<String, JSONObject>()
    private var lastAutoKey: String? = null
    private var lastAutoEndMs = 0L
    private var lastAutoAt = 0L

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun key(mediaType: MediaType, mediaId: Int): String? =
        if (mediaType == MediaType.TV && mediaId > 0) "tv:$mediaId" else null

    fun isIntro(interval: SkipInterval?): Boolean = interval != null && interval.type.lowercase() in INTRO_TYPES

    private fun load(key: String): JSONObject = cache.getOrPut(key) {
        runCatching { JSONObject(prefs?.getString(key, null) ?: "{}") }.getOrDefault(JSONObject())
    }

    private fun save(key: String, data: JSONObject) {
        cache[key] = data
        prefs?.edit()?.putString(key, data.toString())?.apply()
    }

    /** Knopf „Intro überspringen“ von Hand gedrückt */
    fun noteButton(key: String?) {
        key ?: return
        val d = load(key)
        d.put("buttons", d.optInt("buttons") + 1)
        save(key, d)
    }

    /** Jeder Sprung im Film-Player (vor oder zurück) */
    fun noteSeek(key: String?, fromMs: Long, toMs: Long) {
        key ?: return
        // Direkt nach dem automatischen Sprung zurückgespult → Serie wieder vergessen
        if (key == lastAutoKey && System.currentTimeMillis() - lastAutoAt < 20_000L && toMs < lastAutoEndMs - 20_000L) {
            prefs?.edit()?.remove(key)?.apply()
            cache.remove(key)
            lastAutoKey = null
            return
        }
        val jump = toMs - fromMs
        if (fromMs > MAX_START_MS || jump !in MIN_JUMP_MS..MAX_JUMP_MS) return
        val d = load(key)
        val jumps = d.optJSONArray("jumps") ?: JSONArray()
        val list = (0 until jumps.length()).mapNotNull { jumps.optJSONObject(it) }.toMutableList()
        list += JSONObject().put("from", fromMs).put("to", toMs)
        while (list.size > 4) list.removeAt(0)
        d.put("jumps", JSONArray(list))
        save(key, d)
    }

    /** Zwei ähnliche Sprünge von Hand → gelernter Intro-Abschnitt */
    fun learnedInterval(key: String?): SkipInterval? {
        key ?: return null
        val jumps = load(key).optJSONArray("jumps") ?: return null
        val list = (0 until jumps.length()).mapNotNull { jumps.optJSONObject(it) }
        for (i in list.lastIndex downTo 1) {
            val a = list[i]
            for (j in i - 1 downTo 0) {
                val b = list[j]
                if (kotlin.math.abs(a.optLong("from") - b.optLong("from")) <= TOLERANCE_MS &&
                    kotlin.math.abs(a.optLong("to") - b.optLong("to")) <= TOLERANCE_MS
                ) {
                    val start = minOf(a.optLong("from"), b.optLong("from"))
                    val end = (a.optLong("to") + b.optLong("to")) / 2
                    return SkipInterval(startMs = start, endMs = end, type = "intro", provider = "fiptv")
                }
            }
        }
        return null
    }

    /** Diese Serie automatisch überspringen? */
    fun auto(key: String?): Boolean {
        key ?: return false
        return load(key).optInt("buttons") >= 2 || learnedInterval(key) != null
    }

    fun markAuto(context: Context, key: String?, endMs: Long) {
        lastAutoKey = key
        lastAutoEndMs = endMs
        lastAutoAt = System.currentTimeMillis()
        Toast.makeText(context, "Intro übersprungen – zum Ansehen einfach zurückspulen", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Springt über ein gelerntes Intro, wenn die Serie keine Intro-Zeiten aus IntroDB/AniSkip hat.
 * (Mit Intro-Zeiten übernimmt das die normale Auto-Überspringen-Logik des Players.)
 */
@Composable
internal fun FiptvIntroLearnEffect(
    key: String?,
    episodeKey: String,
    positionMs: Long,
    isPlaying: Boolean,
    browsing: Boolean,
    intervals: List<SkipInterval>,
    seekTo: (Long) -> Unit,
) {
    val context = LocalContext.current
    remember(context) { FiptvIntroLearn.init(context); true }
    var done by remember(episodeKey) { mutableStateOf(false) }
    LaunchedEffect(positionMs / 1000L, episodeKey) {
        if (done || key == null || !isPlaying || browsing) return@LaunchedEffect
        if (intervals.any { FiptvIntroLearn.isIntro(it) }) return@LaunchedEffect
        if (!FiptvIntroLearn.auto(key)) return@LaunchedEffect
        val learned = FiptvIntroLearn.learnedInterval(key) ?: return@LaunchedEffect
        if (positionMs in learned.startMs until (learned.endMs - 3_000L)) {
            done = true
            seekTo(learned.endMs)
            FiptvIntroLearn.markAuto(context, key, learned.endMs)
        } else if (positionMs > learned.endMs) {
            done = true
        }
    }
}
