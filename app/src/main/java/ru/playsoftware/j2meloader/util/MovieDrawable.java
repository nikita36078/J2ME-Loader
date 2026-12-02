package ru.playsoftware.j2meloader.util;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Movie;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Plays an animated GIF, centre-cropped to its bounds. Frames are rendered off-screen so it also works on hardware canvases. */
public class MovieDrawable extends Drawable {
	private final Movie movie;
	private final long start = System.currentTimeMillis();
	private Bitmap buf;
	private Canvas bc;
	private float k = 1f;
	private long lastT = -1000;
	private int alpha = 255;
	private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);

	public MovieDrawable(Movie m) {
		movie = m;
	}

	@Override
	public void draw(Canvas c) {
		int w = getBounds().width(), h = getBounds().height();
		if (w <= 0 || h <= 0 || movie.width() <= 0 || movie.height() <= 0) return;
		try {
			if (buf == null) {
				k = Math.min(1f, 640f / Math.max(movie.width(), movie.height()));
				buf = Bitmap.createBitmap(Math.max(1, Math.round(movie.width() * k)),
						Math.max(1, Math.round(movie.height() * k)), Bitmap.Config.ARGB_8888);
				bc = new Canvas(buf);
			}
			long t = (System.currentTimeMillis() - start) % Math.max(1, movie.duration());
			if (Math.abs(t - lastT) >= 40) {
				lastT = t;
				movie.setTime((int) t);
				buf.eraseColor(0);
				bc.save();
				bc.scale(k, k);
				movie.draw(bc, 0, 0);
				bc.restore();
			}
			float s = Math.max(w / (float) buf.getWidth(), h / (float) buf.getHeight());
			paint.setAlpha(alpha);
			c.save();
			c.clipRect(getBounds());
			c.translate(getBounds().left + (w - buf.getWidth() * s) / 2f, getBounds().top + (h - buf.getHeight() * s) / 2f);
			c.scale(s, s);
			c.drawBitmap(buf, 0, 0, paint);
			c.restore();
		} catch (Throwable ignored) {
		}
		invalidateSelf();
	}

	@Override
	public void setAlpha(int a) {
		alpha = a;
	}

	@Override
	public void setColorFilter(ColorFilter cf) {
	}

	@Override
	public int getOpacity() {
		return PixelFormat.OPAQUE;
	}
}
