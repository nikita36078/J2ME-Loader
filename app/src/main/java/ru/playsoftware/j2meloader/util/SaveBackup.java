package ru.playsoftware.j2meloader.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import ru.playsoftware.j2meloader.config.Config;

/** Keeps the last few copies of a game's save data and puts one back on request. */
public final class SaveBackup {
	private static final int KEEP = 5;

	private SaveBackup() {
	}

	public static File dir(String game) {
		return new File(Config.getEmulatorDir() + "/Save backups/" + game);
	}

	/** Newest first. */
	public static List<File> list(String game) {
		List<File> out = new ArrayList<>();
		File[] fs = dir(game).listFiles();
		if (fs != null) for (File f : fs) if (f.getName().endsWith(".zip")) out.add(f);
		Collections.sort(out, (a, b) -> b.getName().compareTo(a.getName()));
		return out;
	}

	public static String label(File zip) {
		try {
			Date d = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(zip.getName().replace(".zip", ""));
			return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(d);
		} catch (Exception e) {
			return zip.getName();
		}
	}

	private static long signature(File f) {
		if (f.isFile()) return f.length() * 31 + f.lastModified();
		long s = 0;
		File[] kids = f.listFiles();
		if (kids != null) for (File k : kids) s += signature(k) + k.getName().hashCode();
		return s;
	}

	private static boolean hasFiles(File f) {
		if (f.isFile()) return true;
		File[] kids = f.listFiles();
		if (kids != null) for (File k : kids) if (hasFiles(k)) return true;
		return false;
	}

	/** Copies the save folder into a new zip. Without force, does nothing when nothing changed since the last copy. Returns the zip or null. */
	public static File backup(File data, String game, boolean force) {
		try {
			if (data == null || !data.isDirectory() || !hasFiles(data)) return null;
			File dir = dir(game);
			//noinspection ResultOfMethodCallIgnored
			dir.mkdirs();
			long sig = signature(data);
			File sigFile = new File(dir, ".sig");
			if (!force && sigFile.isFile()) {
				try (InputStream in = new FileInputStream(sigFile)) {
					byte[] b = new byte[64];
					int n = in.read(b);
					if (n > 0 && String.valueOf(sig).equals(new String(b, 0, n, "UTF-8").trim())) return null;
				}
			}
			File out = new File(dir, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".zip");
			try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out))) {
				add(z, data, "");
			}
			try (FileOutputStream os = new FileOutputStream(sigFile)) {
				os.write(String.valueOf(sig).getBytes("UTF-8"));
			}
			List<File> all = list(game);
			for (int i = KEEP; i < all.size(); i++) //noinspection ResultOfMethodCallIgnored
				all.get(i).delete();
			return out;
		} catch (Throwable t) {
			return null;
		}
	}

	private static void add(ZipOutputStream z, File f, String rel) throws Exception {
		File[] kids = f.listFiles();
		if (kids == null) return;
		byte[] buf = new byte[8192];
		for (File k : kids) {
			String name = rel + k.getName();
			if (k.isDirectory()) {
				add(z, k, name + "/");
			} else {
				z.putNextEntry(new ZipEntry(name));
				try (InputStream in = new FileInputStream(k)) {
					int n;
					while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
				}
				z.closeEntry();
			}
		}
	}

	private static void wipe(File f) {
		File[] kids = f.listFiles();
		if (kids != null) for (File k : kids) {
			wipe(k);
			//noinspection ResultOfMethodCallIgnored
			k.delete();
		}
	}

	/** Replaces the save folder with the contents of a backup. Returns false when it failed. */
	public static boolean restore(File zip, File data) {
		try {
			//noinspection ResultOfMethodCallIgnored
			data.mkdirs();
			String root = data.getCanonicalPath() + File.separator;
			wipe(data);
			byte[] buf = new byte[8192];
			try (ZipInputStream z = new ZipInputStream(new FileInputStream(zip))) {
				ZipEntry e;
				while ((e = z.getNextEntry()) != null) {
					File out = new File(data, e.getName());
					// never write outside the save folder
					if (!out.getCanonicalPath().startsWith(root)) continue;
					if (e.isDirectory()) {
						//noinspection ResultOfMethodCallIgnored
						out.mkdirs();
						continue;
					}
					//noinspection ResultOfMethodCallIgnored
					out.getParentFile().mkdirs();
					try (FileOutputStream os = new FileOutputStream(out)) {
						int n;
						while ((n = z.read(buf)) > 0) os.write(buf, 0, n);
					}
				}
			}
			return true;
		} catch (Throwable t) {
			return false;
		}
	}
}
