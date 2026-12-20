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
    /** Order-level discount, taken off the subtotal. */
    val discountPence: Long = 0,
    /** Note for the kitchen or receipt. */
    val note: String = "",
    /** Cash handed over by the customer, for cash sales. */
    val tenderedPence: Long? = null,
    /** When it was refunded or voided, by whom and why. */
    val statusAtMillis: Long? = null,
    val statusBy: String = "",
    val statusReason: String = "",
) {
    val subtotalPence: Long get() = lines.sumOf { it.totalPence }
    val totalPence: Long get() = (subtotalPence - discountPence).coerceAtLeast(0)
    val itemCount: Int get() = lines.sumOf { it.quantity }
    val changePence: Long? get() = tenderedPence?.let { (it - totalPence).coerceAtLeast(0) }

    /** VAT included in the total, per rate (UK prices include VAT). A discount reduces each rate in proportion. */
    val vatByRate: Map<Int, Long> get() = vatByRate(lines, discountPence)
}

/** VAT-inclusive takings per VAT rate (0% included) after an order [discount]. */
fun grossByRate(lines: List<OrderLine>, discount: Long): Map<Int, Long> {
    val subtotal = lines.sumOf { it.totalPence }
    if (subtotal <= 0) return emptyMap()
    val total = (subtotal - discount).coerceAtLeast(0)
    return lines.groupBy { it.vatPercent }.mapValues { (_, l) -> l.sumOf { it.totalPence } * total / subtotal }
}

/** VAT inside VAT-inclusive [lines] after an order [discount], per rate, highest rate first. */
fun vatByRate(lines: List<OrderLine>, discount: Long): Map<Int, Long> {
    val subtotal = lines.sumOf { it.totalPence }
    if (subtotal <= 0) return emptyMap()
    val total = (subtotal - discount).coerceAtLeast(0)
    return lines.groupBy { it.vatPercent }.filterKeys { it > 0 }
        .mapValues { (rate, l) ->
            val gross = l.sumOf { it.totalPence } * total / subtotal
            Math.round(gross * rate / (100.0 + rate))
        }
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
