package ru.playsoftware.j2meloader.ui.navigation

import android.net.Uri

object Routes {
    const val LIBRARY = "library"
    const val PROFILES = "profiles"
    const val SETTINGS = "settings"
    const val BACKUP = "backup"
    const val CONFIG_APP = "config_app/{appId}"
    const val CONFIG_PROFILE = "config_profile/{profileName}"
    const val RUNNER = "runner/{appId}"

    fun configApp(appId: Int): String = "config_app/$appId"
    fun configProfile(profileName: String): String = "config_profile/${Uri.encode(profileName)}"
    fun runner(appId: Int): String = "runner/$appId"
}
