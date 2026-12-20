package net.orderweb.lite.feature.sale

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuOption
import net.orderweb.lite.data.menu.MenuRepository
import net.orderweb.lite.data.menu.OptionGroup
import net.orderweb.lite.data.menu.parsePence
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.printer.SalePrintMode

/** Choosing options for an item before it goes in the basket (or changing a line already there). */
data class OptionPicker(val item: MenuItem, val chosen: Map<Long, Set<Long>>, val lineId: Long? = null) {
    fun missing(): List<OptionGroup> = item.optionGroups.filter { it.required && chosen[it.id].isNullOrEmpty() }
    fun options(): List<MenuOption> = item.optionGroups.flatMap { g -> g.options.filter { it.id in (chosen[g.id] ?: emptySet()) } }
    val unitPence get() = item.pricePence + options().sumOf { it.priceDeltaPence }

    companion object {
        /** Required one-choice groups start on their first option, so a plain latte is one tap. */
        fun start(item: MenuItem) = OptionPicker(item, item.optionGroups.filter { it.required && !it.multiSelect && it.options.isNotEmpty() }
            .associate { it.id to setOf(it.options.first().id) })
    }
}

/** An order put aside to finish later. */
data class HeldOrder(val id: Long, val cart: Cart, val heldAtMillis: Long, val staffName: String)

/** Held orders for this till, shared by every sale screen while the app runs. */
class HeldOrders {
    private val _orders = MutableStateFlow<List<HeldOrder>>(emptyList())
    val orders: StateFlow<List<HeldOrder>> = _orders.asStateFlow()
    private var nextId = 1L

    fun hold(cart: Cart, staffName: String, now: Long) = _orders.update { it + HeldOrder(nextId++, cart, now, staffName) }
    fun take(id: Long): HeldOrder? = _orders.value.firstOrNull { it.id == id }?.also { h -> _orders.update { list -> list - h } }
}

sealed interface SaleDialog {
    data class Discount(val percentMode: Boolean = true, val input: String = "") : SaleDialog
    data class Note(val text: String, val reference: String) : SaleDialog
    data object Held : SaleDialog
    data object ClearConfirm : SaleDialog
    /** Taking money. [tendered] is what the customer handed over, as typed. */
    data class Payment(
        val method: PaymentMethod,
        val tendered: String = "",
        val busy: Boolean = false,
        val error: String? = null,
        /** Print-before-payment: the order ticket is printing, has printed, or failed with [ticketError]. */
        val ticket: TicketStatus = TicketStatus.None,
        val ticketError: String? = null,
    ) : SaleDialog
    /** Paid and saved. [mode] decides whether staff are asked about a receipt. */
    data class Done(val order: Order, val mode: SalePrintMode, val printing: Boolean = false, val message: String? = null) : SaleDialog
}

enum class TicketStatus { None, Printing, Printed, Failed }

data class SaleState(
    val orderNumber: Int? = null,
    val categories: List<Category> = emptyList(),
    val items: List<MenuItem> = emptyList(),
    val categoryId: Long? = null,
    val query: String = "",
    val grid: Boolean = true,
    val cart: Cart,
    val picker: OptionPicker? = null,
    val dialog: SaleDialog? = null,
    val held: List<HeldOrder> = emptyList(),
    /** The sale is finished: the screen goes back to the dashboard. */
    val finished: Boolean = false,
) {
    val visibleItems: List<MenuItem>
        get() {
            val visibleCats = categories.map { it.id }.toSet()
            return items.filter { it.available && it.categoryId in visibleCats }
                .filter { categoryId == null || it.categoryId == categoryId }
                .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                .let { list -> if (categoryId == null) list.sortedWith(compareBy({ c -> categories.indexOfFirst { it.id == c.categoryId } }, { it.position })) else list }
        }
}

interface SaleActions {
    fun selectCategory(id: Long?)
    fun search(query: String)
    fun setGrid(grid: Boolean)
    fun tapItem(item: MenuItem)
    fun toggleOption(group: OptionGroup, option: MenuOption)
    fun confirmPicker()
    fun closePicker()
    fun editLine(lineId: Long)
    fun changeQuantity(lineId: Long, delta: Int)
    fun removeLine(lineId: Long)
    fun askClear()
    fun clear()
    fun hold()
    fun showHeld()
    fun resume(heldId: Long)
    fun openDiscount()
    fun editDiscount(dialog: SaleDialog.Discount)
    fun applyDiscount()
    fun removeDiscount()
    fun openNote()
    fun editNote(dialog: SaleDialog.Note)
    fun saveNote()
    fun pay(method: PaymentMethod)
    fun setTendered(input: String)
    fun confirmPayment()
    /** Print-before-payment: try the order ticket again. */
    fun reprintTicket()
    /** After payment: [print] a receipt (or not), then back to the dashboard. */
    fun finish(print: Boolean)
    /** Called once the screen has left for the dashboard. */
    fun consumeFinished()
    fun closeDialog()
}

