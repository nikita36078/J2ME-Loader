package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The player's own theme: a picture or an animated GIF for the wallpaper, start screen, main menu and
 * home screen. Files live in my_theme/ (one per slot), so the whole theme can be copied between phones.
 */
public final class MyTheme {
	public static final String WALLPAPER = "wallpaper", START = "start", MENU = "menu", HOME = "home";
	public static final String[] SLOTS = {WALLPAPER, START, MENU, HOME};
	private static final Map<String, Drawable> cache = new HashMap<>();
	private static boolean loaded;
	private static int dim = 1;

	private MyTheme() {
	}

	private static File dir(Context c) {
		File d = new File(c.getApplicationContext().getFilesDir(), "my_theme");
		//noinspection ResultOfMethodCallIgnored
		d.mkdirs();
		return d;
	}

	private static File file(Context c, String slot, boolean gif) {
		return new File(dir(c), slot + (gif ? ".gif" : ".jpg"));
	}

	public static void reload(Context c) {
		cache.clear();
		loaded = true;
		try {
			dim = Integer.parseInt(read(new File(dir(c), "dim"), "1"));
		} catch (Exception e) {
			dim = 1;
		}
		for (String s : SLOTS) {
			Drawable d = fresh(c, s);
			if (d != null) cache.put(s, d);
		}
	}

	/** A new drawable of the slot's picture (each view needs its own, they keep their own bounds). */
	public static Drawable fresh(Context c, String s) {
		try {
			File g = file(c, s, true), j = file(c, s, false);
			if (g.isFile()) {
				Movie m = Movie.decodeFile(g.getPath());
				if (m != null && m.duration() > 0) return new MovieDrawable(m);
				Bitmap b = BitmapFactory.decodeFile(g.getPath());
				return b == null ? null : new BitmapDrawable(c.getResources(), b);
			} else if (j.isFile()) {
				Bitmap b = BitmapFactory.decodeFile(j.getPath());
				if (b != null) return new BitmapDrawable(c.getResources(), b);
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static String read(File f, String def) {
		try {
			return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8").trim();
		} catch (Exception e) {
			return def;
		}
	}

	public static void ensure(Context c) {
		if (!loaded) reload(c);
	}

	public static Drawable get(String slot) {
		return cache.get(slot);
	}

	public static boolean has(Context c, String slot) {
		ensure(c);
		return cache.containsKey(slot);
	}

	public static int dim() {
		return dim;
	}

	public static void setDim(Context c, int level) {
		try {
			java.nio.file.Files.write(new File(dir(c), "dim").toPath(), String.valueOf(level).getBytes("UTF-8"));
		} catch (Exception ignored) {
		}
		dim = level;
	}

	public static void clear(Context c, String slot) {
		//noinspection ResultOfMethodCallIgnored
		file(c, slot, true).delete();
		//noinspection ResultOfMethodCallIgnored
		file(c, slot, false).delete();
		reload(c);
	}

	/** Copies a picked picture (kept as is when it is a GIF, shrunk to a JPEG otherwise). */
	public static boolean save(Context c, String slot, Uri uri) {
		try {
			byte[] head = new byte[6];
			try (InputStream in = c.getContentResolver().openInputStream(uri)) {
				if (in == null || in.read(head) < 6) return false;
			}
			boolean gif = head[0] == 'G' && head[1] == 'I' && head[2] == 'F';
			if (gif) {
				try (InputStream in = c.getContentResolver().openInputStream(uri);
					 FileOutputStream out = new FileOutputStream(file(c, slot, true))) {
					byte[] b = new byte[16384];
					int n;
					long total = 0;
					while ((n = in.read(b)) > 0) {
						out.write(b, 0, n);
						total += n;
						if (total > 25L * 1024 * 1024) return false;
					}
				}
				//noinspection ResultOfMethodCallIgnored
				file(c, slot, false).delete();
			} else {
				BitmapFactory.Options o = new BitmapFactory.Options();
				o.inJustDecodeBounds = true;
				try (InputStream in = c.getContentResolver().openInputStream(uri)) {
					BitmapFactory.decodeStream(in, null, o);
				}
				int sample = 1;
				while (Math.max(o.outWidth, o.outHeight) / sample > 1600) sample *= 2;
				o = new BitmapFactory.Options();
				o.inSampleSize = sample;
				Bitmap b;
				try (InputStream in = c.getContentResolver().openInputStream(uri)) {
					b = BitmapFactory.decodeStream(in, null, o);
				}
				if (b == null) return false;
				try (FileOutputStream out = new FileOutputStream(file(c, slot, false))) {
					b.compress(Bitmap.CompressFormat.JPEG, 90, out);
				}
				//noinspection ResultOfMethodCallIgnored
				file(c, slot, true).delete();
			}
			reload(c);
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	/** Paints a slot's picture centre-cropped to w x h. Returns true when it is animated (the caller keeps redrawing). */
	public static boolean cover(Canvas c, Drawable d, float w, float h, int alpha) {
		if (d == null) return false;
		try {
			if (d instanceof MovieDrawable) {
				d.setBounds(0, 0, Math.round(w), Math.round(h));
				d.setAlpha(alpha);
				d.draw(c);
				return true;
			}
			if (d instanceof BitmapDrawable) {
				Bitmap b = ((BitmapDrawable) d).getBitmap();
				if (b == null) return false;
				float s = Math.max(w / b.getWidth(), h / b.getHeight());
				android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
				p.setAlpha(alpha);
				c.save();
				c.clipRect(0, 0, w, h);
				c.translate((w - b.getWidth() * s) / 2f, (h - b.getHeight() * s) / 2f);
				c.scale(s, s);
				c.drawBitmap(b, 0, 0, p);
				c.restore();
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	/** Darkens the picture a little so text stays readable. */
	public static void shade(Canvas c, float w, float h) {
		int a = dim == 0 ? 0 : dim == 1 ? 0x33 : dim == 2 ? 0x66 : 0x99;
		if (a > 0) c.drawColor(a << 24);
	}

	/** Writes every theme picture and the dimming level into one zip. Returns the number of files. */
	public static int exportZip(Context c, File out) throws java.io.IOException {
		int n = 0;
		File[] fs = dir(c).listFiles();
		try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(out))) {
			if (fs != null) for (File f : fs) {
				if (!f.isFile()) continue;
				z.putNextEntry(new java.util.zip.ZipEntry(f.getName()));
				try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
					byte[] b = new byte[16384];
					int r;
					while ((r = in.read(b)) > 0) z.write(b, 0, r);
				}
				z.closeEntry();
				n++;
			}
		}
		return n;
	}

	/** Replaces the theme with the one in a zip made by exportZip. Returns the number of files, 0 if none fit. */
	public static int importZip(Context c, File zip) throws java.io.IOException {
		java.util.Set<String> ok = new java.util.HashSet<>(java.util.Arrays.asList("dim"));
		for (String sl : SLOTS) {
			ok.add(sl + ".jpg");
			ok.add(sl + ".gif");
		}
		int n = 0;
		try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.FileInputStream(zip))) {
			java.util.zip.ZipEntry e;
			while ((e = z.getNextEntry()) != null) {
				if (e.isDirectory() || !ok.contains(e.getName())) continue;
				if (n == 0) {
					File[] old = dir(c).listFiles();
					if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
						f.delete();
				}
				try (FileOutputStream o = new FileOutputStream(new File(dir(c), e.getName()))) {
					byte[] b = new byte[16384];
					int r;
					while ((r = z.read(b)) > 0) o.write(b, 0, r);
				}
				n++;
			}
		}
		reload(c);
		return n;
	}
}
