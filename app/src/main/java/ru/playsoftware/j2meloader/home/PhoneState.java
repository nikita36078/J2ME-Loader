package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

/** Sound profile and keypad lock of the virtual phone. */
public final class PhoneState {
	public static final String[] PROFILES = {"General", "Silent", "Meeting", "Outdoor", "My style"};
	private static final String KEY = "phone_profile";
	public static volatile boolean locked;
	public static volatile int stage;
	/** True while the lock code is being typed. */
	public static volatile boolean codeStage;
	public static final StringBuilder entered = new StringBuilder();

	private PhoneState() {
	}

	private static SharedPreferences sp(Context c) {
		return PreferenceManager.getDefaultSharedPreferences(c);
	}

	public static int profile(Context c) {
		int p = sp(c).getInt(KEY, 0);
		return p < 0 || p >= PROFILES.length ? 0 : p;
	}

	public static void setProfile(Context c, int p) {
		sp(c).edit().putInt(KEY, p).apply();
	}

	/** Silent and Meeting mute the keypad sound and vibration. */
	public static boolean quiet(Context c) {
		int p = profile(c);
		return p == 1 || p == 2;
	}

	public static String profileLabel(Context c) {
		return PROFILES[profile(c)];
	}

	// ------------------------------------------------------------ lock code (default 12345 like the real thing)
	private static String hash(String code) {
		try {
			java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
			byte[] d = md.digest(("arigatome:" + code).getBytes("UTF-8"));
			StringBuilder sb = new StringBuilder();
			for (byte b : d) sb.append(String.format("%02x", b));
			return sb.toString();
		} catch (Exception e) {
			return code;
		}
	}

	public static boolean codeLockOn(Context c) {
		return sp(c).getBoolean("lock_code_on", false);
	}

	public static void setCodeLock(Context c, boolean on) {
		sp(c).edit().putBoolean("lock_code_on", on).apply();
	}

	public static boolean checkCode(Context c, String code) {
		String h = sp(c).getString("lock_code_hash", null);
		return (h == null ? hash("12345") : h).equals(hash(code));
	}

	public static void setCode(Context c, String code) {
		sp(c).edit().putString("lock_code_hash", hash(code)).apply();
	}
}
