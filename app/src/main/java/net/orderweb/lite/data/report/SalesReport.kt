package net.orderweb.lite.data.report

import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.drawer.DrawerEvent
import net.orderweb.lite.data.drawer.DrawerReason
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderStatus
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.order.grossByRate
import net.orderweb.lite.data.order.vatByRate
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

data class VatRow(val rate: Int, val grossPence: Long, val vatPence: Long) { val netPence get() = grossPence - vatPence }
data class HourRow(val hour: Int, val salesPence: Long, val orders: Int)
data class CountRow(val label: String, val count: Int, val pence: Long)

/** Online orders are kept apart from the till's cash and card so they don't inflate them. */
data class OnlineSummary(val count: Int = 0, val totalPence: Long = 0, val paidOnlinePence: Long = 0, val payAtShopPence: Long = 0, val cancelled: Int = 0)

/**
 * Sales figures for one period. Money is in pence, VAT included (UK prices include VAT).
 * Sales count on the day they were made; refunds count on the day they were given; voids never count.
 */
data class SalesReport(
    val fromMillis: Long,
    val toMillis: Long,
    val orderCount: Int = 0,
    /** Takings before refunds, after discounts. */
    val grossPence: Long = 0,
    val discountPence: Long = 0,
    val refundCount: Int = 0,
    val refundPence: Long = 0,
    val voidCount: Int = 0,
    val voidPence: Long = 0,
    /** Cash and card after their refunds. */
    val cashPence: Long = 0,
    val cashCount: Int = 0,
    val cardPence: Long = 0,
    val cardCount: Int = 0,
    val vat: List<VatRow> = emptyList(),
    /** Every hour of the business day, in day order (e.g. 04:00 first when the day ends at 4am). */
    val hours: List<HourRow> = emptyList(),
    val types: List<CountRow> = emptyList(),
    val items: List<CountRow> = emptyList(),
    val staff: List<CountRow> = emptyList(),
    val online: OnlineSummary = OnlineSummary(),
    val drawerOpensNoSale: Int = 0,
) {
    val netPence get() = grossPence - refundPence
    val vatPence get() = vat.sumOf { it.vatPence }
    val averagePence get() = if (orderCount == 0) 0 else grossPence / orderCount
    val busiestHour get() = hours.filter { it.salesPence > 0 }.maxByOrNull { it.salesPence }
    val isEmpty get() = orderCount == 0 && refundCount == 0 && voidCount == 0 && online.count == 0

    fun toJson(): JSONObject = JSONObject()
        .put("from", fromMillis).put("to", toMillis).put("orders", orderCount).put("gross", grossPence).put("discount", discountPence)
        .put("refunds", refundCount).put("refundPence", refundPence).put("voids", voidCount).put("voidPence", voidPence)
        .put("cash", cashPence).put("cashCount", cashCount).put("card", cardPence).put("cardCount", cardCount)
        .put("vat", JSONArray(vat.map { JSONObject().put("rate", it.rate).put("gross", it.grossPence).put("vat", it.vatPence) }))
        .put("hours", JSONArray(hours.map { JSONObject().put("h", it.hour).put("p", it.salesPence).put("n", it.orders) }))
        .put("types", rows(types)).put("items", rows(items)).put("staff", rows(staff))
        .put("online", JSONObject().put("count", online.count).put("total", online.totalPence).put("paid", online.paidOnlinePence).put("shop", online.payAtShopPence).put("cancelled", online.cancelled))
        .put("drawerNoSale", drawerOpensNoSale)

    companion object {
        private fun rows(list: List<CountRow>) = JSONArray(list.map { JSONObject().put("l", it.label).put("n", it.count).put("p", it.pence) })
        private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }
        private fun JSONObject.rows(name: String) = optJSONArray(name)?.objs()?.map { CountRow(it.getString("l"), it.getInt("n"), it.getLong("p")) } ?: emptyList()

        fun fromJson(o: JSONObject) = SalesReport(
            fromMillis = o.getLong("from"), toMillis = o.getLong("to"), orderCount = o.getInt("orders"), grossPence = o.getLong("gross"),
            discountPence = o.getLong("discount"), refundCount = o.getInt("refunds"), refundPence = o.getLong("refundPence"),
            voidCount = o.getInt("voids"), voidPence = o.getLong("voidPence"), cashPence = o.getLong("cash"), cashCount = o.getInt("cashCount"),
            cardPence = o.getLong("card"), cardCount = o.getInt("cardCount"),
            vat = o.getJSONArray("vat").objs().map { VatRow(it.getInt("rate"), it.getLong("gross"), it.getLong("vat")) },
            hours = o.getJSONArray("hours").objs().map { HourRow(it.getInt("h"), it.getLong("p"), it.getInt("n")) },
            types = o.rows("types"), items = o.rows("items"), staff = o.rows("staff"),
            online = o.getJSONObject("online").let { OnlineSummary(it.getInt("count"), it.getLong("total"), it.getLong("paid"), it.getLong("shop"), it.getInt("cancelled")) },
            drawerOpensNoSale = o.getInt("drawerNoSale"),
        )

        /**
         * Builds the report for [fromMillis, toMillis). [orders] may include orders sold outside the range
         * that were refunded or voided inside it. [dayStartHour] orders the hour chart.
         */
        fun build(
            fromMillis: Long,
            toMillis: Long,
            orders: List<Order>,
            online: List<OnlineSale> = emptyList(),
            drawer: List<DrawerEvent> = emptyList(),
            zone: ZoneId = ZoneId.systemDefault(),
            dayStartHour: Int = 0,
        ): SalesReport {
            fun inRange(t: Long?) = t != null && t >= fromMillis && t < toMillis
            val sold = orders.filter { inRange(it.createdAtMillis) && it.status != OrderStatus.Void }
            val refunded = orders.filter { it.status == OrderStatus.Refunded && inRange(it.statusAtMillis) }
            val voided = orders.filter { it.status == OrderStatus.Void && inRange(it.createdAtMillis) }

            fun pay(m: PaymentMethod) = sold.filter { it.payment == m }.sumOf { it.totalPence } - refunded.filter { it.payment == m }.sumOf { it.totalPence }

            val gross = mutableMapOf<Int, Long>(); val vat = mutableMapOf<Int, Long>()
            fun addVat(o: Order, sign: Int) {
                grossByRate(o.lines, o.discountPence).forEach { (r, p) -> gross[r] = (gross[r] ?: 0) + sign * p }
                vatByRate(o.lines, o.discountPence).forEach { (r, p) -> vat[r] = (vat[r] ?: 0) + sign * p }
            }
            sold.forEach { addVat(it, 1) }; refunded.forEach { addVat(it, -1) }

            val hourOf = { t: Long -> Instant.ofEpochMilli(t).atZone(zone).hour }
            val byHour = sold.groupBy { hourOf(it.createdAtMillis) }
            val hours = (0 until 24).map { (dayStartHour + it) % 24 }.map { h -> byHour[h].orEmpty().let { HourRow(h, it.sumOf { o -> o.totalPence }, it.size) } }

            val liveOnline = online.filter { inRange(it.createdAtMillis) && !it.cancelled }
            val types = OrderType.entries.map { t -> sold.filter { it.type == t }.let { CountRow(t.label, it.size, it.sumOf { o -> o.totalPence }) } } +
                CountRow("Online", liveOnline.size, liveOnline.sumOf { it.totalPence })

            val items = sold.flatMap { it.lines }.groupBy { it.name }
                .map { (name, l) -> CountRow(name, l.sumOf { it.quantity }, l.sumOf { it.totalPence }) }
                .sortedWith(compareByDescending<CountRow> { it.count }.thenByDescending { it.pence }).take(10)
            val staff = sold.groupBy { it.staffName }.map { (n, l) -> CountRow(n, l.size, l.sumOf { it.totalPence }) }.sortedByDescending { it.pence }

            return SalesReport(
                fromMillis, toMillis,
                orderCount = sold.size,
                grossPence = sold.sumOf { it.totalPence },
                discountPence = sold.sumOf { it.discountPence },
                refundCount = refunded.size, refundPence = refunded.sumOf { it.totalPence },
                voidCount = voided.size, voidPence = voided.sumOf { it.totalPence },
                cashPence = pay(PaymentMethod.Cash), cashCount = sold.count { it.payment == PaymentMethod.Cash },
                cardPence = pay(PaymentMethod.Card), cardCount = sold.count { it.payment == PaymentMethod.Card },
                vat = gross.keys.sortedDescending().map { r -> VatRow(r, gross[r] ?: 0, vat[r] ?: 0) }.filter { it.grossPence != 0L },
                hours = hours, types = types, items = items, staff = staff,
                online = OnlineSummary(
                    count = liveOnline.size, totalPence = liveOnline.sumOf { it.totalPence },
                    paidOnlinePence = liveOnline.filter { it.paidOnline }.sumOf { it.totalPence },
                    payAtShopPence = liveOnline.filterNot { it.paidOnline }.sumOf { it.totalPence },
                    cancelled = online.count { inRange(it.createdAtMillis) && it.cancelled },
                ),
                drawerOpensNoSale = drawer.count { inRange(it.atMillis) && it.ok && it.reason != DrawerReason.CashSale && it.reason != DrawerReason.Refund },
            )
        }
    }
}

/** The parts of an online order a report needs. */
data class OnlineSale(val createdAtMillis: Long, val totalPence: Long, val paidOnline: Boolean, val cancelled: Boolean) {
    companion object {
        fun of(order: OnlineOrder, createdAtMillis: Long, cancelled: Boolean) =
            OnlineSale(createdAtMillis, order.total.movePointRight(2).toLong(), order.paymentMethod != "cash" && order.isPaid, cancelled)
    }
}
