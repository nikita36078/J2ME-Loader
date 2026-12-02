package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Optional temperature for the home screen. It only goes online when a location is set. */
public final class Weather {
	private static volatile boolean busy;

	private Weather() {
	}

	/** Turns weather on: stores the phone's last known coarse location (needs the location permission). */
	@android.annotation.SuppressLint("MissingPermission")
	public static boolean locate(Context ctx, Runnable done) {
		Context c = ctx.getApplicationContext();
		try {
			android.location.LocationManager lm = (android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
			android.location.Location best = null;
			for (String pv : lm.getProviders(true)) {
				android.location.Location l = lm.getLastKnownLocation(pv);
				if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
			}
			if (best == null) return false;
			PreferenceManager.getDefaultSharedPreferences(c).edit()
					.putString("pref_weather_loc", String.format(java.util.Locale.US, "%.3f,%.3f",
							best.getLatitude(), best.getLongitude()))
					.putLong("weather_time", 0).apply();
			refresh(c, done);
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	public static void off(Context ctx) {
		PreferenceManager.getDefaultSharedPreferences(ctx).edit()
				.remove("pref_weather_loc").remove("weather_txt").apply();
	}

	public static String text(Context c) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(c);
		String loc = sp.getString("pref_weather_loc", "");
		if (loc == null || loc.trim().isEmpty()) return "";
		return sp.getString("weather_txt", "");
	}

	public static void refresh(final Context ctx, final Runnable done) {
		final Context c = ctx.getApplicationContext();
		final SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(c);
		final String loc = sp.getString("pref_weather_loc", "");
		if (loc == null || loc.trim().isEmpty() || busy) return;
		if (System.currentTimeMillis() - sp.getLong("weather_time", 0) < 30 * 60 * 1000L) return;
		busy = true;
		new Thread(() -> {
			try {
				String[] p = loc.split(",");
				String u = "https://api.open-meteo.com/v1/forecast?latitude=" + p[0].trim() + "&longitude="
						+ p[1].trim() + "&current=temperature_2m,weather_code";
				HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
				con.setConnectTimeout(8000);
				con.setReadTimeout(8000);
				StringBuilder sb = new StringBuilder();
				try (BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream()))) {
					String line;
					while ((line = r.readLine()) != null) sb.append(line);
				}
				JSONObject cur = new JSONObject(sb.toString()).getJSONObject("current");
				int code = cur.getInt("weather_code");
				String icon = code == 0 ? "☀" : code <= 3 ? "⛅" : code < 60 ? "🌫"
						: code < 70 ? "🌧" : code < 80 ? "❄" : code < 95 ? "🌦" : "⛈";
				String txt = icon + " " + Math.round(cur.getDouble("temperature_2m")) + "°C";
				sp.edit().putString("weather_txt", txt).putLong("weather_time", System.currentTimeMillis()).apply();
				if (done != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
			} catch (Exception ignored) {
			} finally {
				busy = false;
			}
		}).start();
	}
}
