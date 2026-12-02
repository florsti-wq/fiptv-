package com.arflix.tv.fiptv.player

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import com.arflix.tv.util.FrameRateUtils
import com.arflix.tv.util.PlaybackFrameRate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * fIPTV (Vorbild mtivi): Bildformat und Bildrate für Live TV und Aufnahmen.
 * Der Film-Player hat beides schon von ARVIO (eigene Einstellungen).
 */
object FiptvPicture {
    private const val PREFS = "fiptv_picture"
    private var app: Context? = null

    val modes = listOf("Einpassen", "Füllen (zuschneiden)", "Strecken")
    /** 0 Einpassen, 1 Füllen/Zoom, 2 Strecken */
    var mode by mutableIntStateOf(0)
        private set
    /** Bildrate des Fernsehers an den Sender anpassen (z. B. 50 Hz bei deutschen Sendern) */
    var matchFrameRate by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = p.getInt("mode", 0).coerceIn(0, 2)
        matchFrameRate = p.getBoolean("fps", false)
    }

    private fun save() {
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("mode", mode)?.putBoolean("fps", matchFrameRate)?.apply()
    }

    fun cycleMode() { mode = (mode + 1) % modes.size; save() }
    fun label() = modes[mode]
    fun toggleFrameRate() { matchFrameRate = !matchFrameRate; save() }

    val resizeMode: Int get() = when (mode) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    /**
     * Bildrate messen und – falls eingeschaltet – den Anzeigemodus des Fernsehers umstellen.
     * Gibt eine Funktion zum Aufräumen zurück (stellt den ursprünglichen Modus wieder her).
     */
    fun attachFrameRate(activity: Activity?, player: ExoPlayer): () -> Unit {
        if (activity == null) return {}
        val rate = PlaybackFrameRate()
        val meta = androidx.media3.exoplayer.video.VideoFrameMetadataListener { presentationTimeUs, _, format, _ -> rate.onFrame(presentationTimeUs, format.frameRate) }
        player.setVideoFrameMetadataListener(meta)
        val listener = object : AnalyticsListener {
            override fun onVideoInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: androidx.media3.common.Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
            ) {
                rate.reset()
                rate.onInputFormat(format.frameRate)
            }
        }
        player.addAnalyticsListener(listener)
        val job: Job = CoroutineScope(Dispatchers.Main).launch {
            rate.rate.collectLatest { fps ->
                if (fps > 0f && matchFrameRate) runCatching { FrameRateUtils.matchFrameRateAndWait(activity, fps) }
            }
        }
        return {
            job.cancel()
            runCatching { player.removeAnalyticsListener(listener) }
            runCatching { player.clearVideoFrameMetadataListener(meta) }
            runCatching { FrameRateUtils.restoreOriginalMode(activity) }
        }
    }
}
