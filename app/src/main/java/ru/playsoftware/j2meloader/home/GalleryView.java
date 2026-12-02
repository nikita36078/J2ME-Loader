package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.playsoftware.j2meloader.config.Config;

/** Screenshot viewer drawn inside the phone screen. */
public class GalleryView extends View {
	public interface Host {
		void confirmDelete(String name, Runnable yes);
	}

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final List<File> files = new ArrayList<>();
	private int index;
	private Bitmap bmp;
	private Host host;
	private float zoom = 1f, panX, panY;
	private final android.view.ScaleGestureDetector scaler;
	private final android.view.GestureDetector gestures;

	public GalleryView(Context context) {
		this(context, null);
	}

	public GalleryView(Context context, AttributeSet attrs) {
		super(context, attrs);
		scaler = new android.view.ScaleGestureDetector(context, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
			@Override
			public boolean onScale(android.view.ScaleGestureDetector d) {
				zoom = Math.max(1f, Math.min(6f, zoom * d.getScaleFactor()));
				if (zoom == 1f) {
					panX = 0;
					panY = 0;
				}
				invalidate();
				return true;
			}
		});
		gestures = new android.view.GestureDetector(context, new android.view.GestureDetector.SimpleOnGestureListener() {
			@Override
			public boolean onDown(MotionEvent e) {
				return true;
			}

			@Override
			public boolean onDoubleTap(MotionEvent e) {
				zoom = zoom > 1.01f ? 1f : 2.5f;
				panX = 0;
				panY = 0;
				invalidate();
				return true;
			}

			@Override
			public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
				if (zoom > 1.01f) {
					panX -= dx;
					panY -= dy;
					invalidate();
				}
				return true;
			}

			@Override
			public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
				if (zoom <= 1.01f && Math.abs(vx) > Math.abs(vy) && Math.abs(vx) > 600) {
					move(vx < 0 ? 1 : -1);
					return true;
				}
				return false;
			}
		});
	}

	public void setHost(Host h) {
		host = h;
	}

	public void reload() {
		files.clear();
		File[] all = new File(ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.IMAGES).getPath()).listFiles();
		if (all != null) {
			Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
			for (File f : all) {
				String n = f.getName().toLowerCase();
				if (f.isFile() && (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif"))) files.add(f);
			}
		}
		index = Math.max(0, Math.min(files.size() - 1, index));
		load();
	}

	public void select(File f) {
		int i = files.indexOf(f);
		if (i >= 0) {
			index = i;
			load();
		}
	}

	private void load() {
		if (bmp != null) {
			bmp.recycle();
			bmp = null;
		}
		if (!files.isEmpty()) {
			try {
				BitmapFactory.Options o = new BitmapFactory.Options();
				o.inJustDecodeBounds = true;
				BitmapFactory.decodeFile(files.get(index).getPath(), o);
				int big = Math.max(o.outWidth, o.outHeight), ss = 1;
				while (big / ss > 2048) ss *= 2;
				o.inJustDecodeBounds = false;
				o.inSampleSize = ss;
				bmp = BitmapFactory.decodeFile(files.get(index).getPath(), o);
			} catch (Throwable ignored) {
			}
		}
		zoom = 1f;
		panX = 0;
		panY = 0;
		invalidate();
	}

	private boolean slideshow;
	private final android.os.Handler slideHandler = new android.os.Handler(android.os.Looper.getMainLooper());
	private final Runnable slideTick = new Runnable() {
		@Override
		public void run() {
			if (!slideshow) return;
			move(1);
			slideHandler.postDelayed(this, 3000);
		}
	};

	public boolean isSlideshow() {
		return slideshow;
	}

	public void toggleSlideshow() {
		slideshow = !slideshow;
		slideHandler.removeCallbacks(slideTick);
		if (slideshow) slideHandler.postDelayed(slideTick, 3000);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		slideshow = false;
		slideHandler.removeCallbacks(slideTick);
	}

	public void move(int d) {
		if (files.isEmpty()) return;
		index = (index + d + files.size()) % files.size();
		load();
	}

	public File current() {
		return files.isEmpty() ? null : files.get(index);
	}

	public void deleteCurrent() {
		if (files.isEmpty() || host == null) return;
		final File f = files.get(index);
		host.confirmDelete(f.getName(), () -> {
			//noinspection ResultOfMethodCallIgnored
			f.delete();
			reload();
		});
	}

	@Override
	protected void onDraw(Canvas c) {
		ru.playsoftware.j2meloader.util.Fonts.plain(paint, getContext(), false);
		float w = getWidth(), h = getHeight();
		Brand.paintBg(c, getWidth(), getHeight());
		float th = h * 0.09f;
		paint.setColor(Brand.cur().title);
		c.drawRect(0, 0, w, th, paint);
		paint.setColor(0xFFFFFFFF);
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 1.1f);
		paint.setTextAlign(Paint.Align.LEFT);
		ru.playsoftware.j2meloader.util.Fonts.text(c, "🖼 Gallery", w * 0.04f, th * 0.72f, paint);
		if (files.isEmpty()) {
			paint.setColor(Brand.fg());
			paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
			ru.playsoftware.j2meloader.util.Fonts.text(c, "No screenshots yet.", w * 0.04f, th * 2f, paint);
			return;
		}
		if (bmp != null) {
			float availH = h - th - h * 0.1f;
			float s = Math.min(w / bmp.getWidth(), availH / bmp.getHeight());
			float bw = bmp.getWidth() * s, bh = bmp.getHeight() * s;
			bw *= zoom;
			bh *= zoom;
			float maxX = Math.max(0, (bw - w) / 2f), maxY = Math.max(0, (bh - availH) / 2f);
			panX = Math.max(-maxX, Math.min(maxX, panX));
			panY = Math.max(-maxY, Math.min(maxY, panY));
			RectF dst = new RectF((w - bw) / 2f + panX, th + (availH - bh) / 2f + panY,
					(w + bw) / 2f + panX, th + (availH + bh) / 2f + panY);
			c.save();
			c.clipRect(0, th, w, th + availH);
			c.drawBitmap(bmp, null, dst, paint);
			c.restore();
		}
		paint.setColor(Brand.fg());
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 0.9f);
		paint.setTextAlign(Paint.Align.CENTER);
		ru.playsoftware.j2meloader.util.Fonts.text(c, (index + 1) + " / " + files.size() + "   " + files.get(index).getName(), w / 2f, h * 0.97f, paint);
		paint.setTextAlign(Paint.Align.LEFT);
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		scaler.onTouchEvent(e);
		if (!scaler.isInProgress()) gestures.onTouchEvent(e);
		return true;
	}
}
