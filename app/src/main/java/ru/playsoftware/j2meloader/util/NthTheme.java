package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Manages Nokia .nth themes: the built-in one (assets/themes), downloaded and imported ones, and the active choice. */
public final class NthTheme {
	public static final String PREF = "nth_id";
	private static final int MAX_BYTES = 60 * 1024 * 1024;

	private NthTheme() {
	}

	public static boolean looksLikeNth(Uri uri) {
		String p = uri == null ? null : uri.getPath();
		return p != null && p.toLowerCase(Locale.ROOT).endsWith(".nth");
	}

	private static File root(Context c) {
		return new File(c.getFilesDir(), "themes");
	}

	private static SharedPreferences prefs(Context c) {
		return androidx.preference.PreferenceManager.getDefaultSharedPreferences(c);
	}

	public static List<String> builtIn(Context c) {
		List<String> out = new ArrayList<>();
		try {
			String[] l = c.getAssets().list("themes");
			if (l != null) {
				for (String s : l) if (s.toLowerCase(Locale.ROOT).endsWith(".nth")) out.add(s.substring(0, s.length() - 4));
			}
		} catch (Exception ignored) {
		}
		Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	/** Built-in themes first, then the ones the user imported. */
	public static List<String> all(Context c) {
		List<String> out = builtIn(c);
		File[] dirs = root(c).listFiles();
		List<String> user = new ArrayList<>();
		if (dirs != null) {
			for (File d : dirs) if (d.isDirectory() && !out.contains(d.getName()) && new File(d, "theme.xml").exists()
					|| d.isDirectory() && !out.contains(d.getName()) && new File(d, "theme_descriptor.xml").exists()) {
				user.add(d.getName());
			}
		}
		Collections.sort(user, String.CASE_INSENSITIVE_ORDER);
		out.addAll(user);
		return out;
	}

	public static String activeId(Context c) {
		return prefs(c).getString(PREF, null);
	}

	/** Reads the saved choice at start-up. */
	public static void loadActive(Context c) {
		String id = activeId(c);
		Theme.cur = id == null ? null : prepare(c, id);
	}

	/** Unpacks a built-in theme the first time it is needed, then loads it. */
	public static Theme prepare(Context c, String id) {
		try {
			File dir = new File(root(c), id);
			if (!dir.isDirectory() || dir.list() == null || dir.list().length == 0) {
				try (InputStream in = c.getAssets().open("themes/" + id + ".nth")) {
					extract(readStream(in), dir);
				}
			}
			return Theme.load(id, dir);
		} catch (Throwable t) {
			return null;
		}
	}

	/** Applies the theme and remembers it for the active phone. */
	public static boolean select(Context c, String id) {
		boolean ok = apply(c, id);
		if (ok) {
			try {
				ru.playsoftware.j2meloader.config.ProfileModel m = ru.playsoftware.j2meloader.config.PhoneProfiles
						.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(c));
				m.nthTheme = id == null ? "" : id;
				ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(m);
			} catch (Throwable ignored) {
			}
		}
		return ok;
	}

	/** Applies the theme (null = no theme) without touching the phone. Returns false when it could not be loaded. */
	public static boolean apply(Context c, String id) {
		if (id == null) {
			prefs(c).edit().remove(PREF).apply();
			Theme.cur = null;
			return true;
		}
		Theme t = prepare(c, id);
		if (t == null) return false;
		prefs(c).edit().putString(PREF, id).apply();
		Theme.cur = t;
		return true;
	}

	private static final String BASE = "https://raw.githubusercontent.com/Kihra09/ArigatoMe/main/themes/";

	private static byte[] fetch(String url) throws Exception {
		java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
		h.setConnectTimeout(10000);
		h.setReadTimeout(20000);
		try {
			if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP " + h.getResponseCode());
			try (InputStream in = h.getInputStream()) {
				return readStream(in);
			}
		} finally {
			h.disconnect();
		}
	}

