package net.orderweb.lite.data.printer

/** A receipt printer the till prints to. */
data class PrinterConfig(
    val id: Long = 0,
    val name: String,
    val connection: PrinterConnection,
    val paper: PaperWidth = PaperWidth.Mm80,
    /** The printer used for receipts and reprints. */
    val isDefault: Boolean = false,
    /** Kick the cash drawer (plugged into the printer) after a cash sale. */
    val openDrawerOnCash: Boolean = true,
)

sealed interface PrinterConnection {
    /** Ethernet or Wi-Fi printer that accepts raw ESC/POS on a TCP port (9100 on Xprinter). */
    data class Network(val host: String, val port: Int = DEFAULT_PORT) : PrinterConnection

    /** USB printer, found again by its vendor and product IDs. */
    data class Usb(val vendorId: Int, val productId: Int, val label: String) : PrinterConnection

    companion object { const val DEFAULT_PORT = 9100 }
}

/** Paper width and how many characters fit across in the normal font. */
enum class PaperWidth(val label: String, val chars: Int) { Mm80("80 mm", 48), Mm58("58 mm", 32) }

val PrinterConnection.summary: String
    get() = when (this) {
        is PrinterConnection.Network -> "Network · $host${if (port != PrinterConnection.DEFAULT_PORT) ":$port" else ""}"
        is PrinterConnection.Usb -> "USB · $label"
    }

/** Checks an IPv4 address such as 192.168.1.50. */
fun isValidIpv4(host: String): Boolean {
    val parts = host.trim().split(".")
    return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it.isDigit() } && p.toInt() in 0..255 }
}
