package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.microedition.util.ContextHolder;

/** The phone's own file system: eight folders under one root the user can pick. */
public final class PhoneStore {
	public static final String IMAGES = "Images", VIDEOS = "Videos", MUSIC = "Music", RECORDINGS = "Recordings",
			TONES = "Tones", THEMES = "Themes", RECEIVED = "Received files", GAMES = "Games";
	public static final String[] FOLDERS = {IMAGES, VIDEOS, MUSIC, RECORDINGS, TONES, THEMES, RECEIVED, GAMES};

	private PhoneStore() {
	}

	private static SharedPreferences prefs() {
		return PreferenceManager.getDefaultSharedPreferences(ContextHolder.getAppContext());
	}

	/** Root of the phone memory. Default sits next to the app's data folder. */
	public static synchronized File root() {
		String p = prefs().getString("phone_root", null);
		File r = p == null ? defaultRoot() : new File(p);
		if (!r.isDirectory() && !r.mkdirs()) r = fallbackRoot();
		if (!r.canWrite()) r = fallbackRoot();
		return r;
	}

	private static File defaultRoot() {
		Context c = ContextHolder.getAppContext();
		File ext = c.getExternalFilesDir(null);
		File parent = ext == null ? null : ext.getParentFile();
		if (parent != null) {
			File f = new File(parent, "phone");
			if (f.isDirectory() || f.mkdirs()) return f;
		}
		return fallbackRoot();
	}

	private static File fallbackRoot() {
		Context c = ContextHolder.getAppContext();
		File ext = c.getExternalFilesDir(null);
		File f = new File(ext != null ? ext : c.getFilesDir(), "phone");
		//noinspection ResultOfMethodCallIgnored
		f.mkdirs();
		return f;
	}

	public static File dir(String folder) {
		File d = new File(root(), folder);
		//noinspection ResultOfMethodCallIgnored
		d.mkdirs();
		return d;
	}

	public static void init() {
		for (String f : FOLDERS) dir(f);
		if (!prefs().getBoolean("phone_migrated", false)) {
			prefs().edit().putBoolean("phone_migrated", true).apply();
			new Thread(() -> {
				copyAll(new File(ru.playsoftware.j2meloader.config.Config.getEmulatorDir(), "music"), dir(MUSIC), false);
				copyAll(new File(ru.playsoftware.j2meloader.config.Config.SCREENSHOTS_DIR), dir(IMAGES), true);
			}, "PhoneMigrate").start();
		}
	}

