package net.orderweb.lite.feature.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.cloud.ApiResult
import net.orderweb.lite.cloud.CloudSync
import net.orderweb.lite.cloud.Credentials
import net.orderweb.lite.cloud.OrderWebApi
import net.orderweb.lite.cloud.SyncStatus
import net.orderweb.lite.data.cloud.CloudSettings
import net.orderweb.lite.data.cloud.CloudSettingsStore
import net.orderweb.lite.data.cloud.looksLikeApiKey
import net.orderweb.lite.data.cloud.looksLikeSlug
import net.orderweb.lite.data.db.CloudDao
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The cloud sync form as typed. The key field is empty unless a new key is being entered. */
data class CloudForm(
    val baseUrl: String = CloudSettings.DEFAULT_BASE_URL,
    val slug: String = "",
    val deviceId: String = "",
    val newKey: String = "",
    val enabled: Boolean = false,
    val printingTill: Boolean = true,
    val sendReports: Boolean = false,
)

data class TestResult(val ok: Boolean, val text: String)

data class CloudSyncState(
    val form: CloudForm = CloudForm(),
    val saved: CloudSettings = CloudSettings(),
    val status: SyncStatus = SyncStatus(),
    val pendingAcks: Int = 0,
    val errors: Map<String, String> = emptyMap(),
    val testing: Boolean = false,
    val test: TestResult? = null,
    val message: String? = null,
) {
    val dirty get() = form.newKey.isNotBlank() || form != CloudForm(saved.baseUrl, saved.slug, saved.deviceId, "", saved.enabled, saved.printingTill, saved.sendReports)
}

interface CloudSyncActions {
    fun edit(change: (CloudForm) -> CloudForm)
    fun save()
    fun testConnection()
    fun syncNow()
    fun removeKey()
}

class CloudSyncViewModel(
    private val store: CloudSettingsStore,
    private val sync: CloudSync,
    private val api: OrderWebApi,
    dao: CloudDao,
    /** Starts or stops the background service when sync is switched on or off. */
    private val onEnabledChanged: (Boolean) -> Unit,
) : ViewModel(), CloudSyncActions {
    private val local = MutableStateFlow(CloudSyncState(form = store.settings.value.toForm()))

    val state: StateFlow<CloudSyncState> = combine(local, store.settings, sync.status, dao.observeOutboxCount()) { l, saved, status, acks ->
        l.copy(saved = saved, status = status, pendingAcks = acks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value.copy(saved = store.settings.value))

    override fun edit(change: (CloudForm) -> CloudForm) = local.update { it.copy(form = change(it.form), errors = emptyMap(), message = null, test = null) }

    private fun validate(f: CloudForm, needKey: Boolean): Map<String, String> = buildMap {
        val url = f.baseUrl.trim().toHttpUrlOrNull()
        if (url == null || url.scheme != "https") put("baseUrl", "Enter the https:// address, such as https://orderweb.net")
        if (!looksLikeSlug(f.slug)) put("slug", "Lower-case letters, numbers and dashes, such as urban-bistro")
        if (f.deviceId.isBlank()) put("deviceId", "Enter a device ID")
        if (f.newKey.isNotBlank() && !looksLikeApiKey(f.newKey)) put("newKey", "The key starts with pos_ followed by 64 letters and numbers")
        if (needKey && f.newKey.isBlank() && !store.settings.value.hasApiKey) put("newKey", "Enter the POS key from OrderWeb")
    }

    override fun save() {
        val f = local.value.form
        val errors = validate(f, needKey = f.enabled)
        if (errors.isNotEmpty()) { local.update { it.copy(errors = errors) }; return }
        val before = store.settings.value
        val connectionChanged = before.baseUrl != f.baseUrl.trim().trimEnd('/') || before.slug != f.slug.trim()
        if (f.newKey.isNotBlank()) store.setApiKey(f.newKey)
        store.update {
            it.copy(
                baseUrl = f.baseUrl, slug = f.slug, deviceId = f.deviceId, enabled = f.enabled, printingTill = f.printingTill, sendReports = f.sendReports,
                // A different restaurant starts again as a first install, so old orders are reviewed, not printed.
                lastSync = if (connectionChanged) null else it.lastSync,
            )
        }
        sync.restart()
        onEnabledChanged(f.enabled)
        local.update { it.copy(form = it.form.copy(newKey = ""), message = if (f.enabled) "Saved. Connecting to OrderWeb…" else "Saved. Online orders are off on this till.") }
    }

    /** Read-only check: asks for one waiting order, which changes nothing on OrderWeb. */
    override fun testConnection() {
        val f = local.value.form
        val errors = validate(f, needKey = true)
        if (errors.isNotEmpty()) { local.update { it.copy(errors = errors) }; return }
        val key = f.newKey.trim().ifBlank { store.apiKey() } ?: return
        local.update { it.copy(testing = true, test = null) }
        viewModelScope.launch {
            val r = api.pullOrders(Credentials(f.baseUrl.trim().trimEnd('/'), f.slug.trim(), f.deviceId.trim(), key), limit = 1)
            val result = when (r) {
                is ApiResult.Ok -> TestResult(true, "Connected to ${r.value.tenantName ?: f.slug.trim()}. The key works.")
                is ApiResult.Failed -> TestResult(false, explain(r))
            }
            local.update { it.copy(testing = false, test = result) }
        }
    }

    override fun syncNow() = sync.syncNow()

    override fun removeKey() {
        store.setApiKey(null)
        store.update { it.copy(enabled = false) }
        sync.restart()
        onEnabledChanged(false)
        local.update { it.copy(form = it.form.copy(enabled = false, newKey = ""), message = "Key removed. Online orders are off.") }
    }

    class Factory(
        private val store: CloudSettingsStore,
        private val sync: CloudSync,
        private val api: OrderWebApi,
        private val dao: CloudDao,
        private val onEnabledChanged: (Boolean) -> Unit,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CloudSyncViewModel(store, sync, api, dao, onEnabledChanged) as T
    }

    companion object {
        fun explain(r: ApiResult.Failed) = when {
            r.code == 0 -> "Couldn't reach OrderWeb. Check the internet connection and the website address."
            r.code == 401 -> "OrderWeb rejected the key. Check the key, and that the device ID matches the one registered with a device key."
            r.code == 404 -> "Restaurant not found. Check the restaurant code and website address."
            r.code == 429 -> "Too many tries. Wait a minute and test again."
            r.code >= 500 -> "OrderWeb is busy or down (HTTP ${r.code}). Try again shortly."
            else -> "OrderWeb said: ${r.message} (HTTP ${r.code})"
        }
    }
}

private fun CloudSettings.toForm() = CloudForm(baseUrl, slug, deviceId, "", enabled, printingTill, sendReports)
