package ru.playsoftware.j2meloader.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.File

@Entity(
    tableName = "apps",
    indices = [Index(value = ["path"], unique = true)]
)
data class AppItem(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val path: String,
    val title: String,
    val author: String,
    val version: String,
    val imagePath: String? = null
) {
    fun getAppDir(appsRootDir: File): File = File(appsRootDir, path)

    fun getIconFile(appsRootDir: File): File? =
        imagePath?.let { File(appsRootDir, it.trimStart('/')) }
}
