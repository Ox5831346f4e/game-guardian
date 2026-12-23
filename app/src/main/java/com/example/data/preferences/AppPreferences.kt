package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.x140nDataStore: DataStore<Preferences> by preferencesDataStore(name = "x140n_prefs")

data class UserPrefs(
    val selectedPackage: String = "com.x140n.injector",
    val selectedAppLabel: String = "X140N Injector",
    val activeScriptId: Long? = null,
    val masterEnabled: Boolean = true,
    val lastHttpsUrl: String = "",
    val overlayX: Int = 24,
    val overlayY: Int = 360
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val SELECTED_PACKAGE = stringPreferencesKey("selected_package")
        val SELECTED_APP_LABEL = stringPreferencesKey("selected_app_label")
        val ACTIVE_SCRIPT_ID = longPreferencesKey("active_script_id")
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        val LAST_HTTPS_URL = stringPreferencesKey("last_https_url")
        val OVERLAY_X = intPreferencesKey("overlay_x")
        val OVERLAY_Y = intPreferencesKey("overlay_y")
    }

    val prefs: Flow<UserPrefs> = context.x140nDataStore.data.map { p ->
        UserPrefs(
            selectedPackage = p[Keys.SELECTED_PACKAGE] ?: context.packageName,
            selectedAppLabel = p[Keys.SELECTED_APP_LABEL] ?: "X140N Injector",
            activeScriptId = p[Keys.ACTIVE_SCRIPT_ID]?.takeIf { it > 0L },
            masterEnabled = p[Keys.MASTER_ENABLED] ?: true,
            lastHttpsUrl = p[Keys.LAST_HTTPS_URL] ?: "",
            overlayX = p[Keys.OVERLAY_X] ?: 24,
            overlayY = p[Keys.OVERLAY_Y] ?: 360
        )
    }

    suspend fun setSelectedApp(packageName: String, label: String) {
        context.x140nDataStore.edit { p ->
            p[Keys.SELECTED_PACKAGE] = packageName
            p[Keys.SELECTED_APP_LABEL] = label
        }
    }

    suspend fun setActiveScriptId(id: Long?) {
        context.x140nDataStore.edit { p ->
            p[Keys.ACTIVE_SCRIPT_ID] = id ?: -1L
        }
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        context.x140nDataStore.edit { p ->
            p[Keys.MASTER_ENABLED] = enabled
        }
    }

    suspend fun setLastHttpsUrl(url: String) {
        context.x140nDataStore.edit { p ->
            p[Keys.LAST_HTTPS_URL] = url
        }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        context.x140nDataStore.edit { p ->
            p[Keys.OVERLAY_X] = x
            p[Keys.OVERLAY_Y] = y
        }
    }
}
