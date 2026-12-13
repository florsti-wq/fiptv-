package com.arflix.tv.fiptv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.arflix.tv.fiptv.fiptvTap
import com.arflix.tv.ui.screens.player.PlayerViewModel
import com.arflix.tv.ui.screens.player.subtitles.SubtitleSyncMatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * fIPTV: „Per Knopfdruck synchronisieren“. Zeigt den nächsten Untertitel-Satz; der Nutzer drückt,
 * sobald er ihn hört, und die Verzögerung wird so gesetzt, dass der Satz genau dann erscheint.
 * Fire TV: OK = jetzt gehört, ◀ ▶ = anderer Satz, Zurück = abbrechen. Handy: Knöpfe antippen.
 */
object FiptvTapSync {
    /** Zähler: jede Erhöhung öffnet das Fenster (vom TV-Panel und vom Handy-Menü). */
    val requests = MutableStateFlow(0)
    fun request() { requests.value = requests.value + 1 }

    var isOpen by mutableStateOf(false)
        internal set
    internal var loading by mutableStateOf(false)
    internal var message by mutableStateOf<String?>(null)
    internal var cues by mutableStateOf<List<SubtitleSyncMatcher.TimedCue>>(emptyList())
    internal var index by mutableIntStateOf(0)

    /** Automatische Korrektur, die beim Öffnen schon galt (wird zur Zeit der Datei addiert). */
    internal var autoMs = 0L
    internal var positionMs: () -> Long = { 0L }
    internal var applyManual: (Long) -> Unit = {}
    internal var stopAuto: () -> Unit = {}
    internal var done by mutableStateOf<String?>(null)

    fun close() {
        isOpen = false
        loading = false
        cues = emptyList()
        message = null
    }

    internal fun next() { if (cues.isNotEmpty()) index = (index + 1).coerceAtMost(cues.lastIndex) }
    internal fun prev() { if (cues.isNotEmpty()) index = (index - 1).coerceAtLeast(0) }

    internal fun heardNow() {
        val cue = cues.getOrNull(index) ?: return
        val manual = (positionMs() - cue.startMs - autoMs).coerceIn(-120_000L, 120_000L)
        stopAuto()
        applyManual(manual)
        val sec = manual / 100 / 10.0
        done = "Untertitel-Verzögerung: ${if (manual > 0) "+" else ""}${"%.1f".format(sec).replace('.', ',')} s"
        close()
    }

    /** Tasten am Fire TV, solange das Fenster offen ist. */
    fun onKey(key: Key): Boolean {
        when (key) {
            Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> if (!loading && message == null) heardNow() else close()
            Key.DirectionRight, Key.DirectionDown -> next()
            Key.DirectionLeft, Key.DirectionUp -> prev()
            Key.Back, Key.Escape -> close()
            else -> return false
        }
        return true
    }
}

private fun cueText(cue: SubtitleSyncMatcher.TimedCue?): String =
    cue?.text?.replace(Regex("<[^>]+>|\\{[^}]*\\}"), "")?.trim()?.takeIf { it.isNotEmpty() } ?: "…"

/** Im Player einhängen (TV und Handy). [manualMs] = aktuelle Verzögerung, [onSetManual] setzt sie. */
@Composable
fun FiptvTapSyncHost(
    viewModel: PlayerViewModel,
    positionMs: () -> Long,
    manualMs: Long,
    onSetManual: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentManual by rememberUpdatedState(manualMs)
    val currentSet by rememberUpdatedState(onSetManual)
    val currentPos by rememberUpdatedState(positionMs)
    val req by FiptvTapSync.requests.collectAsState()
    LaunchedEffect(req) {
        if (req == 0) return@LaunchedEffect
        FiptvTapSync.positionMs = { currentPos() }
        FiptvTapSync.applyManual = { currentSet(it) }
        FiptvTapSync.stopAuto = { viewModel.fiptvStopAutoSyncForManual() }
        FiptvTapSync.cues = emptyList()
        FiptvTapSync.message = null
        FiptvTapSync.loading = true
        FiptvTapSync.isOpen = true
        val cues = runCatching { viewModel.fiptvSelectedSubtitleCues() }.getOrNull()
        if (!FiptvTapSync.isOpen) return@LaunchedEffect
        FiptvTapSync.loading = false
        if (cues.isNullOrEmpty()) {
            FiptvTapSync.message = "Das geht nur mit einem geladenen Untertitel (nicht mit Untertiteln aus der Videodatei oder der KI-Übersetzung)."
            return@LaunchedEffect
        }
        val auto = viewModel.fiptvAutoSyncOffsetMs()
        FiptvTapSync.autoMs = auto
        FiptvTapSync.cues = cues
        val now = currentPos()
        val shift = auto + currentManual
        FiptvTapSync.index = cues.indexOfFirst { it.startMs + shift >= now - 500 }.let { if (it < 0) cues.lastIndex else it }
    }
    LaunchedEffect(FiptvTapSync.done) {
        if (FiptvTapSync.done != null) { delay(3500); FiptvTapSync.done = null }
    }

    FiptvTapSync.done?.let { note ->
        Box(modifier.fillMaxSize().zIndex(30f), contentAlignment = Alignment.TopCenter) {
            Text(
                note, color = Color.White, fontSize = 15.sp,
                modifier = Modifier.padding(top = 28.dp).clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
    if (!FiptvTapSync.isOpen) return
    Box(modifier.fillMaxSize().zIndex(30f), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.padding(top = 36.dp).widthIn(max = 640.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.88f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Per Knopfdruck synchronisieren", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            when {
                FiptvTapSync.loading -> Text("Untertitel wird gelesen …", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                FiptvTapSync.message != null -> {
                    Text(FiptvTapSync.message!!, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, textAlign = TextAlign.Center)
                    TapButton("Schließen", true) { FiptvTapSync.close() }
                }
                else -> {
                    Text("Drücke OK, sobald du diesen Satz hörst:", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                    Text(
                        "„${cueText(FiptvTapSync.cues.getOrNull(FiptvTapSync.index))}“",
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    )
                    Text(
                        "Nächster Satz: ${cueText(FiptvTapSync.cues.getOrNull(FiptvTapSync.index + 1))}",
                        color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TapButton("◀ Vorheriger", false) { FiptvTapSync.prev() }
                        TapButton("Jetzt gehört!", true) { FiptvTapSync.heardNow() }
                        TapButton("Nächster ▶", false) { FiptvTapSync.next() }
                        TapButton("Abbrechen", false) { FiptvTapSync.close() }
                    }
                    Text("Fire TV: OK = jetzt gehört · ◀ ▶ = anderer Satz · Zurück = abbrechen",
                        color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun TapButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (primary) Color.Black else Color.White,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.14f))
            .fiptvTap(onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}
