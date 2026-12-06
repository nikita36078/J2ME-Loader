/*
 * Playtime tracking helper, used from the ':midlet' emulator process.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package ru.playsoftware.j2meloader.appsdb;

import android.util.Log;

import java.io.File;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.config.Config;

/**
 * Records play sessions into the apps database from the emulator process.
 * The update is a single atomic SQL statement (see {@link AppItemDao#addPlaytime}),
 * so it is safe even if the main process is using the same database.
 *
 * Sessions are queued and written on an IO thread, but the emulator process
 * can be killed at any moment (MidletThread calls Process.killProcess), so
 * {@link #flush()} must be called from a background thread right before the
 * process is terminated to drain the queue synchronously.
 */
public class PlayStats {
	private static final String TAG = PlayStats.class.getSimpleName();

	private static AppDatabase db;
	private static final ConcurrentLinkedQueue<Object[]> pending = new ConcurrentLinkedQueue<>();

	private PlayStats() {
	}

	/**
	 * @param appPath absolute path of the installed app directory
	 * @param deltaMs foreground time of the just-finished session, in ms
	 */
	public static void recordSession(String appPath, long deltaMs) {
		if (appPath == null || deltaMs <= 0) {
			return;
		}
		// 'path' column stores the app dir name relative to the 'converted' dir
		String name = new File(appPath).getName();
		if (name.isEmpty()) {
			return;
		}
		// called from Activity.onPause (main thread): Room forbids main-thread
		// queries, so queue it and hop to an IO thread.
		pending.offer(new Object[]{name, deltaMs});
		Schedulers.io().scheduleDirect(PlayStats::drainPending);
	}

	/**
	 * Synchronous variant, only callable from a background thread.
	 */
	public static void recordSessionSync(String appPath, long deltaMs) {
		if (appPath == null || deltaMs <= 0) {
			return;
		}
		String name = new File(appPath).getName();
		if (name.isEmpty()) {
			return;
		}
		write(name, deltaMs);
	}

	/**
	 * Drains any queued session writes on the calling thread. Must be called
	 * from a background thread before Process.killProcess, otherwise the
	 * async write may never land and the session is lost.
	 */
	public static void flush() {
		if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
			// Room forbids main-thread IO: hop to IO instead
			Schedulers.io().scheduleDirect(PlayStats::drainPending);
			return;
		}
		drainPending();
	}

	private static void drainPending() {
		Object[] entry;
		while ((entry = pending.poll()) != null) {
			write((String) entry[0], (Long) entry[1]);
		}
	}

	private static void write(String name, long deltaMs) {
		synchronized (PlayStats.class) {
			try {
				if (db == null) {
					db = AppDatabase.open(Config.getEmulatorDir() + Config.APPS_DB_NAME);
				}
				int rows = db.appItemDao().addPlaytime(name, deltaMs, System.currentTimeMillis());
				// also accumulate into the per-day totals for the heatmap;
				// INSERT OR IGNORE + UPDATE keeps it compatible with the
				// platform SQLite on API 21 (no upsert support)
				long day = StatsDaily.epochDay(System.currentTimeMillis());
				db.statsDailyDao().insertDay(new StatsDaily(day, 0));
				db.statsDailyDao().addMs(day, deltaMs);
				Log.i(TAG, "recordSession: path=" + name + " deltaMs=" + deltaMs + " rows=" + rows);
			} catch (Exception e) {
				// stats are non-critical: never crash the emulator over them
				Log.w(TAG, "recordSession failed", e);
			}
		}
	}
}
