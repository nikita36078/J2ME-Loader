package ru.playsoftware.j2meloader.util;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;

import javax.microedition.util.GameFx;

import ru.playsoftware.j2meloader.home.PadPrefs;

/**
 * Known per-game fixes. Entries come from assets/compat.json and from compat.json in Received files
 * (yours win). Each entry: {"match": "title part", "fps": 30, "ptr": 24, "font": 120, "boost": 300, "note": "5 = fire"}.
 * Applied once, the first time a game starts. "Export profile" on the Game profile page writes such an entry.
 */
public final class CompatDb {
	private CompatDb() {
	}

	private static String read(InputStream in) throws Exception {
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		byte[] b = new byte[8192];
		int n;
		while ((n = in.read(b)) > 0) o.write(b, 0, n);
		return o.toString("UTF-8");
	}

	private static JSONObject find(JSONArray a, String title) {
		if (a == null || title == null) return null;
		String t = title.toLowerCase();
		for (int i = 0; i < a.length(); i++) {
			JSONObject e = a.optJSONObject(i);
			if (e == null) continue;
			String m = e.optString("match", "").toLowerCase();
			if (!m.isEmpty() && t.contains(m)) return e;
		}
		return null;
	}

	public static void applyIfNew(Context c, String gameKey, String title) {
		try {
			android.content.SharedPreferences pp = PadPrefs.get(c);
			if (pp.getBoolean("compat_done_" + gameKey, false)) return;
			pp.edit().putBoolean("compat_done_" + gameKey, true).apply();
			JSONObject e = null;
			File mine = new File(PhoneStore.dir(PhoneStore.RECEIVED), "compat.json");
			if (mine.isFile()) {
				try (InputStream in = new FileInputStream(mine)) {
					e = find(new JSONArray(read(in)), title);
				} catch (Exception ignored) {
				}
			}
			if (e == null) {
				try (InputStream in = c.getAssets().open("compat.json")) {
					e = find(new JSONArray(read(in)), title);
				} catch (Exception ignored) {
				}
			}
			if (e == null) return;
			android.content.SharedPreferences.Editor ed = pp.edit();
			for (String k : new String[]{"fps", "ptr", "font", "boost"}) {
				if (e.has(k)) ed.putInt(GameFx.key(gameKey, k), e.optInt(k));
			}
			String note = e.optString("note", "");
			if (!note.isEmpty()) ed.putString("note_" + gameKey, note);
			ed.apply();
		} catch (Throwable ignored) {
		}
	}

	/** Writes this game's profile as a compat entry into Received files. Returns the file name or null. */
	public static String export(Context c, String gameKey, String title) {
		try {
			android.content.SharedPreferences pp = PadPrefs.get(c);
			JSONObject e = new JSONObject();
			e.put("match", title);
			for (String k : new String[]{"fps", "ptr", "font", "boost"}) {
				if (pp.contains(GameFx.key(gameKey, k))) e.put(k, pp.getInt(GameFx.key(gameKey, k), 0));
			}
			String note = pp.getString("note_" + gameKey, "");
			if (!note.isEmpty()) e.put("note", note);
			String name = "Profile_" + title.replaceAll("[^A-Za-z0-9._-]", "_") + ".json";
			try (FileOutputStream o = new FileOutputStream(new File(PhoneStore.dir(PhoneStore.RECEIVED), name))) {
				o.write(new JSONArray().put(e).toString(2).getBytes("UTF-8"));
			}
			return name;
		} catch (Throwable t) {
			return null;
		}
	}
}
