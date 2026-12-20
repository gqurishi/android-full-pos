package net.orderweb.lite.print

import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.report.SalesReport
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** X and Z reports on the receipt printer. */
object ReportFormatter {
    private val DateTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.UK)

    /**
     * [zNumber] null prints an X report (a look at the figures so far); otherwise the Z report that closed the day.
     */
    fun format(
        report: SalesReport,
        business: BusinessProfile,
        title: String,
        printedAtMillis: Long,
        zNumber: Int? = null,
        staffName: String = "",
        width: Int = 42,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Receipt {
        val b = ReceiptBuilder(width)
        fun t(m: Long) = Instant.ofEpochMilli(m).atZone(zone).format(DateTime)
        b.center(business.name.ifBlank { "Report" }.uppercase(), bold = true)
        b.center(if (zNumber != null) "Z REPORT #$zNumber" else "X REPORT", bold = true, big = true)
        b.center(if (zNumber != null) "End of day. Figures locked." else "Figures so far. Nothing reset.")
        b.rule()
        b.text(title, bold = true)
        b.pair("From", t(report.fromMillis))
        b.pair("To", t(report.toMillis))
        b.pair("Printed", t(printedAtMillis))
        if (staffName.isNotBlank()) b.pair("By", staffName)
        b.rule()

        b.text("SALES", bold = true)
        b.pair("Orders", report.orderCount.toString())
        b.pair("Gross sales", formatPence(report.grossPence))
        if (report.discountPence > 0) b.pair("  after discounts of", formatPence(report.discountPence))
        b.pair("Refunds (${report.refundCount})", formatPence(-report.refundPence))
        b.pair("NET SALES", formatPence(report.netPence), bold = true)
        b.pair("Average order", formatPence(report.averagePence))
        if (report.voidCount > 0) b.pair("Voided (${report.voidCount})", formatPence(report.voidPence))
        b.rule()

        b.text("PAYMENTS", bold = true)
        b.pair("Cash (${report.cashCount})", formatPence(report.cashPence))
        b.pair("Card (${report.cardCount})", formatPence(report.cardPence))
        b.pair("Drawer opened, no sale", report.drawerOpensNoSale.toString())
        b.rule()

        b.text("VAT", bold = true)
        val cols = { a: String, c: String, d: String, e: String ->
            val w = (width - a.length).coerceAtLeast(12) / 3
            a + c.padStart(w) + d.padStart(w) + e.padStart(width - a.length - 2 * w)
        }
        b.text(cols("Rate ", "Net", "VAT", "Gross"))
        report.vat.forEach { b.text(cols("${it.rate}%".padEnd(5), money(it.netPence), money(it.vatPence), money(it.grossPence))) }
        b.pair("Total VAT", formatPence(report.vatPence), bold = true)
        b.rule()

        b.text("BY TYPE", bold = true)
        report.types.filter { it.count > 0 }.forEach { b.pair("${it.label} (${it.count})", formatPence(it.pence)) }
        if (report.online.count > 0) {
            b.pair("  online, paid online", formatPence(report.online.paidOnlinePence))
            b.pair("  online, pay at shop", formatPence(report.online.payAtShopPence))
            b.text("Online orders are not in cash/card above.")
        }
        b.rule()

        val busy = report.hours.filter { it.orders > 0 }
        if (busy.isNotEmpty()) {
            b.text("BY HOUR", bold = true)
            busy.forEach { b.pair("%02d:00  %d order%s".format(it.hour, it.orders, if (it.orders == 1) "" else "s"), formatPence(it.salesPence)) }
            b.rule()
        }
        if (report.items.isNotEmpty()) {
            b.text("BEST SELLERS", bold = true)
            report.items.forEach { b.pair("${it.count} x ${it.label}", formatPence(it.pence)) }
            b.rule()
        }
        if (report.staff.isNotEmpty()) {
            b.text("BY STAFF", bold = true)
            report.staff.forEach { b.pair("${it.label} (${it.count})", formatPence(it.pence)) }
            b.rule()
        }
        b.center("End of report")
        return b.build()
    }

    private fun money(p: Long) = formatPence(p).replace("£", "")
}
