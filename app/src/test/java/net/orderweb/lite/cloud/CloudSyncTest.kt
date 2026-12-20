package net.orderweb.lite.cloud

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.cloud.CloudSettings
import net.orderweb.lite.data.cloud.CloudSettingsStore
import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.cloud.looksLikeApiKey
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.print.Receipt
import net.orderweb.lite.print.TicketKind
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList

class FakeCloudStore(initial: CloudSettings, private var key: String? = KEY) : CloudSettingsStore {
    private val state = MutableStateFlow(initial.copy(hasApiKey = key != null))
    override val settings: StateFlow<CloudSettings> = state
    override fun apiKey() = key
    override fun update(change: (CloudSettings) -> CloudSettings) { state.value = change(state.value) }
    override fun setApiKey(key: String?) { this.key = key; state.value = state.value.copy(hasApiKey = key != null) }

    companion object { val KEY = "pos_" + "ab12".repeat(16) }
}

fun sampleOrder(id: String = "ord_1", number: String = "1042", payment: String = "pending", advanceAt: String? = null) = JSONObject(
    """
    {"contract_version":2,"id":"$id","order_number":"$number","customer_name":"John Smith","customer_phone":"07123456789",
     "address":"1 High Street, London, N1 1AA","subtotal":"26.70","discount_amount":"0.00","delivery_fee":"2.50",
     "service_charge_amount":"0.00","card_tips":"1.50","total":"30.70","order_type":"delivery","payment_method":"cash",
     "payment_status":"$payment","special_instructions":"Ring the bell","is_advance":${advanceAt != null},
     "scheduled_for":${advanceAt?.let { "\"$it\"" } ?: "null"},"created_at":"2026-12-18T18:30:00.000Z",
     "items":[{"id":101,"display_name":"Medium Curry (Chicken)","quantity":2,"price":8.5,"specialInstructions":"No onion",
       "selectedAddons":[{"name":"Pilau Rice","price":0,"quantity":1,"group_name":"Rice"},{"name":"Keema Naan","price":4.85,"quantity":1}]}],
     "gift_card":null,"loyalty":null,"some_future_field":{"x":1}}
    """.trimIndent(),
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnlineOrderProcessorTest {
    private lateinit var db: AppDatabase
    private var now = 1_766_082_600_000L // 2026-12-18T18:30:00Z
    private val store = FakeCloudStore(CloudSettings(slug = "test-rest", deviceId = "android-till-1", enabled = true))
    private lateinit var processor: OnlineOrderProcessor
    private val dao get() = db.cloudDao()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        processor = OnlineOrderProcessor(db, store, { now })
    }

    @After fun tearDown() = db.close()

    @Test fun `parses money exactly and ignores unknown fields`() {
        val o = OnlineOrder.parse(sampleOrder())
        assertEquals(BigDecimal("26.70"), o.items.single().lineTotal) // (8.50 + 0 + 4.85) x 2
        assertEquals(BigDecimal("30.70"), o.total)
        assertTrue(o.needsPayment)
        assertTrue(looksLikeApiKey(FakeCloudStore.KEY))
        assertFalse(looksLikeApiKey("pos_123"))
    }

    @Test fun `new order is saved once, queued once and received is sent`() = runTest {
        assertEquals(ProcessResult.New, processor.onOrder(sampleOrder(), OrderSource.Live))
        assertEquals(ProcessResult.Updated, processor.onOrder(sampleOrder(), OrderSource.Pull)) // re-send
        assertEquals(1, dao.orderCount())
        assertEquals(1, dao.dueJobs(now).size)
        val outbox = dao.allOutbox()
        assertEquals(listOf(ApiPaths.RECEIVED), outbox.map { it.path })
        val body = JSONObject(outbox.single().body)
        assertEquals("test-rest", body.getString("tenant"))
        assertEquals("android-till-1", body.getString("device_id"))
    }

    @Test fun `printed order re-sent gets one fresh printed ack and no second print`() = runTest {
        processor.onOrder(sampleOrder(), OrderSource.Live)
        processor.printSucceeded(dao.dueJobs(now).single())
        assertEquals(PrintState.Printed.name, dao.order("ord_1")!!.printState)
        val acks = { runBlocking { dao.allOutbox().filter { it.path == ApiPaths.ACK } } }
        assertEquals(1, acks().size)
        assertTrue(acks().single().idempotencyKey!!.isNotBlank())
        processor.onOrder(sampleOrder(), OrderSource.Live) // ack still waiting: no duplicate
        assertEquals(1, acks().size)
        dao.deleteOutbox(acks().single().id) // ack delivered, but OrderWeb re-sent anyway
        processor.onOrder(sampleOrder(), OrderSource.Pull)
        assertEquals(1, acks().size)
        assertTrue(dao.dueJobs(now).isEmpty())
    }

    @Test fun `advance order prints three hours before its time`() = runTest {
        processor.onOrder(sampleOrder(advanceAt = "2026-12-19T19:00:00+00:00"), OrderSource.Live)
        val due = OnlineOrderProcessor.parseTime("2026-12-19T16:00:00Z")!!
        assertTrue(dao.dueJobs(now).isEmpty())
        assertEquals(due, dao.nextJobDue())
        processor.onUpdated(sampleOrder(advanceAt = "2026-12-19T20:00:00+00:00"), "schedule")
        assertEquals(due + 3_600_000, dao.nextJobDue())
    }

    @Test fun `cancel before printing drops the ticket, after printing prints a slip`() = runTest {
        processor.onOrder(sampleOrder(), OrderSource.Live)
        processor.onCancelled(JSONObject().put("id", "ord_1")) // void with empty data
        assertTrue(dao.dueJobs(now).isEmpty())
        assertEquals("John Smith", OnlineOrder.parse(JSONObject(dao.order("ord_1")!!.json)).customerName)

        processor.onOrder(sampleOrder("ord_2"), OrderSource.Live)
        processor.printSucceeded(dao.dueJobs(now).single())
        processor.onCancelled(sampleOrder("ord_2", payment = "refunded"))
        assertEquals(listOf(JobType.CANCEL), dao.dueJobs(now).map { it.type })
    }

    @Test fun `display-only till and missed orders do not print by themselves`() = runTest {
        processor.onOrder(sampleOrder("missed"), OrderSource.Missed)
        assertEquals(PrintState.Review.name, dao.order("missed")!!.printState)
        store.update { it.copy(printingTill = false) }
        processor.onOrder(sampleOrder("other"), OrderSource.Live)
        assertEquals(PrintState.DisplayOnly.name, dao.order("other")!!.printState)
        assertTrue(dao.dueJobs(now).isEmpty())
        processor.printNow("missed")
        assertEquals(1, dao.dueJobs(now).size)
    }

    @Test fun `pulls reporting zero tips do not wipe real tips`() = runTest {
        processor.onOrder(sampleOrder(), OrderSource.Live)
        processor.onOrder(sampleOrder().put("card_tips", "0.00"), OrderSource.Pull)
        assertEquals(BigDecimal("1.50"), OnlineOrder.parse(JSONObject(dao.order("ord_1")!!.json)).cardTips)
    }

    @Test fun `ticket shows NOT PAID, add-ons and notes`() {
        val r = OnlineTicketFormatter.format(OnlineOrder.parse(sampleOrder()), BusinessProfile(name = "Urban Bistro"), TicketKind.Ticket, 48)
        val text = r.lines.joinToString("\n")
        assertTrue(text, text.contains("*** NOT PAID ***"))
        assertTrue(text.contains("2 x Medium Curry (Chicken)") && text.contains("£26.70"))
        assertTrue(text.contains("+ Keema Naan") && text.contains("** No onion") && text.contains("Ring the bell"))
        assertTrue(text.contains("£30.70"))
        assertTrue(r.lines.all { it.length <= 48 })
    }
}

