/*
 * Copyright 2018 Nikita Shakarun
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.appsdb;

import android.annotation.SuppressLint;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.io.File;

import ru.playsoftware.j2meloader.EmulatorApplication;
import ru.playsoftware.j2meloader.applist.AppFolder;
import ru.playsoftware.j2meloader.applist.AppItem;

@Database(entities = {AppItem.class, AppFolder.class}, version = AppDatabase.VERSION,
		exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
	private static final String TAG = AppDatabase.class.getSimpleName();

	public static final int VERSION = 2;

	private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase db) {
			db.execSQL("ALTER TABLE apps ADD COLUMN folderId INTEGER NOT NULL DEFAULT 0");
			db.execSQL("CREATE TABLE IF NOT EXISTS folders (" +
					"id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
					"parentId INTEGER NOT NULL DEFAULT 0, " +
					"name TEXT NOT NULL)");
			db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_folders_parentId_name " +
					"ON folders (parentId, name)");
		}
	};

	public abstract AppItemDao appItemDao();

	public abstract AppFolderDao appFolderDao();

	@SuppressLint("RestrictedApi")
	static synchronized AppDatabase open(String path) {
		File dbFile = new File(path);
		boolean restored = DatabaseBackup.applyPendingRestore(dbFile);
		AppDatabase database = create(path);
		if (restored) {
			try {
				// Open to verify the restored database before the app starts using it
				database.getOpenHelper().getWritableDatabase();
			} catch (RuntimeException e) {
				Log.e(TAG, "Can't open restored database", e);
				closeQuietly(database);
				if (!DatabaseBackup.rollbackRestore(dbFile)) {
					throw e;
				}
				database = create(path);
			}
		}
		return database;
	}

	private static AppDatabase create(String path) {
		return Room.databaseBuilder(EmulatorApplication.getInstance(), AppDatabase.class, path)
				.addMigrations(MIGRATION_1_2)
				.fallbackToDestructiveMigration(true)
				.build();
	}

	private static void closeQuietly(AppDatabase database) {
		try {
			database.close();
		} catch (RuntimeException e) {
			Log.w(TAG, "Can't close database", e);
		}
	}
}
