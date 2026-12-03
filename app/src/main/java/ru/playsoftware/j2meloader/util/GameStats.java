package ru.playsoftware.j2meloader.util;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

/** Play time and launch count per game, written by the game process and read by the launcher. */
public final class GameStats {
	private GameStats() {
	}

	private static File file(Context c) {
		return new File(c.getApplicationContext().getFilesDir(), "stats.properties");
	}

	public static Properties snapshot(Context c) {
		return load(c);
	}

	private static Properties load(Context c) {
		Properties p = new Properties();
		File f = file(c);
		if (f.isFile()) {
			try (FileInputStream in = new FileInputStream(f)) {
				p.load(in);
			} catch (Exception ignored) {
			}
		}
		return p;
	}

	/** Writes to a temporary file and renames it, so a crash can never leave a half-written stats file. */
	private static void save(Context c, Properties p) {
		File f = file(c);
		File tmp = new File(f.getPath() + ".tmp");
		try (FileOutputStream out = new FileOutputStream(tmp)) {
			p.store(out, null);
			out.getFD().sync();
		} catch (Exception e) {
			//noinspection ResultOfMethodCallIgnored
			tmp.delete();
			return;
		}
		if (!tmp.renameTo(f)) {
			//noinspection ResultOfMethodCallIgnored
			f.delete();
			//noinspection ResultOfMethodCallIgnored
			tmp.renameTo(f);
		}
	}

	/** Read, change and write the stats while holding a file lock (the game and the launcher are separate processes). */
	private static synchronized void mutate(Context c, java.util.function.Consumer<Properties> change) {
		java.io.RandomAccessFile raf = null;
		java.nio.channels.FileLock lock = null;
		try {
			raf = new java.io.RandomAccessFile(new File(file(c).getPath() + ".lock"), "rw");
			lock = raf.getChannel().lock();
		} catch (Exception ignored) {
		}
		try {
			Properties p = load(c);
			change.accept(p);
			save(c, p);
		} finally {
			try {
				if (lock != null) lock.release();
				if (raf != null) raf.close();
			} catch (Exception ignored) {
			}
		}
	}

	public static void addPlay(Context c, String key) {
		mutate(c, p -> {
			p.setProperty("plays_" + key, String.valueOf(plays(p, key) + 1));
			markOpened(p, key, dayKey(System.currentTimeMillis()));
			// lists of games and streaks are built from time_ keys, so a game opened just now must have one
			if (p.getProperty("time_" + key) == null) p.setProperty("time_" + key, "0");
		});
	}

	public static void addTime(Context c, String key, long ms) {
		if (ms <= 0) return;
		mutate(c, p -> addTimeTo(p, key, ms));
	}

	private static void addTimeTo(Properties p, String key, long ms) {
		p.setProperty("time_" + key, String.valueOf(time(p, key) + ms));
		String dk = "day_" + dayKey(System.currentTimeMillis());
		p.setProperty(dk, String.valueOf(parse(p.getProperty(dk)) + ms));
		String gk = "gday_" + key + "_" + dayKey(System.currentTimeMillis());
		p.setProperty(gk, String.valueOf(parse(p.getProperty(gk)) + ms));
	}

	/** One finished play session (for longest / average). */
	public static void addSession(Context c, String key, long ms) {
		if (ms < 5000) return;
		mutate(c, p -> {
			p.setProperty("ses_" + key, String.valueOf(parse(p.getProperty("ses_" + key)) + 1));
			p.setProperty("sest_" + key, String.valueOf(parse(p.getProperty("sest_" + key)) + ms));
			if (ms > parse(p.getProperty("max_" + key))) p.setProperty("max_" + key, String.valueOf(ms));
		});
	}

	/** Remembers that the game was opened on that day: opening a game is all a streak day needs. */
	static void markOpened(Properties p, String key, String dk) {
		p.setProperty("open_" + dk, "1");
		p.setProperty("gopen_" + key + "_" + dk, "1");
	}

	/**
	 * True when the game (or, with key == null, any game) was opened that day; restored days count too.
	 * Older stats that only hold play time count as opened when there is any time on that day.
	 */
	public static boolean played(Properties p, String key, String dk) {
		if (key == null) {
			return p.getProperty("open_" + dk) != null || day(p, dk) > 0 || p.getProperty("opt_rest_" + dk) != null;
		}
		return p.getProperty("gopen_" + key + "_" + dk) != null || gameDay(p, key, dk) > 0;
	}

