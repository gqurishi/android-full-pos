package net.orderweb.lite.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.orderweb.lite.data.cloud.objects
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What the till needs to talk to one OrderWeb restaurant. Never log this: it holds the API key. */
class Credentials(val baseUrl: String, val slug: String, val deviceId: String, val apiKey: String) {
    override fun toString() = "Credentials($baseUrl, $slug, $deviceId, key hidden)"
}

/** Result of one call to OrderWeb. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>

    /** [code] is the HTTP status, or 0 when the server could not be reached. */
    data class Failed(val code: Int, val message: String, val retryAfterSeconds: Long? = null) : ApiResult<Nothing> {
        val keyRejected get() = code == 401
        /** Network trouble, rate limits and server errors are worth retrying; 400, 404 and 409 are not. */
        val retryable get() = code == 0 || code == 408 || code == 429 || code >= 500
    }
}

class PullResult(val orders: List<JSONObject>, val timestamp: String?, val tenantName: String?)

/**
 * OrderWeb POS API over OkHttp (contract version 2). The key goes only in the X-API-Key header,
 * never in a URL. Blocking work runs on the IO dispatcher.
 */
class OrderWebApi(private val client: OkHttpClient = defaultClient()) {
    // The socket stays quiet between pings, so it must not time out on reads; our own pong check catches dead links.
    private val socketClient by lazy { client.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build() }

    suspend fun pullOrders(
        c: Credentials,
        limit: Int = 200,
        status: String? = null,
        since: String? = null,
        includeAll: Boolean = false,
    ): ApiResult<PullResult> {
        val url = url(c, "api/pos/pull-orders") ?: return badUrl()
        val full = url.newBuilder()
            .addQueryParameter("tenant", c.slug)
            .addQueryParameter("limit", limit.toString())
            .apply {
                status?.let { addQueryParameter("status", it) }
                since?.let { addQueryParameter("since", it) } // HttpUrl encodes it
                if (includeAll) addQueryParameter("include_all", "true")
            }.build()
        return when (val r = call(Request.Builder().url(full).get().headers(c).build())) {
            is ApiResult.Failed -> r
            is ApiResult.Ok -> ApiResult.Ok(
                PullResult(
                    orders = (r.value.optJSONArray("orders") ?: JSONArray()).objects(),
                    timestamp = r.value.optString("timestamp").takeIf { it.isNotBlank() },
                    tenantName = r.value.optJSONObject("tenant")?.optString("name")?.takeIf { it.isNotBlank() },
                ),
            )
        }
    }

    /** POST a JSON body to [path] (such as "api/pos/orders/ack"). */
    suspend fun post(c: Credentials, path: String, body: String, idempotencyKey: String? = null): ApiResult<JSONObject> {
        val url = url(c, path) ?: return badUrl()
        val request = Request.Builder().url(url).headers(c)
            .apply { idempotencyKey?.let { header("Idempotency-Key", it) } }
            .post(body.toRequestBody(JSON))
            .build()
        return call(request)
    }

    /** Opens the live order feed. The caller owns the socket and must close it. */
    fun openSocket(c: Credentials, listener: WebSocketListener): WebSocket? {
        val url = url(c, "ws/pos/${c.slug}") ?: return null
        return socketClient.newWebSocket(Request.Builder().url(url).headers(c).build(), listener)
    }

    private fun Request.Builder.headers(c: Credentials) = apply {
        header("X-API-Key", c.apiKey)
        header("X-Device-Id", c.deviceId)
        header("Accept", "application/json")
    }

    private fun url(c: Credentials, path: String): HttpUrl? =
        c.baseUrl.trimEnd('/').toHttpUrlOrNull()?.newBuilder()?.addPathSegments(path)?.build()

    private fun badUrl() = ApiResult.Failed(400, "Website address is not valid")

    private suspend fun call(request: Request): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                val json = runCatching { JSONObject(text) }.getOrNull()
                if (response.isSuccessful) {
                    ApiResult.Ok(json ?: JSONObject())
                } else {
                    val retryAfter = response.header("Retry-After")?.toLongOrNull() ?: json?.optLong("retry_after_seconds")?.takeIf { it > 0 }
                    ApiResult.Failed(response.code, json?.optString("error")?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}", retryAfter)
                }
            }
        } catch (e: IOException) {
            ApiResult.Failed(0, e.message ?: "No connection")
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
