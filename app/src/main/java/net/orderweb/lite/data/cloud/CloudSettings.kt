package net.orderweb.lite.data.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** How this till connects to OrderWeb. The API key itself is kept encrypted, never in plain text. */
data class CloudSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val slug: String = "",
    val deviceId: String = "",
    val hasApiKey: Boolean = false,
    /** Sync on/off. Off means no connection at all. */
    val enabled: Boolean = false,
    /** Only one tablet per restaurant should print online orders and send print acks. */
    val printingTill: Boolean = true,
    /** Time of the last fully successful catch-up, from the server's clock (ISO UTC). */
    val lastSync: String? = null,
    /** Send each Z report to OrderWeb. The daily report API needs the restaurant key, not a device key. */
    val sendReports: Boolean = false,
) {
    val isConfigured get() = slug.isNotBlank() && hasApiKey && deviceId.isNotBlank() && baseUrl.isNotBlank()

    companion object {
        const val DEFAULT_BASE_URL = "https://orderweb.net"
        fun newDeviceId() = "android-" + UUID.randomUUID().toString()
    }
}

/** Reads and writes [CloudSettings]. Separate from the API key so tests can fake it. */
interface CloudSettingsStore {
    val settings: StateFlow<CloudSettings>
    fun apiKey(): String?
    fun update(change: (CloudSettings) -> CloudSettings)
    fun setApiKey(key: String?)
}

/** SharedPreferences for the settings; the API key is AES-GCM encrypted with a key held in the Android Keystore. */
class PrefsCloudSettingsStore(context: Context) : CloudSettingsStore {
    private val prefs = context.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    override val settings: StateFlow<CloudSettings> = _settings.asStateFlow()

    private fun load(): CloudSettings {
        val deviceId = prefs.getString("device_id", null) ?: CloudSettings.newDeviceId().also { prefs.edit().putString("device_id", it).apply() }
        return CloudSettings(
            baseUrl = prefs.getString("base_url", CloudSettings.DEFAULT_BASE_URL)!!,
            slug = prefs.getString("slug", "")!!,
            deviceId = deviceId,
            hasApiKey = prefs.contains("api_key"),
            enabled = prefs.getBoolean("enabled", false),
            printingTill = prefs.getBoolean("printing_till", true),
            lastSync = prefs.getString("last_sync", null),
            sendReports = prefs.getBoolean("send_reports", false),
        )
    }

    @Synchronized
    override fun update(change: (CloudSettings) -> CloudSettings) {
        val s = change(_settings.value)
        prefs.edit()
            .putString("base_url", s.baseUrl.trim().trimEnd('/'))
            .putString("slug", s.slug.trim())
            .putString("device_id", s.deviceId.trim())
            .putBoolean("enabled", s.enabled)
            .putBoolean("printing_till", s.printingTill)
            .putString("last_sync", s.lastSync)
            .putBoolean("send_reports", s.sendReports)
            .apply()
        _settings.value = s.copy(baseUrl = s.baseUrl.trim().trimEnd('/'), slug = s.slug.trim(), deviceId = s.deviceId.trim(), hasApiKey = prefs.contains("api_key"))
    }

    override fun apiKey(): String? = prefs.getString("api_key", null)?.let { runCatching { KeyCipher.decrypt(it) }.getOrNull() }

    @Synchronized
    override fun setApiKey(key: String?) {
        if (key.isNullOrBlank()) prefs.edit().remove("api_key").apply()
        else prefs.edit().putString("api_key", KeyCipher.encrypt(key.trim())).apply()
        _settings.value = _settings.value.copy(hasApiKey = !key.isNullOrBlank())
    }
}

/** Encrypts small secrets with an AES key that never leaves the Android Keystore. */
internal object KeyCipher {
    private const val ALIAS = "orderweb_lite_api_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.iv + cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        val data = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12)) }
        return String(cipher.doFinal(data, 12, data.size - 12))
    }
}

/** Checks an API key looks like "pos_" plus 64 hex characters. */
fun looksLikeApiKey(key: String) = Regex("^pos_[0-9a-fA-F]{64}$").matches(key.trim())

/** Checks a tenant slug such as "urban-bistro". */
fun looksLikeSlug(slug: String) = Regex("^[a-z0-9][a-z0-9-]{1,62}$").matches(slug.trim())
