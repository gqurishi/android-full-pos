package net.orderweb.lite.cloud

import androidx.room.withTransaction
import net.orderweb.lite.data.cloud.CloudSettingsStore
import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.cloud.optStringOrNull
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.OnlineOrderEntity
import net.orderweb.lite.data.db.OutboxEntity
import net.orderweb.lite.data.db.PrintJobEntity
import org.json.JSONObject
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

/** Where an online order is in printing, on this till. */
enum class PrintState {
    /** Ticket queued (advance orders: waiting for the 3-hour point). */
    Queued,
    Printed,
    /** Last try failed; it is retried automatically. */
    Failed,
    /** Missed while offline, or found on first set-up: staff decide whether to print. */
    Review,
    /** Staff chose not to print it from Review. */
    Skipped,
    /** This till is not the printing till, so it only shows orders. */
    DisplayOnly,
    /** Another till printed it. */
    PrintedElsewhere;

    companion object {
        fun of(s: String) = entries.firstOrNull { it.name == s } ?: Queued
    }
}

/** How an order reached the till. */
enum class OrderSource { Live, Pull, Missed, FirstInstall }

enum class ProcessResult { New, Updated, Ignored, Unknown, Invalid }

object JobType {
    const val TICKET = "ticket"
    const val CHANGED = "changed"
    const val CANCEL = "cancel"
}

object ApiPaths {
    const val RECEIVED = "api/pos/orders/received"
    const val ACK = "api/pos/orders/ack"
    const val HEARTBEAT = "api/pos/heartbeat"
    /** Restaurant key only. Field names agreed with OrderWeb before going live. */
    const val DAILY_REPORT = "api/pos/reports/daily"
}

/**
 * Applies OrderWeb order events to the local database (guide sections 8, 10 and 11).
 * Every change happens in one transaction together with the print jobs and acks it causes,
 * so a crash can never leave an order printed without its ack queued.
 */
