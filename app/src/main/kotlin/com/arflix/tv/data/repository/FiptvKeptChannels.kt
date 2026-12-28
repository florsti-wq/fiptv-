package com.arflix.tv.data.repository

import android.content.Context

/**
 * fIPTV (nach ARVIO 2.7 #1352): Merkt sich, in welcher gespeicherten Liste die Sender von vor einer
 * Änderung der Quellen liegen. Jede Zusammenstellung hat ihre eigene Liste; bis die neue vollständig
 * ist, werden die Sender unveränderter Quellen aus der alten gezeigt.
 */
internal class FiptvKeptChannels(context: Context) {
    /** [idPrefixes]: womit die Sender-IDs der unveränderten Quellen beginnen. */
    data class Kept(val listKey: String, val idPrefixes: Set<String>)

    private val prefs = context.getSharedPreferences("fiptv_kept_channels", Context.MODE_PRIVATE)

    fun read(listKey: String): Kept? {
        val lines = prefs.getString(listKey, null)?.split('\n') ?: return null
        return Kept(lines.first(), lines.drop(1).toSet())
    }

    fun write(listKey: String, kept: Kept?) {
        val editor = prefs.edit()
        if (kept == null) editor.remove(listKey)
        else editor.putString(listKey, (listOf(kept.listKey) + kept.idPrefixes).joinToString("\n"))
        editor.apply()
    }
}
