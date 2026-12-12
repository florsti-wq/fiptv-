package com.arflix.tv.fiptv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** fIPTV: auf Wunsch nach der Profilauswahl direkt mit dem zuletzt gesehenen Sender starten. */
object FiptvStartLive {
    private const val PREFS = "fiptv_start_live"
    private var appContext: Context? = null

    var enabled by mutableStateOf(false)
        private set
    var lastChannelId: String? = null
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("enabled", false)
        lastChannelId = p.getString("last", null)
        // Neu (Dez. 2026): 0 = TV-Startseite. Ältere Wahl (Schlüssel „view“: 0 zuletzt, 1 alle, 2 Favoriten) übernehmen.
        view = if (p.contains("view2")) p.getInt("view2", 0).let { if (it in VIEWS.indices) it else 0 }
        else when (p.getInt("view", 0)) { 1 -> 2; 2 -> 3; else -> 0 }
    }

    /** fIPTV: womit Live TV beginnt – 0 Startseite (wie Haven), 1 zuletzt, 2 Alle Sender, 3 Favoriten */
    val VIEWS = listOf("Startseite", "Wie zuletzt", "Alle Sender", "Favoriten")
    var view by mutableStateOf(0)
        private set
    fun cycleView() {
        view = (view + 1) % VIEWS.size
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("view2", view)?.apply()
    }
    fun viewLabel() = VIEWS[view]
    /** Kategorie beim Öffnen von Live TV (null = wie zuletzt) */
    fun startCategory(): String? = oneShotCategory?.also { oneShotCategory = null } ?: when (view) { 2 -> "all"; 3 -> "fav"; else -> null }
    /** TV-Startseite zeigen? */
    val startPage: Boolean get() = view == 0
    /** Von der Startseite gewählte Kategorie (einmalig) */
    var oneShotCategory: String? = null
    val startInSports: Boolean get() = false

    fun toggle() {
        enabled = !enabled
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("enabled", enabled)?.apply()
    }

    fun rememberChannel(id: String) {
        if (id == lastChannelId) return
        lastChannelId = id
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("last", id)?.apply()
    }

    /** Nur beim ersten Profilwechsel nach dem App-Start. */
    private var used = false
    fun channelForStartup(): String? {
        if (used || !enabled) return null
        used = true
        return lastChannelId
    }
}
