package net.orderweb.lite.data.report

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.cloud.ApiPaths
import net.orderweb.lite.data.cloud.CloudSettingsStore
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.OutboxEntity
import net.orderweb.lite.data.db.ZReportEntity
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Where a Z report is on its way to OrderWeb. */
enum class CloudState(val label: String) {
    NotSent("Not sent"), Waiting("Waiting to send"), Sent("Sent to cloud"), Failed("Not accepted");
    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: NotSent }
}

/** A closed day. */
data class ZReport(
    val number: Int,
    val date: LocalDate,
    val closedAtMillis: Long,
    val closedBy: String,
    val report: SalesReport,
    val cloud: CloudState,
    val cloudError: String?,
)

/**
 * A business day runs from [dayEndHour] on its date to [dayEndHour] the next morning,
 * so a late order at 1am still counts for the evening before.
 */
data class BusinessDay(val dayEndHour: Int = 4) {
    fun start(date: LocalDate, zone: ZoneId) = date.atTime(dayEndHour, 0).atZone(zone).toInstant().toEpochMilli()
    fun range(from: LocalDate, toInclusive: LocalDate, zone: ZoneId) = start(from, zone) to start(toInclusive.plusDays(1), zone)
    fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).minusHours(dayEndHour.toLong()).toLocalDate()
}

/** Report options an admin picks. */
interface ReportSettings {
    val dayEndHour: StateFlow<Int>
    fun setDayEndHour(hour: Int)
    companion object { const val DEFAULT_DAY_END = 4; val CHOICES = 0..6 }
}

class PrefsReportSettings(context: Context) : ReportSettings {
    private val prefs = context.getSharedPreferences("reports", Context.MODE_PRIVATE)
    private val _hour = MutableStateFlow(prefs.getInt("day_end_hour", ReportSettings.DEFAULT_DAY_END))
    override val dayEndHour = _hour.asStateFlow()
    override fun setDayEndHour(hour: Int) { prefs.edit().putInt("day_end_hour", hour).apply(); _hour.value = hour }
}

class MemoryReportSettings(hour: Int = ReportSettings.DEFAULT_DAY_END) : ReportSettings {
    private val _hour = MutableStateFlow(hour)
    override val dayEndHour = _hour.asStateFlow()
    override fun setDayEndHour(hour: Int) { _hour.value = hour }
}

/** Z reports: closing days, keeping them, and sending them to OrderWeb through the outbox. */
class ReportRepository(
    private val db: AppDatabase,
    private val cloud: CloudSettingsStore,
    private val wakeOutbox: () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao get() = db.reportDao()

    val zReports: Flow<List<ZReport>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    suspend fun zFor(date: LocalDate) = dao.byDate(date.toString())?.toModel()

    /**
     * Closes [date] with its final [report]: numbers it, locks it, and queues it for the cloud if reports are sent.
     * Returns null if that day was already closed.
     */
    suspend fun closeDay(date: LocalDate, report: SalesReport, staffName: String): ZReport? {
        val z = db.withTransaction {
            if (dao.byDate(date.toString()) != null) return@withTransaction null
            val e = ZReportEntity(
                number = dao.maxNumber() + 1, businessDate = date.toString(), closedAt = clock(), closedBy = staffName,
                json = report.toJson().toString(), cloudState = CloudState.NotSent.name,
            )
            dao.insert(e)
            e.toModel()
        } ?: return null
        return if (cloud.settings.value.sendReports) send(z.number).let { zFor(date) } else z
    }

    /** Queues a Z report for OrderWeb. Returns a message if it can't be sent from this till. */
    suspend fun send(number: Int): String? {
        val s = cloud.settings.value
        if (!s.isConfigured) return "Set up Cloud sync first."
        val z = dao.byNumber(number)?.toModel() ?: return "Report not found."
        val now = clock()
        db.withTransaction {
            db.cloudDao().insertOutbox(
                OutboxEntity(
                    path = ApiPaths.DAILY_REPORT, body = body(z, s.slug, s.deviceId).toString(), idempotencyKey = UUID.randomUUID().toString(),
                    orderId = zKey(number), nextTryAt = now, createdAt = now,
                ),
            )
            dao.setCloud(number, CloudState.Waiting.name, null)
        }
        wakeOutbox()
        return null
    }

    /** Called by the outbox once OrderWeb answers for a report. */
    suspend fun cloudResult(outboxRef: String?, sent: Boolean, error: String?) {
        val number = outboxRef?.removePrefix(Z_PREFIX)?.toIntOrNull() ?: return
        dao.setCloud(number, if (sent) CloudState.Sent.name else CloudState.Failed.name, error)
    }

    suspend fun cloudRetrying(outboxRef: String?, error: String?) {
        val number = outboxRef?.removePrefix(Z_PREFIX)?.toIntOrNull() ?: return
        dao.setCloud(number, CloudState.Waiting.name, error)
    }

    companion object {
        const val Z_PREFIX = "z:"
        fun zKey(number: Int) = "$Z_PREFIX$number"
        private fun pounds(p: Long) = BigDecimal.valueOf(p, 2)

        /** The daily report body (guide section 14: reportDate, totalSales, totalOrders, cashSales, cardSales, plus VAT and till fields). */
        fun body(z: ZReport, slug: String, deviceId: String): JSONObject {
            val r = z.report
            return JSONObject()
                .put("tenant", slug).put("device_id", deviceId)
                .put("reportDate", z.date.toString())
                .put("totalSales", pounds(r.netPence)).put("totalOrders", r.orderCount)
                .put("cashSales", pounds(r.cashPence)).put("cardSales", pounds(r.cardPence))
                .put("grossSales", pounds(r.grossPence)).put("refunds", pounds(r.refundPence)).put("refundCount", r.refundCount)
                .put("discounts", pounds(r.discountPence)).put("voidCount", r.voidCount)
                .put("vatTotal", pounds(r.vatPence))
                .put("vatBreakdown", JSONArray(r.vat.map { JSONObject().put("rate", it.rate).put("gross", pounds(it.grossPence)).put("net", pounds(it.netPence)).put("vat", pounds(it.vatPence)) }))
                .put("onlineOrders", r.online.count).put("onlineSales", pounds(r.online.totalPence))
                .put("zNumber", z.number).put("closedAt", Instant.ofEpochMilli(z.closedAtMillis).toString()).put("closedBy", z.closedBy)
                .put("source", "orderweb-lite")
        }
    }
}

private fun ZReportEntity.toModel() = ZReport(
    number, LocalDate.parse(businessDate), closedAt, closedBy, SalesReport.fromJson(JSONObject(json)), CloudState.of(cloudState), cloudError,
)
