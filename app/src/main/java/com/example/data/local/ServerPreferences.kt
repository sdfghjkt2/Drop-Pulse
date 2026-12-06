package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ServerConfigPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "droppulse_prefs")

class ServerPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val POLL_INTERVAL = intPreferencesKey("poll_interval_seconds")
        val SSE_ENABLED = booleanPreferencesKey("sse_enabled")
        val NOTIFIED_ALERT_IDS = stringSetPreferencesKey("notified_alert_ids")
    }

    val configFlow: Flow<ServerConfigPrefs> = context.dataStore.data.map { prefs ->
        ServerConfigPrefs(
            serverUrl = normalizeBaseUrl(prefs[Keys.SERVER_URL] ?: ServerConfigPrefs.DEFAULT_SERVER_URL),
            pollIntervalSeconds = (prefs[Keys.POLL_INTERVAL] ?: 60).coerceIn(15, 3600),
            sseEnabled = prefs[Keys.SSE_ENABLED] ?: true
        )
    }

    suspend fun getCurrentConfig(): ServerConfigPrefs = configFlow.first()

    suspend fun saveServerUrl(url: String) {
        val normalized = normalizeBaseUrl(url)
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = normalized
        }
    }

    suspend fun savePollInterval(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.POLL_INTERVAL] = seconds.coerceIn(15, 3600)
        }
    }

    suspend fun saveSseEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SSE_ENABLED] = enabled
        }
    }

    suspend fun hasNotifiedAlert(alertId: String): Boolean {
        val ids = context.dataStore.data.first()[Keys.NOTIFIED_ALERT_IDS] ?: emptySet()
        return ids.contains(alertId)
    }

    suspend fun markAlertNotified(alertId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.NOTIFIED_ALERT_IDS]?.toMutableSet() ?: mutableSetOf()
            current.add(alertId)
            // Keep bounded to most recent 150 IDs
            val trimmed = if (current.size > 150) current.toList().takeLast(150).toSet() else current
            prefs[Keys.NOTIFIED_ALERT_IDS] = trimmed
        }
    }

    companion object {
        fun normalizeBaseUrl(raw: String): String {
            var trimmed = raw.trim().removeSuffix("/")
            if (trimmed.isEmpty()) return ServerConfigPrefs.DEFAULT_SERVER_URL
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                val isLocal = trimmed.startsWith("localhost") ||
                    trimmed.startsWith("127.") ||
                    trimmed.startsWith("10.") ||
                    trimmed.startsWith("192.168.")
                trimmed = if (isLocal) "http://$trimmed" else "https://$trimmed"
            }
            return trimmed
        }
    }
}