class OnlineOrderProcessor(
    private val db: AppDatabase,
    private val settings: CloudSettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Called after a transaction adds print jobs or acks, so the senders wake up. */
    private val onWork: () -> Unit = {},
) {
    private val dao get() = db.cloudDao()
    private val printingTill get() = settings.settings.value.printingTill

    suspend fun onOrder(json: JSONObject, source: OrderSource): ProcessResult {
        val id = json.optStringOrNull("id") ?: return ProcessResult.Invalid
        val order = runCatching { OnlineOrder.parse(json) }.getOrElse { return ProcessResult.Invalid }
        val now = clock()
        val result = db.withTransaction {
            val existing = dao.order(id)
            if (existing == null) {
                val printAt = printTime(order, now)
                val state = when {
                    !printingTill -> PrintState.DisplayOnly
                    source == OrderSource.Missed || source == OrderSource.FirstInstall -> PrintState.Review
                    else -> PrintState.Queued
                }
                dao.insertOrder(
                    OnlineOrderEntity(
                        id = id, orderNumber = order.orderNumber, json = json.toString(), printState = state.name,
                        printAt = printAt, scheduledFor = order.scheduledFor?.let(::parseTime), paymentStatus = order.paymentStatus,
                        cancelled = order.paymentStatus == "cancelled" || order.paymentStatus == "refunded",
                        createdAt = parseTime(order.createdAt) ?: now, receivedAt = now,
                        // Orders found on first set-up are old news: don't ring for them.
                        seen = source == OrderSource.FirstInstall,
                    ),
                )
                if (state == PrintState.Queued) dao.insertJob(PrintJobEntity(orderId = id, type = JobType.TICKET, dueAt = printAt))
                enqueue(ApiPaths.RECEIVED, JSONObject().put("order_id", id).put("received_at", iso(now)), idempotent = false, orderId = id)
                ProcessResult.New
            } else if (existing.cancelled) {
                ProcessResult.Ignored
            } else {
                val state = PrintState.of(existing.printState)
                if (state == PrintState.Printed && printingTill) {
                    // OrderWeb is still re-sending, so our printed ack hasn't landed. Send it again (once at a time).
                    if (dao.allOutbox().none { it.orderId == id && it.path == ApiPaths.ACK && it.body.contains("\"printed\"") }) {
                        enqueuePrinted(id, now)
                    }
                }
                val merged = mergeKeepingTips(JSONObject(existing.json), json)
                val updated = existing.copy(json = merged.toString(), paymentStatus = order.paymentStatus.ifBlank { existing.paymentStatus })
                if (updated != existing) dao.updateOrder(updated)
                ProcessResult.Updated
            }
        }
        onWork()
        return result
    }

    /** `order_updated`: [reason] is OrderWeb's update_reason. */
    suspend fun onUpdated(json: JSONObject, reason: String?): ProcessResult {
        val id = json.optStringOrNull("id") ?: return ProcessResult.Invalid
        val order = runCatching { OnlineOrder.parse(json) }.getOrElse { return ProcessResult.Invalid }
        val now = clock()
        val result = db.withTransaction {
            val existing = dao.order(id) ?: return@withTransaction ProcessResult.Unknown
            var updated = existing.copy(
                json = mergeKeepingTips(JSONObject(existing.json), json).toString(),
                orderNumber = order.orderNumber,
                paymentStatus = order.paymentStatus.ifBlank { existing.paymentStatus },
            )
            when (reason) {
                "items" -> if (PrintState.of(existing.printState) == PrintState.Printed && printingTill && !existing.cancelled) {
                    val job = dao.job(id, JobType.CHANGED)
                    if (job == null) dao.insertJob(PrintJobEntity(orderId = id, type = JobType.CHANGED, dueAt = now))
                    else dao.updateJob(job.copy(state = "pending", attempts = 0, dueAt = now, lastError = null))
                }
                "schedule" -> {
                    val printAt = printTime(order, now)
                    updated = updated.copy(printAt = printAt, scheduledFor = order.scheduledFor?.let(::parseTime))
                    dao.job(id, JobType.TICKET)?.takeIf { it.state != "done" }?.let { dao.updateJob(it.copy(dueAt = printAt)) }
                }
            }
            dao.updateOrder(updated)
            ProcessResult.Updated
        }
        onWork()
        return result
    }

    /** `order_cancelled` (cancel, refund or void). A void can have empty data: keep the local details then. */
    suspend fun onCancelled(json: JSONObject): ProcessResult {
        val id = json.optStringOrNull("id") ?: return ProcessResult.Invalid
        val now = clock()
        val result = db.withTransaction {
            val existing = dao.order(id) ?: return@withTransaction ProcessResult.Unknown
            if (existing.cancelled) return@withTransaction ProcessResult.Ignored
            dao.cancelJob(id, JobType.TICKET)
            dao.cancelJob(id, JobType.CHANGED)
            val hasItems = (json.optJSONArray("items")?.length() ?: 0) > 0
            val status = json.optStringOrNull("payment_status")
            dao.updateOrder(
                existing.copy(
                    cancelled = true,
                    json = if (hasItems) mergeKeepingTips(JSONObject(existing.json), json).toString() else existing.json,
                    paymentStatus = status ?: existing.paymentStatus,
                ),
            )
            if (PrintState.of(existing.printState) == PrintState.Printed && printingTill) {
                dao.insertJob(PrintJobEntity(orderId = id, type = JobType.CANCEL, dueAt = now))
            }
            ProcessResult.Updated
        }
        onWork()
        return result
    }

    /** `print_status_updated`: another till printed it, so this one doesn't need to. */
    suspend fun onPrintStatus(orderId: String, status: String?, deviceId: String?) {
        if (status != "printed" || deviceId == settings.settings.value.deviceId) return
        db.withTransaction {
            val existing = dao.order(orderId) ?: return@withTransaction
            val state = PrintState.of(existing.printState)
            if (state == PrintState.Printed) return@withTransaction
            dao.cancelJob(orderId, JobType.TICKET)
            dao.updateOrder(existing.copy(printState = PrintState.PrintedElsewhere.name))
        }
    }

    /** `order_payment_updated`: a till settled it. */
    suspend fun onPaymentUpdated(orderId: String) {
        db.withTransaction {
            val existing = dao.order(orderId) ?: return@withTransaction
            dao.updateOrder(existing.copy(paymentStatus = "paid", completed = true))
        }
    }

    /** For pulled orders already held: refresh the data, never print. */
    suspend fun isKnown(id: String) = dao.order(id) != null

    // ---- Staff actions ----

    /** Print (or reprint) now. From Review or Skipped this is the first print and gets acked. */
    suspend fun printNow(orderId: String) {
        val now = clock()
        db.withTransaction {
            val existing = dao.order(orderId) ?: return@withTransaction
            val job = dao.job(orderId, JobType.TICKET)
            if (job == null) dao.insertJob(PrintJobEntity(orderId = orderId, type = JobType.TICKET, dueAt = now))
            else dao.updateJob(job.copy(state = "pending", attempts = 0, dueAt = now, lastError = null))
            val state = PrintState.of(existing.printState)
            if (state == PrintState.Review || state == PrintState.Skipped || state == PrintState.Failed) {
                dao.updateOrder(existing.copy(printState = PrintState.Queued.name, printAt = now))
            }
        }
        onWork()
    }

    suspend fun skip(orderId: String) = db.withTransaction {
        val existing = dao.order(orderId) ?: return@withTransaction
        dao.updateOrder(existing.copy(printState = PrintState.Skipped.name, seen = true))
    }

    /** Finished and paid at the till. [paymentMethod]: cash, card or gift_card. */
    suspend fun complete(orderId: String, paymentMethod: String) {
        val now = clock()
        db.withTransaction {
            val existing = dao.order(orderId) ?: return@withTransaction
            if (existing.cancelled || existing.completed) return@withTransaction
            dao.updateOrder(existing.copy(completed = true, paymentStatus = "paid", seen = true))
            enqueue(
                ApiPaths.ACK,
                JSONObject().put("order_id", orderId).put("status", "completed").put("payment_method", paymentMethod).put("paid_at", iso(now)),
                idempotent = true, orderId = orderId,
            )
        }
        onWork()
    }

    suspend fun markAllSeen() = dao.markAllSeen()

    // ---- Called by the print loop ----

    suspend fun printSucceeded(job: PrintJobEntity) {
        val now = clock()
        db.withTransaction {
            dao.updateJob(job.copy(state = "done", attempts = job.attempts + 1, lastError = null))
            if (job.type != JobType.TICKET) return@withTransaction
            val order = dao.order(job.orderId) ?: return@withTransaction
            val firstPrint = PrintState.of(order.printState) != PrintState.Printed
            dao.updateOrder(order.copy(printState = PrintState.Printed.name, lastError = null))
            if (firstPrint && printingTill) enqueuePrinted(job.orderId, now)
        }
        onWork()
    }

    suspend fun printFailed(job: PrintJobEntity, reason: String, retryIn: Long) {
        val now = clock()
        db.withTransaction {
            dao.updateJob(job.copy(state = "failed", attempts = job.attempts + 1, dueAt = now + retryIn, lastError = reason))
            if (job.type != JobType.TICKET) return@withTransaction
            val order = dao.order(job.orderId) ?: return@withTransaction
            if (PrintState.of(order.printState) == PrintState.Printed) return@withTransaction
            dao.updateOrder(order.copy(printState = PrintState.Failed.name, lastError = reason))
            // Tell OrderWeb once per run of failures; it keeps re-sending anyway.
            if (job.attempts == 0 && printingTill) {
                enqueue(ApiPaths.ACK, JSONObject().put("order_id", job.orderId).put("status", "failed").put("reason", reason.take(200)), idempotent = true, orderId = job.orderId)
            }
        }
        onWork()
    }

    private suspend fun enqueuePrinted(orderId: String, now: Long) = enqueue(
        ApiPaths.ACK, JSONObject().put("order_id", orderId).put("status", "printed").put("printed_at", iso(now)), idempotent = true, orderId = orderId,
    )

    /** Queues a request. The body is fixed now, so retries send exactly the same bytes with the same key. */
    private suspend fun enqueue(path: String, body: JSONObject, idempotent: Boolean, orderId: String?) {
        val s = settings.settings.value
        body.put("tenant", s.slug).put("device_id", s.deviceId)
        val now = clock()
        dao.insertOutbox(
            OutboxEntity(
                path = path, body = body.toString(), idempotencyKey = if (idempotent) UUID.randomUUID().toString() else null,
                orderId = orderId, nextTryAt = now, createdAt = now,
            ),
        )
    }

    companion object {
        const val ADVANCE_PRINT_BEFORE_MS = 3 * 60 * 60 * 1000L

        /** Advance orders print 3 hours before their time, or now if that has passed. */
        fun printTime(order: OnlineOrder, now: Long): Long {
            if (!order.isAdvance) return now
            val at = order.scheduledFor?.let(::parseTime) ?: return now
            return maxOf(now, at - ADVANCE_PRINT_BEFORE_MS)
        }

        fun parseTime(s: String): Long? = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(s).toEpochMilli() }.getOrNull()

        fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()

        private val TIP_FIELDS = listOf("card_tips", "service_charge_amount")

        /** Known limitation 1: pulls and re-sends may report tips and service charge as 0.00. Keep real values. */
        fun mergeKeepingTips(old: JSONObject, new: JSONObject): JSONObject {
            val out = JSONObject(new.toString())
            for (f in TIP_FIELDS) {
                val before = old.optString(f).toBigDecimalOrNull() ?: continue
                val after = new.optString(f).toBigDecimalOrNull() ?: BigDecimal.ZERO
                if (before.signum() != 0 && after.signum() == 0) out.put(f, old.optString(f))
            }
            return out
        }
    }
}
