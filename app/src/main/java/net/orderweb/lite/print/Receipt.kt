package net.orderweb.lite.print

import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A receipt as plain lines, ready for any printer. 42 characters fits 80mm receipt paper. */
data class Receipt(val lines: List<String>, val width: Int)

object ReceiptFormatter {
    private val DateTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.UK)

    fun format(order: Order, business: BusinessProfile, reprint: Boolean, zone: ZoneId = ZoneId.systemDefault(), width: Int = 42): Receipt {
        val out = mutableListOf<String>()
        fun center(s: String) = out.add(s.take(width).let { " ".repeat((width - it.length) / 2) + it })
        fun pair(left: String, right: String) {
            val space = width - right.length
            out.add(left.take(space - 1).padEnd(space) + right)
        }
        fun rule() = out.add("-".repeat(width))

        if (reprint) center("*** REPRINT ***")
        center(business.name.ifBlank { "Receipt" }.uppercase())
        listOf(business.addressLine1, business.addressLine2, listOf(business.city, business.postcode).filter { it.isNotBlank() }.joinToString(" "), business.phone)
            .filter { it.isNotBlank() }.forEach { center(it) }
        rule()
        pair("Order #${order.number}", order.type.label)
        pair(Instant.ofEpochMilli(order.createdAtMillis).atZone(zone).format(DateTime), order.reference)
        out.add("Served by ${order.staffName}")
        if (order.status != OrderStatus.Completed) center("*** ${order.status.label.uppercase()} ***")
        rule()
        order.lines.forEach { line ->
            pair("${line.quantity} x ${line.name}", formatPence(line.totalPence))
            if (line.options.isNotBlank()) out.add("    ${line.options}".take(width))
        }
        rule()
        pair("TOTAL", formatPence(order.totalPence))
        pair("Paid by ${order.payment.label}", formatPence(order.totalPence))
        order.vatByRate.forEach { (rate, vat) -> pair("  includes VAT at $rate%", formatPence(vat)) }
        if (business.vatNumber.isNotBlank()) out.add("VAT no. ${business.vatNumber}")
        rule()
        center("Thank you!")
        return Receipt(out, width)
    }
}

/** Sends receipts to a printer. A receipt-printer (ESC/POS) version comes with the Printers stage. */
interface ReceiptPrinter {
    /** Returns null on success, or a message to show if it could not print. */
    suspend fun print(receipt: Receipt, jobName: String): String?
}
