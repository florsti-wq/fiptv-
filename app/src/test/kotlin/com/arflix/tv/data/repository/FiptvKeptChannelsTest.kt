package com.arflix.tv.data.repository

import android.app.Application
import com.arflix.tv.data.model.IptvChannel
import com.arflix.tv.data.model.IptvNowNext
import com.arflix.tv.data.model.IptvProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, manifest = Config.NONE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FiptvKeptChannelsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test fun `nur die Sender der gefragten Liste kommen zurück, in Reihenfolge`() {
        val store = IptvChannelStore(context)
        try {
            store.replaceAll("alt", listOf("a:2", "b:1", "a:1", "ab:1").map { IptvChannel(it, it, "http://x/$it", "G") }, 1L)
            assertEquals(listOf("a:2", "a:1"), store.channelsWithPrefix("alt", "a:").map { it.id })
            assertTrue(store.channelsWithPrefix("neu", "a:").isEmpty())
        } finally { store.close() }
    }

    @Test fun `das Programm unveränderter Listen zieht mit um, auch über gemeinsame Einträge`() {
        val now = System.currentTimeMillis()
        fun show(title: String) = IptvNowNext(now = IptvProgram(title, startUtcMillis = now - 60_000, endUtcMillis = now + 60_000))
        val index = IptvEpgIndex(context, "kept-test.db")
        try {
            index.replaceChannels("alt", mapOf("a:1" to show("Direkt"), "b:1" to show("Andere"), "@xml:x" to show("Geteilt")), now,
                aliases = mapOf("@xml:x" to listOf("a:2", "b:2")))
            index.carryOver("alt", "neu", setOf("a:"), now)
            val moved = index.loadNowNext("neu", setOf("a:1", "a:2", "b:1", "b:2"))
            assertEquals("Direkt", moved["a:1"]?.now?.title)
            assertEquals("Geteilt", moved["a:2"]?.now?.title)
            assertNull(moved["b:1"]?.now)
            assertNull(moved["b:2"]?.now)
            assertEquals("zählt nicht als vollständig", 0L, index.fullRefreshAtMs("neu"))
        } finally { index.close() }
    }

    @Test fun `gemerkte Liste übersteht Speichern und Löschen`() {
        val kept = FiptvKeptChannels(context)
        val entry = FiptvKeptChannels.Kept("alt", setOf("a:", "stalker:p1:"))
        kept.write("neu", entry)
        assertEquals(entry, FiptvKeptChannels(context).read("neu"))
        kept.write("neu", null)
        assertNull(kept.read("neu"))
    }
}
