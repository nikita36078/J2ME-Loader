package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;

import ru.playsoftware.j2meloader.util.GameStats;

/** Player level, daily challenge and achievements, worked out from the play stats and the arcade scores. */
public final class Progress {
	private Progress() {
	}

	public static final String[] GAMES = {"runner", "snake", "t2048"};

	public static final class Ach {
		public final String id, name, desc;

		Ach(String id, String name, String desc) {
			this.id = id;
			this.name = name;
			this.desc = desc;
		}
	}

	public static final Ach[] ACHS = {
			new Ach("first", "Hello!", "Open your first game"),
			new Ach("col5", "Collector", "Open 5 different games"),
			new Ach("col15", "Big collector", "Open 15 different games"),
			new Ach("st3", "On a roll", "3-day streak"),
			new Ach("st7", "Week warrior", "7-day streak"),
			new Ach("st30", "Unstoppable", "30-day streak"),
			new Ach("hour", "Marathon", "Play for an hour in one day"),
			new Ach("run300", "Speedy blob", "Run 300 m in Blob Dash"),
			new Ach("run1000", "Super speedy", "Run 1000 m in Blob Dash"),
			new Ach("snk15", "Long snek", "Eat 15 hearts in Snek"),
			new Ach("snk40", "Mega snek", "Eat 40 hearts in Snek"),
			new Ach("t512", "Halfway there", "Make 512 in Pop 2048"),
			new Ach("t2048", "Legend", "Make 2048 in Pop 2048"),
			new Ach("lv5", "Level 5", "Reach level 5"),
			new Ach("lv10", "Level 10", "Reach level 10")
	};

	private static SharedPreferences sp(Context c) {
		return PreferenceManager.getDefaultSharedPreferences(c);
	}

	private static String today() {
		return GameStats.dayKey(System.currentTimeMillis());
	}

	// ------------------------------------------------------------ arcade scores
	public static int best(Context c, String game) {
		return sp(c).getInt("arc_best_" + game, 0);
	}

	/** Remembers a finished run: the all-time best and the best of today. Returns true for a new record. */
	public static boolean score(Context c, String game, int score) {
		SharedPreferences p = sp(c);
		SharedPreferences.Editor e = p.edit();
		boolean record = score > p.getInt("arc_best_" + game, 0);
		if (record) e.putInt("arc_best_" + game, score);
		String dk = "arc_day_" + game + "_" + today();
		if (score > p.getInt(dk, 0)) e.putInt(dk, score);
		e.apply();
		return record;
	}

	// ------------------------------------------------------------ level
	public static long xp(Context c) {
		Properties st = GameStats.snapshot(c);
		long ms = 0;
		int collected = 0;
		HashSet<String> days = new HashSet<>();
		for (String k : st.stringPropertyNames()) {
			if (k.startsWith("time_")) {
				ms += GameStats.time(st, k.substring(5));
				if (GameStats.plays(st, k.substring(5)) > 0) collected++;
			} else if (k.startsWith("open_")) {
				days.add(k.substring(5));
			} else if (k.startsWith("day_") && GameStats.day(st, k.substring(4)) > 0) {
				days.add(k.substring(4));
			}
		}
		return ms / 60000 + 15L * days.size() + 10L * collected + sp(c).getInt("arc_bonus", 0);
	}

	public static int level(long xp) {
		return 1 + (int) Math.floor(Math.sqrt(xp / 40.0));
	}

	public static long xpFor(int level) {
		return 40L * (level - 1) * (level - 1);
	}

	/** 0..1 progress inside the current level. */
	public static float levelFraction(long xp) {
		int l = level(xp);
		return (xp - xpFor(l)) / (float) Math.max(1, xpFor(l + 1) - xpFor(l));
	}

	private static void bonus(Context c, int add) {
		SharedPreferences p = sp(c);
		p.edit().putInt("arc_bonus", p.getInt("arc_bonus", 0) + add).apply();
	}

	// ------------------------------------------------------------ daily challenge
	private static final String[] CHALLENGES = {
			"Open 2 different games today",
			"Play for 10 minutes today",
			"Run 100 m in Blob Dash today",
			"Eat 10 hearts in Snek today",
			"Make 256 in Pop 2048 today"};

	public static String challengeText(Context c) {
		return CHALLENGES[Math.abs(today().hashCode()) % CHALLENGES.length];
	}

	private static boolean challengeMet(Context c) {
		Properties st = GameStats.snapshot(c);
		String d = today();
		switch (Math.abs(d.hashCode()) % CHALLENGES.length) {
			case 0: {
				int n = 0;
				for (String k : st.stringPropertyNames()) if (k.startsWith("gopen_") && k.endsWith("_" + d)) n++;
				return n >= 2;
			}
			case 1:
				return GameStats.day(st, d) >= 600000L;
			case 2:
				return sp(c).getInt("arc_day_runner_" + d, 0) >= 100;
			case 3:
				return sp(c).getInt("arc_day_snake_" + d, 0) >= 10;
			default:
				return sp(c).getInt("arc_day_t2048_" + d, 0) >= 256;
		}
	}

	public static boolean challengeDone(Context c) {
		return sp(c).getBoolean("arc_chal_" + today(), false);
	}

	// ------------------------------------------------------------ achievements
	public static boolean unlocked(Context c, String id) {
		return sp(c).getLong("arc_ach_" + id, 0) > 0;
	}

	private static boolean earned(Context c, String id, Properties st, long xp) {
		switch (id) {
			case "first":
			case "col5":
			case "col15": {
				int n = 0;
				for (String k : st.stringPropertyNames()) if (k.startsWith("plays_") && GameStats.plays(st, k.substring(6)) > 0) n++;
				return n >= ("first".equals(id) ? 1 : "col5".equals(id) ? 5 : 15);
			}
			case "st3":
				return GameStats.streak(st, null) >= 3;
			case "st7":
				return GameStats.streak(st, null) >= 7;
			case "st30":
				return GameStats.streak(st, null) >= 30;
			case "hour":
				for (String k : st.stringPropertyNames()) if (k.startsWith("day_") && GameStats.day(st, k.substring(4)) >= 3600000L) return true;
				return false;
			case "run300": return best(c, "runner") >= 300;
			case "run1000": return best(c, "runner") >= 1000;
			case "snk15": return best(c, "snake") >= 15;
			case "snk40": return best(c, "snake") >= 40;
			case "t512": return best(c, "t2048") >= 512;
			case "t2048": return best(c, "t2048") >= 2048;
			case "lv5": return level(xp) >= 5;
			case "lv10": return level(xp) >= 10;
			default: return false;
		}
	}

	/** Awards what was earned since the last check; returns the names of new badges and challenge messages. */
	public static List<String> update(Context c) {
		List<String> news = new ArrayList<>();
		try {
			Properties st = GameStats.snapshot(c);
			if (!challengeDone(c) && challengeMet(c)) {
				sp(c).edit().putBoolean("arc_chal_" + today(), true).apply();
				bonus(c, 40);
				news.add("Daily challenge done! +40 XP");
			}
			long xp = xp(c);
			for (Ach a : ACHS) {
				if (unlocked(c, a.id) || !earned(c, a.id, st, xp)) continue;
				sp(c).edit().putLong("arc_ach_" + a.id, System.currentTimeMillis()).apply();
				bonus(c, 20);
				news.add("Badge: " + a.name + " +20 XP");
			}
		} catch (Throwable ignored) {
		}
		return news;
	}

	public static int unlockedCount(Context c) {
		int n = 0;
		for (Ach a : ACHS) if (unlocked(c, a.id)) n++;
		return n;
	}
}
