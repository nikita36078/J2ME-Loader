package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** Draws an old-screen look (CRT, scanlines, LCD grid, tints) over the game screen. Touches pass through. */
public class ScreenFilterView extends View {
	private final Paint paint = new Paint();
	private final Paint vignette = new Paint();
	private String mode = "off";

	public ScreenFilterView(Context context) {
		this(context, null);
	}

	public ScreenFilterView(Context context, AttributeSet attrs) {
		super(context, attrs);
		setClickable(false);
		setFocusable(false);
	}

	public void setMode(String m) {
		mode = m == null ? "off" : m;
		invalidate();
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		float r = Math.max(w, h) * 0.75f;
		if (r > 0) {
			vignette.setShader(new RadialGradient(w / 2f, h / 2f, r,
					new int[]{0x00000000, 0x00000000, 0x99000000},
					new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
		}
	}

	private void scanlines(Canvas c, int w, int h, int alpha) {
		float d = getResources().getDisplayMetrics().density;
		int period = Math.max(3, Math.round(3 * d));
		int thick = Math.max(1, period / 3);
		paint.setColor(alpha << 24);
		for (int y = 0; y < h; y += period) {
			c.drawRect(0, y, w, y + thick, paint);
		}
	}

	private void rgbMask(Canvas c, int w, int h) {
		float d = getResources().getDisplayMetrics().density;
		int step = Math.max(1, Math.round(d));
		int[] cols = {0x18FF0000, 0x1800FF00, 0x180000FF};
		int i = 0;
		for (int x = 0; x < w; x += step) {
			paint.setColor(cols[i++ % 3]);
			c.drawRect(x, 0, x + step, h, paint);
		}
	}

	private void grid(Canvas c, int w, int h, int alpha) {
		float d = getResources().getDisplayMetrics().density;
		int cell = Math.max(3, Math.round(3 * d));
		paint.setColor(alpha << 24);
		for (int y = 0; y < h; y += cell) {
			c.drawRect(0, y, w, y + 1, paint);
		}
		for (int x = 0; x < w; x += cell) {
			c.drawRect(x, 0, x + 1, h, paint);
		}
	}

	@Override
	protected void onDraw(Canvas c) {
		int w = getWidth();
		int h = getHeight();
		switch (mode) {
			case "crt":
				scanlines(c, w, h, 0x50);
				rgbMask(c, w, h);
				c.drawRect(0, 0, w, h, vignette);
				break;
			case "scan":
				scanlines(c, w, h, 0x44);
				break;
			case "lcd":
				grid(c, w, h, 0x38);
				break;
			case "gb":
				c.drawColor(0x609BBC0F);
				grid(c, w, h, 0x26);
				break;
			case "sepia":
				c.drawColor(0x45704214);
				break;
			case "dim":
				c.drawColor(0x66000000);
				break;
			case "glass":
				grid(c, w, h, 0x14);
				c.drawRect(0, 0, w, h, vignette);
				break;
			default:
				break;
		}
	}
}
