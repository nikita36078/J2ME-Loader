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

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import ru.playsoftware.j2meloader.EmulatorApplication;
import ru.playsoftware.j2meloader.applist.AppFolder;
import ru.playsoftware.j2meloader.applist.AppItem;

@Database(entities = {AppItem.class, AppFolder.class}, version = 2, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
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

	static synchronized AppDatabase open(String path) {
		return Room.databaseBuilder(EmulatorApplication.getInstance(), AppDatabase.class, path)
				.addMigrations(MIGRATION_1_2)
				.build();
	}
}
