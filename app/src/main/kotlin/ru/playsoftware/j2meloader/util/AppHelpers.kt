package ru.playsoftware.j2meloader.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.MainActivity
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.AppItem
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import java.io.File

object AppHelpers {
    const val EXTRA_LAUNCH_APP_ID = "launch_app_id"

    fun requestAppShortcut(context: Context, item: AppItem): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val appsDir = WorkDirManager.getAppsDir(context)
        val iconFile = item.getIconFile(appsDir)
        val bitmap = iconFile?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.absolutePath) }
        val icon = if (bitmap != null) {
            IconCompat.createWithBitmap(bitmap)
        } else {
            IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_LAUNCH_APP_ID, item.id)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "midlet_${item.id}")
            .setShortLabel(item.title.take(24))
            .setIcon(icon)
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    suspend fun writeDiagnosticLog(context: Context): File = withContext(Dispatchers.IO) {
        val logFile = File(WorkDirManager.getWorkDir(context), "log.txt")
        val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time"))
        val output = process.inputStream.bufferedReader().use { it.readText() }
        logFile.writeText(output)
        logFile
    }
}
