package ru.playsoftware.j2meloader.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * One shared set of emulator settings ("phone") used by every game.
 * The active phone is a profile in the templates folder; it is copied into a game's
 * config folder each time the game starts.
 */
public final class PhoneProfiles {
	private static final String TAG = "PhoneProfiles";
	public static final String PREF_ACTIVE = "pref_active_phone";
	private static final String DEFAULT_NAME = "Phone 1";
	private static final String PREF_RES_PREFIX = "res_";

	private PhoneProfiles() {}

	public static List<Profile> list() {
		List<Profile> all = ProfilesManager.getProfiles();
		Collections.sort(all);
		return all;
	}

	/** Returns the active phone, creating the default one when none exists. */
	public static Profile active(Context context) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
		List<Profile> all = list();
		String name = sp.getString(PREF_ACTIVE, null);
		for (Profile p : all) {
			if (p.getName().equals(name)) {
				ensureConfig(p);
				return p;
			}
		}
		Profile p = all.isEmpty() ? new Profile(DEFAULT_NAME) : all.get(0);
		ensureConfig(p);
		sp.edit().putString(PREF_ACTIVE, p.getName()).apply();
		return p;
	}

	public static void setActive(Context context, String name) {
		PreferenceManager.getDefaultSharedPreferences(context)
				.edit().putString(PREF_ACTIVE, name).apply();
	}

	private static void ensureConfig(Profile p) {
		p.create();
		if (!new File(p.getDir(), Config.MIDLET_CONFIG_FILE).exists()) {
			ProfilesManager.saveConfig(new ProfileModel(p.getDir()));
		}
	}

	public static ProfileModel loadModel(Profile p) {
		ensureConfig(p);
		ProfileModel m = ProfilesManager.loadConfig(p.getDir());
		return m != null ? m : new ProfileModel(p.getDir());
	}

	public static void saveModel(ProfileModel m) {
		ProfilesManager.saveConfig(m);
	}

	/** Creates a new phone as a copy of the active one. */
	public static Profile create(Context context, String name) {
		Profile src = active(context);
		Profile dst = new Profile(name);
		dst.create();
		try {
			ProfilesManager.save(dst, src.getDir().getPath(), true, false);
		} catch (IOException e) {
			Log.e(TAG, "create: ", e);
		}
		return dst;
	}

	public static final String[] SIZES = {"", "128x160", "160x128", "176x208", "208x176", "176x220", "220x176", "240x320",
			"320x240", "240x400", "400x240", "320x480", "480x320", "360x640", "640x360"};

	/** Per-game screen resolution picker (the only per-game setting). */
	public static void showResolutionDialog(Context context, String gameKey) {
		String[] labels = new String[SIZES.length];
		labels[0] = context.getString(ru.playsoftware.j2meloader.R.string.phone_resolution_default);
		for (int i = 1; i < SIZES.length; i++) {
			labels[i] = SIZES[i].replace("x", " x ");
		}
		java.util.function.IntConsumer pick = which -> {
			if (which == 0) {
				clearGameResolution(context, gameKey);
			} else {
				String[] wh = SIZES[which].split("x");
				setGameResolution(context, gameKey, Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
			}
			ru.playsoftware.j2meloader.util.ScreenToast.show(context, ru.playsoftware.j2meloader.R.string.phone_resolution_saved);
		};
		if (context instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) context).screenMenu(
					context.getString(ru.playsoftware.j2meloader.R.string.phone_resolution_title), labels, 0, pick);
		}
	}

	/** Phone name with its icon. */
	public static String label(Profile p) {
		String icon = "";
		try {
			ProfileModel m = loadModel(p);
			if (m.phoneIcon != null) icon = m.phoneIcon;
		} catch (Exception ignored) {
		}
		return icon.isEmpty() ? p.getName() : icon + " " + p.getName();
	}

	/** Applies a starting preset to a phone (used when creating a new phone). */
	public static void applyPreset(Profile p, int which) {
		if (which <= 0) {
			return;
		}
		ProfileModel m = loadModel(p);
		switch (which) {
			case 1: m.screenWidth = 240; m.screenHeight = 320; m.phoneTouch = false; m.phoneLandscape = false; break;
			case 2: m.screenWidth = 176; m.screenHeight = 220; m.phoneTouch = false; m.phoneLandscape = false; break;
			case 3: m.screenWidth = 360; m.screenHeight = 640; m.phoneTouch = true; m.phoneLandscape = false; break;
			case 4: m.screenWidth = 640; m.screenHeight = 360; m.phoneTouch = true; m.phoneLandscape = true; break;
			case 5: m.screenWidth = 240; m.screenHeight = 320; m.phoneTouch = false; m.phoneLandscape = false; m.phoneBrand = "nokia"; break; // Nokia 6300 style
			case 6: m.screenWidth = 240; m.screenHeight = 320; m.phoneTouch = false; m.phoneLandscape = false; m.phoneBrand = "nokia"; m.uiTheme = "light"; break; // Nokia N95 style
			case 7: m.screenWidth = 176; m.screenHeight = 220; m.phoneTouch = false; m.phoneLandscape = false; m.phoneBrand = "se"; break; // Sony Ericsson W810 style
			case 8: m.screenWidth = 176; m.screenHeight = 220; m.phoneTouch = false; m.phoneLandscape = false; m.phoneBrand = "samsung"; break; // Samsung E250 style
			default: m.screenWidth = 360; m.screenHeight = 640; m.phoneTouch = true; m.phoneLandscape = false; m.phoneBrand = "nokia"; break; // Nokia 5800 style
		}
		saveModel(m);
	}

	/** A game can be installed on several phones: the owner pref holds their names separated by "|". */
	public static boolean owns(String value, String phone) {
		if (value == null) return false;
		for (String s : value.split("\\|")) {
			if (s.equals(phone)) return true;
		}
		return false;
	}

	public static void addOwner(Context context, String gamePath, String phone) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
		String cur = sp.getString("own_" + gamePath, null);
		if (owns(cur, phone)) return;
		sp.edit().putString("own_" + gamePath, cur == null || cur.isEmpty() ? phone : cur + "|" + phone).apply();
	}

	/** Keeps game ownership when a phone is renamed. */
	public static void renameOwner(Context context, String from, String to) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
		SharedPreferences.Editor ed = sp.edit();
		for (java.util.Map.Entry<String, ?> en : sp.getAll().entrySet()) {
			if (en.getKey().startsWith("own_") && en.getValue() instanceof String && owns((String) en.getValue(), from)) {
				StringBuilder sb = new StringBuilder();
				for (String s : ((String) en.getValue()).split("\\|")) {
					if (sb.length() > 0) sb.append('|');
					sb.append(s.equals(from) ? to : s);
				}
				ed.putString(en.getKey(), sb.toString());
			}
		}
		ed.apply();
	}

	public static void setGameResolution(Context context, String gameKey, int w, int h) {
		PreferenceManager.getDefaultSharedPreferences(context).edit()
				.putString(PREF_RES_PREFIX + gameKey, w + "x" + h).apply();
	}

	public static void clearGameResolution(Context context, String gameKey) {
		PreferenceManager.getDefaultSharedPreferences(context).edit()
				.remove(PREF_RES_PREFIX + gameKey).apply();
	}

	/** Copies the active phone's settings into the game's config folder. */
	public static void applyTo(Context context, File gameConfigDir, String gameKey) {
		//noinspection ResultOfMethodCallIgnored
		gameConfigDir.mkdirs();
		Profile phone = active(context);
		try {
			ProfilesManager.load(phone, gameConfigDir.getPath(), true, true);
		} catch (IOException e) {
			Log.e(TAG, "applyTo: ", e);
		}
		if (!phone.hasKeyLayout()) {
			//noinspection ResultOfMethodCallIgnored
			new File(gameConfigDir, Config.MIDLET_KEY_LAYOUT_FILE).delete();
		}
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
		String res = sp.getString(PREF_RES_PREFIX + gameKey, null);
		try {
			ProfileModel m = ProfilesManager.loadConfig(gameConfigDir);
			if (m != null) {
				ProfileModel pm = loadModel(phone);
				// The keypad is the shared phone keypad view, not the old canvas keyboard.
				m.showKeyboard = false;
				m.phoneTouch = pm.phoneTouch;
				m.phoneLandscape = pm.phoneLandscape;
				m.orientation = pm.phoneTouch && pm.phoneLandscape ? 3 : 2;
				if (res != null) {
					String[] wh = res.split("x");
					m.screenWidth = Integer.parseInt(wh[0]);
					m.screenHeight = Integer.parseInt(wh[1]);
				}
				// 360x640 games start in fullscreen landscape (640x360) unless the player chose portrait
				SharedPreferences pp = ru.playsoftware.j2meloader.home.PadPrefs.get(context);
				if (m.screenWidth == 360 && m.screenHeight == 640 && pp.getInt("rot_" + gameKey, 0) == 0) {
					m.screenWidth = 640;
					m.screenHeight = 360;
					pp.edit().putInt("rot_" + gameKey, 2).apply();
					setGameResolution(context, gameKey, 640, 360);
				}
				ProfilesManager.saveConfig(m);
			}
		} catch (Exception e) {
			Log.e(TAG, "applyTo: bad config " + res, e);
		}
		sp.edit().putLong("lp_" + gameKey, System.currentTimeMillis()).apply();
	}
}
