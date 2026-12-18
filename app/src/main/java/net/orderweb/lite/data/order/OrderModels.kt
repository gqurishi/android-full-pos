package net.orderweb.lite.data.order


/** A finished sale. Lines and totals are copied at the time of sale, so later menu edits don't change history. */
data class Order(
    val id: Long = 0,
    val number: Int,
    val type: OrderType,
    val status: OrderStatus = OrderStatus.Completed,
    val createdAtMillis: Long,
    val staffName: String,
    /** Table number for eat-in or customer name for takeaway, if given. */
    val reference: String = "",
    val payment: PaymentMethod,
    val lines: List<OrderLine> = emptyList(),
    val printCount: Int = 0,
) {
    val totalPence: Long get() = lines.sumOf { it.totalPence }
    val itemCount: Int get() = lines.sumOf { it.quantity }

    /** VAT included in the total, per rate. UK prices are VAT inclusive. */
    val vatByRate: Map<Int, Long>
        get() = lines.groupBy { it.vatPercent }.filterKeys { it > 0 }
            .mapValues { (rate, l) -> l.sumOf { it.totalPence } * rate / (100 + rate) }
            .toSortedMap(compareByDescending { it })
}

data class OrderLine(
    val name: String,
    val quantity: Int,
    val unitPricePence: Long,
    /** Chosen options, e.g. "Large, Oat". Prices of options are included in the unit price. */
    val options: String = "",
    val vatPercent: Int = 20,
) {
    val totalPence: Long get() = unitPricePence * quantity
}

enum class OrderStatus(val label: String) { Completed("Completed"), Refunded("Refunded"), Void("Void") }

enum class PaymentMethod(val label: String) { Card("Card"), Cash("Cash") }

enum class OrderType(val label: String) { EatIn("Eat-in"), Takeaway("Takeaway") }
