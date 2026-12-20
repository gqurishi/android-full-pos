package net.orderweb.lite.print

import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.cloud.OnlineOrder
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TicketKind { Ticket, Changed, Cancelled }

/** Kitchen/counter ticket for an OrderWeb online order. Totals are printed exactly as OrderWeb sent them. */
object OnlineTicketFormatter {
    val London: ZoneId = ZoneId.of("Europe/London")
    private val DateTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.UK)
    private val DayTime = DateTimeFormatter.ofPattern("EEE dd MMM HH:mm", Locale.UK)

    fun money(v: BigDecimal) = (if (v.signum() < 0) "-£" else "£") + v.abs().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()

    fun format(order: OnlineOrder, business: BusinessProfile, kind: TicketKind, width: Int, zone: ZoneId = London, reprint: Boolean = false): Receipt {
        val b = ReceiptBuilder(width)
        if (reprint) b.center("*** REPRINT ***", bold = true)
        when (kind) {
            TicketKind.Changed -> { b.center("*** CHANGED ORDER ***", bold = true, big = true); b.center("Replaces the earlier ticket", bold = true) }
            TicketKind.Cancelled -> { b.center("*** CANCELLED ***", bold = true, big = true); b.center("DO NOT MAKE THIS ORDER", bold = true) }
            TicketKind.Ticket -> Unit
        }
        if (business.name.isNotBlank()) b.center(business.name.uppercase(), bold = true)
        b.center("ONLINE ORDER", bold = true)
        b.center("#${order.orderNumber}", bold = true, big = true)
        b.center(order.orderType.label.uppercase(), bold = true, big = true)
        if (order.isAdvance && order.scheduledFor != null) {
            val at = runCatching { OffsetDateTime.parse(order.scheduledFor).atZoneSameInstant(zone).format(DayTime) }.getOrDefault(order.scheduledFor)
            b.center("ADVANCE ORDER FOR", bold = true)
            b.center(at, bold = true, big = true)
        }
        runCatching { Instant.parse(order.createdAt).atZone(zone).format(DateTime) }.getOrNull()?.let { b.center("Placed $it") }
        b.rule()
        if (order.customerName.isNotBlank()) b.text(order.customerName, bold = true)
        order.customerPhone?.let { b.text("Tel $it") }
        order.address?.let { wrap(it, width).forEach { line -> b.text(line) } }
        b.rule()

        if (kind == TicketKind.Cancelled) {
            order.items.forEach { b.text("${it.quantity} x ${it.name}") }
            b.rule()
            b.center("Stop this order", bold = true)
            return b.build()
        }

        order.items.forEach { item ->
            b.pair("${item.quantity} x ${item.name}", money(item.lineTotal), bold = true)
            item.addons.forEach { a ->
                val label = "   + " + (if (a.quantity > 1) "${a.quantity} x " else "") + a.name
                if (a.price.signum() == 0) b.text(label) else b.pair(label, money(a.price))
            }
            item.instructions?.let { note -> wrap("** $note", width - 3).forEach { b.text("   $it", bold = true) } }
        }
        b.rule()
        b.pair("Subtotal", money(order.subtotal))
        if (order.discount.signum() != 0) b.pair("Discount", money(order.discount.negate()))
        if (order.deliveryFee.signum() != 0) b.pair("Delivery fee", money(order.deliveryFee))
        if (order.serviceCharge.signum() != 0) b.pair("Service charge", money(order.serviceCharge))
        if (order.cardTips.signum() != 0) b.pair("Tip", money(order.cardTips))
        b.pair("TOTAL", money(order.total), bold = true, big = true)
        b.rule()
        when {
            order.needsPayment -> {
                b.center("*** NOT PAID ***", bold = true, big = true)
                b.center("Collect ${money(order.total)}${paidBy(order)}", bold = true)
            }
            order.isPaid -> b.center("PAID${paidBy(order).uppercase()}", bold = true, big = true)
            order.paymentStatus.isNotBlank() -> b.center(order.paymentStatus.uppercase(), bold = true, big = true)
        }
        order.voucherCode?.let { b.text("Voucher: $it") }
        order.specialInstructions?.let { note ->
            b.rule()
            b.text("NOTES:", bold = true)
            wrap(note, width).forEach { b.text(it, bold = true) }
        }
        return b.build()
    }

    private fun paidBy(order: OnlineOrder) = when (order.paymentMethod) {
        "cash" -> " - cash"
        "card" -> " - card"
        "gift_card" -> " - gift card"
        "" -> ""
        else -> " - ${order.paymentMethod}"
    }

    /** Splits text into lines of at most [width] characters, breaking at spaces where possible. */
    fun wrap(text: String, width: Int): List<String> {
        val out = mutableListOf<String>()
        text.lines().forEach { para ->
            var line = ""
            para.split(' ').filter { it.isNotEmpty() }.forEach { word ->
                var w = word
                while (w.length > width) { if (line.isNotEmpty()) { out += line; line = "" }; out += w.take(width); w = w.drop(width) }
                line = when {
                    line.isEmpty() -> w
                    line.length + 1 + w.length <= width -> "$line $w"
                    else -> { out += line; w }
                }
            }
            if (line.isNotEmpty()) out += line
        }
        return out
    }
}
