package com.arflix.tv.navigation

/**
 * fIPTV: Zugang zu den zusätzlichen Bereichen (Mediathek, später YouTube) aus allen Bildschirmen,
 * ohne jedem Bildschirm einen eigenen Navigations-Rückruf hinzuzufügen.
 * AppNavigation setzt [navigator] beim Aufbau.
 */
object FiptvNav {
    const val MEDIATHEK = "fiptv_mediathek"
    const val VOD = "fiptv_vod"
    const val YOUTUBE = "fiptv_youtube"
    const val SPORT = "fiptv_sport"
    const val MYFILMS = "fiptv_myfilms"

    @Volatile
    var navigator: ((String) -> Unit)? = null

    fun open(route: String) {
        navigator?.invoke(route)
    }

    /** Für Bildschirme an der Größengrenze (Live TV): fIPTV-Reiter der oberen Leiste öffnen. */
    fun openItem(item: com.arflix.tv.ui.components.SidebarItem?) {
        when (item) {
            com.arflix.tv.ui.components.SidebarItem.VOD -> open(VOD)
            com.arflix.tv.ui.components.SidebarItem.MEDIATHEK -> open(MEDIATHEK)
            com.arflix.tv.ui.components.SidebarItem.YOUTUBE -> open(YOUTUBE)
            com.arflix.tv.ui.components.SidebarItem.SPORT -> open(SPORT)
            com.arflix.tv.ui.components.SidebarItem.MYFILMS -> open(MYFILMS)
            else -> Unit
        }
    }
}