	/** Copies (never moves) the files of src into dst, skipping names that already exist. */
	private static void copyAll(File src, File dst, boolean imagesOnly) {
		File[] l = src.listFiles();
		if (l == null) return;
		for (File f : l) {
			if (!f.isFile()) continue;
			String n = f.getName().toLowerCase(Locale.ROOT);
			boolean img = n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
			boolean vid = n.endsWith(".mp4") || n.endsWith(".3gp");
			File o = new File(imagesOnly && vid ? dir(VIDEOS) : dst, f.getName());
			if (imagesOnly && !img && !vid) continue;
			if (o.exists()) continue;
			try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(o)) {
				copy(in, out);
			} catch (Exception ignored) {
			}
		}
	}

	/** Chosen base folder (e.g. Documents): files go to base/ArigatoMe/phone. */
	public static void setBase(File base) {
		File r = new File(base, "ArigatoMe/phone");
		prefs().edit().putString("phone_root", r.getPath()).putBoolean("phone_migrated", false).apply();
		init();
	}

	public static void useAppFolder() {
		prefs().edit().remove("phone_root").putBoolean("phone_migrated", false).apply();
		init();
	}

	public static boolean customRoot() {
		return prefs().getString("phone_root", null) != null;
	}

	/** Real path for a folder picked with the system picker (primary or SD storage only), or null. */
	public static File treeToFile(Uri tree) {
		try {
			String id = DocumentsContract.getTreeDocumentId(tree);
			int i = id.indexOf(':');
			String vol = i < 0 ? id : id.substring(0, i), rel = i < 0 ? "" : id.substring(i + 1);
			File base = "primary".equals(vol) ? Environment.getExternalStorageDirectory() : new File("/storage/" + vol);
			File f = rel.isEmpty() ? base : new File(base, rel);
			String lower = rel.toLowerCase(Locale.ROOT);
			if (lower.equals("android") || lower.startsWith("android/data") || lower.startsWith("android/obb")) return null;
			return f;
		} catch (Exception e) {
			return null;
		}
	}

	public static boolean hasAllFiles() {
		if (android.os.Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
		return androidx.core.content.ContextCompat.checkSelfPermission(ContextHolder.getAppContext(),
				android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
	}

	// ------------------------------------------------------------ sorting and import
	public static String folderFor(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.matches(".*\\.(jpg|jpeg|png|gif|bmp|webp)")) return IMAGES;
		if (n.matches(".*\\.(mp4|3gp|3g2|mkv|webm|avi)")) return VIDEOS;
		if (n.matches(".*\\.(mp3|ogg|oga|wav|m4a|aac|flac|wma|opus)")) return MUSIC;
		if (n.matches(".*\\.(mid|midi|amr|rng|imy)")) return TONES;
		if (n.endsWith(".nth")) return THEMES;
		if (n.matches(".*\\.(jar|jad)")) return GAMES;
		return RECEIVED;
	}

	private static final String AUDIO = "mp3|ogg|oga|wav|m4a|aac|flac|wma|opus|mid|midi|amr|aiff|aif|ape|mka|3gp|rng|imy";
	private static final String VIDEO = "mp4|3gp|3g2|mkv|webm|avi|mov|flv|wmv|mpg|mpeg|m4v|ts|rmvb";

	/** What each folder takes: Themes only .nth, Games only .jar/.jad, Images png/jpg/gif, Music and Videos any audio / video. */
	public static boolean accepts(String folder, String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (folder == null || RECEIVED.equals(folder)) return true;
		switch (folder) {
			case IMAGES: return n.matches(".*\\.(png|jpg|jpeg|gif)");
			case VIDEOS: return n.matches(".*\\.(" + VIDEO + ")");
			case MUSIC: return n.matches(".*\\.(" + AUDIO.replace("|3gp", "").replace("|rng|imy", "") + ")");
			case RECORDINGS: return n.matches(".*\\.(mp3|ogg|wav|m4a|aac|amr|3gp|flac|opus)");
			case TONES: return n.matches(".*\\.(" + AUDIO + ")");
			case THEMES: return n.endsWith(".nth");
			case GAMES: return n.endsWith(".jar") || n.endsWith(".jad");
			default: return true;
		}
	}

	/** Files skipped by the last import because the folder does not take their type. */
	public static volatile int lastSkipped;

	public static boolean isAudio(String n) {
		return n.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|ogg|oga|wav|m4a|aac|flac|wma|opus|mid|midi|amr|3gp)");
	}

	public static void copy(InputStream in, OutputStream out) throws java.io.IOException {
		byte[] b = new byte[16384];
		int n;
		while ((n = in.read(b)) > 0) out.write(b, 0, n);
	}

	private static String displayName(Context c, Uri u) {
		String name = null;
		try (Cursor q = c.getContentResolver().query(u, null, null, null, null)) {
			if (q != null && q.moveToFirst()) {
				int i = q.getColumnIndex(OpenableColumns.DISPLAY_NAME);
				if (i >= 0) name = q.getString(i);
			}
		} catch (Exception ignored) {
		}
		if (name == null) name = u.getLastPathSegment();
		if (name == null) name = "file" + System.currentTimeMillis();
		return name.replace('/', '_');
	}

	private static File unique(File dir, String name) {
		File f = new File(dir, name);
		if (!f.exists()) return f;
		int dot = name.lastIndexOf('.');
		String b = dot > 0 ? name.substring(0, dot) : name, e = dot > 0 ? name.substring(dot) : "";
		for (int i = 2; i < 1000; i++) {
			f = new File(dir, b + " (" + i + ")" + e);
			if (!f.exists()) return f;
		}
		return f;
	}

	/**
	 * Imports picked files. {@code hint} is the folder the user is in (null = sort by type). Zips are unpacked
	 * into the right folders, except in Games where they are kept whole so they can be installed from there.
	 * Returns how many files arrived.
	 */
	public static int importAll(Context c, List<Uri> uris, String hint) {
		int n = 0;
		lastSkipped = 0;
		for (Uri u : uris) {
			String name = displayName(c, u);
			String low = name.toLowerCase(Locale.ROOT);
			try {
				if (low.endsWith(".zip") && (hint == null || !RECEIVED.equals(hint))) {
					try (InputStream in = c.getContentResolver().openInputStream(u)) {
						n += unzip(in, hint);
					}
					continue;
				}
				String f = hint != null ? hint : folderFor(name);
				if (!accepts(f, name)) {
					lastSkipped++;
					continue;
				}
				File out = unique(dir(f), name);
				try (InputStream in = c.getContentResolver().openInputStream(u);
					 OutputStream os = new FileOutputStream(out)) {
					copy(in, os);
				}
				n++;
			} catch (Exception ignored) {
			}
		}
		return n;
	}

	private static int unzip(InputStream in, String hint) throws java.io.IOException {
		int n = 0;
		try (ZipInputStream z = new ZipInputStream(in)) {
			ZipEntry e;
			while ((e = z.getNextEntry()) != null) {
				if (e.isDirectory()) continue;
				String name = e.getName();
				name = name.substring(name.lastIndexOf('/') + 1);
				if (name.isEmpty() || name.startsWith(".")) continue;
				String f = hint != null ? hint : folderFor(name);
				if (!accepts(f, name)) {
					lastSkipped++;
					continue;
				}
				File out = unique(dir(f), name);
				try (OutputStream os = new FileOutputStream(out)) {
					copy(z, os);
				}
				n++;
			}
		}
		return n;
	}

	/** Bluetooth-received files: copies new files from the system Bluetooth folder into Received files. */
	public static int collectBluetooth() {
		int n = 0;
		File[] srcs = {new File(Environment.getExternalStorageDirectory(), "Download/Bluetooth"),
				new File(Environment.getExternalStorageDirectory(), "Bluetooth")};
		for (File s : srcs) {
			File[] l = s.listFiles();
			if (l == null) continue;
			for (File f : l) {
				if (!f.isFile()) continue;
				File out = new File(dir(RECEIVED), f.getName());
				if (out.exists() && out.length() == f.length()) continue;
				try (InputStream in = new FileInputStream(f); OutputStream os = new FileOutputStream(unique(dir(RECEIVED), f.getName()))) {
					copy(in, os);
					n++;
				} catch (Exception ignored) {
				}
			}
		}
		return n;
	}

	public static List<File> list(File dir, String folder) {
		List<File> all = list(dir);
		if (folder == null || RECEIVED.equals(folder)) return all;
		List<File> out = new ArrayList<>();
		for (File f : all) if (f.isFile() && accepts(folder, f.getName())) out.add(f);
		return out;
	}

	public static List<File> list(File dir) {
		List<File> out = new ArrayList<>();
		File[] l = dir.listFiles();
		if (l == null) return out;
		java.util.Arrays.sort(l, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1)
				: String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName()));
		for (File f : l) if (!f.getName().startsWith(".")) out.add(f);
		return out;
	}
}