	/** Themes that can be downloaded and are not installed yet; null when the list cannot be reached. Call off the main thread. */
	public static List<String> available(Context c) {
		try {
			String[] lines = new String(fetch(BASE + "index.txt"), "UTF-8").split("\\r?\\n");
			List<String> have = all(c);
			List<String> out = new ArrayList<>();
			for (String l : lines) {
				String id = l.trim();
				if (id.matches("[A-Za-z0-9_.-]+") && !have.contains(id)) out.add(id);
			}
			return out;
		} catch (Throwable t) {
			return null;
		}
	}

	/** Downloads and installs one theme from the catalogue (does not apply it). Call off the main thread. */
	public static boolean download(Context c, String id) {
		if (id == null || !id.matches("[A-Za-z0-9_.-]+")) return false;
		try {
			return add(c, fetch(BASE + id + ".nth"), id + ".nth") != null;
		} catch (Throwable t) {
			return false;
		}
	}

	private static void say(Context c, ru.playsoftware.j2meloader.home.ScreenHost host, String text) {
		if (host == null || !host.toast(text)) ScreenToast.show(c, text);
	}

	/** Asks which theme to download, fetches it and tells the person. */
	public static void downloadFlow(final Context c, final ru.playsoftware.j2meloader.home.ScreenHost host, final Runnable done) {
		final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
		say(c, host, "Checking themes...");
		new Thread(() -> {
			final List<String> list = available(c);
			ui.post(() -> {
				if (list == null) {
					say(c, host, "Could not reach the theme list. Check your connection.");
				} else if (list.isEmpty()) {
					say(c, host, "All themes are already installed");
				} else {
					String[] names = new String[list.size()];
					for (int i = 0; i < names.length; i++) names[i] = list.get(i).replace('_', ' ');
					host.screenMenu("Download a theme", names, 0, i -> {
						final String id = list.get(i);
						say(c, host, "Downloading " + names[i] + "...");
						new Thread(() -> {
							final boolean ok = download(c, id);
							ui.post(() -> {
								say(c, host, ok ? names[i] + " installed. Choose it in Theme." : "Download failed");
								if (ok && done != null) done.run();
							});
						}, "ThemeDownload").start();
					});
				}
			});
		}, "ThemeList").start();
	}

