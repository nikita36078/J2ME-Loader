/*
 * Copyright 2018 Nikita Shakarun
 * Copyright 2020-2023 Yury Kharchenko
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

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Update;
import androidx.sqlite.db.SupportSQLiteQuery;

import java.util.List;

import io.reactivex.Completable;
import io.reactivex.Flowable;
import io.reactivex.Single;
import ru.playsoftware.j2meloader.applist.AppItem;

@Dao
public interface AppItemDao {

	@RawQuery(observedEntities = AppItem.class)
	Flowable<List<AppItem>> getAll(SupportSQLiteQuery query);

	@RawQuery(observedEntities = AppItem.class)
	Single<List<AppItem>> getAllSingle(SupportSQLiteQuery query);

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	Completable insert(AppItem item);

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	Completable insert(List<AppItem> items);

	@Update
	Completable update(AppItem item);

	@Delete
	Completable delete(AppItem item);

	@Delete
	Completable delete(List<AppItem> items);

	@Query("DELETE FROM apps")
	Completable deleteAll();

	@Query("SELECT * FROM apps WHERE title = :name AND author = :vendor")
	AppItem get(String name, String vendor);

	@Query("SELECT * FROM apps WHERE id = :id")
	AppItem get(int id);

	/**
	 * Toggles favorite state and records the moment it was favorited
	 * (reset to 0 when unfavorited), so favorites can be ordered by time.
	 */
	@Query("UPDATE apps SET favorite = :favorite, "
			+ "favoritedAt = CASE WHEN :favorite THEN :now ELSE 0 END WHERE id = :id")
	Completable setFavorite(int id, boolean favorite, long now);

	/**
	 * Accumulate playtime stats directly in SQL, so that writes from the
	 * emulator process and updates from the main process never overwrite
	 * each other with stale entity data.
	 */
	@Query("UPDATE apps SET playtimeMs = playtimeMs + :deltaMs, "
			+ "lastPlayed = :now WHERE path = :path")
	int addPlaytime(String path, long deltaMs, long now);

	/**
	 * Rows installed before the jarSize column existed (value 0), used for
	 * the one-time size backfill run in the background on startup.
	 */
	@Query("SELECT * FROM apps WHERE jarSize = 0")
	List<AppItem> getWithoutJarSize();

	@Query("UPDATE apps SET jarSize = :size, sizeBucket = :bucket WHERE id = :id")
	void updateJarSize(int id, long size, int bucket);

	/**
	 * Source file keys ("lowercase name|size") of all installed apps, used to
	 * instantly skip already installed files at the start of a batch install.
	 */
	@Query("SELECT srcName FROM apps WHERE srcName IS NOT NULL")
	List<String> getSrcNames();

	/**
	 * Rows installed before the installedAt column existed (value 0), used
	 * for the one-time backfill run in the background on startup.
	 */
	@Query("SELECT * FROM apps WHERE installedAt = 0")
	List<AppItem> getWithoutInstalledAt();

	@Query("UPDATE apps SET installedAt = :at WHERE id = :id")
	void updateInstalledAt(int id, long at);
}