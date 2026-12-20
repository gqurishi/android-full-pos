package net.orderweb.lite.feature.reports

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.orderweb.lite.cloud.ApiPaths
import net.orderweb.lite.cloud.FakeCloudStore
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.cloud.CloudSettings
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderLine
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.OrderStatus
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.report.BusinessDay
import net.orderweb.lite.data.report.CloudState
import net.orderweb.lite.data.report.MemoryReportSettings
import net.orderweb.lite.data.report.OnlineSale
import net.orderweb.lite.data.report.ReportRepository
import net.orderweb.lite.data.report.SalesReport
import net.orderweb.lite.feature.orders.OrderHistoryState
import net.orderweb.lite.feature.orders.OrderHistoryViewModel
import net.orderweb.lite.feature.orders.RefundHooks
import net.orderweb.lite.print.Receipt
import net.orderweb.lite.print.ReceiptPrinter
import org.json.JSONObject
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

val London: ZoneId = ZoneId.of("Europe/London")
val Day: LocalDate = LocalDate.of(2026, 12, 18)
fun at(day: LocalDate, h: Int, m: Int = 0) = day.atTime(h, m).atZone(London).toInstant().toEpochMilli()

fun sale(
    millis: Long, total: Long, pay: PaymentMethod, staff: String = "Tom", type: OrderType = OrderType.Takeaway,
    vat: Int = 20, status: OrderStatus = OrderStatus.Completed, statusAt: Long? = null, discount: Long = 0, number: Int = 0,
) = Order(
    number = number, type = type, status = status, createdAtMillis = millis, staffName = staff, payment = pay,
    lines = listOf(OrderLine(if (vat == 0) "Croissant" else "Latte", 1, total, vatPercent = vat)), discountPence = discount, statusAtMillis = statusAt,
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportsTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() { Dispatchers.resetMain(); db.close() }

    private fun waitUntil(what: String = "", check: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!check()) { check(System.currentTimeMillis() < end) { "timed out $what" }; Thread.sleep(20) }
    }

    @Test fun `report counts sales, refunds on their own day, leaves out voids and online`() {
        val bd = BusinessDay(4)
        val (from, to) = bd.range(Day, Day, London)
        val orders = listOf(
            sale(at(Day, 9, 10), 600, PaymentMethod.Cash, "Tom"),
            sale(at(Day, 9, 40), 1200, PaymentMethod.Card, "Aisha", OrderType.EatIn, discount = 200),
            sale(at(Day, 12, 5), 300, PaymentMethod.Card, "Tom", vat = 0),
            sale(at(Day.plusDays(1), 1, 30), 500, PaymentMethod.Cash, "Tom"), // 1:30am counts for the evening before
            sale(at(Day, 10, 0), 900, PaymentMethod.Card, status = OrderStatus.Void),
            // Sold the day before, refunded today: comes off today.
            sale(at(Day.minusDays(1), 15, 0), 400, PaymentMethod.Cash, status = OrderStatus.Refunded, statusAt = at(Day, 11, 0)),
        )
        val online = listOf(OnlineSale(at(Day, 18, 0), 2500, paidOnline = true, cancelled = false), OnlineSale(at(Day, 19, 0), 1000, false, true))
        val r = SalesReport.build(from, to, orders, online, zone = London, dayStartHour = 4)

        assertEquals(4, r.orderCount)
        assertEquals(600 + 1000 + 300 + 500L, r.grossPence)
        assertEquals(200L, r.discountPence)
        assertEquals(1 to 400L, r.refundCount to r.refundPence)
        assertEquals(2000L, r.netPence)
        assertEquals(1 to 900L, r.voidCount to r.voidPence)
        assertEquals("cash after its refund", 600 + 500 - 400L, r.cashPence)
        assertEquals(1300L, r.cardPence)
        assertEquals(r.netPence, r.cashPence + r.cardPence)
        // VAT: 20% on 600 + 1000 + 500 - 400 = 1700 -> 100 + 167 + 83 - 67; 0% on 300.
        assertEquals(listOf(20, 0), r.vat.map { it.rate })
        assertEquals(1700L, r.vat[0].grossPence)
        assertEquals(100L + 167 + 83 - 67, r.vat[0].vatPence)
        assertEquals(300L, r.vat[1].grossPence)
        assertEquals(0L, r.vat[1].vatPence)
        assertEquals("hours start at the day's start", 4, r.hours.first().hour)
        assertEquals(2, r.hours.first { it.hour == 9 }.orders)
        assertEquals(9, r.busiestHour!!.hour)
        assertEquals(listOf("Tom", "Aisha"), r.staff.map { it.label })
        assertEquals(listOf(1, 3, 1), r.types.map { it.count })
        assertEquals("online kept apart", 2500L, r.online.totalPence)
        assertEquals(1, r.online.cancelled)
        assertEquals(r, SalesReport.fromJson(JSONObject(r.toJson().toString())))
    }

    @Test fun `business day ends at the chosen hour`() {
        val bd = BusinessDay(4)
        assertEquals(Day, bd.dateOf(at(Day.plusDays(1), 3, 59), London))
        assertEquals(Day.plusDays(1), bd.dateOf(at(Day.plusDays(1), 4, 0), London))
        assertEquals(Day.plusDays(1), BusinessDay(0).dateOf(at(Day.plusDays(1), 0, 30), London))
    }

    @Test fun `closing a day numbers it, locks it and queues it for the cloud`() = runBlocking {
        val store = FakeCloudStore(CloudSettings(slug = "test-rest", deviceId = "till-1", sendReports = false))
        val repo = ReportRepository(db, store, clock = { at(Day, 22, 0) })
        val report = SalesReport(0, 1, orderCount = 2, grossPence = 1000, cashPence = 400, cardPence = 600)
        val z1 = repo.closeDay(Day, report, "Admin")!!
        assertEquals(1, z1.number)
        assertEquals(CloudState.NotSent, z1.cloud)
        assertNull("can't close twice", repo.closeDay(Day, report, "Admin"))
        assertTrue(db.cloudDao().allOutbox().isEmpty())

        store.update { it.copy(sendReports = true) }
        val z2 = repo.closeDay(Day.plusDays(1), report, "Admin")!!
        assertEquals(2, z2.number)
        assertEquals(CloudState.Waiting, z2.cloud)
        val queued = db.cloudDao().allOutbox().single()
        assertEquals(ApiPaths.DAILY_REPORT, queued.path)
        assertTrue(queued.idempotencyKey!!.isNotBlank())
        val body = JSONObject(queued.body)
        assertEquals("test-rest", body.getString("tenant"))
        assertEquals("2026-12-19", body.getString("reportDate"))
        assertEquals(2, body.getInt("zNumber"))

        store.update { it.copy(slug = "") }
        assertEquals("Set up Cloud sync first.", repo.send(1))
    }

    @Test fun `admin refunds and voids in order history`() {
        val orders = OrderRepository(db)
        val nums = runBlocking {
            listOf(sale(at(Day, 9), 500, PaymentMethod.Cash), sale(at(Day, 10), 700, PaymentMethod.Card)).map { orders.save(it) }
        }
        val cashRefunds = mutableListOf<Int>()
        val vm = OrderHistoryViewModel(
            orders, net.orderweb.lite.data.business.BusinessRepository(ApplicationProvider.getApplicationContext(), db), flowOf(emptyList()), London,
            staffName = "Admin", canRefund = true,
            hooks = object : RefundHooks {
                override suspend fun isDayClosed(millis: Long) = true
                override suspend fun cashRefund(order: Order) { cashRefunds += order.number }
            },
            clock = { at(Day, 12) },
        )
        val actions = vm.actions(object : ReceiptPrinter { override suspend fun print(jobName: String, build: (Int) -> Receipt): String? = null })
        val job = CoroutineScope(Dispatchers.Unconfined).launch { vm.state.collect { } }
        actions.setDay(Day)
        waitUntil("orders") { vm.state.value.orders.size == 2 }
        val cash = vm.state.value.orders.first { it.number == nums[0] }
        val card = vm.state.value.orders.first { it.number == nums[1] }

        actions.askStatus(cash, OrderStatus.Refunded)
        actions.confirmStatus()
        assertEquals("Add a reason", vm.state.value.statusChange!!.error)
        actions.editStatusReason("Cold coffee")
        actions.confirmStatus()
        waitUntil("refund") { vm.state.value.statusChange == null }
        val refunded = runBlocking { orders.ordersBetween(0, Long.MAX_VALUE).first() }.first { it.number == nums[0] }
        assertEquals(OrderStatus.Refunded, refunded.status)
        assertEquals("Admin", refunded.statusBy)
        assertEquals("Cold coffee", refunded.statusReason)
        assertEquals(at(Day, 12), refunded.statusAtMillis)
        assertEquals("cash refund opens the drawer", listOf(nums[0]), cashRefunds)

        actions.askStatus(card, OrderStatus.Void)
        actions.editStatusReason("Rang up twice")
        actions.confirmStatus()
        waitUntil("void refused") { vm.state.value.statusChange?.error != null }
        assertTrue(vm.state.value.statusChange!!.error!!.contains("closed"))
        job.cancel()
    }

    @Test fun `reports screen closes the day, prints the Z report and locks it`() {
        val orders = OrderRepository(db)
        runBlocking {
            orders.save(sale(at(Day, 9), 500, PaymentMethod.Cash))
            orders.save(sale(at(Day, 13), 800, PaymentMethod.Card, "Aisha"))
        }
        val repo = ReportRepository(db, FakeCloudStore(CloudSettings()), clock = { at(Day, 22) })
        val printed = mutableListOf<String>()
        val vm = ReportsViewModel(
            orders, repo, MemoryReportSettings(4), null, flowOf(emptyList()), { BusinessProfile(name = "Urban Bistro") },
            object : ReceiptPrinter { override suspend fun print(jobName: String, build: (Int) -> Receipt): String? { printed += build(42).lines.joinToString("\n"); return null } },
            "Admin", London, clock = { at(Day, 21) },
        )
        val job = CoroutineScope(Dispatchers.Unconfined).launch { vm.state.collect { } }
        waitUntil("report") { vm.state.value.report.orderCount == 2 }
        assertEquals(Day, vm.state.value.fromDate)
        assertTrue(vm.state.value.canClose)

        vm.setStaff("Aisha")
        waitUntil("staff filter") { vm.state.value.report.orderCount == 1 }
        assertTrue("close needs all staff", !vm.state.value.canClose)
        vm.setStaff(null)
        waitUntil { vm.state.value.report.orderCount == 2 }

        vm.printX()
        waitUntil("X") { printed.size == 1 }
        assertTrue(printed[0].contains("X REPORT") && printed[0].contains("£13.00"))

        vm.askClose(); assertTrue(vm.state.value.confirmClose)
        vm.confirmClose()
        waitUntil("Z") { printed.size == 2 && vm.state.value.locked }
        val z = printed[1]
        assertTrue(z, z.contains("Z REPORT #1") && z.contains("NET SALES") && z.contains("Cash (1)") && z.contains("20%"))
        assertTrue(printed.all { p -> p.lines().all { it.length <= 42 } })
        assertTrue(!vm.state.value.canClose)

        // A sale after closing doesn't change the locked figures.
        runBlocking { orders.save(sale(at(Day, 21, 30), 999, PaymentMethod.Cash)) }
        Thread.sleep(200)
        assertEquals(1300L, vm.state.value.report.grossPence)
        job.cancel()
    }
}
