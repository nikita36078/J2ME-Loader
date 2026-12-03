package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import androidx.preference.PreferenceManager;

import java.util.HashSet;
import java.util.Map;
import java.util.Properties;

import ru.playsoftware.j2meloader.util.GameStats;

/** Small cached numbers for the home screen widgets (last game, streaks). */
final class HomeData {
	static String recentTitle = "";
	static Bitmap recentIcon;
	static int bestStreak, activeCount;
	private static long at;

	private HomeData() {
	}

	static void refresh(Context c) {
		long now = System.currentTimeMillis();
		if (now - at < 20000) return;
		at = now;
		try {
			SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(c);
			long best = 0;
			String bk = null;
			for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
				if (!e.getKey().startsWith("gtitle_") || !(e.getValue() instanceof String)) continue;
				String k = e.getKey().substring(7);
				long lp = Math.max(sp.getLong("lp_" + k, 0), sp.getLong("lp_" + e.getValue().toString().replace(' ', '_'), 0));
				if (lp > best) {
					best = lp;
					bk = k;
				}
			}
			recentTitle = bk == null ? "" : GameApps.titleOf(sp, bk);
			recentIcon = bk == null ? null : GameApps.iconOf(sp, bk);
			Properties st = GameStats.snapshot(c);
			HashSet<String> seen = new HashSet<>();
			int top = 0, act = 0;
			for (String k : st.stringPropertyNames()) {
				if (!k.startsWith("time_")) continue;
				String g = k.substring(5);
				if (!seen.add(GameApps.titleOf(sp, g).toLowerCase())) continue;
				int[] info = GameStats.streakInfo(c, st, g);
				top = Math.max(top, info[0]);
				if (info[0] > 0 && info[1] == 1) act++;
			}
			bestStreak = top;
			activeCount = act;
		} catch (Throwable ignored) {
		}
	}
}
