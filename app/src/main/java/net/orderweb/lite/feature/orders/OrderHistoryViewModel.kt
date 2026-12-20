package net.orderweb.lite.feature.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import net.orderweb.lite.data.db.OnlineOrderEntity
import net.orderweb.lite.feature.online.OnlineOrderRow
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.print.TicketKind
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

/** Which orders to list: everything, one till order type, or online orders only. */
enum class HistoryFilter(val label: String) { All("All orders"), EatIn("Eat-in"), Takeaway("Takeaway"), Online("Online") }

/** One row in Order history: a till sale or an OrderWeb online order. */
sealed interface HistoryItem {
    val key: String
    val atMillis: Long
    data class Till(val order: Order) : HistoryItem { override val key get() = "t${order.id}"; override val atMillis get() = order.createdAtMillis }
    data class Online(val row: OnlineOrderRow, override val atMillis: Long) : HistoryItem { override val key get() = "o${row.id}" }
}

data class OrderHistoryState(
    val period: Period = Period.Today,
    /** A single day picked from the calendar; replaces [period] while set. */
    val day: LocalDate? = null,
    val type: OrderType? = null,
    val filter: HistoryFilter = HistoryFilter.All,
    val query: String = "",
    /** Till orders after every filter, newest first. */
    val orders: List<Order> = emptyList(),
    /** Online orders after every filter. */
    val online: List<HistoryItem.Online> = emptyList(),
    val selectedId: Long? = null,
    val selectedOnlineId: String? = null,
    val message: String? = null,
    val printing: Boolean = false,
    /** Admins can refund and void till orders. */
    val canRefund: Boolean = false,
    val statusChange: StatusChange? = null,
) {
    /** Everything shown, newest first. */
    val items: List<HistoryItem> get() = (orders.map { HistoryItem.Till(it) } + online).sortedByDescending { it.atMillis }
    val selectedOnline get() = online.firstOrNull { it.row.id == selectedOnlineId }?.row
    val selected get() = if (selectedOnlineId != null) null else orders.firstOrNull { it.id == selectedId }
    /** Takings, leaving out refunded, void and cancelled orders. */
    val totalPence: Long
        get() = orders.filter { it.status == net.orderweb.lite.data.order.OrderStatus.Completed }.sumOf { it.totalPence } +
            online.filterNot { it.row.cancelled }.sumOf { it.row.order.total.movePointRight(2).toLong() }
    val periodLabel get() = day?.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM yyyy", java.util.Locale.UK)) ?: period.label
}

/** The refund or void being confirmed. */
data class StatusChange(val order: Order, val status: net.orderweb.lite.data.order.OrderStatus, val reason: String = "", val busy: Boolean = false, val error: String? = null)

/** Online orders matching an order-number, customer name or phone search. */
fun List<HistoryItem.Online>.searched(query: String): List<HistoryItem.Online> {
    val q = query.trim().removePrefix("#")
    if (q.isEmpty()) return this
    return filter { it.row.order.orderNumber.contains(q, true) || it.row.order.customerName.contains(q, true) || (it.row.order.customerPhone ?: "").contains(q) }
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
    /** Show one calendar day. */
    fun setDay(day: LocalDate)
    fun setType(type: OrderType?)
    fun setFilter(filter: HistoryFilter)
    fun selectOnline(id: String)
    fun reprintOnline(row: OnlineOrderRow)
    fun search(query: String)
    fun select(order: Order)
    fun reprint(order: Order)
    fun dismissMessage()
    /** Starts a refund or void of a completed till order. */
    fun askStatus(order: Order, status: net.orderweb.lite.data.order.OrderStatus) {}
    fun editStatusReason(reason: String) {}
    fun confirmStatus() {}
    fun cancelStatus() {}
}

