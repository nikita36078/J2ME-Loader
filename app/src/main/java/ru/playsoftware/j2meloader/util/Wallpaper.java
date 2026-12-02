package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Stores and loads the user's chosen game-menu wallpaper. */
public final class Wallpaper {
	private static final int MAX_SIZE = 1600;

	private Wallpaper() {}

	private static File file(Context context) {
		String name = ru.playsoftware.j2meloader.config.PhoneProfiles.active(context).getName();
		return new File(context.getFilesDir(), "wallpaper_" + Integer.toHexString(name.hashCode()) + ".jpg");
	}

	private static File legacy(Context context) {
		return new File(context.getFilesDir(), "wallpaper.jpg");
	}

	/** The player's own wallpaper of the active phone, drawn behind every app too (null = none). */
	public static Drawable everywhere;

	private static File gifFile(Context context) {
		return new File(file(context).getPath().replace(".jpg", ".gif"));
	}

	public static boolean save(Context context, Uri uri) {
		try {
			byte[] head = new byte[6];
			try (InputStream in = context.getContentResolver().openInputStream(uri)) {
				if (in != null && in.read(head) == 6 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F') {
					try (InputStream in2 = context.getContentResolver().openInputStream(uri);
						 FileOutputStream out = new FileOutputStream(gifFile(context))) {
						byte[] b = new byte[16384];
						int n;
						while (in2 != null && (n = in2.read(b)) > 0) out.write(b, 0, n);
					}
					//noinspection ResultOfMethodCallIgnored
					file(context).delete();
					return true;
				}
			}
		} catch (Exception ignored) {
		}
		try {
			//noinspection ResultOfMethodCallIgnored
			gifFile(context).delete();
			BitmapFactory.Options bounds = new BitmapFactory.Options();
			bounds.inJustDecodeBounds = true;
			try (InputStream in = context.getContentResolver().openInputStream(uri)) {
				if (in == null) {
					return false;
				}
				BitmapFactory.decodeStream(in, null, bounds);
			}
			int sample = 1;
			int big = Math.max(bounds.outWidth, bounds.outHeight);
			while (big / sample > MAX_SIZE) {
				sample *= 2;
			}
			BitmapFactory.Options opts = new BitmapFactory.Options();
			opts.inSampleSize = sample;
			Bitmap bmp;
			try (InputStream in = context.getContentResolver().openInputStream(uri)) {
				if (in == null) {
					return false;
				}
				bmp = BitmapFactory.decodeStream(in, null, opts);
			}
			if (bmp == null) {
				return false;
			}
			try (FileOutputStream out = new FileOutputStream(file(context))) {
				bmp.compress(Bitmap.CompressFormat.JPEG, 90, out);
			}
			bmp.recycle();
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	public static Drawable load(Context context) {
		try {
			File g = gifFile(context);
			if (g.isFile()) {
				android.graphics.Movie m = android.graphics.Movie.decodeFile(g.getPath());
				if (m != null && m.duration() > 0) return new MovieDrawable(m);
			}
		} catch (Throwable ignored) {
		}
		File f = file(context);
		if (!f.isFile()) {
			f = legacy(context);
		}
		if (!f.isFile()) {
			return null;
		}
		Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
		return bmp == null ? null : new BitmapDrawable(context.getResources(), bmp);
	}

	/** Built-in preset by name ("ocean", "forest", ...), or null. */
	public static Drawable preset(Context context, String name) {
		if (name == null || name.isEmpty()) return null;
		int id = context.getResources().getIdentifier("wp_" + name, "drawable", context.getPackageName());
		return id == 0 ? null : androidx.core.content.ContextCompat.getDrawable(context, id);
	}

	/** Wallpaper for the active phone: own image, else chosen preset, else the brand default. */
	public static Drawable resolve(Context c) {
		MyTheme.ensure(c);
		Drawable mine = MyTheme.get(MyTheme.WALLPAPER);
		if (mine != null) {
			everywhere = null;
			Drawable f = MyTheme.fresh(c, MyTheme.WALLPAPER);
			return f != null ? f : mine;
		}
		Theme th = Theme.cur;
		if (th != null) {
			String wn = th.wallpaper != null && th.wallpaper.toLowerCase(java.util.Locale.ROOT).endsWith(".gif") ? th.wallpaper : null;
			if (wn == null && th.bmp(th.wallpaper) == null) {
				String g = th.gridBg != null && th.gridBg.toLowerCase(java.util.Locale.ROOT).endsWith(".gif") ? th.gridBg : null;
				wn = g;
			}
			android.graphics.Movie mv = th.movie(wn);
			if (mv != null) return new MovieDrawable(mv);
			Bitmap tb = th.wallpaperBmp();
			if (tb != null) return new android.graphics.drawable.BitmapDrawable(c.getResources(), tb);
		}
		ru.playsoftware.j2meloader.config.ProfileModel pm = ru.playsoftware.j2meloader.config.PhoneProfiles
				.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(c));
		Drawable d = null;
		if ("custom".equals(pm.wallpaper)) {
			d = load(c);
		} else {
			String n = pm.wallpaper != null && !pm.wallpaper.isEmpty() ? pm.wallpaper
					: ru.playsoftware.j2meloader.home.Brand.get(pm.phoneBrand).defaultWallpaper;
			d = preset(c, n);
		}
		everywhere = "custom".equals(pm.wallpaper) ? load(c) : null;
		if (d == null) {
			d = androidx.core.content.ContextCompat.getDrawable(c, ru.playsoftware.j2meloader.R.drawable.c2_wallpaper);
		}
		return d;
	}

	public static void clear(Context context) {
		//noinspection ResultOfMethodCallIgnored
		file(context).delete();
		//noinspection ResultOfMethodCallIgnored
		gifFile(context).delete();
		//noinspection ResultOfMethodCallIgnored
		legacy(context).delete();
	}
}
