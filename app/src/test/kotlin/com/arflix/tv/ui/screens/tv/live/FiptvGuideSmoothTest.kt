package com.arflix.tv.ui.screens.tv.live

import com.arflix.tv.data.model.IptvNowNext
import com.arflix.tv.data.model.IptvProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FiptvGuideSmoothTest {
    private fun show(title: String, start: Long, end: Long) = IptvProgram(title, startUtcMillis = start, endUtcMillis = end)

    private val fresh = IptvNowNext(now = show("B", 100, 200), next = show("C", 200, 300))
    private val stored = IptvNowNext(
        recent = listOf(show("A", 0, 100)), now = show("B", 100, 200), next = show("Überlappt", 150, 260),
        upcoming = listOf(show("C", 200, 300), show("D", 320, 400)),
    )

    @Test fun `zu jeder Zeit genau wie ohne Zwischenspeicher, vorwärts und rückwärts`() {
        val cache = GuideMergeCache()
        for (now in (-10L..420L) + (420L downTo -10L)) {
            assertEquals("Zeit $now", mergeGuideSlices(fresh, stored, now), cache.merge("a", fresh, stored, now))
            assertEquals("Zeit $now", mergeGuideSlices(null, stored, now), cache.merge("b", null, stored, now))
        }
    }

    @Test fun `ohne Änderung dasselbe Objekt, mit neuen Daten ein neues`() {
        val cache = GuideMergeCache()
        val first = cache.merge("a", fresh, stored, 110)
        assertSame(first, cache.merge("a", fresh, stored, 149))
        assertNotSame(first, cache.merge("a", fresh, stored, 150))
        val current = cache.merge("a", fresh, stored, 155)
        assertNotSame(current, cache.merge("a", fresh.copy(), stored, 155))
        assertNull(cache.merge("leer", null, null, 155))
    }
}
