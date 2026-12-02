package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import ru.playsoftware.j2meloader.R;

/** Start-up and shut-down screen: brand name fades in or out with a jingle. */
public class BootView extends View {
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Brand brand;
	private final boolean shutdown;
	private final long start = System.currentTimeMillis();
	private long DURATION = 2300;
	private android.graphics.Movie gfx;

	public BootView(Context context, Brand brand, boolean shutdown, Runnable onDone) {
		super(context);
		this.brand = brand;
		this.shutdown = shutdown;
		setClickable(true);
		ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		java.io.File tone = th == null ? null : (shutdown ? (th.shutdownTone != null ? th.file(th.shutdownTone) : null) : (th.startupTone != null ? th.file(th.startupTone) : null));
		if (th != null) {
			gfx = th.movie(shutdown ? th.shutdownGfx : th.startupGfx);
			if (gfx != null) {
				DURATION = Math.max(2300, Math.min(6000, gfx.duration()));
				setLayerType(LAYER_TYPE_SOFTWARE, null);
			}
		}
		boolean played = false;
		if (tone != null) {
			try {
				final android.media.MediaPlayer mp = new android.media.MediaPlayer();
				mp.setDataSource(tone.getPath());
				mp.prepare();
				mp.start();
				new Handler(Looper.getMainLooper()).postDelayed(() -> {
					try {
						mp.release();
					} catch (Exception ignored) {
					}
				}, DURATION + 1500);
				played = true;
			} catch (Exception ignored) {
			}
		}
		if (!played) Jingle.play(brand.jingle, shutdown);
		new Handler(Looper.getMainLooper()).postDelayed(onDone, DURATION);
	}

	private Typeface font;
	private android.graphics.Bitmap logo;

	@Override
	protected void onDraw(Canvas c) {
		long t = System.currentTimeMillis() - start;
		float p = Math.min(1f, t / (float) DURATION);
		float a = Math.max(0f, shutdown ? 1f - p : Math.min(1f, p * 2.2f));
		c.drawColor(0xFF000000);
		float w = getWidth(), h = getHeight();
		ru.playsoftware.j2meloader.util.MyTheme.ensure(getContext());
		android.graphics.drawable.Drawable mine = ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.START);
		if (mine != null) {
			ru.playsoftware.j2meloader.util.MyTheme.cover(c, mine, w, h, Math.round(255 * a));
			if (p < 1f) postInvalidateOnAnimation();
			return;
		}
		if (gfx != null) {
			gfx.setTime((int) Math.min(t, gfx.duration() - 1));
			float sc = Math.min(w / gfx.width(), h / gfx.height());
			c.save();
			c.translate((w - gfx.width() * sc) / 2f, (h - gfx.height() * sc) / 2f);
			c.scale(sc, sc);
			gfx.draw(c, 0, 0);
			c.restore();
			if (p < 1f) postInvalidateOnAnimation();
			return;
		}
		if (font == null) {
			try {
				font = Typeface.createFromAsset(getContext().getAssets(), "Pacifico-Regular.ttf");
			} catch (Exception e) {
				font = Typeface.DEFAULT_BOLD;
			}
		}
		if (logo == null) {
			logo = android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.java_logo);
		}
		float pop = shutdown ? 1f : 0.94f + 0.06f * Math.min(1f, p * 3f);
		c.save();
		c.scale(pop, pop, w / 2f, h / 2f);
		paint.setTextAlign(Paint.Align.CENTER);
		paint.setColor(0xFFFFFFFF);
		paint.setAlpha((int) (255 * a));
		paint.setTypeface(font);
		paint.setTextSize(Math.min(w * 0.17f, h * 0.1f));
		if (ru.playsoftware.j2meloader.util.Theme.cur == null) c.drawText("ArigatoMe", w / 2f, h * 0.44f, paint);
		if (logo != null) {
			float lw = Math.min(w * 0.36f, h * 0.2f * logo.getWidth() / logo.getHeight());
			float lh = lw * logo.getHeight() / logo.getWidth();
			android.graphics.RectF dst = new android.graphics.RectF(w / 2f - lw / 2f, h * 0.49f,
					w / 2f + lw / 2f, h * 0.49f + lh);
			paint.setAlpha((int) (255 * a));
			c.drawBitmap(logo, null, dst, paint);
		}
		c.restore();
		if (p < 1f) postInvalidateOnAnimation();
	}
}
