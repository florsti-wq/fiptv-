package com.arflix.tv.fiptv.vod

/**
 * fIPTV: Wird ein Titel aus dem VOD-Reiter geöffnet, steht die IPTV-Quelle des Anbieters
 * an erster Stelle (auch beim automatischen Abspielen). Stremio & Co. bleiben als
 * Ausweichmöglichkeit darunter. Von der Startseite oder der Suche aus bleibt alles wie bisher.
 */
object FiptvVodPrefer {
    @Volatile private var pending: Int? = null
    @Volatile private var active: Int? = null

    /** Aus dem VOD-Reiter vor dem Öffnen der Detailseite. */
    fun mark(tmdbId: Int) { pending = tmdbId }

    /** Detailseite lädt einen Titel: gilt nur, wenn er aus dem VOD-Reiter kam. */
    fun enter(tmdbId: Int) {
        active = if (pending == tmdbId) tmdbId else if (active == tmdbId && pending == null) tmdbId else null
        pending = null
    }

    fun appliesTo(tmdbId: Int): Boolean = tmdbId > 0 && active == tmdbId

    /** 0 = IPTV-Quelle (bzw. keine Bevorzugung), 1 = andere Quelle */
    fun rank(tmdbId: Int, addonId: String): Int =
        if (appliesTo(tmdbId) && !com.arflix.tv.data.model.IptvVodSourceIds.isIptvVodAddonId(addonId)) 1 else 0
}
