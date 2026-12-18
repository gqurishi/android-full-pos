package net.orderweb.lite.data.printer

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** When the till prints for a sale. Chosen by an admin in Printers. */
enum class SalePrintMode(val title: String, val summary: String) {
    BeforePayment("Print before payment", "The order prints as soon as staff tap Cash or Card, then they take payment. Good for kitchen or barista tickets."),
    AskAfterPayment("Ask after payment", "Staff take payment first, then choose Yes or No to print a receipt."),
}

interface SalePrintSettings {
    val mode: StateFlow<SalePrintMode>
    fun setMode(mode: SalePrintMode)
}

class PrefsSalePrintSettings(context: Context) : SalePrintSettings {
    private val prefs = context.getSharedPreferences("printing", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(
        SalePrintMode.entries.firstOrNull { it.name == prefs.getString("sale_print_mode", null) } ?: SalePrintMode.AskAfterPayment,
    )
    override val mode: StateFlow<SalePrintMode> = _mode.asStateFlow()

    override fun setMode(mode: SalePrintMode) {
        prefs.edit().putString("sale_print_mode", mode.name).apply()
        _mode.value = mode
    }
}

/** In-memory version for tests and previews. */
class MemorySalePrintSettings(initial: SalePrintMode = SalePrintMode.AskAfterPayment) : SalePrintSettings {
    private val _mode = MutableStateFlow(initial)
    override val mode: StateFlow<SalePrintMode> = _mode.asStateFlow()
    override fun setMode(mode: SalePrintMode) { _mode.value = mode }
}
