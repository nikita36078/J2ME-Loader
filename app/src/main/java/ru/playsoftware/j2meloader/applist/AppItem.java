/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2018 Nikita Shakarun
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

package ru.playsoftware.j2meloader.applist;

import android.content.Context;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;

@Entity(tableName = "apps", indices = {@Index(value = {"path"}, unique = true)})
public class AppItem {
	/** size bucket: under 300 KiB */
	public static final int SIZE_BUCKET_SMALL = 0;
	/** 300 KiB .. 500 KiB */
	public static final int SIZE_BUCKET_MEDIUM = 1;
	/** 500 KiB .. 1 MiB */
	public static final int SIZE_BUCKET_LARGE = 2;
	/** over 1 MiB */
	public static final int SIZE_BUCKET_HUGE = 3;
	/** not recorded (installed before this field existed) */
	public static final int SIZE_BUCKET_UNKNOWN = 4;

	@PrimaryKey(autoGenerate = true)
	private int id;
	private String imagePath;
	private String title;
	private final String author;
	private final String version;
	private final String path;
	private boolean favorite;
	private long favoritedAt;
	private long playtimeMs;
	private long lastPlayed;
	private long jarSize;
	private int sizeBucket = SIZE_BUCKET_UNKNOWN;
	/** lower-case display name of the source JAR/JAD the app was installed from */
	private String srcName;
	/** when the app was first installed (epoch millis); 0 = unknown,
	 * backfilled from the mtime of the installed jar copy */
	private long installedAt;

	public long getInstalledAt() {
		return installedAt;
	}

	public void setInstalledAt(long installedAt) {
		this.installedAt = installedAt;
	}

	public String getSrcName() {
		return srcName;
	}

	public void setSrcName(String srcName) {
		this.srcName = srcName;
	}

	public AppItem(String path, String title, String author, String version) {
		this.path = path;
		this.title = title;
		this.author = author;
		this.version = version;
	}

	public int getId() {
		return id;
	}

	public void setId(int id) {
		this.id = id;
	}

	public String getPath() {
		return path;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getImagePath() {
		return imagePath;
	}

	public void setImagePath(String imagePath) {
		this.imagePath = imagePath;
	}

	public String getAuthor() {
		return author;
	}

	public String getVersion() {
		return version;
	}

	public String getPathExt() {
		return Config.getAppDir() + path;
	}

	public void setImagePathExt(String imagePath) {
		if (imagePath.length() > 0 && imagePath.charAt(0) != '/') {
			imagePath = "/" + imagePath;
		}
		this.imagePath = path + imagePath;
	}

	public String getImagePathExt() {
		if (imagePath == null) {
			return null;
		}
		return Config.getAppDir() + imagePath;
	}

	public boolean isFavorite() {
		return favorite;
	}

	public void setFavorite(boolean favorite) {
		this.favorite = favorite;
	}

	public long getFavoritedAt() {
		return favoritedAt;
	}

	public void setFavoritedAt(long favoritedAt) {
		this.favoritedAt = favoritedAt;
	}

	public long getPlaytimeMs() {
		return playtimeMs;
	}

	public void setPlaytimeMs(long playtimeMs) {
		this.playtimeMs = playtimeMs;
	}

	public long getLastPlayed() {
		return lastPlayed;
	}

	public void setLastPlayed(long lastPlayed) {
		this.lastPlayed = lastPlayed;
	}

	public long getJarSize() {
		return jarSize;
	}

	public int getSizeBucket() {
		return sizeBucket;
	}

	/**
	 * Records the original (downloaded) JAR size and derives the size bucket
	 * used by the category browsing view.
	 */
	public void setJarSize(long jarSize) {
		this.jarSize = jarSize;
		if (jarSize <= 0) {
			this.sizeBucket = SIZE_BUCKET_UNKNOWN;
		} else if (jarSize < 300 * 1024L) {
			this.sizeBucket = SIZE_BUCKET_SMALL;
		} else if (jarSize < 500 * 1024L) {
			this.sizeBucket = SIZE_BUCKET_MEDIUM;
		} else if (jarSize < 1024 * 1024L) {
			this.sizeBucket = SIZE_BUCKET_LARGE;
		} else {
			this.sizeBucket = SIZE_BUCKET_HUGE;
		}
	}

	public void setSizeBucket(int sizeBucket) {
		this.sizeBucket = sizeBucket;
	}

	/**
	 * @return a human readable JAR size, e.g. "412 KB" or "1.8 MB", null if unknown
	 */
	public String getJarSizeText() {
		if (jarSize <= 0) {
			return null;
		}
		if (jarSize < 1024L) {
			return jarSize + " B";
		}
		if (jarSize < 1024L * 1024L) {
			return Math.round(jarSize / 1024.0) + " KB";
		}
		double mb = jarSize / (1024.0 * 1024.0);
		return (mb >= 10 ? Math.round(mb) : Math.round(mb * 10) / 10.0) + " MB";
	}

	/**
	 * @return a human readable playtime string, e.g. "1h 23m" or "45m" or "<1m"
	 */
	public String getPlaytimeText() {
		if (playtimeMs <= 0) {
			return null;
		}
		long minutes = playtimeMs / 60000;
		if (minutes == 0) {
			return "<1m";
		}
		long hours = minutes / 60;
		minutes %= 60;
		if (hours > 0) {
			return hours + "h " + minutes + "m";
		}
		return minutes + "m";
	}

	public String getAuthorExt(Context context) {
		return context.getString(R.string.author) + author;
	}

	public String getVersionExt(Context context) {
		return context.getString(R.string.version) + version;
	}

}
