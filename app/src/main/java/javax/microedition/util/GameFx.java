package javax.microedition.util;

import android.content.Context;

import ru.playsoftware.j2meloader.home.PadPrefs;

/** Per-game extras chosen on the Game profile page; read by the canvas, fonts and audio. */
public final class GameFx {
	/** Frame limit (0 = the profile's own). */
	public static int fps;
	/** Pointer events are moved up by this many game pixels (finger offset for touch-as-mouse). */
	public static int ptrDy;
	/** Extra audio gain in millibels (0 = none). */
	public static int boostMb;
	/** Multiplier for the three font sizes. */
	public static float fontScale = 1f;

	private GameFx() {
	}

	public static String key(String game, String name) {
		return "fx_" + game + "_" + name;
	}

	public static void load(Context c, String game) {
		android.content.SharedPreferences p = PadPrefs.get(c);
		fps = p.getInt(key(game, "fps"), 0);
		ptrDy = p.getInt(key(game, "ptr"), 0);
		boostMb = p.getInt(key(game, "boost"), 0);
		fontScale = p.getInt(key(game, "font"), 100) / 100f;
	}

	// ---- input latency probe and key log (shown on the keypad and in Game profile)
	/** Show the latency overlay on the keypad. */
	public static boolean probe;
	private static long inSum, inCount, inMax, lastIn, lastQueue, queueMax;
	private static final String[] LOG = new String[40];
	private static int logAt, logCount;

	public static synchronized void recordIn(long ms) {
		lastIn = ms;
		inSum += ms;
		inCount++;
		if (ms > inMax) inMax = ms;
	}

	public static synchronized void recordQueue(long ms) {
		lastQueue = ms;
		if (ms > queueMax) queueMax = ms;
	}

	public static synchronized void resetProbe() {
		inSum = inCount = inMax = lastIn = lastQueue = queueMax = 0;
		logCount = logAt = 0;
	}

	public static synchronized String probeText() {
		long avg = inCount == 0 ? 0 : inSum / inCount;
		return "touch>key " + lastIn + " ms (avg " + avg + ", max " + inMax + ")  queue " + lastQueue + " ms (max " + queueMax + ")";
	}

	/** One line per key event, newest last. */
	public static synchronized void logKey(String name, boolean down, long inMs) {
		LOG[logAt] = (down ? "v " : "^ ") + name + (down ? "  " + inMs + " ms" : "");
		logAt = (logAt + 1) % LOG.length;
		if (logCount < LOG.length) logCount++;
	}

	public static synchronized String[] keyLog() {
		String[] out = new String[logCount];
		for (int i = 0; i < logCount; i++) out[i] = LOG[(logAt - logCount + i + LOG.length * 2) % LOG.length];
		return out;
	}
}
