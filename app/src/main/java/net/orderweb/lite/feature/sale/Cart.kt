package net.orderweb.lite.feature.sale

import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuOption
import net.orderweb.lite.data.order.OrderLine
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.vatByRate

/** One line in the basket: an item with its chosen options. */
data class CartLine(
    val id: Long,
    val item: MenuItem,
    /** Chosen options in menu order. */
    val options: List<MenuOption> = emptyList(),
    val quantity: Int = 1,
) {
    val unitPence: Long get() = item.pricePence + options.sumOf { it.priceDeltaPence }
    val totalPence: Long get() = unitPence * quantity
    val optionsText: String get() = options.joinToString(", ") { it.name }

    fun toOrderLine() = OrderLine(item.name, quantity, unitPence, optionsText, item.vat.percent)
}

/** A discount on the whole order: a percentage or a fixed amount. */
sealed interface Discount {
    data class Percent(val percent: Int) : Discount
    data class Amount(val pence: Long) : Discount

    fun pence(subtotal: Long): Long = when (this) {
        is Percent -> Math.round(subtotal * percent.coerceIn(0, 100) / 100.0)
        is Amount -> pence.coerceIn(0, subtotal)
    }

    val label: String
        get() = when (this) {
            is Percent -> "$percent%"
            is Amount -> net.orderweb.lite.data.menu.formatPence(pence)
        }
}

/** The order being built. Pure data, so the maths is easy to test. */
data class Cart(
    val type: OrderType,
    val lines: List<CartLine> = emptyList(),
    val discount: Discount? = null,
    val note: String = "",
    /** Table number (eat-in) or customer name (takeaway). */
    val reference: String = "",
    private val nextId: Long = 1,
    /** The lines as they were when the order ticket printed (print-before-payment mode). */
    val printedLines: List<CartLine>? = null,
) {
    /** True when the ticket already printed for exactly these lines. */
    val ticketUpToDate: Boolean get() = printedLines == lines
    val subtotalPence: Long get() = lines.sumOf { it.totalPence }
    val discountPence: Long get() = discount?.pence(subtotalPence) ?: 0
    val totalPence: Long get() = subtotalPence - discountPence
    val itemCount: Int get() = lines.sumOf { it.quantity }
    val isEmpty: Boolean get() = lines.isEmpty()
    val vatByRate: Map<Int, Long> get() = vatByRate(lines.map { it.toOrderLine() }, discountPence)
    val vatPence: Long get() = vatByRate.values.sum()

    /** Adds an item; the same item with the same options adds to the existing line. */
    fun add(item: MenuItem, options: List<MenuOption> = emptyList()): Cart {
        val same = lines.indexOfFirst { it.item.id == item.id && it.options == options }
        return if (same >= 0) copy(lines = lines.toMutableList().also { it[same] = it[same].copy(quantity = it[same].quantity + 1) })
        else copy(lines = lines + CartLine(nextId, item, options), nextId = nextId + 1)
    }

    fun changeQuantity(lineId: Long, delta: Int): Cart =
        copy(lines = lines.mapNotNull { if (it.id != lineId) it else it.copy(quantity = it.quantity + delta).takeIf { l -> l.quantity > 0 } })

    fun remove(lineId: Long) = copy(lines = lines.filterNot { it.id == lineId })

    fun replace(lineId: Long, options: List<MenuOption>) = copy(lines = lines.map { if (it.id == lineId) it.copy(options = options) else it })
}
