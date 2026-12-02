package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Settings owned by the game process (control layouts, gamepad options). They live in their own
 * file so the launcher process never overwrites them.
 */
public final class PadPrefs {
	private PadPrefs() {
	}

	public static SharedPreferences get(Context c) {
		return c.getApplicationContext().getSharedPreferences("pad_layout", Context.MODE_PRIVATE);
	}
}
