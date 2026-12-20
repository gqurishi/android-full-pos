package net.orderweb.lite.feature.orders

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderLine
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.order.SampleOrders
import net.orderweb.lite.print.ReceiptFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OrdersTest {
    private val zone = ZoneId.of("Europe/London")
    private val today = LocalDate.of(2026, 12, 18)
    private fun at(day: LocalDate, h: Int) = day.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()

    private fun order(millis: Long, type: OrderType = OrderType.Takeaway, ref: String = "") = Order(
        number = 0, type = type, createdAtMillis = millis, staffName = "Tom Hughes", reference = ref, payment = PaymentMethod.Card,
        lines = listOf(OrderLine("Latte", 2, 340, "Large, Oat"), OrderLine("Croissant", 1, 260)),
    )

    @Test fun `orders get running numbers and are found by day`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = OrderRepository(db)
        assertEquals(1001, repo.save(order(at(today.minusDays(1), 10))))
        assertEquals(1002, repo.save(order(at(today, 9))))
        assertEquals(1003, repo.save(order(at(today, 11), OrderType.EatIn, "Table 4")))

        val (from, to) = Period.Today.range(today, zone)
        val todays = repo.ordersBetween(from, to).first()
        assertEquals(listOf(1003, 1002), todays.map { it.number })
        assertEquals(940L, todays.first().totalPence)
        assertEquals("Large, Oat", todays.first().lines.first().options)

        repo.markPrinted(todays.first().id)
        assertEquals(1, repo.ordersBetween(from, to).first().first().printCount)

        val (yFrom, yTo) = Period.Yesterday.range(today, zone)
        assertEquals(listOf(1001), repo.ordersBetween(yFrom, yTo).first().map { it.number })
        db.close()
    }

    @Test fun `search by number and filter by type`() {
        val list = listOf(order(1).copy(number = 1042), order(2, OrderType.EatIn, "Table 3").copy(number = 1043))
        assertEquals(listOf(1042), list.filtered(null, "#1042").map { it.number })
        assertEquals(listOf(1043), list.filtered(OrderType.EatIn, "").map { it.number })
        assertEquals(listOf(1043), list.filtered(null, "table 3").map { it.number })
    }

    @Test fun `receipt shows reprint, lines, total and VAT`() {
        val r = ReceiptFormatter.format(
            order(at(today, 9)).copy(number = 1042), BusinessProfile(name = "Urban Bistro", city = "London", postcode = "N1 7GU"),
            reprint = true, zone = zone,
        )
        val text = r.lines.joinToString("\n")
        assertTrue(r.lines.all { it.length <= 42 })
        assertTrue(text.contains("*** REPRINT ***"))
        assertTrue(text.contains("Order #1042"))
        assertTrue(text.contains("2 x Latte"))
        assertTrue(text.contains("£9.40"))
        assertTrue(text.contains("includes VAT at 20%") && text.contains("£1.57")) // 940 x 20/120 = 156.67, rounded
    }

    @Test fun `sample orders cover three days`() {
        val orders = SampleOrders.generate(today, zone)
        assertEquals(50, orders.size)
        assertTrue(orders.all { it.lines.isNotEmpty() })
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun `history shows till and online orders, filters and picks a day`() {
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.test.UnconfinedTestDispatcher())
        try {
            val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
            val repo = OrderRepository(db)
            val now = java.time.LocalDate.now(zone)
            kotlinx.coroutines.runBlocking { repo.save(order(now.atTime(9, 0).atZone(zone).toInstant().toEpochMilli())); repo.save(order(now.minusDays(3).atTime(9, 0).atZone(zone).toInstant().toEpochMilli())) }
            val onlineAt = now.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
            val web = net.orderweb.lite.data.db.OnlineOrderEntity(
                id = "w1", orderNumber = "W-1", json = net.orderweb.lite.cloud.sampleOrder("w1", "W-1", "paid").toString(), printState = "Printed",
                printAt = null, scheduledFor = null, paymentStatus = "paid", createdAt = onlineAt, receivedAt = onlineAt,
            )
            val vm = OrderHistoryViewModel(repo, net.orderweb.lite.data.business.BusinessRepository(ApplicationProvider.getApplicationContext(), db), kotlinx.coroutines.flow.flowOf(listOf(web)), zone)
            val printed = mutableListOf<String>()
            val actions = vm.actions(object : net.orderweb.lite.print.ReceiptPrinter {
                override suspend fun print(jobName: String, build: (width: Int) -> net.orderweb.lite.print.Receipt): String? { printed += build(42).lines.joinToString("\n"); return null }
            })
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
            val job = scope.launch { vm.state.collect { } }
            fun state(check: (OrderHistoryState) -> Boolean): OrderHistoryState {
                val end = System.currentTimeMillis() + 5_000
                while (!check(vm.state.value)) { check(System.currentTimeMillis() < end) { "timed out: ${vm.state.value}" }; Thread.sleep(20) }
                return vm.state.value
            }
            val today = state { it.items.size == 2 }
            assertEquals("newest first: the online order", "ow1", today.items.first().key)
            assertEquals("w1", today.selectedOnlineId)
            actions.reprintOnline(today.selectedOnline!!)
            state { !it.printing && it.message != null }
            assertTrue(printed.single().contains("*** REPRINT ***") && printed.single().contains("#W-1"))

            actions.setFilter(HistoryFilter.Online)
            state { it.items.size == 1 && it.orders.isEmpty() }
            actions.setFilter(HistoryFilter.All)
            actions.setDay(now.minusDays(3))
            val day = state { it.day != null && it.items.size == 1 }
            assertTrue(day.online.isEmpty())
            job.cancel()
            db.close()
        } finally {
            kotlinx.coroutines.Dispatchers.resetMain()
        }
    }
}
