package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** The phone's own clock: time zone, 12/24 h, date format and a manual offset when auto-update is off. */
public final class PhoneClock {
	private PhoneClock() {
	}

	private static SharedPreferences sp(Context c) {
		return PreferenceManager.getDefaultSharedPreferences(c);
	}

	public static Date now(Context c) {
		SharedPreferences s = sp(c);
		long off = s.getBoolean("clock_auto", true) ? 0 : s.getLong("clock_offset", 0);
		return new Date(System.currentTimeMillis() + off);
	}

	public static TimeZone zone(Context c) {
		String z = sp(c).getString("clock_tz", "");
		return z.isEmpty() ? TimeZone.getDefault() : TimeZone.getTimeZone(z);
	}

	private static String fmt(Context c, String pattern, Date d) {
		SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.getDefault());
		f.setTimeZone(zone(c));
		return f.format(d);
	}

	public static String time(Context c, Date d) {
		return fmt(c, sp(c).getBoolean("clock_24h", true) ? "HH:mm" : "h:mm a", d);
	}

	public static String date(Context c, Date d) {
		return fmt(c, sp(c).getString("clock_datefmt", "dd-MM").replace('m', 'M'), d);
	}

	public static String day(Context c, Date d) {
		return fmt(c, "EEE", d);
	}

	public static String pattern(Context c, String p, Date d) {
		return fmt(c, p, d);
	}
}
