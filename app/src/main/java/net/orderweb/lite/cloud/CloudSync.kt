package net.orderweb.lite.cloud

import net.orderweb.lite.data.report.CloudState
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import net.orderweb.lite.data.cloud.CloudSettingsStore
import net.orderweb.lite.data.cloud.optStringOrNull
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.print.Receipt
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.time.Instant

enum class Connection(val label: String) {
    Off("Sync is off"),
    NotSetUp("Not set up"),
    Connecting("Connecting…"),
    Online("Connected"),
    Offline("Offline, retrying"),
    KeyInvalid("POS key not valid"),
}

data class SyncStatus(
    val connection: Connection = Connection.Off,
    val tenantName: String? = null,
    /** Last message or successful pull, epoch millis. */
    val lastContactAt: Long? = null,
    val lastError: String? = null,
    val lastPrintAt: Long? = null,
    val printerOk: Boolean? = null,
)

/** Waits used by the sync engine; tests shrink them. */
data class SyncTiming(
    val pingEvery: Long = 30_000,
    val pongTimeout: Long = 10_000,
    val reconnect: List<Long> = listOf(1_000, 2_000, 5_000, 10_000, 30_000),
    val pullEvery: Long = 60_000,
    val heartbeatEvery: Long = 60_000,
    val outboxWaits: List<Long> = listOf(5_000, 15_000, 30_000, 60_000, 120_000, 300_000),
    val printRetry: List<Long> = listOf(15_000, 30_000, 60_000, 120_000, 300_000),
    /** Longest the print and outbox loops sleep before checking again. */
    val idleCheck: Long = 30_000,
)

/** The printer online tickets go to. */
interface TicketPrinter {
    /** Characters across, or null when no receipt printer is set up. */
    suspend fun width(): Int?
    /** Returns null on success, or the printer's error. */
    suspend fun print(receipt: Receipt): String?
}

/** Builds the receipt for a print job, or null if the order is gone. */
fun interface TicketBuilder {
    suspend fun build(orderId: String, type: String, width: Int): Receipt?
}

/**
 * Keeps this till in step with OrderWeb (integration guide v2):
 * WebSocket with ping/pong and reconnect, catch-up pulls on connect and every minute, heartbeat,
 * the ack retry queue, and printing of queued tickets.
 */
