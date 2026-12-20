package net.orderweb.lite.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.drawer.CashDrawer
import net.orderweb.lite.data.drawer.DrawerEvent
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.report.BusinessDay
import net.orderweb.lite.data.report.OnlineSale
import net.orderweb.lite.data.report.ReportRepository
import net.orderweb.lite.data.report.ReportSettings
import net.orderweb.lite.data.report.SalesReport
import net.orderweb.lite.data.report.ZReport
import net.orderweb.lite.print.ReceiptPrinter
import net.orderweb.lite.print.ReportFormatter
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class ReportPeriod(val label: String) { Today("Today"), Yesterday("Yesterday"), Week("This week"), Month("This month"), Custom("Pick dates") }

data class ReportsState(
    val period: ReportPeriod = ReportPeriod.Today,
    val fromDate: LocalDate = LocalDate.of(2026, 1, 1),
    val toDate: LocalDate = fromDate,
    /** The current business day. */
    val today: LocalDate = fromDate,
    val dayEndHour: Int = ReportSettings.DEFAULT_DAY_END,
    /** Null for everyone. */
    val staff: String? = null,
    val staffNames: List<String> = emptyList(),
    val report: SalesReport = SalesReport(0, 0),
    /** The Z report when one closed day is shown. */
    val z: ZReport? = null,
    val zReports: List<ZReport> = emptyList(),
    val selectedHour: Int? = null,
    val confirmClose: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val loaded: Boolean = false,
) {
    val singleDay get() = fromDate == toDate
    /** Showing the figures locked by a Z report rather than live ones. */
    val locked get() = z != null && staff == null
    val canClose get() = singleDay && z == null && staff == null && !fromDate.isAfter(today)
    val title: String
        get() {
            val f = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)
            return if (singleDay) fromDate.format(f) else "${fromDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK))} – ${toDate.format(f)}"
        }
}

