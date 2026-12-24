/*
 * Copyright 2026 Nikita Shakarun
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
import androidx.room.Query;

import java.util.List;

import io.reactivex.Completable;
import io.reactivex.Flowable;
import ru.playsoftware.j2meloader.applist.AppFolder;

@Dao
public interface AppFolderDao {

	@Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
	Flowable<List<AppFolder>> getAll();

	@Insert
	Completable insert(AppFolder folder);

	@Query("UPDATE folders SET name = :name WHERE id = :id")
	Completable rename(int id, String name);

	@Delete
	Completable delete(AppFolder folder);

	@Query("DELETE FROM folders WHERE id = :id")
	void deleteById(int id);
}
