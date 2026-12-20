package net.orderweb.lite.feature.drawer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.drawer.CashDrawer
import net.orderweb.lite.data.drawer.DrawerEvent
import net.orderweb.lite.data.drawer.DrawerReason
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderStatus
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.printer.PrinterConfig
import java.time.LocalDate
import java.time.ZoneId

data class DrawerResult(val ok: Boolean, val text: String)

data class CashDrawerState(
    val printer: PrinterConfig? = null,
    val printerChecked: Boolean = false,
    val events: List<DrawerEvent> = emptyList(),
    val cashSalesPence: Long = 0,
    val cashSalesCount: Int = 0,
    val reason: DrawerReason = DrawerReason.NoSale,
    val note: String = "",
    val busy: Boolean = false,
    val result: DrawerResult? = null,
) {
    val opensToday get() = events.count { it.ok }
    val manualOpensToday get() = events.count { it.ok && it.reason != DrawerReason.CashSale && it.reason != DrawerReason.Refund }
}

interface CashDrawerActions {
    fun selectReason(reason: DrawerReason)
    fun editNote(note: String)
    fun open()
}

class CashDrawerViewModel(
    private val drawer: CashDrawer,
    orders: OrderRepository,
    private val staffName: String,
    zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel(), CashDrawerActions {
    private val ui = MutableStateFlow(CashDrawerState())
    private val today = LocalDate.now(zone)
    private val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val to = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    val state: StateFlow<CashDrawerState> = combine(ui, drawer.eventsBetween(from, to), orders.ordersBetween(from, to)) { s, events, sales ->
        val cash = sales.filter { it.payment == PaymentMethod.Cash && it.status == OrderStatus.Completed }
        s.copy(events = events, cashSalesPence = cash.sumOf { it.totalPence }, cashSalesCount = cash.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CashDrawerState())

    init {
        viewModelScope.launch { val p = drawer.printer(); ui.update { it.copy(printer = p, printerChecked = true) } }
    }

    override fun selectReason(reason: DrawerReason) = ui.update { it.copy(reason = reason, result = null) }
    override fun editNote(note: String) = ui.update { it.copy(note = note.take(80), result = null) }

    override fun open() {
        val s = ui.value
        if (s.busy) return
        ui.update { it.copy(busy = true, result = null) }
        viewModelScope.launch {
            val error = drawer.open(staffName, s.reason, s.note)
            ui.update {
                it.copy(
                    busy = false, note = if (error == null) "" else it.note,
                    result = if (error == null) DrawerResult(true, "Drawer opened (${s.reason.label.lowercase()})") else DrawerResult(false, error),
                )
            }
        }
    }

    class Factory(private val drawer: CashDrawer, private val orders: OrderRepository, private val staffName: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CashDrawerViewModel(drawer, orders, staffName) as T
    }
}
