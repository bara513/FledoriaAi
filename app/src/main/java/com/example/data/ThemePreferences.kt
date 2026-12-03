package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "munjiz_settings")

class ThemePreferences(context: Context) {
  private val appContext = context.applicationContext
  private val themeKey = stringPreferencesKey("theme_preference")

  val themePreference: Flow<ThemePreference> =
    appContext.settingsDataStore.data.map { prefs ->
      val raw = prefs[themeKey]
      enumValues<ThemePreference>().firstOrNull { it.name == raw } ?: ThemePreference.SYSTEM
    }

  suspend fun setThemePreference(preference: ThemePreference) {
    appContext.settingsDataStore.edit { prefs -> prefs[themeKey] = preference.name }
  }
}
