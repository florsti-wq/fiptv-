@file:Suppress("UnsafeOptInUsageError")

package com.arflix.tv.fiptv.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * fIPTV: Sprache hervorheben („Dialog-Boost“).
 *
 * Gesprochenes liegt fast immer in der Mitte: bei 5.1/7.1 im Center-Kanal, bei Stereo in dem Anteil,
 * der links und rechts gleich ist. Dieser Teil wird angehoben, Musik/Effekte/Raumklang (Seiten,
 * hintere Kanäle, Bass) abgesenkt. Zusätzlich hebt [FiptvNightMode] im Tonfilter die
 * Sprachfrequenzen (ca. 1–4 kHz) an und senkt dumpfes Dröhnen ab.
 *
 * Stufen: 0 Aus, 1 Leicht, 2 Stark. Wirkt nicht, wenn der Ton unverändert an einen AV-Receiver
 * oder eine Soundbar durchgereicht wird (Dolby/DTS-Durchleitung).
 */
object FiptvDialogue {
    private const val PREFS = "fiptv_dialogue"
    private var appContext: Context? = null
    private val labels = listOf("Aus", "Leicht", "Stark")

    @Volatile private var current = 0

    var level by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        level = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("level", 0).coerceIn(0, 2)
        current = level
    }

    fun label(l: Int = level): String = labels[l]

    fun cycle() = set((level + 1) % labels.size)

    fun set(value: Int) {
        level = value.coerceIn(0, 2)
        current = level
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("level", level)?.apply()
    }

    /** Neuer Tonverarbeiter für einen Player (jeder Player braucht seinen eigenen). */
    fun newProcessor(): AudioProcessor = Processor()

    /** Renderer-Fabrik mit Sprach-Hervorhebung (Live TV, Aufnahmen). */
    class RenderersFactory(context: Context) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(newProcessor()))
                .build()
    }

    private class Processor : BaseAudioProcessor() {
        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            val ok = (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) &&
                inputAudioFormat.channelCount in setOf(2, 6, 8)
            // immer aktiv (bei Stufe 0 nur durchreichen), damit das Umschalten ohne Neustart wirkt
            return if (ok) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val size = inputBuffer.remaining()
            if (size == 0) return
            val out = replaceOutputBuffer(size)
            val lvl = current
            if (lvl == 0) {
                out.put(inputBuffer)
                out.flip()
                return
            }
            val ch = inputAudioFormat.channelCount
            val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
            val bytes = if (float) 4 else 2
            val frames = size / (ch * bytes)
            val inBuf = inputBuffer.order(ByteOrder.nativeOrder())
            val start = inBuf.position()
            val sample = FloatArray(ch)

            // Verstärkungen je Stufe
            val mid = if (lvl == 1) 1.25f else 1.45f        // Stereo: Mitte (Sprache)
            val side = if (lvl == 1) 0.55f else 0.30f       // Stereo: Seiten (Musik, Raum)
            val center = if (lvl == 1) 1.6f else 2.1f       // 5.1/7.1: Center-Kanal
            val others = if (lvl == 1) 0.7f else 0.5f       // 5.1/7.1: übrige Kanäle
            val lfe = if (lvl == 1) 0.6f else 0.4f          // Bass-Kanal

            for (f in 0 until frames) {
                val base = start + f * ch * bytes
                for (c in 0 until ch) {
                    sample[c] = if (float) inBuf.getFloat(base + c * 4) else inBuf.getShort(base + c * 2) / 32768f
                }
                if (ch == 2) {
                    val m = (sample[0] + sample[1]) * 0.5f
                    val s = (sample[0] - sample[1]) * 0.5f
                    sample[0] = m * mid + s * side
                    sample[1] = m * mid - s * side
                } else {
                    // Reihenfolge: vorne links, vorne rechts, Center, Bass, hinten/seitlich …
                    for (c in 0 until ch) sample[c] *= when (c) { 2 -> center; 3 -> lfe; else -> others }
                }
                for (c in 0 until ch) {
                    // weiche Begrenzung statt hartem Übersteuern
                    var v = sample[c]
                    if (v > 0.9f) v = 0.9f + (v - 0.9f) / (1f + (v - 0.9f) * 10f)
                    else if (v < -0.9f) v = -0.9f + (v + 0.9f) / (1f - (v + 0.9f) * 10f)
                    v = v.coerceIn(-1f, 1f)
                    if (float) out.putFloat(v) else out.putShort((v * 32767f).toInt().toShort())
                }
            }
            inBuf.position(inBuf.limit())
            out.flip()
        }
    }
}