/** What refunds and voids need from the rest of the app. */
interface RefundHooks {
    /** True if the business day of [millis] has been closed with a Z report. */
    suspend fun isDayClosed(millis: Long): Boolean = false
    /** Opens the drawer to hand back cash. */
    suspend fun cashRefund(order: Order) {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderHistoryViewModel(
    private val orders: OrderRepository,
    private val business: BusinessRepository,
    private val onlineOrders: Flow<List<OnlineOrderEntity>> = flowOf(emptyList()),
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val staffName: String = "",
    canRefund: Boolean = false,
    private val hooks: RefundHooks = object : RefundHooks {},
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val ui = MutableStateFlow(OrderHistoryState(canRefund = canRefund))

    private fun OrderHistoryState.range(): Pair<Long, Long> =
        day?.let { d -> d.atStartOfDay(zone).toInstant().toEpochMilli() to d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }
            ?: period.range(LocalDate.now(zone), zone)

    val state: StateFlow<OrderHistoryState> = ui
        .map { it.range() }
        .distinctUntilChanged()
        .flatMapLatest { (from, to) -> orders.ordersBetween(from, to) }
        .let { tillFlow -> combine(ui, tillFlow, onlineOrders) { ui, list, online ->
            val (from, to) = ui.range()
            val till = when (ui.filter) {
                HistoryFilter.Online -> emptyList()
                HistoryFilter.EatIn -> list.filtered(OrderType.EatIn, ui.query)
                HistoryFilter.Takeaway -> list.filtered(OrderType.Takeaway, ui.query)
                HistoryFilter.All -> list.filtered(ui.type, ui.query)
            }
            val web = if (ui.filter == HistoryFilter.All || ui.filter == HistoryFilter.Online) {
                online.filter { it.createdAt in from until to }.mapNotNull { e -> OnlineOrderRow.of(e)?.let { HistoryItem.Online(it, e.createdAt) } }.searched(ui.query)
            } else emptyList()
            val shown = ui.copy(orders = till, online = web)
            val keep = shown.selectedOnlineId?.takeIf { id -> web.any { it.row.id == id } } != null ||
                shown.selectedId?.takeIf { id -> till.any { it.id == id } } != null
            if (keep) shown else when (val first = shown.items.firstOrNull()) {
                is HistoryItem.Till -> shown.copy(selectedId = first.order.id, selectedOnlineId = null)
                is HistoryItem.Online -> shown.copy(selectedId = null, selectedOnlineId = first.row.id)
                null -> shown.copy(selectedId = null, selectedOnlineId = null)
            }
        } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OrderHistoryState())

    fun actions(printer: ReceiptPrinter) = object : OrderHistoryActions {
        override fun setPeriod(period: Period) = ui.update { it.copy(period = period, day = null, selectedId = null, selectedOnlineId = null) }
        override fun setDay(day: LocalDate) = ui.update { it.copy(day = day, selectedId = null, selectedOnlineId = null) }
        override fun setType(type: OrderType?) = ui.update { it.copy(type = type) }
        override fun setFilter(filter: HistoryFilter) = ui.update { it.copy(filter = filter, selectedId = null, selectedOnlineId = null) }
        override fun selectOnline(id: String) = ui.update { it.copy(selectedOnlineId = id, selectedId = null) }
        override fun reprintOnline(row: OnlineOrderRow) {
            if (ui.value.printing) return
            ui.update { it.copy(printing = true) }
            viewModelScope.launch {
                val profile = business.profile.first()
                val kind = if (row.cancelled) TicketKind.Cancelled else TicketKind.Ticket
                val error = printer.print("Online order ${row.order.orderNumber}") { width ->
                    OnlineTicketFormatter.format(row.order, profile, kind, width, reprint = true)
                }
                ui.update { it.copy(printing = false, message = error ?: "Reprint of online order #${row.order.orderNumber} sent") }
            }
        }
        override fun search(query: String) = ui.update { it.copy(query = query) }
        override fun select(order: Order) = ui.update { it.copy(selectedId = order.id, selectedOnlineId = null) }
        override fun dismissMessage() = ui.update { it.copy(message = null) }
        override fun askStatus(order: Order, status: net.orderweb.lite.data.order.OrderStatus) {
            if (!ui.value.canRefund || order.status != net.orderweb.lite.data.order.OrderStatus.Completed) return
            ui.update { it.copy(statusChange = StatusChange(order, status)) }
        }
        override fun editStatusReason(reason: String) = ui.update { s -> s.copy(statusChange = s.statusChange?.copy(reason = reason.take(120), error = null)) }
        override fun cancelStatus() = ui.update { it.copy(statusChange = null) }
        override fun confirmStatus() {
            val c = ui.value.statusChange ?: return
            if (c.busy) return
            if (c.reason.isBlank()) { ui.update { it.copy(statusChange = c.copy(error = "Add a reason")) }; return }
            ui.update { it.copy(statusChange = c.copy(busy = true)) }
            viewModelScope.launch {
                val isVoid = c.status == net.orderweb.lite.data.order.OrderStatus.Void
                if (isVoid && hooks.isDayClosed(c.order.createdAtMillis)) {
                    ui.update { it.copy(statusChange = c.copy(busy = false, error = "That day is closed. Use Refund instead.")) }
                    return@launch
                }
                val done = orders.setStatus(c.order.id, c.status, staffName, c.reason, clock())
                if (done && !isVoid && c.order.payment == net.orderweb.lite.data.order.PaymentMethod.Cash) hooks.cashRefund(c.order)
                val msg = when {
                    !done -> "Order #${c.order.number} was already changed"
                    isVoid -> "Order #${c.order.number} voided"
                    else -> "Order #${c.order.number} refunded: give back ${net.orderweb.lite.data.menu.formatPence(c.order.totalPence)} by ${c.order.payment.label.lowercase()}"
                }
                ui.update { it.copy(statusChange = null, message = msg) }
            }
        }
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

    class Factory(
        private val orders: OrderRepository,
        private val business: BusinessRepository,
        private val onlineOrders: Flow<List<OnlineOrderEntity>>,
        private val staffName: String = "",
        private val canRefund: Boolean = false,
        private val hooks: RefundHooks = object : RefundHooks {},
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            OrderHistoryViewModel(orders, business, onlineOrders, ZoneId.systemDefault(), staffName, canRefund, hooks) as T
    }
}
