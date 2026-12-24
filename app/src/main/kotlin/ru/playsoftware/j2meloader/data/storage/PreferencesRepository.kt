package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "mokia_nostalgia_settings")

enum class SortField(val index: Int, val labelVi: String, val labelEn: String) {
    TITLE(0, "Tên ứng dụng", "Name"),
    AUTHOR(1, "Nhà phát hành", "Vendor"),
    RECENT(2, "Thứ tự cài đặt", "Install order")
}

enum class ShellColor(val id: String) {
    BLACK("black"),
    CYAN("cyan");

    companion object {
        fun fromId(id: String?): ShellColor = entries.find { it.id == id } ?: BLACK
    }
}

enum class CrtMode(val id: String) {
    OFF("off"),
    SUBTLE("subtle"),
    CLASSIC("classic");

    companion object {
        fun fromId(id: String?): CrtMode = entries.find { it.id == id } ?: OFF
    }
}

enum class UiLanguage(val id: String) {
    VI("vi"),
    EN("en");

    companion object {
        fun fromId(id: String?): UiLanguage = entries.find { it.id == id } ?: VI
    }
}

data class AppPreferences(
    val shellColor: ShellColor = ShellColor.BLACK,
    val crtMode: CrtMode = CrtMode.OFF,
    val uiLanguage: UiLanguage = UiLanguage.VI,
    val themeMode: String = "dark",
    val blackBackground: Boolean = false,
    val gridView: Boolean = true,
    val sortField: SortField = SortField.TITLE,
    val sortAscending: Boolean = true,
    val defaultProfile: String = "",
    val keepScreenOn: Boolean = true,
    val vibration: Boolean = true,
    val showStatusBar: Boolean = true,
    val addCutoutArea: Boolean = false,
    val keyphoneMode: Boolean = true,
    val showToolbarInRunner: Boolean = true,
    val screenshotShortcut: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SHELL_COLOR = stringPreferencesKey("pref_shell_color")
        val CRT_MODE = stringPreferencesKey("pref_crt_mode")
        val UI_LANGUAGE = stringPreferencesKey("pref_ui_language")
        val THEME_MODE = stringPreferencesKey("pref_theme")
        val BLACK_BG = booleanPreferencesKey("pref_black_background")
        val GRID_VIEW = booleanPreferencesKey("pref_apps_view_grid")
        val SORT_FIELD = intPreferencesKey("pref_app_sort_field")
        val SORT_ASC = booleanPreferencesKey("pref_app_sort_asc")
        val DEFAULT_PROFILE = stringPreferencesKey("default_profile")
        val KEEP_SCREEN = booleanPreferencesKey("pref_wakelock_switch")
        val VIBRATION = booleanPreferencesKey("pref_vibration_switch")
        val STATUS_BAR = booleanPreferencesKey("pref_statusbar_switch")
        val CUTOUT_AREA = booleanPreferencesKey("pref_add_cutout_area")
        val KEYPHONE = booleanPreferencesKey("pref_keyphone_switch")
        val SHOW_TOOLBAR = booleanPreferencesKey("pref_actionbar_switch")
        val SCREENSHOT_SHORTCUT = booleanPreferencesKey("pref_screenshot_switch")
    }

    val preferencesFlow: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        val fieldIdx = prefs[Keys.SORT_FIELD] ?: 0
        AppPreferences(
            shellColor = ShellColor.fromId(prefs[Keys.SHELL_COLOR]),
            crtMode = CrtMode.fromId(prefs[Keys.CRT_MODE]),
            uiLanguage = UiLanguage.fromId(prefs[Keys.UI_LANGUAGE]),
            themeMode = prefs[Keys.THEME_MODE] ?: "dark",
            blackBackground = prefs[Keys.BLACK_BG] ?: false,
            gridView = prefs[Keys.GRID_VIEW] ?: true,
            sortField = SortField.entries.find { it.index == fieldIdx } ?: SortField.TITLE,
            sortAscending = prefs[Keys.SORT_ASC] ?: true,
            defaultProfile = prefs[Keys.DEFAULT_PROFILE].orEmpty(),
            keepScreenOn = prefs[Keys.KEEP_SCREEN] ?: true,
            vibration = prefs[Keys.VIBRATION] ?: true,
            showStatusBar = prefs[Keys.STATUS_BAR] ?: true,
            addCutoutArea = prefs[Keys.CUTOUT_AREA] ?: false,
            keyphoneMode = prefs[Keys.KEYPHONE] ?: true,
            showToolbarInRunner = prefs[Keys.SHOW_TOOLBAR] ?: true,
            screenshotShortcut = prefs[Keys.SCREENSHOT_SHORTCUT] ?: true
        )
    }

    suspend fun setShellColor(color: ShellColor) {
        context.settingsDataStore.edit { it[Keys.SHELL_COLOR] = color.id }
    }

    suspend fun setCrtMode(mode: CrtMode) {
        context.settingsDataStore.edit { it[Keys.CRT_MODE] = mode.id }
    }

    suspend fun setUiLanguage(language: UiLanguage) {
        context.settingsDataStore.edit { it[Keys.UI_LANGUAGE] = language.id }
    }

    suspend fun setThemeMode(mode: String) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setGridView(grid: Boolean) {
        context.settingsDataStore.edit { it[Keys.GRID_VIEW] = grid }
    }

    suspend fun setSort(field: SortField, ascending: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.SORT_FIELD] = field.index
            it[Keys.SORT_ASC] = ascending
        }
    }

    suspend fun setDefaultProfile(name: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_PROFILE] = name }
    }

    suspend fun setBoolean(key: String, value: Boolean) {
        context.settingsDataStore.edit { prefs ->
            when (key) {
                "keep_screen" -> prefs[Keys.KEEP_SCREEN] = value
                "vibration" -> prefs[Keys.VIBRATION] = value
                "status_bar" -> prefs[Keys.STATUS_BAR] = value
                "cutout_area" -> prefs[Keys.CUTOUT_AREA] = value
                "keyphone" -> prefs[Keys.KEYPHONE] = value
                "show_toolbar" -> prefs[Keys.SHOW_TOOLBAR] = value
                "screenshot" -> prefs[Keys.SCREENSHOT_SHORTCUT] = value
                "black_bg" -> prefs[Keys.BLACK_BG] = value
            }
        }
    }
}