interface ReportsActions {
    fun setPeriod(period: ReportPeriod)
    fun setDates(from: LocalDate, to: LocalDate)
    fun setStaff(name: String?)
    fun setDayEnd(hour: Int)
    fun selectHour(hour: Int?)
    fun printX()
    fun askClose()
    fun cancelClose()
    fun confirmClose()
    fun reprintZ(number: Int)
    fun sendZ(number: Int)
    fun dismissMessage()
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val orders: OrderRepository,
    private val reports: ReportRepository,
    private val settings: ReportSettings,
    private val drawer: CashDrawer?,
    private val online: Flow<List<OnlineSale>>,
    private val profile: suspend () -> BusinessProfile,
    private val printer: ReceiptPrinter,
    private val staffName: String,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(), ReportsActions {
    private val ui = MutableStateFlow(ReportsState().let { s -> dates(s.copy(dayEndHour = settings.dayEndHour.value)) })

    private fun businessDay(h: Int) = BusinessDay(h)

    /** Fills in the dates for the chosen period. */
    private fun dates(s: ReportsState): ReportsState {
        val today = businessDay(s.dayEndHour).dateOf(clock(), zone)
        val (from, to) = when (s.period) {
            ReportPeriod.Today -> today to today
            ReportPeriod.Yesterday -> today.minusDays(1) to today.minusDays(1)
            ReportPeriod.Week -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            ReportPeriod.Month -> today.withDayOfMonth(1) to today
            ReportPeriod.Custom -> s.fromDate to s.toDate
        }
        return s.copy(today = today, fromDate = from, toDate = to)
    }

    private data class Key(val from: LocalDate, val to: LocalDate, val hour: Int)

    val state: StateFlow<ReportsState> = ui
        .map { Key(it.fromDate, it.toDate, it.dayEndHour) }
        .distinctUntilChanged()
        .flatMapLatest { k ->
            val (from, to) = businessDay(k.hour).range(k.from, k.to, zone)
            val events: Flow<List<DrawerEvent>> = drawer?.eventsBetween(from, to) ?: flowOf(emptyList())
            combine(orders.activityBetween(from, to), online, events, reports.zReports) { o, web, d, zs ->
                Data(from, to, o, web, d, zs)
            }
        }
        .let { data ->
            combine(ui, data) { s, d ->
                val staffNames = d.orders.map { it.staffName }.distinct().sorted()
                val mine = s.staff?.let { n -> d.orders.filter { it.staffName == n } } ?: d.orders
                val live = SalesReport.build(
                    d.from, d.to, mine,
                    online = if (s.staff == null) d.online else emptyList(),
                    drawer = d.drawer.filter { s.staff == null || it.staffName == s.staff },
                    zone = zone, dayStartHour = s.dayEndHour,
                )
                val z = if (s.singleDay) d.zs.firstOrNull { it.date == s.fromDate } else null
                s.copy(
                    staffNames = staffNames, z = z, zReports = d.zs,
                    report = if (z != null && s.staff == null) z.report else live, loaded = true,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ui.value)

    private class Data(val from: Long, val to: Long, val orders: List<net.orderweb.lite.data.order.Order>, val online: List<OnlineSale>, val drawer: List<DrawerEvent>, val zs: List<ZReport>)

    override fun setPeriod(period: ReportPeriod) = ui.update { dates(it.copy(period = period, selectedHour = null)) }
    override fun setDates(from: LocalDate, to: LocalDate) = ui.update {
        val (a, b) = if (to.isBefore(from)) to to from else from to to
        dates(it.copy(period = ReportPeriod.Custom, fromDate = a, toDate = b, selectedHour = null))
    }
    override fun setStaff(name: String?) = ui.update { it.copy(staff = name) }
    override fun setDayEnd(hour: Int) {
        settings.setDayEndHour(hour)
        ui.update { dates(it.copy(dayEndHour = hour)) }
    }
    override fun selectHour(hour: Int?) = ui.update { it.copy(selectedHour = if (it.selectedHour == hour) null else hour) }
    override fun dismissMessage() = ui.update { it.copy(message = null) }
    override fun askClose() { if (state.value.canClose) ui.update { it.copy(confirmClose = true) } }
    override fun cancelClose() = ui.update { it.copy(confirmClose = false) }

    private fun print(title: String, report: SalesReport, z: Int?, by: String, done: String) {
        ui.update { it.copy(busy = true) }
        viewModelScope.launch {
            val p = profile()
            val error = printer.print(if (z != null) "Z report $z" else "X report") { width ->
                ReportFormatter.format(report, p, title, clock(), z, by, width, zone)
            }
            ui.update { it.copy(busy = false, message = error?.let { e -> "$done, but it didn't print: $e" } ?: done) }
        }
    }

    override fun printX() {
        val s = state.value
        if (s.busy) return
        print(s.title + (s.staff?.let { " · $it" } ?: ""), s.report, null, staffName, "X report printed")
    }

    override fun confirmClose() {
        val s = state.value
        if (s.busy || !s.canClose) return
        ui.update { it.copy(busy = true, confirmClose = false) }
        viewModelScope.launch {
            val z = reports.closeDay(s.fromDate, s.report, staffName)
            if (z == null) { ui.update { it.copy(busy = false, message = "That day is already closed") }; return@launch }
            print(s.title, z.report, z.number, staffName, "Day closed with Z report #${z.number}")
        }
    }

    override fun reprintZ(number: Int) {
        val z = state.value.zReports.firstOrNull { it.number == number } ?: return
        if (state.value.busy) return
        print(z.date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)) + " (reprint)", z.report, z.number, z.closedBy, "Z report #$number printed")
    }

    override fun sendZ(number: Int) {
        viewModelScope.launch {
            val error = reports.send(number)
            ui.update { it.copy(message = error ?: "Z report #$number queued for the cloud") }
        }
    }

    class Factory(
        private val orders: OrderRepository,
        private val reports: ReportRepository,
        private val settings: ReportSettings,
        private val drawer: CashDrawer,
        private val online: Flow<List<OnlineSale>>,
        private val profile: suspend () -> BusinessProfile,
        private val printer: ReceiptPrinter,
        private val staffName: String,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReportsViewModel(orders, reports, settings, drawer, online, profile, printer, staffName) as T
    }
}
