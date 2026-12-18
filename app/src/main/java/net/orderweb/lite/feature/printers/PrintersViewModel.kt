package net.orderweb.lite.feature.printers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.business.BusinessRepository
import net.orderweb.lite.data.printer.PaperWidth
import net.orderweb.lite.data.printer.PrinterConfig
import net.orderweb.lite.data.printer.PrinterConnection
import net.orderweb.lite.data.printer.PrinterRepository
import net.orderweb.lite.data.printer.isValidIpv4
import net.orderweb.lite.data.printer.summary
import net.orderweb.lite.print.PrintService
import net.orderweb.lite.print.ReceiptFormatter
import net.orderweb.lite.print.escpos.NetworkScanner
import net.orderweb.lite.print.escpos.UsbPrinters

enum class ConnectionKind(val label: String) { Network("Network (Ethernet)"), Usb("USB") }

/** A USB printer the tablet can see right now. */
data class UsbChoice(val vendorId: Int, val productId: Int, val label: String)

/** Printer being added or edited, as typed. */
data class PrinterDraft(
    val id: Long = 0,
    val name: String = "Receipt printer",
    val kind: ConnectionKind = ConnectionKind.Network,
    val host: String = "",
    val port: String = PrinterConnection.DEFAULT_PORT.toString(),
    val usb: UsbChoice? = null,
    val paper: PaperWidth = PaperWidth.Mm80,
    val isDefault: Boolean = false,
    val openDrawerOnCash: Boolean = true,
    val nameError: String? = null,
    val hostError: String? = null,
    val usbError: String? = null,
    val confirmDelete: Boolean = false,
) {
    val isNew get() = id == 0L

    fun validate(): PrinterDraft = copy(
        nameError = if (name.isBlank()) "Give the printer a name" else null,
        hostError = if (kind == ConnectionKind.Network && (!isValidIpv4(host) || port.toIntOrNull() !in 1..65535)) "Enter the printer's IP address, e.g. 192.168.1.87" else null,
        usbError = if (kind == ConnectionKind.Usb && usb == null) "Plug in the printer and pick it from the list" else null,
    )

    val hasErrors get() = nameError != null || hostError != null || usbError != null

    fun toConfig() = PrinterConfig(
        id = id, name = name.trim(),
        connection = when (kind) {
            ConnectionKind.Network -> PrinterConnection.Network(host.trim(), port.toIntOrNull() ?: PrinterConnection.DEFAULT_PORT)
            ConnectionKind.Usb -> PrinterConnection.Usb(usb!!.vendorId, usb.productId, usb.label)
        },
        paper = paper, isDefault = isDefault, openDrawerOnCash = openDrawerOnCash,
    )

    companion object {
        fun from(p: PrinterConfig) = when (val c = p.connection) {
            is PrinterConnection.Network -> PrinterDraft(p.id, p.name, ConnectionKind.Network, c.host, c.port.toString(), null, p.paper, p.isDefault, p.openDrawerOnCash)
            is PrinterConnection.Usb -> PrinterDraft(p.id, p.name, ConnectionKind.Usb, usb = UsbChoice(c.vendorId, c.productId, c.label), paper = p.paper, isDefault = p.isDefault, openDrawerOnCash = p.openDrawerOnCash)
        }
    }
}

/** Result of the last test print or drawer kick. */
data class PrinterStatus(val ok: Boolean, val text: String)

data class PrintersState(
    val printers: List<PrinterConfig> = emptyList(),
    val editor: PrinterDraft? = null,
    val status: Map<Long, PrinterStatus> = emptyMap(),
    /** Status for the printer being edited (id 0 when new). */
    val editorStatus: PrinterStatus? = null,
    val busy: Boolean = false,
    val usbDevices: List<UsbChoice> = emptyList(),
    val scanning: Boolean = false,
    val found: List<String>? = null,
    val tabletIp: String? = null,
    val printMode: net.orderweb.lite.data.printer.SalePrintMode = net.orderweb.lite.data.printer.SalePrintMode.AskAfterPayment,
)

