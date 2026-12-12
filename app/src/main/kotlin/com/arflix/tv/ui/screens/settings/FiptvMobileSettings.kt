package com.arflix.tv.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import com.arflix.tv.fiptv.FiptvEffects
import com.arflix.tv.fiptv.FiptvNightMode
import com.arflix.tv.fiptv.FiptvPip
import com.arflix.tv.fiptv.FiptvSleepTimer
import com.arflix.tv.fiptv.FiptvSpace
import com.arflix.tv.fiptv.FiptvStartLive
import com.arflix.tv.fiptv.FiptvTransfer
import com.arflix.tv.fiptv.live.FiptvChannelCleanup
import com.arflix.tv.fiptv.live.FiptvEpgOffset
import com.arflix.tv.fiptv.player.FiptvDialogue
import com.arflix.tv.fiptv.player.FiptvLiveLatency
import com.arflix.tv.fiptv.rec.FiptvTimeshift
import com.arflix.tv.ui.components.MobileSettingsCategory
import com.arflix.tv.ui.components.MobileSettingsRow

/*
 * fIPTV: Die Handy-Einstellungen sind eigene Seiten (nicht die Zeilen der Fernseher-Ansicht).
 * Hier stehen die fIPTV-Einstellungen für das Handy – gleiche Schalter wie am Fernseher.
 */

private fun onOff(on: Boolean) = if (on) "An" else "Aus"

