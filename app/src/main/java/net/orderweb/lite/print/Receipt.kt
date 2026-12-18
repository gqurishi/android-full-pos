package net.orderweb.lite.print

import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Align { Left, Center, Right }

/** One printed line. [big] is double width and height, so it fits half as many characters. */
data class ReceiptLine(val text: String, val align: Align = Align.Left, val bold: Boolean = false, val big: Boolean = false)

/** A receipt as lines, ready for any printer. [width] is characters across in the normal font. */
data class Receipt(val rows: List<ReceiptLine>, val width: Int) {
    /** Plain text version, for previews and non-thermal printers. */
    val lines: List<String>
        get() = rows.map { r ->
            val w = if (r.big) width / 2 else width
            when (r.align) {
                Align.Left -> r.text
                Align.Center -> " ".repeat(((w - r.text.length) / 2).coerceAtLeast(0)) + r.text
                Align.Right -> r.text.padStart(w)
            }
        }
}

/** Builds receipts line by line, keeping every line inside the paper width. */
class ReceiptBuilder(private val width: Int) {
    private val rows = mutableListOf<ReceiptLine>()
    fun center(s: String, bold: Boolean = false, big: Boolean = false) = apply {
        rows += ReceiptLine(s.take(if (big) width / 2 else width), Align.Center, bold, big)
    }
    fun text(s: String, bold: Boolean = false) = apply { rows += ReceiptLine(s.take(width), Align.Left, bold) }
    fun pair(left: String, right: String, bold: Boolean = false, big: Boolean = false) = apply {
        val w = if (big) width / 2 else width
        val space = (w - right.length).coerceAtLeast(1)
        rows += ReceiptLine(left.take(space - 1).padEnd(space) + right.take(w - 1), Align.Left, bold, big)
    }
    fun rule() = apply { rows += ReceiptLine("-".repeat(width)) }
    fun blank() = apply { rows += ReceiptLine("") }
    fun build() = Receipt(rows.toList(), width)
}

object ReceiptFormatter {
    private val DateTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.UK)

    fun format(order: Order, business: BusinessProfile, reprint: Boolean, zone: ZoneId = ZoneId.systemDefault(), width: Int = 42, unpaid: Boolean = false): Receipt {
        val b = ReceiptBuilder(width)
        if (reprint) b.center("*** REPRINT ***", bold = true)
        if (unpaid) b.center("ORDER TICKET", bold = true, big = true)
        b.center(business.name.ifBlank { "Receipt" }.uppercase(), bold = true, big = true)
        listOf(business.addressLine1, business.addressLine2, listOf(business.city, business.postcode).filter { it.isNotBlank() }.joinToString(" "), business.phone)
            .filter { it.isNotBlank() }.forEach { b.center(it) }
        b.rule()
        b.pair("Order #${order.number}", order.type.label, bold = true)
        b.pair(Instant.ofEpochMilli(order.createdAtMillis).atZone(zone).format(DateTime), order.reference)
        b.text("Served by ${order.staffName}")
        if (order.status != OrderStatus.Completed) b.center("*** ${order.status.label.uppercase()} ***", bold = true)
        b.rule()
        order.lines.forEach { line ->
            b.pair("${line.quantity} x ${line.name}", formatPence(line.totalPence))
            if (line.options.isNotBlank()) b.text("    ${line.options}")
        }
        b.rule()
        if (order.discountPence > 0) {
            b.pair("Subtotal", formatPence(order.subtotalPence))
            b.pair("Discount", formatPence(-order.discountPence))
        }
        b.pair("TOTAL", formatPence(order.totalPence), bold = true, big = true)
        val tendered = order.tenderedPence
        if (unpaid) {
            b.center("*** NOT PAID YET ***", bold = true)
        } else if (order.payment == net.orderweb.lite.data.order.PaymentMethod.Cash && tendered != null) {
            b.pair("Cash", formatPence(tendered))
            b.pair("Change", formatPence(order.changePence ?: 0), bold = true)
        } else {
            b.pair("Paid by ${order.payment.label}", formatPence(order.totalPence))
        }
        order.vatByRate.forEach { (rate, vat) -> b.pair("  includes VAT at $rate%", formatPence(vat)) }
        if (business.vatNumber.isNotBlank()) b.text("VAT no. ${business.vatNumber}")
        if (order.note.isNotBlank()) { b.rule(); b.text("Note: ${order.note}".take(width * 3)) }
        b.rule()
        b.center("Thank you!")
        return b.build()
    }

    /** A short page to check a printer works and the paper width is right. */
    fun testPage(printerName: String, connection: String, width: Int, business: BusinessProfile): Receipt =
        ReceiptBuilder(width)
            .center("TEST PRINT", bold = true, big = true)
            .center(business.name.ifBlank { "OrderWeb Lite" })
            .rule()
            .text("Printer: $printerName")
            .text(connection)
            .text("Paper: $width characters wide")
            .rule()
            .pair("Left", "Right")
            .text("Bold text", bold = true)
            .pair("Prices", "£12.50")
            .text("0123456789".repeat(width / 10 + 1).take(width))
            .rule()
            .center("If this looks right, you're ready.")
            .build()
}

/** Sends receipts to a printer. */
interface ReceiptPrinter {
    /**
     * Prints a receipt built by [build] for the printer's width in characters.
     * Returns null on success, or a message to show if it could not print.
     */
    suspend fun print(jobName: String, build: (width: Int) -> Receipt): String?
}
