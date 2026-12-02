package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings and layout formats carry a version; each step upgrades old data once so a rename never resets users. */
public final class Migrations {
	public static final int CURRENT = 1;

	private Migrations() {
	}

	public static void run(Context c) {
		try {
			SharedPreferences p = c.getApplicationContext().getSharedPreferences("schema", Context.MODE_PRIVATE);
			int v = p.getInt("version", 0);
			if (v >= CURRENT) return;
			// v0 -> v1: first versioned release, nothing to convert yet. Add "if (v < 2) { ... }" blocks here later.
			p.edit().putInt("version", CURRENT).apply();
		} catch (Throwable ignored) {
		}
	}
}
