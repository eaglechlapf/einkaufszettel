package de.einkaufszettel.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** [localNetworkBlocked]: gescheitert, weil Android den Zugriff auf das Heimnetz noch nicht erlaubt. */
class ApiException(val status: Int, message: String, val localNetworkBlocked: Boolean = false) : Exception(message)

private fun unreachable(e: IOException): ApiException =
    if (e.isLocalNetworkBlocked()) ApiException(0, "Keine Erlaubnis für den Zugriff auf das Heimnetz", localNetworkBlocked = true)
    else ApiException(0, "Server nicht erreichbar: ${e.message ?: e.javaClass.simpleName}")

/** Prüft, ob Android die Verbindung zu einer Adresse gerade sperrt. Gesetzt beim Start der App. */
@Volatile var localNetworkCheck: (InetAddress) -> Boolean = { false }

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/**
 * One HTTP client for the whole process. App and widget share its connection pool, so a widget
 * refresh reuses the open connection instead of building a new one (with a new TLS handshake)
 * for every load.
 */
val sharedHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .socketFactory(LocalNetworkSocketFactory { localNetworkCheck(it) })
        .build()
}

/** Thin REST client for the Einkaufszettel server. */
class ApiClient(val http: OkHttpClient = sharedHttpClient) {
    @Volatile var baseUrl: String = ""
    @Volatile var token: String? = null

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private suspend fun call(method: String, path: String, body: JsonObject? = null): JsonElement? =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) throw ApiException(0, "Keine Server-Adresse eingestellt")
            val requestBody = when {
                body != null -> body.toString().toRequestBody(jsonType)
                method == "GET" -> null
                else -> "{}".toRequestBody(jsonType)
            }
            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/api" + path)
                .method(method, requestBody)
                .apply { token?.let { header("Authorization", "Bearer $it") } }
                .build()
            val response = try {
                http.newCall(request).execute()
            } catch (e: IOException) {
                throw unreachable(e)
            } catch (e: IllegalArgumentException) {
                throw ApiException(0, "Ungültige Server-Adresse")
            }
            response.use { res ->
                val text = res.body.string()
                val json = runCatching { AppJson.parseToJsonElement(text) }.getOrNull()
                if (!res.isSuccessful) {
                    val msg = (json as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull
                    throw ApiException(res.code, msg ?: "Fehler ${res.code}")
                }
                json
            }
        }

    private inline fun <reified T> JsonElement?.decode(): T =
        AppJson.decodeFromJsonElement(this ?: throw ApiException(0, "Leere Antwort"))

    private fun obj(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(
        pairs.filter { it.second != null }.associate { (k, v) ->
            k to when (v) {
                is String -> JsonPrimitive(v)
                is Boolean -> JsonPrimitive(v)
                is Number -> JsonPrimitive(v)
                else -> JsonPrimitive(v.toString())
            }
        }
    )

    // ----- auth -----
    suspend fun config(): ServerConfig = call("GET", "/config").decode()
    suspend fun login(username: String, password: String): AuthResponse =
        call("POST", "/auth/login", obj("username" to username, "password" to password, "client" to "Android")).decode()
    suspend fun register(username: String, password: String, displayName: String?): AuthResponse =
        call("POST", "/auth/register", obj("username" to username, "password" to password,
            "displayName" to displayName?.ifBlank { null }, "client" to "Android")).decode()
    suspend fun logout() { call("POST", "/auth/logout") }
    suspend fun me(): User = call("GET", "/me").decode()
    suspend fun updateDisplayName(name: String): User = call("PATCH", "/me", obj("displayName" to name)).decode()
    suspend fun changePassword(current: String, new: String) {
        call("PATCH", "/me", obj("currentPassword" to current, "newPassword" to new))
    }

    // ----- lists -----
    suspend fun lists(): List<ShoppingList> = call("GET", "/lists").decode()
    suspend fun list(id: Long): ShoppingList = call("GET", "/lists/$id").decode()
    suspend fun createList(name: String): ShoppingList = call("POST", "/lists", obj("name" to name)).decode()
    suspend fun renameList(id: Long, name: String) { call("PATCH", "/lists/$id", obj("name" to name)) }
    suspend fun deleteList(id: Long) { call("DELETE", "/lists/$id") }
    suspend fun leaveList(id: Long) { call("POST", "/lists/$id/leave") }
    suspend fun removeMember(listId: Long, userId: Long) { call("DELETE", "/lists/$listId/members/$userId") }
    suspend fun clearChecked(listId: Long) { call("POST", "/lists/$listId/clear-checked") }

    // ----- items -----
    suspend fun addItem(listId: Long, name: String, spec: String?): Item =
        call("POST", "/lists/$listId/items", obj("name" to name, "spec" to spec?.ifBlank { null })).decode()
    suspend fun setChecked(itemId: Long, checked: Boolean) { call("PATCH", "/items/$itemId", obj("checked" to checked)) }
    suspend fun editItem(itemId: Long, name: String, spec: String) {
        call("PATCH", "/items/$itemId", obj("name" to name, "spec" to spec))
    }
    suspend fun deleteItem(itemId: Long) { call("DELETE", "/items/$itemId") }

    // ----- invitations -----
    suspend fun invitations(): List<Invitation> = call("GET", "/invitations").decode()
    suspend fun accept(id: Long): ShoppingList = call("POST", "/invitations/$id/accept").decode()
    suspend fun decline(id: Long) { call("POST", "/invitations/$id/decline") }
    suspend fun pendingInvitations(listId: Long): List<PendingInvitation> = call("GET", "/lists/$listId/invitations").decode()
    suspend fun invite(listId: Long, username: String): PendingInvitation =
        call("POST", "/lists/$listId/invitations", obj("username" to username)).decode()
    suspend fun cancelInvitation(listId: Long, invId: Long) { call("DELETE", "/lists/$listId/invitations/$invId") }

    // ----- Push -----
    suspend fun pushConfig(): PushConfig = call("GET", "/push/config").decode()
    suspend fun registerPush(fid: String) { call("PUT", "/push/device", obj("fid" to fid)) }
    suspend fun unregisterPush() { call("DELETE", "/push/device") }

    // ---------- App-Updates ----------
    suspend fun latestApp(): AppRelease = call("GET", "/app/latest").decode()

    /** Lädt die neueste APK über den eigenen Server in [dest]. */
    suspend fun downloadApk(dest: java.io.File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/api/app/download")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .build()
        val client = http.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw unreachable(e)
        }
        response.use { res ->
            if (!res.isSuccessful) {
                val msg = runCatching { AppJson.parseToJsonElement(res.body.string()).str("error") }.getOrNull()
                throw ApiException(res.code, msg ?: "Download fehlgeschlagen (${res.code})")
            }
            val body = res.body
            val total = body.contentLength()
            dest.parentFile?.mkdirs()
            val tmp = java.io.File(dest.path + ".part")
            body.byteStream().use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            if (!tmp.renameTo(dest)) throw ApiException(0, "APK konnte nicht gespeichert werden")
        }
    }

    fun webSocketUrl(): String {
        val base = baseUrl.trimEnd('/')
        val ws = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
            else -> base
        }
        return "$ws/api/ws"
    }
}

fun normalizeServerUrl(input: String): String {
    var url = input.trim().trimEnd('/')
    if (url.isNotEmpty() && !url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
    return url
}

/** Helper to read string fields from raw JSON without a model. */
internal fun JsonElement.str(key: String): String? = jsonObject[key]?.jsonPrimitive?.contentOrNull
