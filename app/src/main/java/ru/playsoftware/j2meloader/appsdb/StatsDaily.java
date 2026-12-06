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

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.TimeZone;

/**
 * Total play time per calendar day, feeding the dashboard activity heatmap.
 * One row per local day; sessions from both processes accumulate into it.
 * Part of the stats_* table family kept separate from the core apps table.
 */
@Entity(tableName = "stats_daily")
public class StatsDaily {
	/** local calendar day as days since the epoch (see {@link #epochDay}) */
	@PrimaryKey
	private long day;
	private long ms;

	public StatsDaily(long day, long ms) {
		this.day = day;
		this.ms = ms;
	}

	public long getDay() {
		return day;
	}

	public void setDay(long day) {
		this.day = day;
	}

	public long getMs() {
		return ms;
	}

	public void setMs(long ms) {
		this.ms = ms;
	}

	/**
	 * Maps a timestamp to its local calendar day, so sessions around
	 * midnight land in the right cell regardless of the time zone.
	 */
	public static long epochDay(long timeMillis) {
		return Math.floorDiv(timeMillis + TimeZone.getDefault().getOffset(timeMillis),
				24L * 3600 * 1000);
	}

	@NonNull
	@Override
	public String toString() {
		return "StatsDaily{day=" + day + ", ms=" + ms + '}';
	}
}
