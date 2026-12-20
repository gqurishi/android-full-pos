package net.orderweb.lite.data.drawer

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.DrawerEventEntity
import net.orderweb.lite.data.printer.PrinterConfig

/** Why the drawer was opened. */
enum class DrawerReason(val label: String) {
    CashSale("Cash sale"),
    Refund("Cash refund"),
    NoSale("No sale"),
    Change("Give change"),
    Float("Float / count"),
    PayIn("Pay in"),
    PayOut("Pay out"),
    Other("Other");

    companion object {
        fun of(s: String) = entries.firstOrNull { it.name == s } ?: Other
        /** Reasons staff can pick when opening it by hand. */
        val manual = listOf(NoSale, Change, Float, PayIn, PayOut, Other)
    }
}

data class DrawerEvent(
    val id: Long,
    val atMillis: Long,
    val staffName: String,
    val reason: DrawerReason,
    val note: String,
    val orderNumber: Int?,
    val error: String?,
) {
    val ok get() = error == null
}

/** Where the drawer is plugged in: the default receipt printer, which kicks it open. */
interface DrawerHardware {
    suspend fun drawerPrinter(): PrinterConfig?
    /** Sends the open pulse. Returns null on success or the printer's error. */
    suspend fun kick(printer: PrinterConfig): String?
}

/**
 * Opens the cash drawer and keeps a log of every open: when, who, why, and whether it worked.
 * Cash sales only open it when the printer's "open drawer on cash" setting is on; opening by hand always tries.
 */
class CashDrawer(private val db: AppDatabase, private val hardware: DrawerHardware, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao get() = db.drawerDao()

    fun eventsBetween(from: Long, to: Long): Flow<List<DrawerEvent>> = dao.observeBetween(from, to).map { rows -> rows.map { it.toModel() } }

    /** Opens it by hand. Returns null on success or a message for staff. */
    suspend fun open(staffName: String, reason: DrawerReason, note: String = ""): String? {
        val printer = hardware.drawerPrinter()
        val error = if (printer == null) "No receipt printer set up. Plug the drawer into the printer and add it in Printers." else hardware.kick(printer)
        dao.insert(DrawerEventEntity(at = clock(), staffName = staffName, reason = reason.name, note = note.trim(), error = error))
        return error
    }

    /** After a cash sale. Does nothing (and logs nothing) when no printer is set to open the drawer for cash. */
    suspend fun openForCashSale(staffName: String, orderNumber: Int): String? {
        val printer = hardware.drawerPrinter()?.takeIf { it.openDrawerOnCash } ?: return null
        val error = hardware.kick(printer)
        dao.insert(DrawerEventEntity(at = clock(), staffName = staffName, reason = DrawerReason.CashSale.name, orderNumber = orderNumber, error = error))
        return error
    }

    /** After a cash refund: opens the drawer to hand the money back, and logs it. */
    suspend fun openForRefund(staffName: String, orderNumber: Int): String? {
        val printer = hardware.drawerPrinter() ?: return null
        val error = hardware.kick(printer)
        dao.insert(DrawerEventEntity(at = clock(), staffName = staffName, reason = DrawerReason.Refund.name, orderNumber = orderNumber, error = error))
        return error
    }

    suspend fun printer() = hardware.drawerPrinter()
}

private fun DrawerEventEntity.toModel() = DrawerEvent(id, at, staffName, DrawerReason.of(reason), note, orderNumber, error)
