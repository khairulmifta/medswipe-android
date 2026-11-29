package com.medswipe.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "medswipe_settings")

data class AppSettings(
    val hapticsEnabled: Boolean = true,
    /** Auto-next is optional and OFF by default (guideline 2). */
    val autoNext: Boolean = false,
)

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            hapticsEnabled = p[HAPTICS] ?: true,
            autoNext = p[AUTO_NEXT] ?: false,
        )
    }

    suspend fun setHaptics(enabled: Boolean) {
        store.edit { it[HAPTICS] = enabled }
    }

    suspend fun setAutoNext(enabled: Boolean) {
        store.edit { it[AUTO_NEXT] = enabled }
    }

    private companion object {
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val AUTO_NEXT = booleanPreferencesKey("auto_next")
    }
}