	/** Days in a row; one missed day per week is forgiven (a free streak freeze). key == null: all games together. */
	public static int streak(Properties p, String key) {
		java.util.Calendar cal = java.util.Calendar.getInstance();
		int n = 0, lastSkip = -100;
		for (int i = 0; i < 400; i++) {
			if (played(p, key, dayKey(cal.getTimeInMillis()))) {
				n++;
			} else if (i > 0) {
				java.util.Calendar older = (java.util.Calendar) cal.clone();
				older.add(java.util.Calendar.DAY_OF_YEAR, -1);
				boolean olderPlayed = played(p, key, dayKey(older.getTimeInMillis()));
				if (n > 0 && olderPlayed && i - lastSkip >= 7) lastSkip = i;
				else break;
			}
			cal.add(java.util.Calendar.DAY_OF_YEAR, -1);
		}
		return n;
	}

	public static boolean activeToday(Properties p, String key) {
		return played(p, key, dayKey(System.currentTimeMillis()));
	}

	/**
	 * Streak of a game for display: {days, active (1 = played today)}. The same game on several phones
	 * counts once, with the highest streak. {0, 0} when there is no streak.
	 */
	public static int[] streakInfo(Context c, Properties p, String key) {
		int best = streak(p, key);
		boolean act = activeToday(p, key);
		try {
			android.content.SharedPreferences sp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(c);
			String title = sp.getString("gtitle_" + key, null);
			if (title != null) {
				for (java.util.Map.Entry<String, ?> e : sp.getAll().entrySet()) {
					if (!e.getKey().startsWith("gtitle_") || !title.equalsIgnoreCase(String.valueOf(e.getValue()))) continue;
					String k2 = e.getKey().substring(7);
					if (k2.equals(key)) continue;
					int s2 = streak(p, k2);
					if (s2 > best) best = s2;
					if (activeToday(p, k2)) act = true;
				}
			}
		} catch (Throwable ignored) {
		}
		return new int[]{best, best > 0 && act ? 1 : 0};
	}

	/** Playtime since Monday of this week. */
	public static long weekTotal(Properties p) {
		java.util.Calendar cal = java.util.Calendar.getInstance();
		long sum = 0;
		int back = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
		for (int i = 0; i <= back; i++) {
			sum += day(p, dayKey(cal.getTimeInMillis()));
			cal.add(java.util.Calendar.DAY_OF_YEAR, -1);
		}
		return sum;
	}

	public static String weekKey() {
		java.util.Calendar c = java.util.Calendar.getInstance();
		c.setFirstDayOfWeek(java.util.Calendar.MONDAY);
		return c.get(java.util.Calendar.YEAR) + "w" + c.get(java.util.Calendar.WEEK_OF_YEAR);
	}

	public static String option(Context c, String k) {
		return load(c).getProperty("opt_" + k, "");
	}

	public static void setOption(Context c, String k, String v) {
		mutate(c, p -> p.setProperty("opt_" + k, v));
	}

	public static long sessions(Properties p, String key) {
		return parse(p.getProperty("ses_" + key));
	}

	public static long sessionTotal(Properties p, String key) {
		return parse(p.getProperty("sest_" + key));
	}

	public static long longest(Properties p, String key) {
		return parse(p.getProperty("max_" + key));
	}

	/** Playtime of one game on one day. */
	public static long gameDay(Properties p, String key, String dayKey) {
		return parse(p.getProperty("gday_" + key + "_" + dayKey));
	}

	public static int plays(Properties p, String key) {
		try {
			return Integer.parseInt(p.getProperty("plays_" + key, "0"));
		} catch (Exception e) {
			return 0;
		}
	}

	public static String dayKey(long t) {
		return new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date(t));
	}

	private static long parse(String s) {
		try {
			return s == null ? 0 : Long.parseLong(s);
		} catch (Exception e) {
			return 0;
		}
	}

	/** Playtime of one day (key from dayKey). */
	public static long day(Properties p, String dayKey) {
		return parse(p.getProperty("day_" + dayKey));
	}

	public static synchronized void reset(Context c) {
		//noinspection ResultOfMethodCallIgnored
		file(c).delete();
	}

	public static long time(Properties p, String key) {
		try {
			return Long.parseLong(p.getProperty("time_" + key, "0"));
		} catch (Exception e) {
			return 0;
		}
	}

	public static int plays(Context c, String key) {
		return plays(load(c), key);
	}

	public static long time(Context c, String key) {
		return time(load(c), key);
	}

	public static String format(long ms) {
		long m = ms / 60000;
		return m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : m + "m";
	}
}
