package net.orderweb.lite.feature.sale

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuOption
import net.orderweb.lite.data.menu.MenuRepository
import net.orderweb.lite.data.menu.OptionGroup
import net.orderweb.lite.data.menu.VatRate
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

private val oat = MenuOption(11, "Oat", 30)
private val large = MenuOption(12, "Large", 50)
private val regular = MenuOption(13, "Regular", 0)
private val latte = MenuItem(
    1, 1, "Latte", pricePence = 340,
    optionGroups = listOf(
        OptionGroup(1, "Size", required = true, options = listOf(regular, large)),
        OptionGroup(2, "Milk", options = listOf(oat)),
    ),
)
private val sandwich = MenuItem(2, 2, "Ham sandwich", pricePence = 500, vat = VatRate.Zero)

class CartTest {
    @Test fun `same item and options merge, different options make a new line`() {
        val cart = Cart(OrderType.Takeaway).add(latte, listOf(regular)).add(latte, listOf(regular)).add(latte, listOf(large, oat))
        assertEquals(2, cart.lines.size)
        assertEquals(2, cart.lines[0].quantity)
        assertEquals(420, cart.lines[1].unitPence)
        assertEquals("Large, Oat", cart.lines[1].optionsText)
        assertEquals(340 * 2 + 420L, cart.subtotalPence)
        assertTrue(cart.changeQuantity(cart.lines[1].id, -1).lines.size == 1)
    }

    @Test fun `discount and VAT`() {
        val cart = Cart(OrderType.EatIn).add(latte, listOf(large)).add(sandwich) // 390 standard + 500 zero
        assertEquals(65, cart.vatPence) // 390 * 20/120
        val half = cart.copy(discount = Discount.Percent(50))
        assertEquals(445, half.discountPence)
        assertEquals(445, half.totalPence)
        assertEquals(33, half.vatPence) // 195 * 20/120 = 32.5 -> 33
        assertEquals(890, cart.copy(discount = Discount.Amount(5000)).discountPence) // never more than the subtotal
    }

    @Test fun `quick cash offers exact then round notes`() {
        assertEquals(listOf(1310L, 1500L, 2000L, 5000L), quickCash(1310))
        assertEquals(listOf(2000L, 5000L), quickCash(2000))
    }

