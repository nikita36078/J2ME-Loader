package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;
import androidx.preference.PreferenceManager;

import ru.playsoftware.j2meloader.R;

/** One base font size for the whole virtual phone, chosen in App Settings (5 presets). */
public final class Fonts {
	public static final float BASE_SP = 15f;
	private static float scale = -1f;
	public static boolean outlineOn = true;

	private Fonts() {
	}

	private static float of(String v) {
		if ("very_small".equals(v)) return 0.8f;
		if ("small".equals(v)) return 0.9f;
		if ("large".equals(v)) return 1.15f;
		if ("very_large".equals(v)) return 1.3f;
		return 1f;
	}

	/** Re-reads the preset; call when the setting may have changed. */
	public static void reload(Context c) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(c);
		scale = of(sp.getString("pref_font_size", "medium"));
		outlineOn = sp.getBoolean("pref_font_outline", true);
		ru.playsoftware.j2meloader.home.Brand.highContrast = sp.getBoolean("high_contrast", false);
		ru.playsoftware.j2meloader.home.Brand.amoled = sp.getBoolean("amoled", false);
		try {
			ru.playsoftware.j2meloader.home.Brand.accent = Integer.parseInt(sp.getString("accent_color", "0"));
		} catch (Exception e) {
			ru.playsoftware.j2meloader.home.Brand.accent = 0;
		}
	}

	public static float scale(Context c) {
		if (scale < 0) reload(c);
		return scale;
	}

	private static float view = 1f;

	/** Scale of the virtual phone screen (1 = 360 wide): text and spacing follow the phone's resolution. */
	public static void setViewScale(float v) {
		view = Math.max(0.6f, Math.min(1.5f, v));
	}

	public static float viewScale() {
		return view;
	}

	private static float k;

	/** Device pixels per virtual-screen pixel (e.g. 3 when a 240-wide phone fills a 720 px view); 0 = unknown. */
	public static void setVirtual(float pxPerVirtual) {
		k = pxPerVirtual <= 0 ? 0 : Math.max(0.5f, Math.min(8f, pxPerVirtual));
	}

	public static float virtual() {
		return k;
	}

	/** Base text size in pixels. */
	public static float px(Context c) {
		if (k > 0) return 13.5f * k * scale(c);
		return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, BASE_SP * scale(c) * view,
				c.getResources().getDisplayMetrics());
	}

	/** A spacing value (in pixels) scaled to the virtual screen. */
	public static int u(int v) {
		return Math.max(1, Math.round(v * (k > 0 ? k : view)));
	}

	/** Stable spacing for list/assistant screens (dp, independent of the phone-screen scale). */
	public static int f(int v) {
		return Math.max(1, Math.round(v * android.content.res.Resources.getSystem().getDisplayMetrics().density));
	}

	/** Stable text size for list/assistant screens: only the font-size setting applies. */
	public static void applyFixed(TextView t, float factor) {
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, BASE_SP * scale(t.getContext()) * factor);
	}

	/** Applies the base size (times a relative factor) to a TextView. */
	public static void apply(TextView t, float factor) {
		t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(t.getContext()) * factor);
	}

	private static Typeface reg, bold, med;

	private static Typeface load(Context c, int id, Typeface fallback) {
		try {
			Typeface t = ResourcesCompat.getFont(c.getApplicationContext(), id);
			return t != null ? t : fallback;
		} catch (Exception e) {
			return fallback;
		}
	}

	/** Fira Sans Regular (Nokia Sans S40 Regular stand-in). */
	public static Typeface regular(Context c) {
		if (reg == null) reg = load(c, R.font.fira_regular, Typeface.DEFAULT);
		return reg;
	}

	/** Fira Sans Bold (titles, softkeys, clock). */
	public static Typeface bold(Context c) {
		if (bold == null) bold = load(c, R.font.fira_bold, Typeface.DEFAULT_BOLD);
		return bold;
	}

	public static Typeface medium(Context c) {
		if (med == null) med = load(c, R.font.fira_medium, regular(c));
		return med;
	}

	/** Condensed look for icon labels: Regular squeezed horizontally. */
	public static void condensed(android.graphics.Paint p, Context c, boolean bold) {
		p.setTypeface(bold ? bold(c) : regular(c));
		p.setTextScaleX(0.88f);
	}

	/** Wide numerals for the clock and keypad digits. */
	public static void wide(android.graphics.Paint p, Context c) {
		p.setTypeface(bold(c));
		p.setTextScaleX(1.08f);
	}

	public static void plain(android.graphics.Paint p, Context c, boolean bold) {
		p.setTypeface(bold ? bold(c) : regular(c));
		p.setTextScaleX(1f);
	}

	/** Outline colour that reads against the given text colour (dark for light text, light for dark text). */
	public static int outlineFor(int color) {
		int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
		int lum = (r * 299 + g * 587 + b * 114) / 1000;
		return lum > 135 ? 0xFF000000 : 0xFFFFFFFF;
	}

	/** Draws text with a thin contrasting outline so it stays readable on any theme picture. */
	public static void text(android.graphics.Canvas c, String s, float x, float y, android.graphics.Paint p) {
		if (s == null || s.isEmpty()) return;
		int col = p.getColor();
		android.graphics.Paint.Style st = p.getStyle();
		float sw = p.getStrokeWidth();
		int a = p.getAlpha();
		if (a > 40 && outlineOn) {
			p.setStyle(android.graphics.Paint.Style.STROKE);
			p.setStrokeWidth(Math.max(1.5f, p.getTextSize() * 0.11f));
			p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
			p.setColor(outlineFor(col));
			p.setAlpha(a);
			c.drawText(s, x, y, p);
		}
		p.setStyle(android.graphics.Paint.Style.FILL);
		p.setStrokeWidth(sw);
		p.setColor(col);
		p.setAlpha(a);
		c.drawText(s, x, y, p);
		p.setStyle(st);
	}

	/** Applies the app font (and an outline-friendly shadow) to every TextView under the view. */
	public static void deepApply(android.view.View v) {
		if (v == null) return;
		if (v instanceof TextView && !(v instanceof android.widget.EditText)) {
			TextView t = (TextView) v;
			Typeface cur = t.getTypeface();
			boolean b = cur != null && cur.isBold();
			t.setTypeface(b ? bold(t.getContext()) : regular(t.getContext()));
			if (outlineOn) t.setShadowLayer(2.5f, 0f, 0f, outlineFor(t.getCurrentTextColor()));
			else t.setShadowLayer(0f, 0f, 0f, 0);
		} else if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup) v;
			for (int i = 0; i < g.getChildCount(); i++) deepApply(g.getChildAt(i));
		}
	}
}
