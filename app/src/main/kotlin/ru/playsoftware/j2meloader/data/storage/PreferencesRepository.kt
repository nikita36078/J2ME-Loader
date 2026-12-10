package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "j2me_loader_prefs")

enum class AppsViewMode { GRID, LIST }

enum class AppSortField { NAME, AUTHOR, VERSION }

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

data class GlobalSettings(
    val appsViewMode: AppsViewMode = AppsViewMode.GRID,
    val sortField: AppSortField = AppSortField.NAME,
    val sortDescending: Boolean = false,
    val defaultProfile: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val blackBackground: Boolean = false,
    val keepScreenOn: Boolean = false,
    val showActionBar: Boolean = true,
    val showStatusBar: Boolean = false,
    val addCutoutArea: Boolean = false,
    val vibrationEnabled: Boolean = true,
    val rawScreenshotMode: Boolean = false,
    val customResolutionPresets: Set<String> = emptySet()
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val APPS_VIEW = intPreferencesKey("apps_view")
        val SORT_FIELD = intPreferencesKey("sort_field")
        val SORT_DESC = booleanPreferencesKey("sort_desc")
        val DEFAULT_PROFILE = stringPreferencesKey("default_profile")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val BLACK_BG = booleanPreferencesKey("black_background")
        val KEEP_SCREEN = booleanPreferencesKey("keep_screen")
        val SHOW_ACTION_BAR = booleanPreferencesKey("show_action_bar")
        val SHOW_STATUS_BAR = booleanPreferencesKey("show_status_bar")
        val ADD_CUTOUT = booleanPreferencesKey("add_cutout_area")
        val VIBRATION = booleanPreferencesKey("vibration_enabled")
        val RAW_SCREENSHOT = booleanPreferencesKey("raw_screenshot_mode")
        val CUSTOM_RESOLUTIONS = stringSetPreferencesKey("custom_resolutions")
    }

    val settingsFlow: Flow<GlobalSettings> = context.dataStore.data.map { prefs ->
        GlobalSettings(
            appsViewMode = if ((prefs[Keys.APPS_VIEW] ?: 0) == 1) AppsViewMode.LIST else AppsViewMode.GRID,
            sortField = AppSortField.entries.getOrElse(prefs[Keys.SORT_FIELD] ?: 0) { AppSortField.NAME },
            sortDescending = prefs[Keys.SORT_DESC] ?: false,
            defaultProfile = prefs[Keys.DEFAULT_PROFILE]?.takeIf { it.isNotBlank() },
            themeMode = AppThemeMode.entries.getOrElse(prefs[Keys.THEME_MODE] ?: 0) { AppThemeMode.SYSTEM },
            blackBackground = prefs[Keys.BLACK_BG] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN] ?: false,
            showActionBar = prefs[Keys.SHOW_ACTION_BAR] ?: true,
            showStatusBar = prefs[Keys.SHOW_STATUS_BAR] ?: false,
            addCutoutArea = prefs[Keys.ADD_CUTOUT] ?: false,
            vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
            rawScreenshotMode = prefs[Keys.RAW_SCREENSHOT] ?: false,
            customResolutionPresets = prefs[Keys.CUSTOM_RESOLUTIONS] ?: emptySet()
        )
    }

    suspend fun toggleAppsViewMode() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.APPS_VIEW] ?: 0
            prefs[Keys.APPS_VIEW] = if (current == 0) 1 else 0
        }
    }

    suspend fun setSort(field: AppSortField) {
        context.dataStore.edit { prefs ->
            val currentField = prefs[Keys.SORT_FIELD] ?: 0
            val currentDesc = prefs[Keys.SORT_DESC] ?: false
            if (currentField == field.ordinal) {
                prefs[Keys.SORT_DESC] = !currentDesc
            } else {
                prefs[Keys.SORT_FIELD] = field.ordinal
                prefs[Keys.SORT_DESC] = false
            }
        }
    }

    suspend fun setDefaultProfile(name: String?) {
        context.dataStore.edit { prefs ->
            if (name.isNullOrBlank()) prefs.remove(Keys.DEFAULT_PROFILE)
            else prefs[Keys.DEFAULT_PROFILE] = name
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.ordinal }
    }

    suspend fun setBlackBackground(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLACK_BG] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN] = enabled }
    }

    suspend fun setShowActionBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_ACTION_BAR] = enabled }
    }

    suspend fun setShowStatusBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_STATUS_BAR] = enabled }
    }

    suspend fun setAddCutoutArea(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ADD_CUTOUT] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VIBRATION] = enabled }
    }

    suspend fun setRawScreenshotMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RAW_SCREENSHOT] = enabled }
    }

    suspend fun addCustomResolution(preset: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_RESOLUTIONS] ?: emptySet()
            prefs[Keys.CUSTOM_RESOLUTIONS] = current + preset
        }
    }

    suspend fun updateCustomResolution(oldPreset: String, newPreset: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_RESOLUTIONS] ?: emptySet()).toMutableSet()
            current.remove(oldPreset)
            current.add(newPreset)
            prefs[Keys.CUSTOM_RESOLUTIONS] = current
        }
    }

    suspend fun deleteCustomResolution(preset: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_RESOLUTIONS] ?: emptySet()).toMutableSet()
            current.remove(preset)
            prefs[Keys.CUSTOM_RESOLUTIONS] = current
        }
    }
}