	/** Imports .nth files, or every .nth inside a .zip. Returns the ids that were added. */
	public static List<String> importUris(Context c, List<Uri> uris) {
		List<String> ids = new ArrayList<>();
		for (Uri u : uris) {
			try (InputStream in = c.getContentResolver().openInputStream(u)) {
				if (in == null) continue;
				byte[] data = readStream(in);
				String name = base(String.valueOf(u.getLastPathSegment()));
				String l = name.toLowerCase(Locale.ROOT);
				if (l.endsWith(".zip")) {
					try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
						ZipEntry e;
						while ((e = z.getNextEntry()) != null) {
							String en = base(e.getName());
							if (!e.isDirectory() && en.toLowerCase(Locale.ROOT).endsWith(".nth")) {
								String id = add(c, readStream(z), en);
								if (id != null) ids.add(id);
							}
						}
					}
				} else {
					String id = add(c, data, name);
					if (id != null) ids.add(id);
				}
			} catch (Throwable ignored) {
			}
		}
		return ids;
	}

	/** Imports one .nth and makes it the active theme. Returns its id, or null. */
	public static String install(Context c, Uri uri) {
		List<Uri> l = new ArrayList<>();
		l.add(uri);
		List<String> ids = importUris(c, l);
		if (ids.isEmpty() || !select(c, ids.get(0))) return null;
		return ids.get(0);
	}

	private static String add(Context c, byte[] data, String fileName) {
		String id = fileName.replaceAll("(?i)\\.nth$", "").replaceAll("[^A-Za-z0-9_.-]", "_");
		if (id.isEmpty()) return null;
		File dir = new File(root(c), id);
		try {
			deleteDir(dir);
			extract(data, dir);
			if (Theme.load(id, dir) == null) {
				deleteDir(dir);
				return null;
			}
			return id;
		} catch (Throwable t) {
			deleteDir(dir);
			return null;
		}
	}

	/** Removes an imported theme (built-in ones cannot be deleted); resets to no theme if it was active. */
	public static boolean delete(Context c, String id) {
		if (builtIn(c).contains(id)) return false;
		if (id.equals(activeId(c))) select(c, null);
		deleteDir(new File(root(c), id));
		return true;
	}

	private static void deleteDir(File d) {
		File[] l = d.listFiles();
		if (l != null) for (File f : l) f.delete();
		d.delete();
	}

	private static void extract(byte[] data, File dir) throws Exception {
		Map<String, byte[]> files = unpack(data);
		dir.mkdirs();
		for (Map.Entry<String, byte[]> e : files.entrySet()) {
			String b = base(e.getKey());
			if (b.isEmpty()) continue;
			try (FileOutputStream out = new FileOutputStream(new File(dir, b))) {
				out.write(e.getValue());
			}
		}
	}

	private static String base(String p) {
		int i = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
		return i >= 0 ? p.substring(i + 1) : p;
	}

	private static byte[] readStream(InputStream in) throws Exception {
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		byte[] buf = new byte[16384];
		int n;
		while ((n = in.read(buf)) > 0) {
			bo.write(buf, 0, n);
			if (bo.size() > MAX_BYTES) throw new java.io.IOException("too big");
		}
		return bo.toByteArray();
	}

	private static Map<String, byte[]> unpack(byte[] data) throws Exception {
		Map<String, byte[]> out = new LinkedHashMap<>();
		if (data.length > 2 && (data[0] & 255) == 0x1f && (data[1] & 255) == 0x8b) {
			data = readStream(new GZIPInputStream(new ByteArrayInputStream(data)));
		}
		if (data.length > 4 && data[0] == 'P' && data[1] == 'K') {
			try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
				ZipEntry e;
				while ((e = z.getNextEntry()) != null) {
					if (!e.isDirectory()) out.put(e.getName(), readStream(z));
				}
			}
			return out;
		}
		int pos = 0; // tar
		while (pos + 512 <= data.length) {
			if (data[pos] == 0) break;
			int ne = pos;
			while (ne < pos + 100 && data[ne] != 0) ne++;
			String name = new String(data, pos, ne - pos, "UTF-8");
			String sz = new String(data, pos + 124, 12, "US-ASCII").trim().replace("\0", "");
			int size = sz.isEmpty() ? 0 : Integer.parseInt(sz, 8);
			char type = (char) data[pos + 156];
			pos += 512;
			if (size < 0 || pos + size > data.length) break;
			if (type == '0' || type == 0) {
				byte[] body = new byte[size];
				System.arraycopy(data, pos, body, 0, size);
				out.put(name, body);
			}
			pos += (size + 511) / 512 * 512;
		}
		return out;
	}

	/** Pulls every .jar out of a .zip into the cache for a batch install; returns their file Uris. */
	public static List<Uri> jarsFromZip(Context c, Uri zip) {
		List<Uri> out = new ArrayList<>();
		File dir = new File(c.getCacheDir(), "zipimport");
		deleteDir(dir);
		dir.mkdirs();
		try (InputStream in = c.getContentResolver().openInputStream(zip);
			 ZipInputStream z = new ZipInputStream(in)) {
			ZipEntry e;
			int n = 0;
			while ((e = z.getNextEntry()) != null) {
				String name = base(e.getName());
				if (e.isDirectory() || e.getName().startsWith("__MACOSX") || !name.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
				File f = new File(dir, (n++) + "_" + name.replaceAll("[^A-Za-z0-9_. -]", "_"));
				try (FileOutputStream fo = new FileOutputStream(f)) {
					byte[] buf = new byte[16384];
					int r;
					while ((r = z.read(buf)) > 0) fo.write(buf, 0, r);
				}
				out.add(Uri.fromFile(f));
			}
		} catch (Throwable ignored) {
		}
		return out;
	}
}
