package ru.playsoftware.j2meloader.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "apps",
    indices = [Index(value = ["path"], unique = true)]
)
data class AppItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val imagePath: String? = null,
    val title: String,
    val author: String = "",
    val version: String = "",
    val path: String,
    @ColumnInfo(defaultValue = "0")
    val folderId: Int = 0
)

@Entity(
    tableName = "folders",
    indices = [Index(value = ["parentId", "name"], unique = true)]
)
data class AppFolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val parentId: Int = 0,
    val name: String
)

@Dao
interface AppItemDao {
    @Query("SELECT * FROM apps ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AppItemEntity>>

    @Query("SELECT * FROM apps")
    suspend fun getAll(): List<AppItemEntity>

    @Query("SELECT * FROM apps WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): AppItemEntity?

    @Query("SELECT * FROM apps WHERE path = :path LIMIT 1")
    suspend fun getByPath(path: String): AppItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AppItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AppItemEntity>)

    @Update
    suspend fun update(item: AppItemEntity)

    @Query("UPDATE apps SET title = :title WHERE id = :id")
    suspend fun rename(id: Int, title: String)

    @Query("UPDATE apps SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Int>, folderId: Int)

    @Query("UPDATE apps SET folderId = 0 WHERE folderId = :folderId")
    suspend fun detachFromFolder(folderId: Int)

    @Delete
    suspend fun delete(items: List<AppItemEntity>)

    @Query("DELETE FROM apps")
    suspend fun deleteAll()
}

@Dao
interface AppFolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AppFolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun getAll(): List<AppFolderEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(folder: AppFolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(folders: List<AppFolderEntity>)

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Int, name: String)

    @Delete
    suspend fun delete(folder: AppFolderEntity)

    @Query("DELETE FROM folders")
    suspend fun deleteAll()
}

@Database(
    entities = [AppItemEntity::class, AppFolderEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appItemDao(): AppItemDao
    abstract fun appFolderDao(): AppFolderDao

    companion object {
        const val DB_NAME = "mokia_nostalgia_apps.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