    @Test fun `picker starts required single choice on its first option`() {
        val p = OptionPicker.start(latte)
        assertEquals(setOf(13L), p.chosen[1])
        assertTrue(p.missing().isEmpty())
        assertEquals(340, p.unitPence)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SaleViewModelTest {
    private lateinit var db: AppDatabase
    private var drawerOpened = 0

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() { Dispatchers.resetMain(); db.close() }

    private fun waitUntil(check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!check()) { check(System.currentTimeMillis() < end) { "timed out" }; Thread.sleep(20) }
    }

    @Test fun `cash sale with discount is saved to order history with change`() {
        val orders = OrderRepository(db)
        val vm = SaleViewModel(
            OrderType.Takeaway, "Tom Hughes", MenuRepository(db), orders, HeldOrders(),
            object : SaleDevices {
                override suspend fun openDrawer(order: Order): String? { drawerOpened++; return null }
                override suspend fun printReceipt(order: Order): String? = null
                override suspend fun printTicket(order: Order): String? = null
            },
        )
        vm.tapItem(latte) // has options: opens the picker
        vm.toggleOption(latte.optionGroups[1], oat)
        vm.confirmPicker()
        vm.tapItem(sandwich)
        vm.openDiscount(); vm.editDiscount(SaleDialog.Discount(false, "1")); vm.applyDiscount()
        vm.openNote(); vm.editNote(SaleDialog.Note("No napkins", "Sam")); vm.saveNote()
        vm.pay(PaymentMethod.Cash)
        vm.setTendered("5")
        val local = vm.javaClass.getDeclaredField("local").apply { isAccessible = true }.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<*>
        vm.confirmPayment()
        assertEquals("cash short of the total is refused", "Enter at least £7.70", ((local.value as SaleState).dialog as SaleDialog.Payment).error)

        vm.setTendered("10")
        vm.confirmPayment()
        waitUntil { (local.value as SaleState).dialog is SaleDialog.Done }
        val done = (local.value as SaleState).dialog as SaleDialog.Done
        assertEquals(1001, done.order.number)
        assertEquals(230L, done.order.changePence)
        assertEquals(1, drawerOpened)
        assertTrue((local.value as SaleState).cart.isEmpty)

        val saved = runBlocking { orders.ordersBetween(0, Long.MAX_VALUE).first() }.single()
        assertEquals(870, saved.subtotalPence)
        assertEquals(100, saved.discountPence)
        assertEquals(770, saved.totalPence)
        assertEquals(1000L, saved.tenderedPence)
        assertEquals("No napkins", saved.note)
        assertEquals("Sam", saved.reference)
        assertEquals(listOf("Latte" to "Regular, Oat", "Ham sandwich" to ""), saved.lines.map { it.name to it.options })
    }

    @Test fun `held order comes back`() {
        val held = HeldOrders()
        val vm = SaleViewModel(OrderType.EatIn, "Tom", MenuRepository(db), OrderRepository(db), held, object : SaleDevices {
            override suspend fun openDrawer(order: Order): String? = null
            override suspend fun printReceipt(order: Order): String? = null
            override suspend fun printTicket(order: Order): String? = null
        })
        vm.tapItem(sandwich); vm.hold()
        assertEquals(1, held.orders.value.size)
        vm.resume(held.orders.value.single().id)
        assertTrue(held.orders.value.isEmpty())
    }

    private class Recorder(var failTicket: Boolean = false) : SaleDevices {
        val tickets = mutableListOf<Order>()
        val receipts = mutableListOf<Order>()
        override suspend fun openDrawer(order: Order): String? = null
        override suspend fun printReceipt(order: Order): String? { receipts += order; return null }
        override suspend fun printTicket(order: Order): String? { tickets += order; return if (failTicket) "Out of paper" else null }
    }

    @Suppress("UNCHECKED_CAST")
    private fun SaleViewModel.now() = (javaClass.getDeclaredField("local").apply { isAccessible = true }.get(this) as kotlinx.coroutines.flow.MutableStateFlow<SaleState>).value

    @Test fun `print before payment prints once, keeps the order if payment is cancelled`() {
        val devices = Recorder(failTicket = true)
        val vm = SaleViewModel(OrderType.Takeaway, "Tom", MenuRepository(db), OrderRepository(db), HeldOrders(), devices, { net.orderweb.lite.data.printer.SalePrintMode.BeforePayment })
        vm.tapItem(sandwich)
        vm.pay(PaymentMethod.Card)
        waitUntil { (vm.now().dialog as SaleDialog.Payment).ticket == TicketStatus.Failed }
        devices.failTicket = false
        vm.reprintTicket()
        waitUntil { (vm.now().dialog as SaleDialog.Payment).ticket == TicketStatus.Printed }
        vm.closeDialog() // payment cancelled
        assertEquals(1, vm.now().cart.itemCount)
        vm.pay(PaymentMethod.Card) // same order: no second ticket
        assertEquals(TicketStatus.Printed, (vm.now().dialog as SaleDialog.Payment).ticket)
        assertEquals(2, devices.tickets.size)
        vm.confirmPayment()
        waitUntil { vm.now().dialog is SaleDialog.Done }
        vm.finish(false)
        assertTrue(vm.now().finished)
        assertTrue(devices.receipts.isEmpty())
    }

    @Test fun `ask after payment prints a receipt only on yes`() {
        val devices = Recorder()
        val vm = SaleViewModel(OrderType.EatIn, "Tom", MenuRepository(db), OrderRepository(db), HeldOrders(), devices)
        vm.tapItem(sandwich)
        vm.pay(PaymentMethod.Card)
        assertEquals(TicketStatus.None, (vm.now().dialog as SaleDialog.Payment).ticket)
        vm.confirmPayment()
        waitUntil { vm.now().dialog is SaleDialog.Done }
        vm.finish(true)
        waitUntil { vm.now().finished }
        assertEquals(1, devices.receipts.size)
        assertTrue(devices.tickets.isEmpty())
        vm.consumeFinished()
        assertNull(vm.now().dialog)
    }
}
