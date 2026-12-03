package ru.playsoftware.j2meloader.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.File;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Small preview pictures for files: photos, video frames, album art, game icons and theme previews. */
public final class Thumbs {
	public interface Ready {
		void done();
	}

	private static final int SIZE = 96;
	private static final LruCache<String, Bitmap> CACHE = new LruCache<>(120);
	private static final Set<String> NONE = java.util.Collections.synchronizedSet(new HashSet<>());
	private static final Set<String> BUSY = java.util.Collections.synchronizedSet(new HashSet<>());
	private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
	private static final Handler UI = new Handler(Looper.getMainLooper());

	private Thumbs() {
	}

	private static String key(File f) {
		return f.getPath() + "|" + f.lastModified();
	}

	/** Cached thumbnail, or null (and a background load is started the first time). */
	public static Bitmap get(File f, Ready cb) {
		String k = key(f);
		Bitmap b = CACHE.get(k);
		if (b != null || NONE.contains(k)) return b;
		if (!BUSY.add(k)) return null;
		POOL.execute(() -> {
			Bitmap r = null;
			try {
				r = load(f);
			} catch (Throwable ignored) {
			}
			if (r != null) CACHE.put(k, r);
			else NONE.add(k);
			BUSY.remove(k);
			if (r != null) UI.post(cb::done);
		});
		return null;
	}

	/** True for types that have a thumbnail (others get a plain icon). */
	public static boolean can(File f) {
		String n = f.getName().toLowerCase(Locale.ROOT);
		return n.matches(".*\\.(png|jpg|jpeg|gif|bmp|webp|mp4|3gp|mkv|webm|avi|mov|mp3|m4a|ogg|flac|aac|wav|jar|nth)");
	}

	private static Bitmap decode(byte[] d) {
		BitmapFactory.Options o = new BitmapFactory.Options();
		o.inJustDecodeBounds = true;
		BitmapFactory.decodeByteArray(d, 0, d.length, o);
		int s = 1;
		while (o.outWidth / (s * 2) >= SIZE && o.outHeight / (s * 2) >= SIZE) s *= 2;
		o = new BitmapFactory.Options();
		o.inSampleSize = s;
		return BitmapFactory.decodeByteArray(d, 0, d.length, o);
	}

	private static byte[] read(ZipFile z, ZipEntry e) throws java.io.IOException {
		try (InputStream in = z.getInputStream(e)) {
			java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
			byte[] b = new byte[8192];
			int n;
			while ((n = in.read(b)) > 0) o.write(b, 0, n);
			return o.toByteArray();
		}
	}

	private static Bitmap load(File f) throws Exception {
		String n = f.getName().toLowerCase(Locale.ROOT);
		if (n.matches(".*\\.(png|jpg|jpeg|gif|bmp|webp)")) {
			BitmapFactory.Options o = new BitmapFactory.Options();
			o.inJustDecodeBounds = true;
			BitmapFactory.decodeFile(f.getPath(), o);
			int s = 1;
			while (o.outWidth / (s * 2) >= SIZE && o.outHeight / (s * 2) >= SIZE) s *= 2;
			o = new BitmapFactory.Options();
			o.inSampleSize = s;
			return BitmapFactory.decodeFile(f.getPath(), o);
		}
		if (n.matches(".*\\.(mp4|3gp|mkv|webm|avi|mov)")) {
			MediaMetadataRetriever r = new MediaMetadataRetriever();
			try {
				r.setDataSource(f.getPath());
				Bitmap b = r.getFrameAtTime(1_000_000);
				if (b == null) b = r.getFrameAtTime();
				return b == null ? null : Bitmap.createScaledBitmap(b, SIZE, Math.max(1, SIZE * b.getHeight() / b.getWidth()), true);
			} finally {
				r.release();
			}
		}
		if (n.matches(".*\\.(mp3|m4a|ogg|flac|aac|wav)")) {
			MediaMetadataRetriever r = new MediaMetadataRetriever();
			try {
				r.setDataSource(f.getPath());
				byte[] pic = r.getEmbeddedPicture();
				return pic == null ? null : decode(pic);
			} finally {
				r.release();
			}
		}
		if (n.endsWith(".jar")) return jarIcon(f);
		if (n.endsWith(".nth")) return themePreview(f);
		return null;
	}

	private static Bitmap jarIcon(File f) throws Exception {
		try (ZipFile z = new ZipFile(f)) {
			ZipEntry m = z.getEntry("META-INF/MANIFEST.MF");
			String icon = null;
			if (m != null) {
				String text = new String(read(z, m), "UTF-8").replace("\r\n ", "").replace("\n ", "");
				for (String line : text.split("\r?\n")) {
					if (line.startsWith("MIDlet-Icon:")) {
						icon = line.substring(12).trim();
						break;
					}
					if (icon == null && line.startsWith("MIDlet-1:")) {
						String[] p = line.substring(9).split(",");
						if (p.length > 1 && !p[1].trim().isEmpty()) icon = p[1].trim();
					}
				}
			}
			if (icon != null) {
				if (icon.startsWith("/")) icon = icon.substring(1);
				ZipEntry e = z.getEntry(icon);
				if (e != null) return decode(read(z, e));
			}
			Enumeration<? extends ZipEntry> en = z.entries();
			while (en.hasMoreElements()) {
				ZipEntry e = en.nextElement();
				String nm = e.getName().toLowerCase(Locale.ROOT);
				if (nm.endsWith(".png") && (nm.contains("icon") || nm.contains("logo"))) return decode(read(z, e));
			}
		}
		return null;
	}

	private static Bitmap themePreview(File f) throws Exception {
		try (ZipFile z = new ZipFile(f)) {
			ZipEntry best = null;
			int bestScore = -1;
			Enumeration<? extends ZipEntry> en = z.entries();
			while (en.hasMoreElements()) {
				ZipEntry e = en.nextElement();
				String nm = e.getName().toLowerCase(Locale.ROOT);
				if (e.isDirectory() || !nm.matches(".*\\.(png|jpg|jpeg|gif)")) continue;
				int sc = nm.contains("preview") ? 100 : nm.contains("wallpaper") ? 60 : nm.contains("idle") || nm.contains("bg") ? 40
						: nm.contains("background") ? 30 : 1;
				sc += (int) Math.min(20, e.getSize() / 4096);
				if (sc > bestScore) {
					bestScore = sc;
					best = e;
				}
			}
			return best == null ? null : decode(read(z, best));
		}
	}
}
