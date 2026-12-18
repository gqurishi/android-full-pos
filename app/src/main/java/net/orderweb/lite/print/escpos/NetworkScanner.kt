package net.orderweb.lite.print.escpos

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket

/** Finds printers on the tablet's network by trying port 9100 on every address in its /24 subnet. */
class NetworkScanner(private val context: Context) {

    /** The tablet's own IPv4 address on Wi-Fi or Ethernet, if any. */
    fun localAddress(): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return props.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }?.hostAddress
    }

    suspend fun scan(port: Int = 9100, timeoutMs: Int = 400): List<String> = withContext(Dispatchers.IO) {
        val own = localAddress() ?: return@withContext emptyList()
        val prefix = own.substringBeforeLast('.')
        val limit = Semaphore(48)
        coroutineScope {
            (1..254).map { "$prefix.$it" }.filter { it != own }.map { host ->
                async {
                    limit.withPermit {
                        runCatching { Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }; host }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }
}
