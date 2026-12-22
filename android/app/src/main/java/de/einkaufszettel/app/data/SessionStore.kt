package de.einkaufszettel.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "session")

data class StoredSession(val serverUrl: String, val token: String?, val userJson: String?) {
    /** Kennung von Server und Konto, null wenn abgemeldet. Artikelnummern gelten nur zusammen mit ihr. */
    val account: String?
        get() {
            if (token == null || serverUrl.isBlank()) return null
            val user = userJson?.let { runCatching { AppJson.decodeFromString(User.serializer(), it) }.getOrNull() }
            return user?.let { "$serverUrl#${it.id}" }
        }
}

/** Persists server address, session token and the logged-in user. */
class SessionStore(private val context: Context) {
    private val serverKey = stringPreferencesKey("server_url")
    private val tokenKey = stringPreferencesKey("token")
    private val userKey = stringPreferencesKey("user")
    private val themeKey = stringPreferencesKey("theme")

    /** "system", "light" or "dark" */
    val themeMode: Flow<String> = context.dataStore.data.map { it[themeKey] ?: "system" }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[themeKey] = mode }
    }

    suspend fun load(): StoredSession {
        val p = context.dataStore.data.first()
        return StoredSession(p[serverKey].orEmpty(), p[tokenKey], p[userKey])
    }

    suspend fun save(serverUrl: String, token: String, user: User) {
        context.dataStore.edit {
            it[serverKey] = serverUrl
            it[tokenKey] = token
            it[userKey] = AppJson.encodeToString(User.serializer(), user)
        }
    }

    suspend fun saveUser(user: User) {
        context.dataStore.edit { it[userKey] = AppJson.encodeToString(User.serializer(), user) }
    }

    suspend fun clearToken() {
        context.dataStore.edit {
            it.remove(tokenKey)
            it.remove(userKey)
        }
    }
}
