package com.arflix.tv.fiptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * fIPTV (wie mtivi): Inkognito-Modus. Solange er an ist, merkt sich fIPTV nichts:
 * kein Weiterschauen-Fortschritt, keine „Zuletzt angesehen“-Sender, keine Meldung an Trakt/MDBList.
 * Gilt bis zum Ausschalten oder Neustart der App (absichtlich nicht gespeichert).
 */
object FiptvIncognito {
    var enabled by mutableStateOf(false)
        private set
    fun toggle() { enabled = !enabled }
}
