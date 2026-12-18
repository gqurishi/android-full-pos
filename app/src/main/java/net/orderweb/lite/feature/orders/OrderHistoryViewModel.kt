package net.orderweb.lite.feature.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.business.BusinessRepository
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.print.ReceiptFormatter
import net.orderweb.lite.print.ReceiptPrinter
import java.time.LocalDate
import java.time.ZoneId

enum class Period(val label: String) { Today("Today"), Yesterday("Yesterday"), Week("Last 7 days"), All("All") }

data class OrderHistoryState(
    val period: Period = Period.Today,
    val type: OrderType? = null,
    val query: String = "",
    /** Orders after every filter, newest first. */
    val orders: List<Order> = emptyList(),
    val selectedId: Long? = null,
    val message: String? = null,
    val printing: Boolean = false,
) {
    val selected get() = orders.firstOrNull { it.id == selectedId }
    /** Takings, leaving out refunded and void orders. */
    val totalPence get() = orders.filter { it.status == net.orderweb.lite.data.order.OrderStatus.Completed }.sumOf { it.totalPence }
}

/** Keeps orders matching the type and order-number search. */
fun List<Order>.filtered(type: OrderType?, query: String): List<Order> {
    val q = query.trim().removePrefix("#")
    return filter { (type == null || it.type == type) && (q.isEmpty() || it.number.toString().contains(q) || it.reference.contains(q, ignoreCase = true)) }
}

/** [from, to) in epoch millis for a period. */
fun Period.range(today: LocalDate, zone: ZoneId): Pair<Long, Long> {
    fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    val tomorrow = start(today.plusDays(1))
    return when (this) {
        Period.Today -> start(today) to tomorrow
        Period.Yesterday -> start(today.minusDays(1)) to start(today)
        Period.Week -> start(today.minusDays(6)) to tomorrow
        Period.All -> 0L to Long.MAX_VALUE
    }
}

interface OrderHistoryActions {
    fun setPeriod(period: Period)
    fun setType(type: OrderType?)
    fun search(query: String)
    fun select(order: Order)
    fun reprint(order: Order)
    fun dismissMessage()
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderHistoryViewModel(
    private val orders: OrderRepository,
    private val business: BusinessRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val ui = MutableStateFlow(OrderHistoryState())

    val state: StateFlow<OrderHistoryState> = ui
        .map { it.period }
        .flatMapLatest { period -> period.range(LocalDate.now(zone), zone).let { (from, to) -> orders.ordersBetween(from, to) } }
        .let { combine(ui, it) { ui, list ->
            val shown = list.filtered(ui.type, ui.query)
            ui.copy(orders = shown, selectedId = ui.selectedId?.takeIf { id -> shown.any { it.id == id } } ?: shown.firstOrNull()?.id)
        } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OrderHistoryState())

    fun actions(printer: ReceiptPrinter) = object : OrderHistoryActions {
        override fun setPeriod(period: Period) = ui.update { it.copy(period = period, selectedId = null) }
        override fun setType(type: OrderType?) = ui.update { it.copy(type = type) }
        override fun search(query: String) = ui.update { it.copy(query = query) }
        override fun select(order: Order) = ui.update { it.copy(selectedId = order.id) }
        override fun dismissMessage() = ui.update { it.copy(message = null) }
        override fun reprint(order: Order) {
            if (ui.value.printing) return
            ui.update { it.copy(printing = true) }
            viewModelScope.launch {
                val profile = business.profile.first()
                val error = printer.print("Order ${order.number}") { width ->
                    ReceiptFormatter.format(order, profile, reprint = true, zone = zone, width = width)
                }
                if (error == null) orders.markPrinted(order.id)
                ui.update { it.copy(printing = false, message = error ?: "Reprint of order #${order.number} sent") }
            }
        }
    }

    class Factory(private val orders: OrderRepository, private val business: BusinessRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = OrderHistoryViewModel(orders, business) as T
    }
}
