package com.arflix.tv.fiptv.live

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * fIPTV (wie mtivi): Programmführer über 15 Tage (7 zurück, heute, 7 voraus) und Zoom des Zeitrasters.
 * [day] 0 = heute (wie bisher ab jetzt), 1–6 = ganzer Tag ab 0 Uhr.
 */
object FiptvGuideView {
    private const val PREFS = "fiptv_guide_view"
    private var app: Context? = null
    private val zoomPx = listOf(2f, 3f, 4f, 6f)
    private val zoomLabels = listOf("Klein (6 Std.)", "Mittel", "Normal", "Groß")

    var day by mutableIntStateOf(0)
        private set
    var zoom by mutableIntStateOf(2)
        private set

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        zoom = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("zoom", 2).coerceIn(0, zoomPx.lastIndex)
    }

    fun chooseDay(d: Int) { day = d.coerceIn(-PAST_DAYS, FUTURE_DAYS) }
    /** Vergangene Tage kommen aus dem gespeicherten Programm (bis 7 Tage, wichtig für „Sendung verpasst“). */
    const val PAST_DAYS = 7
    const val FUTURE_DAYS = 7
    fun cycleZoom() {
        zoom = (zoom + 1) % zoomPx.size
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("zoom", zoom)?.apply()
    }
    fun zoomLabel() = zoomLabels[zoom]

    /** Pixel (dp) je Minute; im kompakten Raster (Handy) entsprechend kleiner. */
    fun pxPerMin(compact: Boolean, base: Float): Float = if (zoom == 2) base else base * zoomPx[zoom] / 4f * (if (compact) 0.8f else 1f)

    fun dayStart(d: Int = day): Long {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).plusDays(d.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun dayLabel(d: Int): String {
        val date = LocalDate.now().plusDays(d.toLong())
        val txt = date.format(DateTimeFormatter.ofPattern("EEE dd.MM.", Locale.GERMANY))
        return when (d) { 0 -> "Heute"; 1 -> "Morgen ($txt)"; -1 -> "Gestern ($txt)"; else -> txt }
    }
}
