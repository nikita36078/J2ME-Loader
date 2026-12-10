package ru.playsoftware.j2meloader.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.playsoftware.j2meloader.data.model.AppItem

@Dao
interface AppDao {
    @Query("SELECT * FROM apps ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AppItem>>

    @Query("SELECT * FROM apps WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): AppItem?

    @Query("SELECT * FROM apps WHERE title = :title AND author = :author LIMIT 1")
    suspend fun getByNameAndVendor(title: String, author: String): AppItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(app: AppItem): Long

    @Update
    suspend fun update(app: AppItem)

    @Delete
    suspend fun delete(app: AppItem)
}
