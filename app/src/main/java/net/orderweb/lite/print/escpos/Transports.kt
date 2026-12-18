package net.orderweb.lite.print.escpos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume

/** Sends raw bytes to a printer. Returns null on success or a message for staff. */
fun interface PrinterTransport {
    suspend fun send(bytes: ByteArray): String?
}

/** Raw TCP, as used by Ethernet and Wi-Fi receipt printers (Xprinter listens on port 9100). */
class NetworkTransport(private val host: String, private val port: Int, private val timeoutMs: Int = 5_000) : PrinterTransport {
    override suspend fun send(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.soTimeout = timeoutMs
                socket.getOutputStream().apply { write(bytes); flush() }
            }
            null
        }.getOrElse { "Can't reach the printer at $host:$port. Check it is on, has paper, and is on the same network. (${it.javaClass.simpleName})" }
    }
}

/** A USB device that looks like a printer. */
data class UsbPrinterDevice(val device: UsbDevice, val label: String) {
    val vendorId get() = device.vendorId
    val productId get() = device.productId
}

/** USB printers through Android's USB host API. Asks the user for permission the first time. */
class UsbPrinters(private val context: Context) {
    private val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    /** Connected USB devices with a printer interface (class 7), or a bulk OUT endpoint as a fallback. */
    fun list(): List<UsbPrinterDevice> = manager.deviceList.values
        .filter { d -> printerInterface(d) != null }
        .map { d ->
            val name = listOfNotNull(d.manufacturerNameOrNull(), d.productNameOrNull()).joinToString(" ").ifBlank { "USB printer" }
            UsbPrinterDevice(d, "$name (${hex(d.vendorId)}:${hex(d.productId)})")
        }

    fun transport(vendorId: Int, productId: Int) = PrinterTransport { bytes -> send(vendorId, productId, bytes) }

    private suspend fun send(vendorId: Int, productId: Int, bytes: ByteArray): String? {
        val device = manager.deviceList.values.firstOrNull { it.vendorId == vendorId && it.productId == productId }
            ?: return "USB printer not found. Check the cable and that the printer is switched on."
        if (!manager.hasPermission(device) && !requestPermission(device)) {
            return "USB permission was not given. Tap Test print again and choose Allow."
        }
        return withContext(Dispatchers.IO) {
            val (intf, endpoint) = printerInterface(device) ?: return@withContext "This USB device doesn't look like a printer."
            val connection = manager.openDevice(device) ?: return@withContext "Couldn't open the USB printer."
            try {
                if (!connection.claimInterface(intf, true)) return@withContext "The USB printer is busy."
                var offset = 0
                while (offset < bytes.size) {
                    val chunk = minOf(CHUNK, bytes.size - offset)
                    val sent = connection.bulkTransfer(endpoint, bytes, offset, chunk, 5_000)
                    if (sent <= 0) return@withContext "Printing over USB stopped part way. Check the printer."
                    offset += sent
                }
                null
            } finally {
                connection.releaseInterface(intf)
                connection.close()
            }
        }
    }

    private suspend fun requestPermission(device: UsbDevice): Boolean = withTimeoutOrNull(60_000) {
        suspendCancellableCoroutine { cont ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    if (intent.action != ACTION_USB_PERMISSION) return
                    runCatching { context.unregisterReceiver(this) }
                    if (cont.isActive) cont.resume(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION_USB_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
            cont.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            manager.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, flags))
        }
    } ?: false

    companion object {
        private const val ACTION_USB_PERMISSION = "net.orderweb.lite.USB_PERMISSION"
        private const val CHUNK = 16 * 1024

        fun hex(v: Int) = "%04X".format(v)

        /** The printer-class interface and its bulk OUT endpoint, if the device has one. */
        fun printerInterface(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
            val interfaces = (0 until device.interfaceCount).map { device.getInterface(it) }
            val ordered = interfaces.sortedByDescending { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }
            for (intf in ordered) {
                val out = (0 until intf.endpointCount).map { intf.getEndpoint(it) }
                    .firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == UsbConstants.USB_DIR_OUT }
                if (out != null && (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER || intf.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC)) {
                    return intf to out
                }
            }
            return null
        }
    }
}

private fun UsbDevice.manufacturerNameOrNull() = runCatching { manufacturerName }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
private fun UsbDevice.productNameOrNull() = runCatching { productName }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
