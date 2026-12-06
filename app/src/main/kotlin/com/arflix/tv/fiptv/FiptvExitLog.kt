package com.arflix.tv.fiptv

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.arflix.tv.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * fIPTV: Warum wurde fIPTV beendet? Hilft bei den Abstürzen nach Updates auf dem Fire TV.
 * - Android 11+ (Fire OS 8): echte Gründe vom System (Absturz, wenig Speicher, vom System beendet, ANR …)
 * - ältere Geräte: Lebenszeichen alle 10 s; fehlt beim nächsten Start ein sauberes Ende, wird es vermerkt.
 * Bleibt auf dem Gerät, wird an niemanden geschickt.
 */
object FiptvExitLog {
    private const val PREFS = "fiptv_exit_log"
    private const val MAX = 15
    // Eigener Hintergrund-Thread: Messen und Speichern nie auf dem Bild-Thread (flüssige Wiedergabe)
    private val handler by lazy { Handler(android.os.HandlerThread("fiptv-exitlog", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper) }
    @Volatile private var looping = false
    private var app: Context? = null
    private var activityRef: java.lang.ref.WeakReference<Activity>? = null

    fun onStart(activity: Activity) {
        activityRef = java.lang.ref.WeakReference(activity)
        val ctx = activity.applicationContext
        if (app != null) return
        app = ctx
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entries = load(ctx)
        val now = System.currentTimeMillis()
        val lastBeat = p.getLong("beat", 0L)
        val clean = p.getBoolean("clean", true)
        val lastStart = p.getLong("start", 0L)
        val lastVersion = p.getInt("version", 0)
        val known = entries.map { it.optLong("t") }.toHashSet()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                am.getHistoricalProcessExitReasons(ctx.packageName, 0, 10)
                    .filter { it.timestamp > lastStart - 5_000L && it.timestamp !in known && it.processName == ctx.packageName }
                    .sortedBy { it.timestamp }
                    .forEach { e ->
                        entries += JSONObject()
                            .put("t", e.timestamp)
                            .put("reason", reasonName(e.reason))
                            .put("desc", e.description.orEmpty().take(160))
                            .put("fg", e.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE)
                            .put("pss", e.pss / 1024).put("rss", e.rss / 1024)
                            .put("after", ((e.timestamp - lastStart) / 1000L).coerceAtLeast(0))
                            .put("ver", lastVersion)
                    }
            }
        } else if (lastBeat > 0 && !clean) {
            // Ohne Systemgrund: selbst gemessene Werte kurz vor dem Ende und ein evtl. Programmfehler
            val crash = ctx.getSharedPreferences("arvio_crash_store", Context.MODE_PRIVATE)
            val crashAt = crash.getLong("last_crash_time", 0L)
            val javaCrash = crashAt in (lastStart - 1_000L)..(lastBeat + 30_000L)
            val trimLevel = p.getInt("trim", -1)
            val trimAt = p.getLong("trimAt", 0L)
            val low = p.getBoolean("low", false)
            val updatedNow = lastVersion != 0 && lastVersion != BuildConfig.VERSION_CODE
            val installedAt = installTime(ctx)
            val reason = when {
                javaCrash -> "Absturz (Programmfehler): " + crash.getString("last_crash_msg", "").orEmpty().take(120)
                // Beim Installieren eines Updates beendet Android die laufende alte Version – das ist normal
                updatedNow && installedAt > 0 && lastBeat in (installedAt - 120_000L)..(installedAt + 5_000L) ->
                    "Wegen Update beendet (normal)"
                low || (trimLevel >= 15 && trimAt >= lastStart) -> "Wahrscheinlich vom System beendet – Speicher knapp"
                else -> "Unerwartet beendet – kein Programmfehler, vermutlich vom System beendet"
            }
            val endAt = if (javaCrash) crashAt else lastBeat
            val measured = p.getInt("total", -1) > 0
            val sinceInstall = p.getLong("installed", 0L).takeIf { it in 1..endAt }?.let { (endAt - it) / 1000L }
            entries += JSONObject().put("t", endAt).put("reason", reason)
                .put("after", ((endAt - lastStart) / 1000L).coerceAtLeast(0)).put("ver", lastVersion)
                .put("fg", true)
                .apply { if (sinceInstall != null && sinceInstall < 3_600L) put("inst", sinceInstall) }
                .put("desc", if (!measured || reason.startsWith("Wegen Update")) "" else "Letzte Messung: frei ${p.getInt("avail", -1)} MB von ${p.getInt("total", -1)} MB" +
                    (if (low) " (System meldet: knapp)" else "") +
                    ", fIPTV ${p.getInt("heap", -1)} MB Java + ${p.getInt("native", -1)} MB nativ" +
                    (if (trimLevel >= 0 && trimAt >= lastStart) ", Speicherwarnung Stufe $trimLevel ${((trimAt - lastStart) / 1000L)} s nach Start" else ", keine Speicherwarnung") +
                    (p.getString("screen", null)?.let { ", zuletzt: $it" } ?: ""))
        }
        // Start vermerken (mit Hinweis, ob es der erste Start nach einem Update ist)
        val updated = lastVersion != 0 && lastVersion != BuildConfig.VERSION_CODE
        if (updated) entries += JSONObject().put("t", now).put("reason", "Update installiert: ${BuildConfig.VERSION_NAME}").put("ver", BuildConfig.VERSION_CODE)
        save(ctx, entries)
        p.edit().putLong("start", now).putLong("installed", installTime(ctx)).putInt("version", BuildConfig.VERSION_CODE).putBoolean("clean", false).putLong("beat", now)
            .remove("trim").remove("trimAt").remove("screen").putBoolean("low", false).apply()
        if (!looping) {
            // Nur einmal pro Prozess – sonst liefen nach jedem Neuaufbau der Activity mehrere Schleifen parallel
            looping = true
            runCatching { ctx.registerComponentCallbacks(trimCallback) }
            handler.post { measure() }
            beat()
        }
    }

    /** Zeitpunkt, an dem diese Version installiert wurde */
    private fun installTime(ctx: Context): Long = runCatching {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    private fun beat() {
        handler.postDelayed({
            measure()
            beat()
        }, 10_000L)
    }

    /** Lebenszeichen mit Speicherwerten (für Geräte ohne Systemgrund) */
    private fun measure() {
        val ctx = app ?: return
        runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val rt = Runtime.getRuntime()
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("beat", System.currentTimeMillis())
                .putInt("avail", (mi.availMem / 1_048_576L).toInt())
                .putInt("total", (mi.totalMem / 1_048_576L).toInt())
                .putBoolean("low", mi.lowMemory)
                .putInt("heap", ((rt.totalMemory() - rt.freeMemory()) / 1_048_576L).toInt())
                .putInt("native", (android.os.Debug.getNativeHeapAllocatedSize() / 1_048_576L).toInt())
                .apply()
        }
    }

    /** Wo man gerade ist (z. B. „Live TV“), für das Protokoll */
    fun screen(name: String) {
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("screen", name)?.apply()
    }

    private val trimCallback = object : android.content.ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("trim", level)?.putLong("trimAt", System.currentTimeMillis())?.apply()
        }
        override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() { onTrimMemory(80) }
    }

    /** Sauberes Ende (App geschlossen/im Hintergrund) */
    fun onStop() {
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("clean", true)?.putLong("beat", System.currentTimeMillis())?.apply()
    }
    fun onResume() {
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("clean", false)?.apply()
    }

    private fun load(ctx: Context): MutableList<JSONObject> = runCatching {
        val a = JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("log", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.toMutableList()
    }.getOrDefault(mutableListOf())

    private fun save(ctx: Context, list: List<JSONObject>) {
        val a = JSONArray()
        list.sortedBy { it.optLong("t") }.takeLast(MAX).forEach { a.put(it) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("log", a.toString()).apply()
    }

    private fun reasonName(r: Int): String = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "Absturz (Programmfehler)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Absturz (Systembibliothek/Decoder)"
        ApplicationExitInfo.REASON_ANR -> "Hing fest (keine Reaktion)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Zu wenig Speicher"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Zu hoher Verbrauch"
        ApplicationExitInfo.REASON_SIGNALED -> "Vom System beendet (Signal)"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "Wegen Update beendet"
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "App-Zustand geändert (z. B. Optimierung)"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "Abhängigkeit beendet"
        ApplicationExitInfo.REASON_EXIT_SELF -> "Selbst beendet"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "Vom Nutzer beendet"
        ApplicationExitInfo.REASON_USER_STOPPED -> "Vom Nutzer gestoppt"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "Berechtigung geändert"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "Start fehlgeschlagen"
        ApplicationExitInfo.REASON_OTHER -> "Sonstiges (System)"
        else -> "Unbekannt ($r)"
    }

    /** Lesbarer Text für die Anzeige. */
    fun report(ctx: Context): String {
        val list = load(ctx)
        if (list.isEmpty()) return "Noch nichts aufgezeichnet. Das Protokoll beginnt mit dieser Version."
        val f = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY)
        return list.sortedByDescending { it.optLong("t") }.joinToString("\n\n") { e ->
            buildString {
                append(f.format(Date(e.optLong("t")))).append(" – ").append(e.optString("reason"))
                if (e.has("after")) append("\n   ").append(e.optLong("after")).append(" s nach dem Start")
                if (e.has("inst")) append(" (").append(e.optLong("inst")).append(" s nach der Installation)")
                if (e.has("fg")) append(if (e.optBoolean("fg")) ", im Vordergrund" else ", im Hintergrund")
                if (e.optLong("pss") > 0) append(", Speicher ").append(e.optLong("pss")).append(" MB")
                e.optString("desc").takeIf { it.isNotBlank() }?.let { append("\n   ").append(it) }
            }
        } + "\n\nGerät: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), fIPTV ${BuildConfig.VERSION_NAME}"
    }

    fun label(): String {
        val ctx = app ?: return ""
        val n = load(ctx).count { r -> r.optString("reason").let { !it.startsWith("Update") && !it.startsWith("Wegen Update") } }
        return if (n == 0) "Keine Einträge" else "$n Einträge"
    }

    fun show() { activityRef?.get()?.let { show(it) } }

    fun show(activity: Activity) {
        android.app.AlertDialog.Builder(activity)
            .setTitle("Beenden-Protokoll")
            .setMessage(report(activity))
            .setPositiveButton("OK", null)
            .show()
    }
}
