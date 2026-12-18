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

    override fun onCreate() {
        super.onCreate()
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
