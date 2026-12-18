package net.orderweb.lite.data.printer

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.PrinterEntity

class PrinterRepository(private val db: AppDatabase) {
    private val dao = db.printerDao()

    val printers: Flow<List<PrinterConfig>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    suspend fun defaultPrinter(): PrinterConfig? = dao.getDefault()?.toModel()

    /** Saves a printer. The first printer, or one marked default, becomes the default. */
    suspend fun save(printer: PrinterConfig): Long = db.withTransaction {
        val makeDefault = printer.isDefault || dao.count() == 0 || (printer.id == 0L && dao.getDefault() == null)
        if (makeDefault) dao.clearDefault()
        val entity = printer.copy(isDefault = makeDefault).toEntity()
        val id = if (printer.id == 0L) dao.insert(entity) else { dao.update(entity); printer.id }
        dao.ensureDefault()
        id
    }

    suspend fun setDefault(id: Long) = db.withTransaction {
        dao.clearDefault()
        dao.markDefault(id)
    }

    suspend fun delete(id: Long) = db.withTransaction {
        dao.delete(id)
        dao.ensureDefault()
    }
}

private fun PrinterEntity.toModel() = PrinterConfig(
    id = id,
    name = name,
    connection = if (kind == "usb") {
        PrinterConnection.Usb(usbVendorId ?: 0, usbProductId ?: 0, usbLabel.orEmpty())
    } else {
        PrinterConnection.Network(host.orEmpty(), port ?: PrinterConnection.DEFAULT_PORT)
    },
    paper = runCatching { PaperWidth.valueOf(paper) }.getOrDefault(PaperWidth.Mm80),
    isDefault = isDefault,
    openDrawerOnCash = openDrawerOnCash,
)

private fun PrinterConfig.toEntity(): PrinterEntity {
    val c = connection
    return PrinterEntity(
        id = id, name = name.trim(),
        kind = if (c is PrinterConnection.Usb) "usb" else "network",
        host = (c as? PrinterConnection.Network)?.host?.trim(),
        port = (c as? PrinterConnection.Network)?.port,
        usbVendorId = (c as? PrinterConnection.Usb)?.vendorId,
        usbProductId = (c as? PrinterConnection.Usb)?.productId,
        usbLabel = (c as? PrinterConnection.Usb)?.label,
        paper = paper.name, isDefault = isDefault, openDrawerOnCash = openDrawerOnCash,
    )
}