interface PrintersActions {
    fun add()
    fun edit(printer: PrinterConfig)
    fun update(draft: PrinterDraft)
    fun save()
    fun delete()
    fun close()
    fun testPrint(printer: PrinterConfig)
    fun testDraft()
    fun openDrawer(printer: PrinterConfig)
    fun setDefault(printer: PrinterConfig)
    fun refreshUsb()
    fun scanNetwork()
    fun setPrintMode(mode: net.orderweb.lite.data.printer.SalePrintMode)
}

class PrintersViewModel(
    private val repo: PrinterRepository,
    private val service: PrintService,
    private val usb: UsbPrinters,
    private val scanner: NetworkScanner,
    private val business: BusinessRepository,
    private val printSettings: net.orderweb.lite.data.printer.SalePrintSettings,
) : ViewModel(), PrintersActions {
    private val ui = MutableStateFlow(PrintersState())

    val state: StateFlow<PrintersState> = combine(ui, repo.printers, printSettings.mode) { ui, printers, mode -> ui.copy(printers = printers, printMode = mode) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrintersState())

    override fun add() {
        ui.update { it.copy(editor = PrinterDraft(), editorStatus = null, found = null, tabletIp = scanner.localAddress()) }
        refreshUsb()
    }

    override fun edit(printer: PrinterConfig) {
        ui.update { it.copy(editor = PrinterDraft.from(printer), editorStatus = null, found = null, tabletIp = scanner.localAddress()) }
        refreshUsb()
    }

    override fun setPrintMode(mode: net.orderweb.lite.data.printer.SalePrintMode) = printSettings.setMode(mode)

    override fun update(draft: PrinterDraft) = ui.update { it.copy(editor = draft) }
    override fun close() = ui.update { it.copy(editor = null, editorStatus = null) }

    override fun save() {
        val draft = ui.value.editor?.validate() ?: return
        if (draft.hasErrors) return ui.update { it.copy(editor = draft) }
        viewModelScope.launch {
            repo.save(draft.toConfig())
            close()
        }
    }

    override fun delete() {
        val draft = ui.value.editor ?: return
        if (!draft.confirmDelete) return ui.update { it.copy(editor = draft.copy(confirmDelete = true)) }
        viewModelScope.launch { repo.delete(draft.id); close() }
    }

    override fun testPrint(printer: PrinterConfig) = run(printer.id) { test(printer) }

    override fun testDraft() {
        val draft = ui.value.editor?.validate() ?: return
        if (draft.hasErrors) return ui.update { it.copy(editor = draft) }
        run(null) { test(draft.toConfig()) }
    }

    override fun openDrawer(printer: PrinterConfig) = run(printer.id) {
        service.openDrawer(printer)?.let { PrinterStatus(false, it) } ?: PrinterStatus(true, "Drawer opened")
    }

    override fun setDefault(printer: PrinterConfig) { viewModelScope.launch { repo.setDefault(printer.id) } }

    override fun refreshUsb() = ui.update { s ->
        s.copy(usbDevices = runCatching { usb.list().map { UsbChoice(it.vendorId, it.productId, it.label) } }.getOrDefault(emptyList()))
    }

    override fun scanNetwork() {
        if (ui.value.scanning) return
        ui.update { it.copy(scanning = true, found = null) }
        viewModelScope.launch {
            val hosts = scanner.scan()
            ui.update { it.copy(scanning = false, found = hosts) }
        }
    }

    private suspend fun test(printer: PrinterConfig): PrinterStatus {
        val page = ReceiptFormatter.testPage(printer.name, printer.connection.summary, printer.paper.chars, business.profile.first())
        return service.print(printer, page)?.let { PrinterStatus(false, it) } ?: PrinterStatus(true, "Test page sent")
    }

    /** Runs a printer job, showing its result on the printer's card (or in the editor when [id] is null). */
    private fun run(id: Long?, job: suspend () -> PrinterStatus) {
        if (ui.value.busy) return
        ui.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = job()
            ui.update { s ->
                if (id == null) s.copy(busy = false, editorStatus = result) else s.copy(busy = false, status = s.status + (id to result))
            }
        }
    }

    class Factory(
        private val repo: PrinterRepository, private val service: PrintService, private val usb: UsbPrinters,
        private val scanner: NetworkScanner, private val business: BusinessRepository,
        private val printSettings: net.orderweb.lite.data.printer.SalePrintSettings,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PrintersViewModel(repo, service, usb, scanner, business, printSettings) as T
    }
}