/** End-to-end against a fake OrderWeb server: WebSocket, pulls, acks and the bad-key stop. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncServerTest {
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val printed = CopyOnWriteArrayList<Receipt>()
    private val fast = SyncTiming(
        pingEvery = 200, pongTimeout = 2_000, reconnect = listOf(100), pullEvery = 60_000, heartbeatEvery = 60_000,
        outboxWaits = listOf(100), printRetry = listOf(100), idleCheck = 200,
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
        db.close()
    }

    private fun engine(store: FakeCloudStore) = CloudSync(
        db, store, OrderWebApi(),
        printer = object : TicketPrinter {
            override suspend fun width() = 48
            override suspend fun print(receipt: Receipt): String? { printed += receipt; return null }
        },
        tickets = TicketBuilder { id, type, width ->
            val e = db.cloudDao().order(id) ?: return@TicketBuilder null
            OnlineTicketFormatter.format(OnlineOrder.parse(JSONObject(e.json)), BusinessProfile(), if (type == JobType.CANCEL) TicketKind.Cancelled else TicketKind.Ticket, width)
        },
        scope = scope, appVersion = "test", timing = fast,
    )

    private fun store() = FakeCloudStore(CloudSettings(baseUrl = server.url("/").toString(), slug = "test-rest", deviceId = "android-till-1", enabled = true))

    private suspend fun waitFor(what: String, check: suspend () -> Boolean) {
        runCatching { withTimeout(10_000) { while (!check()) delay(50) } }.onFailure { throw AssertionError("Timed out waiting for $what. Requests: ${requests.map { it.target }}") }
    }

    @Test fun `live order is saved, printed and acked once`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.url.encodedPath
                return when {
                    path == "/ws/pos/test-rest" -> MockResponse.Builder().webSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.send("""{"type":"connected","tenant":"test-rest"}""")
                            webSocket.send("""{"type":"reservation_updated","data":{}}""") // unknown to us: ignored
                            val event = JSONObject().put("type", "new_order").put("data", sampleOrder())
                            webSocket.send(event.toString())
                            webSocket.send(event.toString()) // duplicate
                        }
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (JSONObject(text).optString("type") == "ping") webSocket.send("""{"type":"pong"}""")
                        }
                    }).build()
                    path == "/api/pos/pull-orders" ->
                        json("""{"success":true,"tenant":{"name":"Test Restaurant"},"orders":[],"timestamp":"2026-12-18T18:30:00.000Z"}""")
                    else -> json("""{"success":true}""")
                }
            }
        }
        val store = store()
        val sync = engine(store)
        sync.restart()

        waitFor("printed ack") { requests.any { it.url.encodedPath == "/api/pos/orders/ack" } }
        waitFor("outbox empty") { db.cloudDao().outboxCount() == 0 }
        waitFor("a ping") { requests.size > 0 && sync.status.value.connection == Connection.Online }
        delay(600) // a few ping/pong rounds; connection must stay up

        assertEquals(Connection.Online, sync.status.value.connection)
        assertEquals(1, printed.size)
        val ticket = printed.single().lines.joinToString("\n")
        assertTrue(ticket.contains("#1042") && ticket.contains("NOT PAID"))
        assertEquals(PrintState.Printed.name, db.cloudDao().order("ord_1")!!.printState)

        val ack = requests.first { it.url.encodedPath == "/api/pos/orders/ack" }
        assertEquals("printed", JSONObject(ack.body!!.utf8()).getString("status"))
        assertTrue(ack.headers["Idempotency-Key"]!!.isNotBlank())
        assertEquals(1, requests.count { it.url.encodedPath == "/api/pos/orders/received" })
        // The key only ever travels in the header.
        assertTrue(requests.all { it.headers["X-API-Key"] == FakeCloudStore.KEY && it.headers["X-Device-Id"] == "android-till-1" })
        assertFalse(requests.any { it.target.contains(FakeCloudStore.KEY) })
        // First install: lastSync saved from the pull's timestamp.
        assertEquals("2026-12-18T18:30:00.000Z", store.settings.value.lastSync)
        assertEquals("Test Restaurant", sync.status.value.tenantName)
    }

    @Test fun `rejected key stops and says so`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse { requests += request; return MockResponse.Builder().code(401).body("""{"error":"Invalid key"}""").build() }
        }
        val sync = engine(store())
        sync.restart()
        waitFor("key invalid") { sync.status.value.connection == Connection.KeyInvalid }
        val count = requests.size
        delay(800)
        assertEquals("no retries after a 401", count, requests.size)
    }

    @Test fun `unsent acks survive server errors and go later`() = runBlocking {
        var fail = true
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return when (request.url.encodedPath) {
                    "/api/pos/orders/received" -> if (fail) MockResponse.Builder().code(503).build() else json("""{"success":true}""")
                    "/api/pos/pull-orders" -> json("""{"success":true,"orders":[${sampleOrder()}],"timestamp":"2026-12-18T18:31:00.000Z"}""")
                    else -> MockResponse.Builder().code(404).build()
                }
            }
        }
        val store = store().also { it.update { s -> s.copy(lastSync = "2026-12-18T18:00:00.000Z") } }
        val sync = engine(store)
        sync.restart()
        waitFor("503s") { requests.count { it.url.encodedPath == "/api/pos/orders/received" } >= 2 }
        assertEquals(1, db.cloudDao().allOutbox().count { it.path == ApiPaths.RECEIVED })
        val bodies = requests.filter { it.url.encodedPath == "/api/pos/orders/received" }.map { it.body!!.utf8() }.toSet()
        assertEquals("retries send exactly the same body", 1, bodies.size)
        fail = false
        waitFor("received delivered") { db.cloudDao().allOutbox().none { it.path == ApiPaths.RECEIVED } }
        // Catch-up after a previous sync also asked for missed and cancelled orders.
        val pulls = requests.filter { it.url.encodedPath == "/api/pos/pull-orders" }.map { it.url }
        assertTrue(pulls.any { it.queryParameter("include_all") == "true" && it.queryParameter("since") == "2026-12-18T17:50:00Z" })
        assertTrue(pulls.any { it.queryParameter("status") == "refunded" })
    }

    @Test fun `z report refused for the key fails alone, then goes when accepted`() = runBlocking {
        var accept = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return when (request.url.encodedPath) {
                    "/ws/pos/test-rest" -> MockResponse.Builder().webSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send("""{"type":"connected"}""") }
                        override fun onMessage(webSocket: WebSocket, text: String) { webSocket.send("""{"type":"pong"}""") }
                    }).build()
                    "/api/pos/reports/daily" -> if (accept) json("""{"success":true}""") else MockResponse.Builder().code(401).body("""{"error":"Restaurant key required"}""").build()
                    "/api/pos/pull-orders" -> json("""{"success":true,"orders":[],"timestamp":"2026-12-18T18:31:00.000Z"}""")
                    else -> json("""{"success":true}""")
                }
            }
        }
        val store = store().also { it.update { s -> s.copy(sendReports = true) } }
        val sync = engine(store)
        val reports = net.orderweb.lite.data.report.ReportRepository(db, store, wakeOutbox = { sync.wakeOutbox() })
        sync.restart()
        waitFor("online") { sync.status.value.connection == Connection.Online }
        val day = java.time.LocalDate.of(2026, 12, 18)
        reports.closeDay(day, net.orderweb.lite.data.report.SalesReport(0, 1, orderCount = 3, grossPence = 1250, cashPence = 500, cardPence = 750), "Admin")
        waitFor("report refused") { reports.zFor(day)?.cloud == net.orderweb.lite.data.report.CloudState.Failed }
        assertTrue(reports.zFor(day)!!.cloudError!!.contains("restaurant key"))
        delay(300)
        assertEquals("online orders keep running", Connection.Online, sync.status.value.connection)
        val body = JSONObject(requests.first { it.url.encodedPath == "/api/pos/reports/daily" }.body!!.utf8())
        assertEquals("2026-12-18", body.getString("reportDate"))
        assertEquals(12.5, body.getDouble("totalSales"), 0.001)
        assertEquals(5.0, body.getDouble("cashSales"), 0.001)
        assertEquals(3, body.getInt("totalOrders"))

        accept = true
        assertEquals(null, reports.send(1))
        waitFor("report sent") { reports.zFor(day)?.cloud == net.orderweb.lite.data.report.CloudState.Sent }
    }

    private fun json(body: String) = MockResponse.Builder().code(200).setHeader("Content-Type", "application/json").body(body).build()
}
