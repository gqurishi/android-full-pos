package net.orderweb.lite

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.orderweb.lite.data.business.BusinessRepository
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.menu.MenuRepository
import net.orderweb.lite.data.order.OrderRepository
import net.orderweb.lite.data.order.SampleOrders
import net.orderweb.lite.data.printer.PrinterRepository
import net.orderweb.lite.print.PrintService
import net.orderweb.lite.print.escpos.NetworkScanner
import net.orderweb.lite.print.escpos.UsbPrinters
import java.time.LocalDate
import java.time.ZoneId
import net.orderweb.lite.data.staff.RoomStaffRepository
import kotlinx.coroutines.flow.first
import net.orderweb.lite.cloud.CloudSync
import net.orderweb.lite.cloud.CloudSyncService
import net.orderweb.lite.cloud.JobType
import net.orderweb.lite.cloud.OrderWebApi
import net.orderweb.lite.cloud.TicketBuilder
import net.orderweb.lite.cloud.TicketPrinter
import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.cloud.PrefsCloudSettingsStore
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.print.Receipt
import net.orderweb.lite.print.TicketKind
import org.json.JSONObject

/** Creates the app's long-lived objects once. Swap for a DI library if the graph grows. */
class OrderWebLiteApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())
    val database by lazy { AppDatabase.create(this) }
    val menuRepository by lazy { MenuRepository(database) }
    val staffRepository by lazy { RoomStaffRepository(database) }
    val businessRepository by lazy { BusinessRepository(this, database) }
    val orderRepository by lazy { OrderRepository(database) }
    val printerRepository by lazy { PrinterRepository(database) }
    val usbPrinters by lazy { UsbPrinters(this) }
    val networkScanner by lazy { NetworkScanner(this) }
    val printService by lazy { PrintService(printerRepository, usbPrinters) }
    val cashDrawer by lazy {
        net.orderweb.lite.data.drawer.CashDrawer(database, object : net.orderweb.lite.data.drawer.DrawerHardware {
            override suspend fun drawerPrinter() = printService.defaultPrinter()
            override suspend fun kick(printer: net.orderweb.lite.data.printer.PrinterConfig) = printService.openDrawer(printer)
        })
    }
    val reportSettings by lazy { net.orderweb.lite.data.report.PrefsReportSettings(this) }
    val reportRepository by lazy { net.orderweb.lite.data.report.ReportRepository(database, cloudSettings, wakeOutbox = { cloudSync.wakeOutbox() }) }
    val salePrintSettings by lazy { net.orderweb.lite.data.printer.PrefsSalePrintSettings(this) }
    val heldOrders = net.orderweb.lite.feature.sale.HeldOrders()
    val cloudSettings by lazy { PrefsCloudSettingsStore(this) }
    val orderWebApi by lazy { OrderWebApi() }
    val cloudSync by lazy {
        CloudSync(
            db = database,
            settings = cloudSettings,
            api = orderWebApi,
            printer = object : TicketPrinter {
                // Online tickets need a real receipt printer: the Android print screen can't confirm printing.
                override suspend fun width() = printService.defaultPrinter()?.paper?.chars
                override suspend fun print(receipt: Receipt): String? {
                    val printer = printService.defaultPrinter() ?: return "No receipt printer set up"
                    return printService.print(printer, receipt)
                }
            },
            tickets = TicketBuilder { orderId, type, width ->
                val entity = database.cloudDao().order(orderId) ?: return@TicketBuilder null
                val order = OnlineOrder.parse(JSONObject(entity.json))
                val kind = when (type) { JobType.CHANGED -> TicketKind.Changed; JobType.CANCEL -> TicketKind.Cancelled; else -> TicketKind.Ticket }
                OnlineTicketFormatter.format(order, businessRepository.profile.first(), kind, width)
            },
            scope = appScope,
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    override fun onCreate() {
        super.onCreate()
        cloudSync.restart()
        if (cloudSettings.settings.value.enabled) CloudSyncService.start(this)
        appScope.launch {
            businessRepository.seedIfEmpty()
            staffRepository.seedIfEmpty()
            menuRepository.seedIfEmpty()
            // Test builds get made-up orders so Order history can be tried before real sales exist.
            if (BuildConfig.DEBUG && orderRepository.isEmpty()) {
                SampleOrders.generate(LocalDate.now(), ZoneId.systemDefault()).forEach { orderRepository.save(it) }
            }
        }
    }
}
