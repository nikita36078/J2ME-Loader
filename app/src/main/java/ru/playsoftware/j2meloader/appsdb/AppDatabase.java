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
import ru.playsoftware.j2meloader.applist.AppItem;

@Database(entities = {AppItem.class, StatsDaily.class}, version = 7, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

	private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			database.execSQL("ALTER TABLE apps ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0");
			database.execSQL("ALTER TABLE apps ADD COLUMN playtimeMs INTEGER NOT NULL DEFAULT 0");
			database.execSQL("ALTER TABLE apps ADD COLUMN lastPlayed INTEGER NOT NULL DEFAULT 0");
		}
	};

	private static final Migration MIGRATION_2_3 = new Migration(2, 3) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			database.execSQL("ALTER TABLE apps ADD COLUMN favoritedAt INTEGER NOT NULL DEFAULT 0");
		}
	};

	private static final Migration MIGRATION_3_4 = new Migration(3, 4) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			database.execSQL("ALTER TABLE apps ADD COLUMN jarSize INTEGER NOT NULL DEFAULT 0");
			// 4 == SIZE_BUCKET_UNKNOWN: backfilled on next reinstall
			database.execSQL("ALTER TABLE apps ADD COLUMN sizeBucket INTEGER NOT NULL DEFAULT 4");
		}
	};

	private static final Migration MIGRATION_4_5 = new Migration(4, 5) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			// source file name, used to instantly skip already installed
			// files during batch installs; NULL for rows installed before
			// this column existed (backfilled on the next batch pass)
			database.execSQL("ALTER TABLE apps ADD COLUMN srcName TEXT");
		}
	};

	private static final Migration MIGRATION_5_6 = new Migration(5, 6) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			// install timestamp; 0 for rows installed before this column
			// existed (backfilled from the mtime of the installed jar copy)
			database.execSQL("ALTER TABLE apps ADD COLUMN installedAt INTEGER NOT NULL DEFAULT 0");
		}
	};

	private static final Migration MIGRATION_6_7 = new Migration(6, 7) {
		@Override
		public void migrate(@NonNull SupportSQLiteDatabase database) {
			// per-day play totals for the dashboard activity heatmap
			database.execSQL("CREATE TABLE IF NOT EXISTS `stats_daily` ("
					+ "`day` INTEGER NOT NULL, `ms` INTEGER NOT NULL, "
					+ "PRIMARY KEY(`day`))");
		}
	};

	public abstract AppItemDao appItemDao();

	public abstract StatsDailyDao statsDailyDao();

	static synchronized AppDatabase open(String path) {
		return Room.databaseBuilder(EmulatorApplication.getInstance(), AppDatabase.class, path)
				// The database lives on shared storage (fuse). WAL mode needs
				// shared memory (-shm) and advisory locks that fuse does not
				// support (SELinux also denies the required ioctls), so writes
				// made from the ':midlet' process would stay stuck in an
				// un-checkpointed -wal file and never become visible to the
				// main process. The rollback journal used by TRUNCATE mode
				// works reliably on fuse.
				.setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
				.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
						MIGRATION_5_6, MIGRATION_6_7)
				.build();
	}
}