/** Till hardware used when a sale is paid. Fakes in tests. */
interface SaleDevices {
    /** Opens (and logs) the cash drawer for a paid cash [order], if a drawer is set up; returns an error message or null. */
    suspend fun openDrawer(order: Order): String?
    suspend fun printReceipt(order: Order): String?
    /** The order before payment, marked NOT PAID YET. */
    suspend fun printTicket(order: Order): String?
}

class SaleViewModel(
    type: OrderType,
    private val staffName: String,
    menu: MenuRepository,
    private val orders: OrderRepository,
    private val heldOrders: HeldOrders,
    private val devices: SaleDevices,
    private val printMode: () -> SalePrintMode = { SalePrintMode.AskAfterPayment },
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(), SaleActions {
    private val local = MutableStateFlow(SaleState(cart = Cart(type)))

    val state: StateFlow<SaleState> = combine(local, menu.categories, menu.items, heldOrders.orders) { l, cats, items, held ->
        l.copy(categories = cats.filter { it.visible }, items = items, held = held)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init { refreshNumber() }

    private fun refreshNumber() { viewModelScope.launch { val n = orders.nextNumber(); local.update { it.copy(orderNumber = n) } } }

    private fun cart(change: (Cart) -> Cart) = local.update { it.copy(cart = change(it.cart)) }

    override fun selectCategory(id: Long?) = local.update { it.copy(categoryId = id) }
    override fun search(query: String) = local.update { it.copy(query = query) }
    override fun setGrid(grid: Boolean) = local.update { it.copy(grid = grid) }

    override fun tapItem(item: MenuItem) {
        if (!item.available) return
        if (item.optionGroups.any { it.options.isNotEmpty() }) local.update { it.copy(picker = OptionPicker.start(item)) }
        else cart { it.add(item) }
    }

    override fun toggleOption(group: OptionGroup, option: MenuOption) = local.update { s ->
        val p = s.picker ?: return@update s
        val current = p.chosen[group.id] ?: emptySet()
        val next = when {
            group.multiSelect -> if (option.id in current) current - option.id else current + option.id
            option.id in current && !group.required -> emptySet()
            else -> setOf(option.id)
        }
        s.copy(picker = p.copy(chosen = p.chosen + (group.id to next)))
    }

    override fun confirmPicker() = local.update { s ->
        val p = s.picker ?: return@update s
        if (p.missing().isNotEmpty()) return@update s
        val cart = if (p.lineId != null) s.cart.replace(p.lineId, p.options()) else s.cart.add(p.item, p.options())
        s.copy(cart = cart, picker = null)
    }

    override fun closePicker() = local.update { it.copy(picker = null) }

    override fun editLine(lineId: Long) = local.update { s ->
        val line = s.cart.lines.firstOrNull { it.id == lineId } ?: return@update s
        if (line.item.optionGroups.isEmpty()) return@update s
        val chosen = line.item.optionGroups.associate { g -> g.id to g.options.filter { it in line.options }.map { it.id }.toSet() }
        s.copy(picker = OptionPicker(line.item, chosen, lineId))
    }

    override fun changeQuantity(lineId: Long, delta: Int) = cart { it.changeQuantity(lineId, delta) }
    override fun removeLine(lineId: Long) = cart { it.remove(lineId) }
    override fun askClear() { if (!local.value.cart.isEmpty) local.update { it.copy(dialog = SaleDialog.ClearConfirm) } }
    override fun clear() = local.update { it.copy(cart = Cart(it.cart.type), dialog = null) }

    override fun hold() {
        val s = local.value
        if (s.cart.isEmpty) return
        heldOrders.hold(s.cart, staffName, clock())
        local.update { it.copy(cart = Cart(it.cart.type), dialog = null) }
    }

    override fun showHeld() = local.update { it.copy(dialog = SaleDialog.Held) }

    override fun resume(heldId: Long) {
        val current = local.value.cart
        val held = heldOrders.take(heldId) ?: return
        // Don't lose what's on screen: it swaps places with the held order.
        if (!current.isEmpty) heldOrders.hold(current, staffName, clock())
        local.update { it.copy(cart = held.cart, dialog = null) }
    }

    override fun openDiscount() {
        val d = local.value.cart.discount
        local.update {
            it.copy(dialog = when (d) {
                is Discount.Percent -> SaleDialog.Discount(true, d.percent.toString())
                is Discount.Amount -> SaleDialog.Discount(false, net.orderweb.lite.data.menu.penceToInput(d.pence))
                null -> SaleDialog.Discount()
            })
        }
    }

    override fun editDiscount(dialog: SaleDialog.Discount) = local.update { it.copy(dialog = dialog) }

    override fun applyDiscount() = local.update { s ->
        val d = s.dialog as? SaleDialog.Discount ?: return@update s
        val discount = if (d.percentMode) d.input.trim().toIntOrNull()?.takeIf { it in 1..100 }?.let { Discount.Percent(it) }
        else parsePence(d.input)?.takeIf { it > 0 }?.let { Discount.Amount(it) }
        if (discount == null) s else s.copy(cart = s.cart.copy(discount = discount), dialog = null)
    }

    override fun removeDiscount() = local.update { it.copy(cart = it.cart.copy(discount = null), dialog = null) }

    override fun openNote() = local.update { it.copy(dialog = SaleDialog.Note(it.cart.note, it.cart.reference)) }
    override fun editNote(dialog: SaleDialog.Note) = local.update { it.copy(dialog = dialog) }
    override fun saveNote() = local.update { s ->
        val d = s.dialog as? SaleDialog.Note ?: return@update s
        s.copy(cart = s.cart.copy(note = d.text.trim(), reference = d.reference.trim()), dialog = null)
    }

    override fun pay(method: PaymentMethod) {
        val cart = local.value.cart
        if (cart.isEmpty) return
        val printFirst = printMode() == SalePrintMode.BeforePayment
        val ticket = when { !printFirst -> TicketStatus.None; cart.ticketUpToDate -> TicketStatus.Printed; else -> TicketStatus.Printing }
        local.update { it.copy(dialog = SaleDialog.Payment(method, ticket = ticket)) }
        if (ticket == TicketStatus.Printing) printTicketNow()
    }

    override fun reprintTicket() {
        val d = local.value.dialog as? SaleDialog.Payment ?: return
        if (d.ticket == TicketStatus.Printing) return
        local.update { it.copy(dialog = d.copy(ticket = TicketStatus.Printing, ticketError = null)) }
        printTicketNow()
    }

    /** Prints the order as it stands. A failed print never blocks payment: staff can retry or carry on. */
    private fun printTicketNow() {
        val s = local.value
        val cart = s.cart
        val ticket = Order(
            number = s.orderNumber ?: 0, type = cart.type, createdAtMillis = clock(), staffName = staffName, reference = cart.reference,
            payment = PaymentMethod.Cash, lines = cart.lines.map { it.toOrderLine() }, discountPence = cart.discountPence, note = cart.note,
        )
        viewModelScope.launch {
            val error = devices.printTicket(ticket)
            local.update { st ->
                val d = st.dialog as? SaleDialog.Payment
                val newCart = if (error == null) st.cart.copy(printedLines = cart.lines) else st.cart
                st.copy(
                    cart = newCart,
                    dialog = d?.copy(ticket = if (error == null) TicketStatus.Printed else TicketStatus.Failed, ticketError = error) ?: st.dialog,
                )
            }
        }
    }

    override fun setTendered(input: String) = local.update { s ->
        val d = s.dialog as? SaleDialog.Payment ?: return@update s
        s.copy(dialog = d.copy(tendered = input, error = null))
    }

    override fun confirmPayment() {
        val s = local.value
        val d = s.dialog as? SaleDialog.Payment ?: return
        if (d.busy) return
        val total = s.cart.totalPence
        val tendered = if (d.method == PaymentMethod.Cash) {
            val t = if (d.tendered.isBlank()) total else parsePence(d.tendered)
            if (t == null || t < total) { local.update { it.copy(dialog = d.copy(error = "Enter at least ${net.orderweb.lite.data.menu.formatPence(total)}")) }; return }
            t
        } else null
        local.update { it.copy(dialog = d.copy(busy = true)) }
        viewModelScope.launch {
            val cart = s.cart
            val order = Order(
                number = 0, type = cart.type, createdAtMillis = clock(), staffName = staffName, reference = cart.reference,
                payment = d.method, lines = cart.lines.map { it.toOrderLine() }, discountPence = cart.discountPence,
                note = cart.note, tenderedPence = tendered,
            )
            val number = orders.save(order)
            val saved = order.copy(number = number)
            val drawerError = if (d.method == PaymentMethod.Cash) devices.openDrawer(saved) else null
            local.update {
                it.copy(cart = Cart(cart.type), dialog = SaleDialog.Done(saved, printMode(), message = drawerError?.let { e -> "Cash drawer: $e" }))
            }
            refreshNumber()
        }
    }

    override fun finish(print: Boolean) {
        val d = local.value.dialog as? SaleDialog.Done ?: return
        if (d.printing) return
        if (!print) { local.update { it.copy(finished = true) }; return }
        local.update { it.copy(dialog = d.copy(printing = true, message = null)) }
        viewModelScope.launch {
            val error = devices.printReceipt(d.order)
            local.update {
                // On a printer problem stay here so staff can try again or skip.
                if (error == null) it.copy(finished = true) else it.copy(dialog = d.copy(printing = false, message = "Receipt didn't print: $error"))
            }
        }
    }

    override fun consumeFinished() = local.update { it.copy(finished = false, dialog = null, cart = Cart(it.cart.type)) }

    override fun closeDialog() = local.update { s ->
        // A finished sale can't be "cancelled" back into the basket.
        when (val d = s.dialog) {
            is SaleDialog.Payment -> if (d.busy) s else s.copy(dialog = null) // the order stays, unpaid
            is SaleDialog.Done -> s // finish with Yes/No or Done
            else -> s.copy(dialog = null)
        }
    }

    class Factory(
        private val type: OrderType,
        private val staffName: String,
        private val menu: MenuRepository,
        private val orders: OrderRepository,
        private val held: HeldOrders,
        private val devices: SaleDevices,
        private val printMode: () -> SalePrintMode,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SaleViewModel(type, staffName, menu, orders, held, devices, printMode) as T
    }
}
