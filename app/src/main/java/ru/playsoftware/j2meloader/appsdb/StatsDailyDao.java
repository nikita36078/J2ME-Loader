/*
 * Copyright 2026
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
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface StatsDailyDao {

	/**
	 * Accumulate a session into its calendar-day row. Split into an
	 * INSERT OR IGNORE + UPDATE pair because the platform SQLite on
	 * API 21 predates "ON CONFLICT DO UPDATE" upserts.
	 */
	@Insert(onConflict = OnConflictStrategy.IGNORE)
	void insertDay(StatsDaily day);

	@Query("UPDATE stats_daily SET ms = ms + :deltaMs WHERE day = :day")
	void addMs(long day, long deltaMs);

	@Query("SELECT * FROM stats_daily WHERE day >= :sinceDay")
	List<StatsDaily> getSince(long sinceDay);
}
