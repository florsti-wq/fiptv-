package com.arflix.tv.fiptv

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import java.lang.ref.WeakReference
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/**
 * fIPTV: Schlaf-Timer. Nach Ablauf geht die App in den Hintergrund – laufende Wiedergabe stoppt dabei,
 * der Fire TV zeigt danach seinen Bildschirmschoner. Eine Minute vorher kommt ein Hinweis.
 */
object FiptvSleepTimer {
    private val handler = Handler(Looper.getMainLooper())
    private var activity: WeakReference<Activity>? = null
    private val choices = listOf(0, 30, 60, 90, 120)
    /** gewählte Dauer in Minuten (0 = aus) */
    val minutes = mutableStateOf(0)
    /** Ende als Zeitstempel (0 = aus) */
    val endsAt = mutableStateOf(0L)

    /** Hinweis „Wiedergabe endet gleich“ sichtbar (mit Weiterschauen-Knopf) */
    val warning = mutableStateOf(false)

    fun attach(a: Activity) { activity = WeakReference(a) }

    /** Weiterschauen: Timer um 30 Minuten verlängern */
    fun extend() { warning.value = false; set(30) }
    /** Sofort beenden */
    fun stopNow() {
        handler.removeCallbacksAndMessages(null)
        warning.value = false; minutes.value = 0; endsAt.value = 0L
        activity?.get()?.moveTaskToBack(true)
    }

    fun label(): String {
        val end = endsAt.value
        if (end <= 0L) return "Aus"
        val left = ((end - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0) + 1
        return "${minutes.value} Min. (noch ca. $left Min.)"
    }

    fun cycle() {
        val next = choices[(choices.indexOf(minutes.value) + 1) % choices.size]
        set(next)
    }

    fun set(min: Int) {
        handler.removeCallbacksAndMessages(null)
        warning.value = false
        minutes.value = min
        if (min <= 0) { endsAt.value = 0L; return }
        val end = System.currentTimeMillis() + min * 60_000L
        endsAt.value = end
        handler.postDelayed({ warning.value = true }, (min - 1).coerceAtLeast(0) * 60_000L)
        handler.postDelayed({
            warning.value = false
            minutes.value = 0; endsAt.value = 0L
            activity?.get()?.moveTaskToBack(true)
        }, min * 60_000L)
    }
}


/** fIPTV (wie mtivi): eine Minute vor Ablauf des Schlaf-Timers – Weiterschauen oder beenden. */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
fun FiptvSleepWarning() {
    if (!FiptvSleepTimer.warning.value) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_000); now = System.currentTimeMillis() } }
    val left = ((FiptvSleepTimer.endsAt.value - now) / 1000L).coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Popup(alignment = Alignment.Center, properties = PopupProperties(focusable = true, dismissOnBackPress = true)) {
        Column(
            Modifier.width(460.dp).background(Color(0xF0141820), RoundedCornerShape(16.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.tv.material3.Text("Schlaf-Timer", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            androidx.tv.material3.Text("Die Wiedergabe endet in $left Sekunden.", color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.tv.material3.Button(onClick = { FiptvSleepTimer.extend() }, modifier = Modifier.focusRequester(focus).fiptvTap { FiptvSleepTimer.extend() }) {
                    androidx.tv.material3.Text("Weiterschauen (+30 Min.)")
                }
                androidx.tv.material3.OutlinedButton(onClick = { FiptvSleepTimer.stopNow() }, modifier = Modifier.fiptvTap { FiptvSleepTimer.stopNow() }) {
                    androidx.tv.material3.Text("Jetzt beenden")
                }
            }
        }
    }
}
