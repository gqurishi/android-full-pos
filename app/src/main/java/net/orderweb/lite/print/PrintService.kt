package net.orderweb.lite.print

import net.orderweb.lite.data.printer.PrinterConfig
import net.orderweb.lite.data.printer.PrinterConnection
import net.orderweb.lite.data.printer.PrinterRepository
import net.orderweb.lite.print.escpos.EscPos
import net.orderweb.lite.print.escpos.NetworkTransport
import net.orderweb.lite.print.escpos.PrinterTransport
import net.orderweb.lite.print.escpos.UsbPrinters

/** Prints receipts on the till's thermal printers. */
class PrintService(private val printers: PrinterRepository, private val usb: UsbPrinters) {

    fun transport(config: PrinterConfig): PrinterTransport = when (val c = config.connection) {
        is PrinterConnection.Network -> NetworkTransport(c.host, c.port)
        is PrinterConnection.Usb -> usb.transport(c.vendorId, c.productId)
    }

    suspend fun print(config: PrinterConfig, receipt: Receipt, openDrawer: Boolean = false): String? =
        transport(config).send(EscPos.encode(receipt, cut = true, openDrawer = openDrawer))

    suspend fun openDrawer(config: PrinterConfig): String? =
        transport(config).send(EscPos.INIT + EscPos.OPEN_DRAWER)

    suspend fun defaultPrinter() = printers.defaultPrinter()
}

/**
 * Prints to the default thermal printer, at that printer's paper width.
 * With no printer set up, falls back to Android's print screen.
 */
class ThermalReceiptPrinter(private val service: PrintService, private val fallback: ReceiptPrinter) : ReceiptPrinter {
    override suspend fun print(jobName: String, build: (width: Int) -> Receipt): String? {
        val printer = service.defaultPrinter() ?: return fallback.print(jobName, build)
        return service.print(printer, build(printer.paper.chars))
    }
}
