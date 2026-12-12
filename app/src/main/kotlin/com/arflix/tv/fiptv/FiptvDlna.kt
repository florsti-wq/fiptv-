package com.arflix.tv.fiptv

import android.content.Context
import android.net.wifi.WifiManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * fIPTV (wie mtivi): an Smart-TVs im Heimnetz senden (DLNA/UPnP MediaRenderer, z. B. Samsung, LG, Sony).
 * Der Fernseher holt den Stream selbst – Zugangsdaten in der Adresse gehen dabei an den Fernseher im eigenen Netz.
 */
object FiptvDlna {
    data class Renderer(val name: String, val controlUrl: String)

    /** Geräte im WLAN suchen (ca. 3 Sekunden). */
    suspend fun discover(context: Context): List<Renderer> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("fiptv-dlna")?.apply { setReferenceCounted(false); acquire() }
        val locations = LinkedHashSet<String>()
        try {
            MulticastSocket().use { socket ->
                socket.soTimeout = 800
                val msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n").toByteArray()
                val group = InetAddress.getByName("239.255.255.250")
                repeat(2) { socket.send(DatagramPacket(msg, msg.size, group, 1900)) }
                val buf = ByteArray(2048)
                val end = System.currentTimeMillis() + 3_000
                while (System.currentTimeMillis() < end) {
                    try {
                        val p = DatagramPacket(buf, buf.size)
                        socket.receive(p)
                        val text = String(p.data, 0, p.length)
                        Regex("(?im)^location:\\s*(\\S+)").find(text)?.groupValues?.get(1)?.let { locations += it.trim() }
                    } catch (_: SocketTimeoutException) { }
                }
            }
        } catch (_: Exception) {
        } finally { runCatching { lock?.release() } }
        locations.mapNotNull { loc -> runCatching { describe(loc) }.getOrNull() }.distinctBy { it.controlUrl }
    }

    private fun describe(location: String): Renderer? {
        val xml = (URL(location).openConnection() as HttpURLConnection).run {
            connectTimeout = 2500; readTimeout = 2500
            inputStream.bufferedReader().use { it.readText() }
        }
        val name = Regex("<friendlyName>([^<]*)</friendlyName>").find(xml)?.groupValues?.get(1)?.trim() ?: "Fernseher"
        val service = Regex("<service>(.*?)</service>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.groupValues[1] }.firstOrNull { it.contains("AVTransport") } ?: return null
        val control = Regex("<controlURL>([^<]*)</controlURL>").find(service)?.groupValues?.get(1)?.trim() ?: return null
        val base = Regex("<URLBase>([^<]*)</URLBase>").find(xml)?.groupValues?.get(1)?.trim() ?: location
        return Renderer(name, URL(URL(base), control).toString())
    }

    private fun soap(r: Renderer, action: String, body: String) {
        val envelope = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID>$body</u:$action></s:Body></s:Envelope>"""
        (URL(r.controlUrl).openConnection() as HttpURLConnection).run {
            requestMethod = "POST"; doOutput = true; connectTimeout = 4000; readTimeout = 6000
            setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            outputStream.use { it.write(envelope.toByteArray()) }
            val code = responseCode
            if (code !in 200..299) throw IllegalStateException("Fernseher antwortet mit $code")
        }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Stream auf dem Fernseher starten. */
    suspend fun play(r: Renderer, url: String, title: String, mime: String = "video/mp2t") = withContext(Dispatchers.IO) {
        val meta = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>${esc(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:$mime:*">${esc(url)}</res></item></DIDL-Lite>"""
        runCatching { soap(r, "Stop", "") }
        soap(r, "SetAVTransportURI", "<CurrentURI>${esc(url)}</CurrentURI><CurrentURIMetaData>${esc(meta)}</CurrentURIMetaData>")
        soap(r, "Play", "<Speed>1</Speed>")
    }

    suspend fun stop(r: Renderer) = withContext(Dispatchers.IO) { runCatching { soap(r, "Stop", "") } }

    /** Zu sendende Sendung (null = Dialog geschlossen) */
    var request by mutableStateOf<Triple<String, String, String>?>(null)
    var last: Renderer? = null
}

/** Auswahl des Fernsehers; schickt [FiptvDlna.request] dorthin. */
@Composable
fun FiptvDlnaDialog() {
    val req = FiptvDlna.request ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<FiptvDlna.Renderer>?>(null) }
    var status by remember { mutableStateOf("Suche Fernseher im WLAN …") }
    LaunchedEffect(req) {
        devices = FiptvDlna.discover(context)
        status = if (devices.isNullOrEmpty()) "Kein DLNA-Fernseher gefunden. Fernseher an und im selben WLAN? Bei manchen Geräten muss „DLNA“/„Medien teilen“ eingeschaltet sein." else "Fernseher wählen:"
    }
    Dialog(onDismissRequest = { FiptvDlna.request = null }) {
        Column(Modifier.width(520.dp).background(com.arflix.tv.fiptv.FiptvTheme.panelOr(Color(0xFF15171E)), RoundedCornerShape(16.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.tv.material3.Text("Auf Fernseher streamen (DLNA)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            androidx.tv.material3.Text(req.second, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            androidx.tv.material3.Text(status, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            devices.orEmpty().forEach { d ->
                androidx.tv.material3.Button(onClick = {
                    status = "Sende an ${d.name} …"
                    scope.launch {
                        val ok = runCatching { FiptvDlna.play(d, req.first, req.second, req.third) }
                        status = ok.fold({ FiptvDlna.last = d; "Läuft auf ${d.name}." }, { "Fehler: ${it.message ?: "Fernseher lehnt den Stream ab"}" })
                    }
                }, modifier = Modifier.fillMaxWidth().fiptvTap {
                    status = "Sende an ${d.name} …"
                    scope.launch { status = runCatching { FiptvDlna.play(d, req.first, req.second, req.third) }.fold({ "Läuft auf ${d.name}." }, { "Fehler: ${it.message}" }) }
                }) { androidx.tv.material3.Text(d.name) }
            }
            FiptvDlna.last?.let { l ->
                androidx.tv.material3.OutlinedButton(onClick = { scope.launch { FiptvDlna.stop(l); status = "Gestoppt." } },
                    modifier = Modifier.fiptvTap { scope.launch { FiptvDlna.stop(l); status = "Gestoppt." } }) { androidx.tv.material3.Text("Wiedergabe auf ${l.name} stoppen") }
            }
            androidx.tv.material3.OutlinedButton(onClick = { FiptvDlna.request = null }, modifier = Modifier.fiptvTap { FiptvDlna.request = null }) {
                androidx.tv.material3.Text("Schließen")
            }
        }
    }
}
