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

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.util.Log;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class DatabaseBackup {
	private static final String TAG = DatabaseBackup.class.getSimpleName();

	public static final String RESTORE_SUFFIX = ".restore";
	public static final String RESTORE_TEMP_SUFFIX = ".restore.tmp";
	public static final String PRE_RESTORE_SUFFIX = ".pre-restore";

	private static final String WAL_SUFFIX = "-wal";
	private static final String SHM_SUFFIX = "-shm";

	private static final int VACUUM_INTO_MIN_MAJOR = 3;
	private static final int VACUUM_INTO_MIN_MINOR = 27;
	private static final int CHECKPOINT_ATTEMPTS = 3;
	private static final int COPY_BUFFER_SIZE = 8192;

	private DatabaseBackup() {
	}

	public static int createSnapshot(@NonNull File dbFile, @NonNull File target) throws IOException {
		delete(target);
		SQLiteDatabase db;
		try {
			db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
		} catch (SQLiteException e) {
			throw new IOException("Can't open database: " + dbFile, e);
		}
		try {
			if (supportsVacuumInto(db)) {
				vacuumInto(db, target);
			} else {
				copyAfterCheckpoint(db, dbFile, target);
			}
		} catch (RuntimeException e) {
			delete(target);
			throw new IOException("Can't snapshot database", e);
		} finally {
			db.close();
		}
		int version;
		try {
			version = readVersion(target);
			checkIntegrity(target);
		} catch (IOException | RuntimeException e) {
			delete(target);
			throw new IOException("Invalid database snapshot", e);
		}
		if (version <= 0) {
			delete(target);
			throw new IOException("Unexpected database version: " + version);
		}
		return version;
	}

	public static int readVersion(@NonNull File dbFile) throws IOException {
		SQLiteDatabase db;
		try {
			db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
		} catch (SQLiteException e) {
			throw new IOException("Can't open database: " + dbFile, e);
		}
		try (Cursor cursor = db.rawQuery("PRAGMA user_version", null)) {
			return cursor.moveToFirst() ? cursor.getInt(0) : -1;
		} catch (SQLiteException e) {
			throw new IOException("Can't read database version", e);
		} finally {
			db.close();
		}
	}

	public static void checkIntegrity(@NonNull File dbFile) throws IOException {
		SQLiteDatabase db;
		try {
			db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
		} catch (SQLiteException e) {
			throw new IOException("Can't open database: " + dbFile, e);
		}
		try (Cursor cursor = db.rawQuery("PRAGMA quick_check", null)) {
			if (!cursor.moveToFirst() || !"ok".equalsIgnoreCase(cursor.getString(0))) {
				throw new IOException("Database integrity check failed");
			}
		} catch (SQLiteException e) {
			throw new IOException("Can't check database integrity", e);
		} finally {
			db.close();
		}
	}

	public static boolean applyPendingRestore(@NonNull File dbFile) {
		File restore = sidecar(dbFile, RESTORE_SUFFIX);
		if (!restore.isFile()) {
			return false;
		}
		File preRestore = sidecar(dbFile, PRE_RESTORE_SUFFIX);
		delete(preRestore);
		delete(sidecar(preRestore, WAL_SUFFIX));
		delete(sidecar(preRestore, SHM_SUFFIX));

		File wal = sidecar(dbFile, WAL_SUFFIX);
		File shm = sidecar(dbFile, SHM_SUFFIX);
		File preWal = sidecar(preRestore, WAL_SUFFIX);
		File preShm = sidecar(preRestore, SHM_SUFFIX);
		if (dbFile.isFile()) {
			if (!move(wal, preWal)) {
				return false;
			}
			if (!move(shm, preShm)) {
				move(preWal, wal);
				return false;
			}
			if (!dbFile.renameTo(preRestore)) {
				Log.e(TAG, "Can't back up current database: " + dbFile);
				move(preWal, wal);
				move(preShm, shm);
				return false;
			}
		}
		delete(wal);
		delete(shm);
		if (!restore.renameTo(dbFile)) {
			Log.e(TAG, "Can't apply database restore: " + restore);
			if (preRestore.isFile()) {
				//noinspection ResultOfMethodCallIgnored
				preRestore.renameTo(dbFile);
				move(preWal, wal);
				move(preShm, shm);
			}
			return false;
		}
		Log.i(TAG, "Applied database restore from backup");
		return true;
	}

	public static boolean rollbackRestore(@NonNull File dbFile) {
		File preRestore = sidecar(dbFile, PRE_RESTORE_SUFFIX);
		if (!preRestore.isFile()) {
			return false;
		}
		delete(dbFile);
		delete(sidecar(dbFile, WAL_SUFFIX));
		delete(sidecar(dbFile, SHM_SUFFIX));
		if (!preRestore.renameTo(dbFile)) {
			Log.e(TAG, "Can't roll back database restore: " + preRestore);
			return false;
		}
		move(sidecar(preRestore, WAL_SUFFIX), sidecar(dbFile, WAL_SUFFIX));
		move(sidecar(preRestore, SHM_SUFFIX), sidecar(dbFile, SHM_SUFFIX));
		Log.i(TAG, "Rolled back database restore");
		return true;
	}

	private static boolean supportsVacuumInto(SQLiteDatabase db) {
		try (Cursor cursor = db.rawQuery("SELECT sqlite_version()", null)) {
			if (!cursor.moveToFirst()) {
				return false;
			}
			String[] parts = cursor.getString(0).split("\\.");
			int major = Integer.parseInt(parts[0]);
			int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
			return major > VACUUM_INTO_MIN_MAJOR
					|| (major == VACUUM_INTO_MIN_MAJOR && minor >= VACUUM_INTO_MIN_MINOR);
		} catch (RuntimeException e) {
			Log.w(TAG, "Can't detect SQLite version", e);
			return false;
		}
	}

	private static void vacuumInto(SQLiteDatabase db, File target) {
		String path = target.getAbsolutePath().replace("'", "''");
		db.execSQL("VACUUM INTO '" + path + "'");
	}

	private static void copyAfterCheckpoint(SQLiteDatabase db, File dbFile, File target)
			throws IOException {
		for (int i = 0; i < CHECKPOINT_ATTEMPTS && !checkpoint(db); i++) {
			try {
				Thread.sleep(50);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				break;
			}
		}
		db.beginTransactionNonExclusive();
		try {
			copyFile(dbFile, target);
			db.setTransactionSuccessful();
		} finally {
			db.endTransaction();
		}
	}

	private static boolean checkpoint(SQLiteDatabase db) {
		try (Cursor cursor = db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)) {
			if (!cursor.moveToFirst()) {
				return true;
			}
			boolean busy = cursor.getInt(0) != 0;
			if (busy) {
				Log.w(TAG, "WAL checkpoint is busy");
			}
			return !busy;
		}
	}

	private static void copyFile(File source, File target) throws IOException {
		try (InputStream in = new FileInputStream(source);
			 FileOutputStream out = new FileOutputStream(target)) {
			byte[] buffer = new byte[COPY_BUFFER_SIZE];
			int read;
			while ((read = in.read(buffer)) != -1) {
				out.write(buffer, 0, read);
			}
			out.flush();
			out.getFD().sync();
		}
	}

	private static File sidecar(File file, String suffix) {
		return new File(file.getPath() + suffix);
	}

	private static boolean move(File from, File to) {
		if (!from.isFile()) {
			return true;
		}
		delete(to);
		if (from.renameTo(to)) {
			return true;
		}
		Log.e(TAG, "Can't move " + from + " to " + to);
		return false;
	}

	private static void delete(File file) {
		if (file.exists() && !file.delete()) {
			Log.w(TAG, "Can't delete file: " + file);
		}
	}
}
