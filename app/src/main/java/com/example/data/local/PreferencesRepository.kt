package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.GraphicsConfig
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.apkadePrefs: DataStore<Preferences> by preferencesDataStore(name = "apkade_prefs")

data class UserPreferences(
    val languageTag: String = "system",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultGraphics: GraphicsConfig = GraphicsConfig(),
)

class PreferencesRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val preferences: Flow<UserPreferences> = context.apkadePrefs.data.map { prefs ->
        val lang = prefs[KEY_LANGUAGE] ?: "system"
        val theme = prefs[KEY_THEME]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.DARK
        val gfx = prefs[KEY_DEFAULT_GRAPHICS]?.let { raw ->
            runCatching { json.decodeFromString<GraphicsConfig>(raw) }.getOrNull()
        } ?: GraphicsConfig()
        UserPreferences(
            languageTag = lang,
            themeMode = theme,
            defaultGraphics = gfx,
        )
    }

    suspend fun setLanguageTag(tag: String) {
        context.apkadePrefs.edit { it[KEY_LANGUAGE] = tag }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.apkadePrefs.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setDefaultGraphics(graphics: GraphicsConfig) {
        context.apkadePrefs.edit { it[KEY_DEFAULT_GRAPHICS] = json.encodeToString(graphics) }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language_tag")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_DEFAULT_GRAPHICS = stringPreferencesKey("default_graphics")

        val supportedLanguages = listOf(
            "system" to null,
            "ar" to "العربية",
            "en" to "English",
            "fr" to "Français",
            "es" to "Español",
            "tr" to "Türkçe",
        )
    }
}