/** Seite „Audio & Untertitel“: Ton. */
@Composable
internal fun FiptvMobileAudioRows() {
    MobileSettingsCategory(title = "TON") {
        MobileSettingsRow(
            icon = Icons.Default.RecordVoiceOver,
            title = "Sprache hervorheben",
            subtitle = "Dialoge lauter und klarer, Musik und Effekte leiser – hilft bei schlechtem Ton, auch bei 5.1/7.1",
            value = FiptvDialogue.level.let { FiptvDialogue.label(it) },
            onClick = { FiptvDialogue.cycle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Bedtime,
            title = "Nachtmodus",
            subtitle = "Gleicht laute und leise Stellen an – Werbung leiser, Dialoge verständlicher",
            value = onOff(FiptvNightMode.enabled),
            toggleChecked = FiptvNightMode.enabled,
            showDivider = false,
            onClick = { FiptvNightMode.toggle() },
        )
    }
}

/** Seite „Wiedergabe & Steuerung“: Live TV und Aufnahmen. */
@Composable
internal fun FiptvMobilePlaybackRows() {
    MobileSettingsCategory(title = "LIVE TV UND AUFNAHMEN") {
        MobileSettingsRow(
            icon = Icons.Default.VideoLibrary,
            title = "Aufnahmen und Downloads",
            subtitle = "Gespeicherte Aufnahmen und heruntergeladene Filme ansehen oder löschen",
            value = "Öffnen",
            onClick = { FiptvEffects.openLibrary() },
        )
        MobileSettingsRow(
            icon = Icons.Default.PauseCircle,
            title = "Live-Pause",
            subtitle = "Beim Pausieren wird zwischengespeichert, danach geht es zeitversetzt weiter",
            value = onOff(FiptvTimeshift.enabled),
            toggleChecked = FiptvTimeshift.enabled,
            onClick = { FiptvTimeshift.toggle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Speed,
            title = "Live-Verzögerung",
            subtitle = "Niedriger = näher am echten Geschehen, bei schwacher Leitung eher Ruckler",
            value = FiptvLiveLatency.mode.let { FiptvLiveLatency.label() },
            onClick = { FiptvLiveLatency.cycle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.History,
            title = "Zeitversatz Programm",
            subtitle = "Programm für alle Sender verschieben – einzelne Sender im Sendermenü",
            value = FiptvEpgOffset.globalMinutes.let { FiptvEpgOffset.label(it) },
            onClick = { FiptvEpgOffset.cycleGlobal() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Schedule,
            title = "Schlaf-Timer",
            subtitle = "Wiedergabe automatisch beenden",
            value = FiptvSleepTimer.minutes.value.let { FiptvSleepTimer.label() },
            onClick = { FiptvSleepTimer.cycle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.PlayCircle,
            title = "Mit letztem Sender starten",
            subtitle = "Nach der Profilauswahl direkt den zuletzt gesehenen Sender öffnen",
            value = onOff(FiptvStartLive.enabled),
            toggleChecked = FiptvStartLive.enabled,
            onClick = { FiptvStartLive.toggle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.LiveTv,
            title = "Live TV beginnt mit",
            subtitle = "Was beim Öffnen von Live TV zuerst kommt",
            value = FiptvStartLive.viewLabel(),
            onClick = { FiptvStartLive.cycleView() },
        )
        MobileSettingsRow(
            icon = Icons.Default.AspectRatio,
            title = "Bildformat Live TV",
            subtitle = "Einpassen, Füllen (zuschneiden) oder Strecken",
            value = com.arflix.tv.fiptv.player.FiptvPicture.label(),
            onClick = { com.arflix.tv.fiptv.player.FiptvPicture.cycleMode() },
        )
        MobileSettingsRow(
            icon = Icons.Default.VisibilityOff,
            title = "Inkognito",
            subtitle = "Bis zum Ausschalten oder Neustart: kein Weiterschauen, kein Verlauf, keine Meldung an Trakt",
            value = onOff(com.arflix.tv.fiptv.FiptvIncognito.enabled),
            toggleChecked = com.arflix.tv.fiptv.FiptvIncognito.enabled,
            onClick = { com.arflix.tv.fiptv.FiptvIncognito.toggle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.PictureInPicture,
            title = "Bild-in-Bild",
            subtitle = "Beim Verlassen der App läuft das Video in einem kleinen Fenster weiter",
            value = onOff(FiptvPip.enabled),
            toggleChecked = FiptvPip.enabled,
            showDivider = false,
            onClick = { FiptvPip.toggle() },
        )
    }
}

/** Seite „Erscheinungsbild“. */
@Composable
internal fun FiptvMobileAppearanceRows() {
    MobileSettingsCategory(title = "FIPTV") {
        MobileSettingsRow(
            icon = Icons.Default.Palette,
            title = "Theme",
            subtitle = "Farben der App (pro Profil, auf allen Geräten)",
            value = com.arflix.tv.fiptv.FiptvTheme.themeLabel(),
            onClick = { com.arflix.tv.fiptv.FiptvTheme.pickerOpen = "theme" },
        )
        MobileSettingsRow(
            icon = Icons.Default.AutoAwesome,
            title = "Symbolstil",
            subtitle = "Linien, Gefüllt, Rund oder Bunt",
            value = com.arflix.tv.fiptv.FiptvTheme.iconLabel(),
            onClick = { com.arflix.tv.fiptv.FiptvTheme.pickerOpen = "icons" },
        )
        MobileSettingsRow(
            icon = Icons.Default.Edit,
            title = "Wörter aus Titeln entfernen",
            subtitle = "Eigene Wörter aus Sender-, Film- und Serientiteln ausblenden",
            value = com.arflix.tv.fiptv.FiptvTitleWords.label(),
            onClick = { com.arflix.tv.fiptv.FiptvTitleWords.editRequested = true },
        )
        MobileSettingsRow(
            icon = Icons.Default.AutoAwesome,
            title = "Animationen",
            subtitle = "Startanimation, Profile, Senderwechsel und Favoriten-Stern",
            value = onOff(FiptvEffects.animations),
            toggleChecked = FiptvEffects.animations,
            onClick = { FiptvEffects.toggleAnimations() },
        )
        MobileSettingsRow(
            icon = Icons.Default.MusicNote,
            title = "Töne",
            subtitle = "Startklang, Klicken, Ton bei OK und Favoriten",
            value = onOff(FiptvEffects.sounds),
            toggleChecked = FiptvEffects.sounds,
            onClick = { FiptvEffects.toggleSounds() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Star,
            title = "Weltraum-Hintergrund",
            subtitle = "Animierter Weltraum hinter Profilauswahl, Startseite und Einstellungen",
            value = FiptvSpace.mode.let { FiptvSpace.modeLabel() },
            onClick = { FiptvSpace.cycleMode() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Star,
            title = "Farbstimmung",
            subtitle = "Farben der Nebel im Weltraum-Hintergrund",
            value = FiptvSpace.palette.let { FiptvSpace.paletteLabel() },
            onClick = { FiptvSpace.cyclePalette() },
        )
        MobileSettingsRow(
            icon = Icons.Default.FormatListBulleted,
            title = "Senderliste aufräumen",
            subtitle = "Gleiche Sender zusammenfassen, Länderkürzel ausblenden, echte Auflösung anzeigen",
            value = onOff(FiptvChannelCleanup.enabledState.value),
            toggleChecked = FiptvChannelCleanup.enabledState.value,
            onClick = { FiptvChannelCleanup.toggle() },
        )
        MobileSettingsRow(
            icon = Icons.Default.Info,
            title = "Beenden-Protokoll",
            subtitle = "Warum fIPTV zuletzt beendet wurde (Absturz, Speicher, System, Update)",
            value = com.arflix.tv.fiptv.FiptvExitLog.label(),
            onClick = { com.arflix.tv.fiptv.FiptvExitLog.show() },
        )
        MobileSettingsRow(
            icon = Icons.Default.BugReport,
            title = "Letzter Absturzbericht",
            subtitle = "Angaben zum letzten Absturz, falls du einen Fehler melden möchtest",
            value = FiptvEffects.lastCrashLabel(),
            showDivider = false,
            onClick = { FiptvEffects.openLastCrash() },
        )
    }
}

/** Seite „TV“: Übertragen per Heimnetz. */
@Composable
internal fun FiptvMobileTransferRows() {
    MobileSettingsCategory(title = "ANDERE GERÄTE") {
        MobileSettingsRow(
            icon = Icons.Default.Devices,
            title = "Auf anderes Gerät übertragen",
            subtitle = "Quellen, Profile, Favoriten und Einstellungen per WLAN kopieren",
            value = "Senden",
            onClick = { FiptvTransfer.sendRequested = true },
        )
        MobileSettingsRow(
            icon = Icons.Default.Devices,
            title = "Von anderem Gerät übernehmen",
            subtitle = "Alles von einem eingerichteten fIPTV-Gerät im WLAN holen – ersetzt die Einrichtung hier",
            value = "Übernehmen",
            showDivider = false,
            onClick = { FiptvTransfer.receiveRequested = true },
        )
    }
}