class CloudSync(
    private val db: AppDatabase,
    private val settings: CloudSettingsStore,
    private val api: OrderWebApi,
    private val printer: TicketPrinter,
    private val tickets: TicketBuilder,
    private val scope: CoroutineScope,
    private val appVersion: String,
    private val timing: SyncTiming = SyncTiming(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val printWake = Channel<Unit>(Channel.CONFLATED)
    private val outboxWake = Channel<Unit>(Channel.CONFLATED)
    private val catchUpWake = Channel<Unit>(Channel.CONFLATED)
    private val catchUpLock = Mutex()

    val processor = OnlineOrderProcessor(db, settings, clock) {
        printWake.trySend(Unit); outboxWake.trySend(Unit)
    }

    private var printJob: Job? = null
    private var networkJob: Job? = null
    private val restartLock = Mutex()

    /** Starts or restarts sync to match the saved settings. Safe to call any time. */
    fun restart() {
        scope.launch {
            restartLock.withLock {
                networkJob?.cancelAndJoin(); networkJob = null
                if (printJob == null) printJob = scope.launch { printLoop() }
                val s = settings.settings.value
                when {
                    !s.enabled -> _status.update { it.copy(connection = Connection.Off, lastError = null) }
                    !s.isConfigured -> _status.update { it.copy(connection = Connection.NotSetUp, lastError = null) }
                    else -> networkJob = scope.launch { runNetwork() }
                }
            }
        }
    }

    fun stop() {
        scope.launch { restartLock.withLock { networkJob?.cancelAndJoin(); networkJob = null } }
        _status.update { it.copy(connection = Connection.Off) }
    }

    /** Runs the catch-up now (the Sync now button), and retries any waiting acks. */
    fun syncNow() {
        catchUpWake.trySend(Unit)
        scope.launch { db.cloudDao().retryOutboxNow(); outboxWake.trySend(Unit); printWake.trySend(Unit) }
    }

    private fun credentials(): Credentials? {
        val s = settings.settings.value
        val key = settings.apiKey() ?: return null
        return Credentials(s.baseUrl, s.slug, s.deviceId, key)
    }

    private suspend fun runNetwork() = coroutineScope {
        val creds = credentials() ?: run { _status.update { it.copy(connection = Connection.NotSetUp) }; return@coroutineScope }
        val stopOnBadKey: () -> Unit = {
            _status.update { it.copy(connection = Connection.KeyInvalid, lastError = "OrderWeb rejected the key or device ID. Enter a valid key.") }
            networkJob?.cancel()
        }
        launch { outboxLoop(creds, stopOnBadKey) }
        launch { heartbeatLoop(creds, stopOnBadKey) }
        launch { pullLoop(creds, stopOnBadKey) }
        socketLoop(creds, stopOnBadKey)
    }

    // ---- WebSocket ----

    private sealed interface SocketEvent {
        data object Open : SocketEvent
        data class Message(val text: String) : SocketEvent
        data class Closed(val code: Int, val reason: String) : SocketEvent
        data class Failed(val httpCode: Int?, val message: String?) : SocketEvent
    }

    private suspend fun socketLoop(creds: Credentials, stopOnBadKey: () -> Unit) {
        var attempt = 0
        while (scope.isActive) {
            _status.update { it.copy(connection = Connection.Connecting) }
            val (wasOpen, end) = connectOnce(creds)
            val badKey = (end is SocketEvent.Failed && end.httpCode == 401) || (end is SocketEvent.Closed && end.code == 4001)
            if (badKey) { stopOnBadKey(); return }
            if (wasOpen) attempt = 0
            val why = when (end) {
                is SocketEvent.Failed -> when (end.httpCode) {
                    400, 404 -> "Website address or restaurant code is wrong (HTTP ${end.httpCode})"
                    null -> "Can't reach OrderWeb: ${end.message ?: "no connection"}"
                    else -> "OrderWeb refused the connection (HTTP ${end.httpCode})"
                }
                is SocketEvent.Closed -> "Connection closed (${end.code})"
                else -> null
            }
            _status.update { it.copy(connection = Connection.Offline, lastError = why) }
            delay(timing.reconnect[attempt.coerceAtMost(timing.reconnect.lastIndex)])
            attempt++
        }
    }

    /** Connects, handles messages until the socket ends, and returns whether it opened and how it ended. */
    private suspend fun connectOnce(creds: Credentials): Pair<Boolean, SocketEvent> = coroutineScope {
        val events = Channel<SocketEvent>(Channel.UNLIMITED)
        val socket = api.openSocket(creds, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { events.trySend(SocketEvent.Open) }
            override fun onMessage(webSocket: WebSocket, text: String) { events.trySend(SocketEvent.Message(text)) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                events.trySend(SocketEvent.Closed(code, reason))
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { events.trySend(SocketEvent.Closed(code, reason)) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                events.trySend(SocketEvent.Failed(response?.code, t.message))
            }
        }) ?: return@coroutineScope false to SocketEvent.Failed(400, "Website address is not valid")

        var opened = false
        var lastPong = clock()
        var pinger: Job? = null
        try {
            for (event in events) {
                when (event) {
                    SocketEvent.Open -> {
                        opened = true
                        lastPong = clock()
                        _status.update { it.copy(connection = Connection.Online, lastError = null, lastContactAt = clock()) }
                        catchUpWake.trySend(Unit) // section 6: catch up after every (re)connect
                        pinger = launch {
                            while (isActive) {
                                delay(timing.pingEvery)
                                val sentAt = clock()
                                socket.send("""{"type":"ping"}""")
                                delay(timing.pongTimeout)
                                if (lastPong < sentAt) { socket.cancel(); break } // no pong: reconnect
                            }
                        }
                    }
                    is SocketEvent.Message -> {
                        _status.update { it.copy(lastContactAt = clock()) }
                        val type = runCatching { JSONObject(event.text).optString("type") }.getOrNull()
                        if (type == "pong") lastPong = clock() else handleEvent(event.text)
                    }
                    is SocketEvent.Closed, is SocketEvent.Failed -> return@coroutineScope opened to event
                }
            }
            opened to SocketEvent.Closed(1006, "")
        } finally {
            pinger?.cancel()
            socket.cancel()
        }
    }

    /** Handles one WebSocket event. Unknown types are ignored, as the guide asks. */
    internal suspend fun handleEvent(text: String) {
        val event = runCatching { JSONObject(text) }.getOrNull() ?: return
        val data = event.optJSONObject("data")
        val result = when (event.optString("type")) {
            "new_order" -> data?.let { processor.onOrder(it, OrderSource.Live) }
            "order_updated" -> data?.let {
                processor.onUpdated(it, it.optStringOrNull("update_reason") ?: event.optStringOrNull("update_reason"))
            }
            "order_cancelled" -> data?.let { processor.onCancelled(it) }
            "print_status_updated" -> event.optStringOrNull("orderId")?.let {
                processor.onPrintStatus(it, event.optStringOrNull("status"), event.optStringOrNull("deviceId")); null
            }
            "order_payment_updated" -> event.optStringOrNull("orderId")?.let { processor.onPaymentUpdated(it); null }
            // Marketplace orders (Uber Eats, Deliveroo, Just Eat) are not handled yet: ignored, never printed.
            else -> null
        }
        if (result == ProcessResult.Unknown) catchUpWake.trySend(Unit) // update for an order we don't have
    }

    // ---- Pulls ----

    private suspend fun pullLoop(creds: Credentials, stopOnBadKey: () -> Unit) {
        catchUpWake.trySend(Unit) // also on start, before the socket opens
        while (scope.isActive) {
            withTimeoutOrNull(timing.pullEvery) { catchUpWake.receive() }
            val result = catchUp(creds, full = true)
            if (result is ApiResult.Failed && result.keyRejected) { stopOnBadKey(); return }
        }
    }

    /**
     * Section 6 catch-up. Step 1 (waiting orders) always; steps 2–3 (missed and cancelled orders since
     * the last sync) when a last sync exists. lastSync moves only when every step worked.
     */
    internal suspend fun catchUp(creds: Credentials, full: Boolean): ApiResult<Unit> = catchUpLock.withLock {
        val lastSync = settings.settings.value.lastSync
        val step1 = api.pullOrders(creds, limit = 200)
        if (step1 is ApiResult.Failed) return@withLock step1.also { noteError(it) }
        step1 as ApiResult.Ok
        val firstInstall = lastSync == null
        val waitingIds = step1.value.orders.mapNotNull { it.optStringOrNull("id") }.toSet()
        step1.value.orders.forEach { processor.onOrder(it, if (firstInstall) OrderSource.FirstInstall else OrderSource.Pull) }

        if (!firstInstall && full) {
            val since = runCatching { Instant.parse(lastSync).minusSeconds(600).toString() }.getOrNull()
            if (since != null) {
                val step2 = api.pullOrders(creds, limit = 1000, since = since, includeAll = true)
                if (step2 is ApiResult.Failed) return@withLock step2.also { noteError(it) }
                (step2 as ApiResult.Ok).value.orders.forEach { o ->
                    val id = o.optStringOrNull("id") ?: return@forEach
                    // Not held and not waiting: OrderWeb may have marked it failed. Staff check before printing.
                    if (id !in waitingIds && !processor.isKnown(id)) processor.onOrder(o, OrderSource.Missed)
                }
                for (status in listOf("cancelled", "refunded")) {
                    val step3 = api.pullOrders(creds, limit = 1000, status = status, since = since, includeAll = true)
                    if (step3 is ApiResult.Failed) return@withLock step3.also { noteError(it) }
                    (step3 as ApiResult.Ok).value.orders.forEach { processor.onCancelled(it) }
                }
            }
        }
        step1.value.timestamp?.let { ts -> settings.update { it.copy(lastSync = ts) } }
        _status.update { it.copy(lastContactAt = clock(), tenantName = step1.value.tenantName ?: it.tenantName) }
        ApiResult.Ok(Unit)
    }

    private fun noteError(f: ApiResult.Failed) {
        if (!f.keyRejected) _status.update { it.copy(lastError = "Pull failed: ${f.message}") }
    }

    // ---- Heartbeat ----

    private suspend fun heartbeatLoop(creds: Credentials, stopOnBadKey: () -> Unit) {
        while (scope.isActive) {
            val dao = db.cloudDao()
            val orders = dao.pendingPrintCount()
            val s = _status.value
            val body = JSONObject()
                .put("tenant", creds.slug)
                .put("device_id", creds.deviceId)
                .put("status", "online")
                .put("pending_acks_count", dao.outboxCount())
                .put("pending_orders_count", orders)
                .put("printer_status", JSONObject().put("receipt", when (s.printerOk) { true -> "ok"; false -> "error"; null -> "unknown" }))
                .put("app_version", appVersion)
            s.lastPrintAt?.let { body.put("last_print_at", Instant.ofEpochMilli(it).toString()) }
            // The response's update/clientUpdate fields are for the Windows POS: ignored.
            val r = api.post(creds, ApiPaths.HEARTBEAT, body.toString())
            if (r is ApiResult.Failed && r.keyRejected) { stopOnBadKey(); return }
            delay(timing.heartbeatEvery)
        }
    }

    // ---- Outbox (acks) ----

    private suspend fun outboxLoop(creds: Credentials, stopOnBadKey: () -> Unit) {
        val dao = db.cloudDao()
        while (scope.isActive) {
            for (item in dao.dueOutbox(clock())) {
                val isReport = item.path == ApiPaths.DAILY_REPORT
                when (val r = api.post(creds, item.path, item.body, item.idempotencyKey)) {
                    is ApiResult.Ok -> { dao.deleteOutbox(item.id); if (isReport) reportState(item, CloudState.Sent, null) }
                    is ApiResult.Failed -> when {
                        // The daily report needs the restaurant key. A device key being refused here must not stop online orders.
                        isReport && (r.keyRejected || !r.retryable) -> {
                            dao.deleteOutbox(item.id)
                            reportState(item, CloudState.Failed, if (r.keyRejected) "OrderWeb refused the key. Reports need the restaurant key." else "HTTP ${r.code}: ${r.message}".take(200))
                        }
                        r.keyRejected -> { stopOnBadKey(); return }
                        r.retryable -> {
                            val wait = r.retryAfterSeconds?.times(1000) ?: timing.outboxWaits[item.attempts.coerceAtMost(timing.outboxWaits.lastIndex)]
                            dao.updateOutbox(item.copy(attempts = item.attempts + 1, nextTryAt = clock() + wait, lastError = "${r.code} ${r.message}".take(200)))
                            if (isReport) reportState(item, CloudState.Waiting, "${r.code} ${r.message}".take(200))
                            if (r.code == 0) break // offline: the rest would fail too
                        }
                        else -> {
                            // 400, 404, 409: retrying the same request cannot help. Logged without the key.
                            Log.w(TAG, "Dropped ${item.path} for order ${item.orderId}: HTTP ${r.code} ${r.message}")
                            dao.deleteOutbox(item.id)
                        }
                    }
                }
            }
            val next = dao.nextOutboxDue()
            val sleep = if (next == null) timing.idleCheck else (next - clock()).coerceIn(0, timing.idleCheck)
            if (sleep > 0) withTimeoutOrNull(sleep) { outboxWake.receive() }
        }
    }

    private suspend fun reportState(item: net.orderweb.lite.data.db.OutboxEntity, state: CloudState, error: String?) {
        val number = item.orderId?.removePrefix(net.orderweb.lite.data.report.ReportRepository.Z_PREFIX)?.toIntOrNull() ?: return
        db.reportDao().setCloud(number, state.name, error)
    }

    /** Wakes the outbox so a newly queued request goes now. */
    fun wakeOutbox() { outboxWake.trySend(Unit) }

    // ---- Printing ----

    private suspend fun printLoop() {
        val dao = db.cloudDao()
        while (scope.isActive) {
            for (job in dao.dueJobs(clock())) {
                val order = dao.order(job.orderId)
                if (order == null || (job.type != JobType.CANCEL && order.cancelled)) {
                    dao.cancelJob(job.orderId, job.type); continue
                }
                val error = runCatching {
                    val width = printer.width() ?: return@runCatching "No receipt printer set up"
                    val receipt = tickets.build(job.orderId, job.type, width) ?: return@runCatching "Order details missing"
                    printer.print(receipt)
                }.getOrElse { it.message ?: "Printer error" }
                if (error == null) {
                    processor.printSucceeded(job)
                    _status.update { it.copy(lastPrintAt = clock(), printerOk = true) }
                } else {
                    processor.printFailed(job, error, timing.printRetry[job.attempts.coerceAtMost(timing.printRetry.lastIndex)])
                    _status.update { it.copy(printerOk = false) }
                }
            }
            val next = dao.nextJobDue()
            val sleep = if (next == null) timing.idleCheck else (next - clock()).coerceIn(0, timing.idleCheck)
            if (sleep > 0) withTimeoutOrNull(sleep) { printWake.receive() }
        }
    }

    companion object {
        private const val TAG = "CloudSync"
    }
}
