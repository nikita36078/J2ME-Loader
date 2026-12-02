package ru.playsoftware.j2meloader.home;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Named keypad styles: built-in presets plus layouts the player saved (kept as files). A game picks a style
 * on the "Layouts" screen; the style is copied into that game's own layout slot, so editing it later only
 * changes that game.
 */
public final class PadStyles {
	public static final String[] BUILTIN = {"Big keys", "Compact", "Racing", "RPG", "Platformer"};
	private static final String MARK = "{S}";

	private PadStyles() {
	}

	private static File dir(Context c) {
		File d = new File(c.getApplicationContext().getFilesDir(), "pad_styles");
		//noinspection ResultOfMethodCallIgnored
		d.mkdirs();
		return d;
	}

	public static boolean builtin(String n) {
		for (String b : BUILTIN) if (b.equals(n)) return true;
		return false;
	}

	public static String clean(String n) {
		return n == null ? "" : n.replaceAll("[^A-Za-z0-9 _-]", "").trim();
	}

	/** The private layout slot of one game, used when a style is chosen. */
	public static int slotFor(String gameKey) {
		return 1000 + (gameKey.hashCode() & 0x7FFFF);
	}

	public static List<String> saved(Context c) {
		List<String> r = new ArrayList<>();
		String[] f = dir(c).list();
		if (f != null) for (String s : f) if (s.endsWith(".style")) r.add(s.substring(0, s.length() - 6));
		java.util.Collections.sort(r);
		return r;
	}

	public static List<String> all(Context c) {
		List<String> r = new ArrayList<>(java.util.Arrays.asList(BUILTIN));
		r.addAll(saved(c));
		return r;
	}

	/** Stores the control layout of a slot (every keypad and orientation) under a name. */
	public static boolean saveFromSlot(Context c, String name, int slot) {
		name = clean(name);
		if (name.isEmpty() || builtin(name)) return false;
		try {
			StringBuilder sb = new StringBuilder();
			String tail = "_" + slot;
			for (Map.Entry<String, ?> e : PadPrefs.get(c).getAll().entrySet()) {
				String k = e.getKey();
				if ((k.startsWith("kc_") || k.startsWith("kx_")) && k.endsWith(tail) && e.getValue() instanceof String) {
					sb.append(k, 0, k.length() - tail.length()).append(MARK).append('\t').append(e.getValue()).append('\n');
				}
			}
			java.nio.file.Files.write(new File(dir(c), name + ".style").toPath(), sb.toString().getBytes("UTF-8"));
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	public static boolean rename(Context c, String from, String to) {
		to = clean(to);
		if (to.isEmpty() || builtin(from) || builtin(to)) return false;
		File dst = new File(dir(c), to + ".style");
		return !dst.exists() && new File(dir(c), clean(from) + ".style").renameTo(dst);
	}

	/** Copies a saved style to the Received files folder so it can be shared. */
	public static File exportFile(Context c, String name) {
		try {
			File src = new File(dir(c), clean(name) + ".style");
			File dst = new File(ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED),
					clean(name) + ".style");
			java.nio.file.Files.copy(src.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			return dst;
		} catch (Throwable e) {
			return null;
		}
	}

	/** Style files waiting in the Received files folder. */
	public static List<File> importable() {
		List<File> r = new ArrayList<>();
		File[] fs = ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED).listFiles();
		if (fs != null) for (File f : fs) if (f.getName().endsWith(".style")) r.add(f);
		return r;
	}

	public static String importFile(Context c, File f) {
		try {
			String n = clean(f.getName().replace(".style", ""));
			if (n.isEmpty() || builtin(n)) n = "Imported " + (System.currentTimeMillis() % 1000);
			java.nio.file.Files.copy(f.toPath(), new File(dir(c), n + ".style").toPath(),
					java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			return n;
		} catch (Throwable e) {
			return null;
		}
	}

	public static void delete(Context c, String name) {
		//noinspection ResultOfMethodCallIgnored
		new File(dir(c), clean(name) + ".style").delete();
	}

	/** Copies a style into a layout slot. Presets are applied by the keypad itself (it knows the keys). */
	public static boolean applyToSlot(Context c, String name, int slot) {
		try {
			android.content.SharedPreferences.Editor ed = PadPrefs.get(c).edit();
			String tail = "_" + slot;
			for (String k : new ArrayList<>(PadPrefs.get(c).getAll().keySet())) {
				if ((k.startsWith("kc_") || k.startsWith("kx_")) && k.endsWith(tail)) ed.remove(k);
				if (k.startsWith("pa_") && k.endsWith(tail)) ed.remove(k);
			}
			ed.remove("preset" + tail);
			if (builtin(name)) {
				ed.putString("preset" + tail, name);
			} else {
				byte[] b = java.nio.file.Files.readAllBytes(new File(dir(c), clean(name) + ".style").toPath());
				for (String line : new String(b, "UTF-8").split("\n")) {
					int t = line.indexOf('\t');
					if (t > 0) ed.putString(line.substring(0, t).replace(MARK, String.valueOf(slot)), line.substring(t + 1));
				}
			}
			ed.apply();
			return true;
		} catch (Throwable e) {
			return false;
		}
	}
}
