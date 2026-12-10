package ru.playsoftware.j2meloader.ui.navigation

import android.net.Uri

object AppRoutes {
    const val LIBRARY = "library"
    const val PROFILES = "profiles"
    const val SETTINGS = "settings"
    const val BACKUP = "backup"

    const val CONFIG_PATTERN = "config?appPath={appPath}&profileName={profileName}&appTitle={appTitle}&appId={appId}"
    const val KEY_CODES_PATTERN = "key_codes?appPath={appPath}&profileName={profileName}"
    const val KEY_MAPPER_PATTERN = "key_mapper?appPath={appPath}&profileName={profileName}"
    const val KEYBOARD_LAYOUT_PATTERN = "keyboard_layout?appPath={appPath}&profileName={profileName}"
    const val CONFIG_FILES_PATTERN = "config_files/{kind}"
    const val RUNNER_PATTERN = "runner/{appId}"

    fun configForApp(appId: Int, appPath: String, appTitle: String): String =
        "config?appPath=${Uri.encode(appPath)}&profileName=&appTitle=${Uri.encode(appTitle)}&appId=$appId"

    fun configForProfile(profileName: String): String =
        "config?appPath=&profileName=${Uri.encode(profileName)}&appTitle=${Uri.encode(profileName)}&appId=-1"

    fun keyCodes(appPath: String, profileName: String): String =
        "key_codes?appPath=${Uri.encode(appPath)}&profileName=${Uri.encode(profileName)}"

    fun keyMapper(appPath: String, profileName: String): String =
        "key_mapper?appPath=${Uri.encode(appPath)}&profileName=${Uri.encode(profileName)}"

    fun keyboardLayout(appPath: String, profileName: String): String =
        "keyboard_layout?appPath=${Uri.encode(appPath)}&profileName=${Uri.encode(profileName)}"

    fun configFiles(kind: String): String = "config_files/$kind"

    fun runner(appId: Int): String = "runner/$appId"
}
