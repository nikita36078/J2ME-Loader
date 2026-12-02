package ru.playsoftware.j2meloader.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import ru.playsoftware.j2meloader.util.Theme;

/** Colour of the phone body (bezel and keypad): the theme wallpaper, blurred; plain grey without a theme. */
final class BodyFill {
	private BodyFill() {
	}

	static final int PLAIN = 0xFF44484E;
	private static Bitmap src, soft;
	private static final Paint P = new Paint(Paint.FILTER_BITMAP_FLAG);
	private static final Rect S = new Rect(), D = new Rect();

	private static Bitmap blurred() {
		Theme th = Theme.cur;
		Bitmap b = null;
		try {
			if (th != null) b = th.wallpaperBmp();
		} catch (Throwable ignored) {
		}
		if (b == null) {
			src = null;
			soft = null;
			return null;
		}
		if (b != src) {
			src = b;
			int w = 24, h = Math.max(8, Math.round(24f * b.getHeight() / Math.max(1, b.getWidth())));
			Bitmap a = Bitmap.createScaledBitmap(b, w, h, true);
			soft = a; // upscaled with filtering later = soft, blurry look
		}
		return soft;
	}

	/** Paints the body behind view v so that bezel and keypad form one continuous surface. */
	static void paint(View v, Canvas c) {
		base(v, c);
		// layered body: light from above, darker toward the chin, and a thin edge highlight
		int w = v.getWidth(), h = v.getHeight();
		if (w <= 0 || h <= 0) return;
		Paint g = new Paint();
		g.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
				new int[]{0x22FFFFFF, 0x00FFFFFF, 0x33000000}, new float[]{0f, 0.45f, 1f},
				android.graphics.Shader.TileMode.CLAMP));
		c.drawRect(0, 0, w, h, g);
		g.setShader(null);
		g.setStyle(Paint.Style.STROKE);
		g.setStrokeWidth(2f);
		g.setColor(0x26FFFFFF);
		c.drawRect(1f, 1f, w - 1f, h - 1f, g);
	}

	private static void base(View v, Canvas c) {
		Bitmap b = blurred();
		if (b == null) {
			c.drawColor(PLAIN);
			return;
		}
		View root = v.getRootView();
		int[] loc = new int[2];
		v.getLocationInWindow(loc);
		int rw = Math.max(1, root.getWidth()), rh = Math.max(1, root.getHeight());
		// centre-crop the wallpaper over the whole window
		float sc = Math.max(rw / (float) b.getWidth(), rh / (float) b.getHeight());
		int cw = Math.round(rw / sc), ch = Math.round(rh / sc);
		S.set((b.getWidth() - cw) / 2, (b.getHeight() - ch) / 2, (b.getWidth() + cw) / 2, (b.getHeight() + ch) / 2);
		D.set(0, 0, rw, rh);
		c.save();
		c.translate(-loc[0] + 0f, -loc[1] + 0f);
		c.drawBitmap(b, S, D, P);
		c.drawColor(0x66000000);
		c.restore();
	}
}
