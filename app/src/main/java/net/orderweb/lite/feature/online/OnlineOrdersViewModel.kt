package net.orderweb.lite.feature.online

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.cloud.CloudSync
import net.orderweb.lite.cloud.Connection
import net.orderweb.lite.cloud.PrintState
import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.db.CloudDao
import net.orderweb.lite.data.db.OnlineOrderEntity
import org.json.JSONObject

/** An online order as the screen shows it. */
data class OnlineOrderRow(
    val order: OnlineOrder,
    val state: PrintState,
    val printAt: Long?,
    val cancelled: Boolean,
    val completed: Boolean,
    val paymentStatus: String,
    val lastError: String?,
) {
    val id get() = order.id
    val needsPayment get() = paymentStatus == "pending"

    fun tab(now: Long): OnlineTab = when {
        cancelled || completed || state == PrintState.Skipped -> OnlineTab.Done
        state == PrintState.Review -> OnlineTab.Review
        state == PrintState.Queued && (printAt ?: 0) > now -> OnlineTab.Advance
        else -> OnlineTab.Active
    }

    companion object {
        fun of(e: OnlineOrderEntity): OnlineOrderRow? = runCatching {
            OnlineOrderRow(OnlineOrder.parse(JSONObject(e.json)), PrintState.of(e.printState), e.printAt, e.cancelled, e.completed, e.paymentStatus, e.lastError)
        }.getOrNull()
    }
}

enum class OnlineTab(val label: String) { Active("Active"), Advance("Advance"), Review("Needs review"), Done("Done") }

data class OnlineOrdersState(
    val orders: List<OnlineOrderRow> = emptyList(),
    val tab: OnlineTab = OnlineTab.Active,
    val selectedId: String? = null,
    val connection: Connection = Connection.Off,
    /** Payment chooser open for this order. */
    val completing: String? = null,
    val now: Long = System.currentTimeMillis(),
) {
    fun inTab(t: OnlineTab) = orders.filter { it.tab(now) == t }.let { list ->
        if (t == OnlineTab.Advance) list.sortedBy { it.printAt } else list
    }
    val visible get() = inTab(tab)
    val selected get() = orders.firstOrNull { it.id == selectedId } ?: visible.firstOrNull()
}

interface OnlineOrdersActions {
    fun selectTab(tab: OnlineTab)
    fun select(id: String)
    fun print(id: String)
    fun skip(id: String)
    fun startComplete(id: String)
    fun cancelComplete()
    /** [method]: cash, card or gift_card. */
    fun complete(id: String, method: String)
}

class OnlineOrdersViewModel(private val dao: CloudDao, private val sync: CloudSync) : ViewModel(), OnlineOrdersActions {
    private val local = MutableStateFlow(OnlineOrdersState())

    val state: StateFlow<OnlineOrdersState> = combine(
        local, dao.observeOrders().map { list -> list.mapNotNull(OnlineOrderRow::of) }, sync.status,
    ) { l, orders, status -> l.copy(orders = orders, connection = status.connection, now = System.currentTimeMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnlineOrdersState())

    init {
        // Opening the screen counts as seeing the new orders, which stops the alert.
        viewModelScope.launch { sync.processor.markAllSeen() }
    }

    override fun selectTab(tab: OnlineTab) = local.update { it.copy(tab = tab, selectedId = null) }
    override fun select(id: String) = local.update { it.copy(selectedId = id) }
    override fun print(id: String) { viewModelScope.launch { sync.processor.printNow(id) } }
    override fun skip(id: String) { viewModelScope.launch { sync.processor.skip(id) } }
    override fun startComplete(id: String) = local.update { it.copy(completing = id) }
    override fun cancelComplete() = local.update { it.copy(completing = null) }
    override fun complete(id: String, method: String) {
        local.update { it.copy(completing = null) }
        viewModelScope.launch { sync.processor.complete(id, method) }
    }

    class Factory(private val dao: CloudDao, private val sync: CloudSync) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = OnlineOrdersViewModel(dao, sync) as T
    }
}
