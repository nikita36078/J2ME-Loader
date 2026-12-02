package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.config.Profile;

/**
 * What every phone is doing right now. Each phone that runs a game does it in its own process (slot 0, 1 or 2),
 * so several phones can play at once; they report here through small files that every process can read.
 */
public final class PhoneStates {
	public static final int SLOTS = 6;
	private static final long FRESH_MS = 9000;

	private PhoneStates() {
	}

	private static File dir(Context c) {
		File d = new File(c.getFilesDir(), "phone_state");
		//noinspection ResultOfMethodCallIgnored
		d.mkdirs();
		return d;
	}

	private static String safe(String name) {
		return name.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	/**
	 * Which game process a phone uses. The slot is chosen once (the lowest free one) and kept in a small file that
	 * every process can read, so it never changes when phones are added, removed or reordered.
	 */
	public static synchronized int slotOf(Context c, String phoneName) {
		File mine = new File(dir(c), safe(phoneName) + ".slot");
		int cur = readSlot(mine);
		if (cur >= 0) return cur;
		boolean[] used = new boolean[SLOTS];
		List<Profile> l = PhoneProfiles.list();
		for (Profile p : l) {
			if (p.getName().equals(phoneName)) continue;
			int o = readSlot(new File(dir(c), safe(p.getName()) + ".slot"));
			if (o >= 0) used[o] = true;
		}
		int pick = -1;
		for (int i = 0; i < SLOTS && pick < 0; i++) if (!used[i]) pick = i;
		if (pick < 0) {
			pick = 0;
			for (int i = 0; i < l.size(); i++) if (l.get(i).getName().equals(phoneName)) pick = i % SLOTS;
		}
		try (FileOutputStream out = new FileOutputStream(mine)) {
			out.write(String.valueOf(pick).getBytes("UTF-8"));
		} catch (Exception ignored) {
		}
		return pick;
	}

	private static int readSlot(File f) {
		if (!f.isFile()) return -1;
		try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
			byte[] b = new byte[8];
			int n = in.read(b);
			int v = Integer.parseInt(new String(b, 0, Math.max(0, n), "UTF-8").trim());
			return v >= 0 && v < SLOTS ? v : -1;
		} catch (Exception e) {
			return -1;
		}
	}

	public static Class<?> activityFor(int slot) {
		switch (slot) {
			case 1: return javax.microedition.shell.MicroActivity2.class;
			case 2: return javax.microedition.shell.MicroActivity3.class;
			case 3: return javax.microedition.shell.MicroActivity4.class;
			case 4: return javax.microedition.shell.MicroActivity5.class;
			case 5: return javax.microedition.shell.MicroActivity6.class;
			default: return javax.microedition.shell.MicroActivity.class;
		}
	}

	/** A game asks the emulator to swap to the other phone; the request is a small file so it crosses processes. */
	public static void requestQuick(Context c, String fromPhone) {
		try (FileOutputStream out = new FileOutputStream(new File(dir(c), "quick.req"))) {
			out.write((System.currentTimeMillis() + "|" + fromPhone).getBytes("UTF-8"));
		} catch (Exception ignored) {
		}
	}

	/** The phone that asked for a quick swap in the last few seconds (and clears the request), or null. */
	public static String takeQuick(Context c) {
		File f = new File(dir(c), "quick.req");
		if (!f.isFile()) return null;
		String text = null;
		try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
			byte[] b = new byte[(int) Math.min(f.length(), 512)];
			int n = in.read(b);
			text = new String(b, 0, Math.max(0, n), "UTF-8");
		} catch (Exception ignored) {
		}
		//noinspection ResultOfMethodCallIgnored
		f.delete();
		if (text == null) return null;
		int i = text.indexOf('|');
		if (i < 0) return null;
		try {
			if (System.currentTimeMillis() - Long.parseLong(text.substring(0, i)) > 8000) return null;
		} catch (NumberFormatException e) {
			return null;
		}
		return text.substring(i + 1);
	}

	public static final String ACTION_OFF = "ru.playsoftware.j2meloader.PHONE_OFF";

	/** Brings this phone's running game to the front (same task as the emulator); false when it has no running game. */
	public static boolean bringToFront(Context c, String phone) {
		try {
			if (game(c, phone) == null) return false;
			android.content.Intent it = new android.content.Intent(c, activityFor(slotOf(c, phone)))
					.addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
			if (!(c instanceof android.app.Activity)) it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
			c.startActivity(it);
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/**
	 * Turns a phone off: its game is asked to close itself and, for phones that run in their own process, that
	 * process ends too, so the next start is completely fresh. Other phones are not touched.
	 */
	public static void turnOff(Context c, String phone) {
		final Context app = c.getApplicationContext();
		final int slot = slotOf(app, phone);
		try {
			app.sendBroadcast(new android.content.Intent(ACTION_OFF).setPackage(app.getPackageName()).putExtra("phone", phone));
		} catch (RuntimeException ignored) {
		}
		gameEnded(app, phone);
		if (slot > 0) {
			// safety net: if the game did not end its own process, end it from here
			final String proc = app.getPackageName() + ":phone" + (slot + 1);
			final String ph = phone;
			new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
				try {
					android.app.ActivityManager am = (android.app.ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
					for (android.app.ActivityManager.RunningAppProcessInfo p : am.getRunningAppProcesses()) {
						if (proc.equals(p.processName)) android.os.Process.killProcess(p.pid);
					}
				} catch (Throwable ignored) {
				}
				gameEnded(app, ph);
			}, 1800);
		}
	}

	// ---- game state (written by the game process)
	public static void gameRunning(Context c, String phone, String title) {
		try {
			JSONObject o = new JSONObject().put("title", title == null ? "" : title).put("ts", System.currentTimeMillis());
			try (FileOutputStream out = new FileOutputStream(new File(dir(c), safe(phone) + ".game.json"))) {
				out.write(o.toString().getBytes("UTF-8"));
			}
		} catch (Exception ignored) {
		}
	}

	public static void gameEnded(Context c, String phone) {
		//noinspection ResultOfMethodCallIgnored
		new File(dir(c), safe(phone) + ".game.json").delete();
		//noinspection ResultOfMethodCallIgnored
		new File(dir(c), safe(phone) + ".game.png").delete();
	}

	/** Title of the game this phone is playing right now, or null. */
	public static String game(Context c, String phone) {
		File f = new File(dir(c), safe(phone) + ".game.json");
		if (!f.isFile() || System.currentTimeMillis() - f.lastModified() > FRESH_MS) return null;
		try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
			byte[] b = new byte[(int) f.length()];
			int n = in.read(b);
			return new JSONObject(new String(b, 0, Math.max(0, n), "UTF-8")).optString("title", "Game");
		} catch (Exception e) {
			return "Game";
		}
	}

	// ---- pictures
	public static File gameShot(Context c, String phone) {
		return new File(dir(c), safe(phone) + ".game.png");
	}

	public static File homeShot(Context c, String phone) {
		return new File(dir(c), safe(phone) + ".home.png");
	}

	public static void save(File f, Bitmap b) {
		if (b == null) return;
		try (FileOutputStream out = new FileOutputStream(f)) {
			b.compress(Bitmap.CompressFormat.PNG, 90, out);
		} catch (Exception ignored) {
		}
	}

	public static Bitmap load(File f) {
		if (!f.isFile()) return null;
		try {
			return BitmapFactory.decodeFile(f.getPath());
		} catch (Throwable t) {
			return null;
		}
	}
}
