package com.example.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val labelBn: String) {
    SYSTEM("সিস্টেম ডিফল্ট"),
    LIGHT("লাইট মোড"),
    DARK("ডার্ক মোড");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

private val Context.wardDataStore by preferencesDataStore(name = "ward6_preferences")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
    private val selectedAreaKey = stringPreferencesKey("selected_area_code")
    private val maskedDisplayKey = booleanPreferencesKey("masked_display_enabled")

    val themeMode: Flow<ThemeMode> = context.wardDataStore.data.map { prefs ->
        ThemeMode.fromRaw(prefs[themeModeKey])
    }

    val onboardingCompleted: Flow<Boolean> = context.wardDataStore.data.map { prefs ->
        prefs[onboardingDoneKey] ?: false
    }

    val selectedAreaCode: Flow<String?> = context.wardDataStore.data.map { prefs ->
        prefs[selectedAreaKey]
    }

    val maskedDisplayEnabled: Flow<Boolean> = context.wardDataStore.data.map { prefs ->
        prefs[maskedDisplayKey] ?: true
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.wardDataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.wardDataStore.edit { it[onboardingDoneKey] = done }
    }

    suspend fun setSelectedAreaCode(code: String?) {
        context.wardDataStore.edit {
            if (code == null) it.remove(selectedAreaKey) else it[selectedAreaKey] = code
        }
    }

    suspend fun setMaskedDisplayEnabled(enabled: Boolean) {
        context.wardDataStore.edit { it[maskedDisplayKey] = enabled }
    }
}
