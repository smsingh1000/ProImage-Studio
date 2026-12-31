package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "studio_prefs")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode")

    val isDarkMode: Flow<Boolean?> = context.studioDataStore.data.map { prefs ->
        if (prefs.contains(darkModeKey)) prefs[darkModeKey] else null
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }
}
