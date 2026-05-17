package com.guanhua.wupinguanli.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

class SettingsDataStore(private val context: Context) {

    companion object {
        private val KEY_SUPABASE_URL = stringPreferencesKey("supabase_url")
        private val KEY_PUBLISHABLE_KEY = stringPreferencesKey("publishable_key")
        private val KEY_HOUSEHOLD_ID = stringPreferencesKey("household_id")
    }

    data class AppConfig(
        val supabaseUrl: String,
        val publishableKey: String,
        val householdId: String
    )

    val config: Flow<AppConfig?> = context.dataStore.data.map { prefs ->
        val url = prefs[KEY_SUPABASE_URL] ?: return@map null
        val key = prefs[KEY_PUBLISHABLE_KEY] ?: return@map null
        val hid = prefs[KEY_HOUSEHOLD_ID] ?: return@map null
        AppConfig(url, key, hid)
    }

    suspend fun saveConfig(url: String, key: String, householdId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SUPABASE_URL] = url
            prefs[KEY_PUBLISHABLE_KEY] = key
            prefs[KEY_HOUSEHOLD_ID] = householdId
        }
    }

    suspend fun clearConfig() {
        context.dataStore.edit { it.clear() }
    }
}
