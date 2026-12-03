package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.util.Fonts;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Nokia C2-03 style home: battery, title, clock with date, and 2 x 4 favorite tiles. */
public class HomeScreenView extends View {
	public interface Listener {
		void onTile(int index);
	}

	public interface ReorderListener {
		void onReorder(int from, int to);
	}


	private static int idleColor() {
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		return t != null && t.idleFont != 0 ? t.idleFont : 0xFFFFFFFF;
	}

	public interface WidgetListener {
		void onWidgets(String serialized);
	}

	public static final String[] WIDGET_TYPES = {"clock", "date", "battery", "music", "weather", "recent", "streak"};
	private final java.util.LinkedHashMap<String, Integer> widgets = new java.util.LinkedHashMap<>();
	private WidgetListener widgetListener;
	private String dragWidget;
	private float downX, downY;
	private String profileLabel = "";

	public void setWidgetListener(WidgetListener l) {
		widgetListener = l;
	}

	public void setProfileLabel(String s) {
		profileLabel = s == null ? "" : s;
		invalidate();
	}

	/** "clock:1,date:2": which widgets are on the home screen and in which row. */
	public void setWidgets(String ser) {
		widgets.clear();
		if (ser != null) {
			for (String part : ser.split(",")) {
				String[] kv = part.split(":");
				if (kv.length == 2) {
					try {
						int r = Integer.parseInt(kv[1].trim());
						if (r >= 0 && r < 6) widgets.put(kv[0].trim(), r);
					} catch (NumberFormatException ignored) {
					}
				}
			}
		}
		ensureWidgetsFree();
		invalidate();
	}

	public String widgetsString() {
		StringBuilder sb = new StringBuilder();
		for (java.util.Map.Entry<String, Integer> e : widgets.entrySet()) {
			if (sb.length() > 0) sb.append(',');
			sb.append(e.getKey()).append(':').append(e.getValue());
		}
		return sb.toString();
	}

	public boolean hasWidget(String type) {
		return widgets.containsKey(type);
	}

	/** Adds the widget on the first free row, or removes it. Returns false when there is no room. */
	public boolean toggleWidget(String type) {
		if (widgets.containsKey(type)) {
			widgets.remove(type);
		} else {
			int row = freeRow(1, null);
			if (row < 0) return false;
			widgets.put(type, row);
		}
		invalidate();
		if (widgetListener != null) widgetListener.onWidgets(widgetsString());
		return true;
	}

	private float hdr() {
		return getHeight() * 0.07f;
	}

	private float cellH() {
		return (getHeight() - hdr()) / 6f;
	}

	private void widgetRect(int row, RectF out) {
		float w = getWidth();
		float top = hdr() + row * cellH();
		out.set(w * 0.02f, top + cellH() * 0.05f, w * 0.98f, top + cellH() * 0.95f);
	}

	private boolean rowHasIcons(int row) {
		for (int i = 0; i < slots.length && i < icons.size(); i++) {
			if (slots[i] / 4 == row) return true;
		}
		return false;
	}

	private boolean rowHasWidget(int row, String except) {
		for (java.util.Map.Entry<String, Integer> e : widgets.entrySet()) {
			if (e.getValue() == row && !e.getKey().equals(except)) return true;
		}
		return false;
	}

	/** Free row nearest to `from` (no icons, no other widget), or -1. */
	private int freeRow(int from, String except) {
		for (int d = 0; d < 6; d++) {
			for (int r : new int[]{from + d, from - d}) {
				if (r >= 0 && r < 6 && !rowHasIcons(r) && !rowHasWidget(r, except)) return r;
			}
		}
		return -1;
	}

	/** Widgets own whole rows; move or drop any that would overlap icons or each other. */
	private void ensureWidgetsFree() {
		boolean changed = false;
		java.util.Set<Integer> used = new java.util.HashSet<>();
		for (String t : new java.util.ArrayList<>(widgets.keySet())) {
			int row = widgets.get(t);
			if (rowHasIcons(row) || used.contains(row)) {
				int found = -1;
				for (int d = 0; d < 6 && found < 0; d++) {
					for (int r : new int[]{row + d, row - d}) {
						if (r >= 0 && r < 6 && !rowHasIcons(r) && !used.contains(r)) {
							found = r;
							break;
						}
					}
				}
				if (found < 0) {
					widgets.remove(t);
				} else {
					widgets.put(t, found);
					used.add(found);
				}
				changed = true;
			} else {
				used.add(row);
			}
		}
		if (changed && widgetListener != null) widgetListener.onWidgets(widgetsString());
	}

	private String widgetAt(float x, float y) {
		RectF r = new RectF();
		for (java.util.Map.Entry<String, Integer> e : widgets.entrySet()) {
			widgetRect(e.getValue(), r);
			if (r.contains(x, y)) return e.getKey();
		}
		return null;
	}

	private ReorderListener reorderListener;
	private int dragFrom = -1, downTile = -1, dragTarget = -1;
	private float dragX, dragY;
	private boolean dragging;
	private int batteryPct = 100;
	private String ticker;
	private final long tickerStart = System.currentTimeMillis();

	/** Currently playing track shown as scrolling text top right; null hides it. */
	public void setTicker(String title) {
		ticker = title == null || title.isEmpty() ? null : title;
		invalidate();
	}
	private final Runnable longPress = new Runnable() {
		@Override
		public void run() {
			if (downTile >= 0 && indexAt(downTile) >= 0) {
				dragging = true;
				dragFrom = indexAt(downTile);
				performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
				invalidate();
			} else {
				String wt = widgetAt(downX, downY);
				if (wt != null) {
					dragWidget = wt;
					dragX = downX;
					dragY = downY;
					performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
					invalidate();
				}
			}
		}
	};

	public void setReorderListener(ReorderListener l) {
		reorderListener = l;
	}

	private void readBattery() {
		try {
			android.content.Intent i = getContext().registerReceiver(null,
					new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
			if (i != null) {
				int level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
				int scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
				if (level >= 0 && scale > 0) batteryPct = level * 100 / scale;
			}
		} catch (Exception ignored) {
		}
	}

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			readBattery();
			Weather.refresh(getContext(), HomeScreenView.this::invalidate);
			invalidate();
			handler.postDelayed(this, 15000);
		}
	};
	private Listener listener;
	private final List<Bitmap> icons = new ArrayList<>();
	private static final int CAP = 24; // free-placement 4 columns x 6 rows
	private int[] slots = new int[0];
	private final List<String> labels = new ArrayList<>();
	private static final int BAR = 20; // slots 20..23 hold the shortcut bar when enabled
	private int[] shortcuts;
	private final android.util.SparseArray<Bitmap> scIcons = new android.util.SparseArray<>();
	private int focus = CAP; // 0..CAP-1 tiles, CAP = the Menu button

	/** Shortcut bar: four menu ids (-1 = empty), or null to hide the bar. */
	public void setShortcuts(int[] ids) {
		shortcuts = ids == null ? null : ids.clone();
		invalidate();
	}

	/** Menu id of the shortcut in this slot, or -1. */
	public int shortcutAt(int slot) {
		if (shortcuts == null || slot < BAR || slot >= CAP) return -1;
		return shortcuts[slot - BAR];
	}

	public boolean barOn() {
		return shortcuts != null;
	}

	private int lastTile = 8;

	/** Grid slot (row * 4 + col) of every icon, same order as the icons. */
	public void setSlots(int[] s) {
		slots = s == null ? new int[0] : s.clone();
		ensureWidgetsFree();
		invalidate();
	}

	/** Index of the icon in the given slot, or -1 if the cell is empty. */
	public int indexAt(int slot) {
		if (shortcuts != null && slot >= BAR) return -1;
		for (int i = 0; i < slots.length && i < icons.size(); i++) {
			if (slots[i] == slot) return i;
		}
		return -1;
	}

	public HomeScreenView(Context context) {
		this(context, null);
	}

	public HomeScreenView(Context context, AttributeSet attrs) {
		super(context, attrs);
	}

	public void setListener(Listener l) {
		listener = l;
	}

	public void setFavorites(List<Bitmap> list) {
		icons.clear();
		icons.addAll(list);
		invalidate();
	}

	public void setLabels(List<String> list) {
		labels.clear();
		labels.addAll(list);
		invalidate();
	}

	public void moveFocus(int dRow, int dCol) {
		if (focus == CAP) {
			if (dRow < 0) focus = lastTile;
			invalidate();
			return;
		}
		int row = focus / 4, col = focus % 4;
		if (row + dRow > 5) {
			lastTile = focus;
			focus = CAP;
			invalidate();
			return;
		}
		row = Math.max(0, Math.min(5, row + dRow));
		col = Math.max(0, Math.min(3, col + dCol));
		focus = row * 4 + col;
		invalidate();
	}

	/** Focused tile index (0-7); it may be an empty slot. */
	public int focused() {
		return focus;
	}

	public boolean menuFocused() {
		return focus == CAP;
	}

	public boolean hasIcon(int i) {
		return indexAt(i) >= 0;
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		handler.post(tick);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		handler.removeCallbacks(tick);
	}

	private void tileRect(int i, RectF out) {
		float w = getWidth(), h = getHeight();
		float cellW = w / 4f, cellH = cellH();
		float x = (i % 4) * cellW, y = hdr() + (i / 4) * cellH;
		out.set(x, y, x + cellW, y + cellH);
	}

	private void drawWidget(Canvas c, String type, RectF card, float u, Date now) {
		paint.setShadowLayer(0, 0, 0, 0);
		paint.setStyle(Paint.Style.FILL);
		paint.setColor((Brand.panel() & 0x00FFFFFF) | 0x66000000);
		c.drawRoundRect(card, card.height() * 0.22f, card.height() * 0.22f, paint);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(Math.max(1.5f, card.height() * 0.02f));
		paint.setColor((idleColor() & 0x00FFFFFF) | 0x55000000);
		c.drawRoundRect(card, card.height() * 0.22f, card.height() * 0.22f, paint);
		paint.setStyle(Paint.Style.FILL);
		paint.setColor(idleColor());
		paint.setTextAlign(Paint.Align.LEFT);
		Locale loc = Locale.getDefault();
		float tx = card.left + card.width() * 0.05f;
		if ("clock".equals(type)) {
			Date pn = PhoneClock.now(getContext());
			String time = PhoneClock.time(getContext(), pn);
			String date = PhoneClock.date(getContext(), pn);
			String day = PhoneClock.day(getContext(), pn);
			float size = Math.min(card.height() * 0.78f, card.width() * 0.26f);
			Fonts.wide(paint, getContext());
			paint.setTextSize(size);
			float baseY = card.bottom - (card.height() - size * 0.72f) / 2f;
			Fonts.text(c, time, tx, baseY, paint);
			float tw = paint.measureText(time);
			Fonts.plain(paint, getContext(), false);
			paint.setTextSize(Math.min(u * 0.055f, card.height() * 0.28f));
			float dx = tx + tw + card.width() * 0.04f;
			Fonts.text(c, date, dx, baseY - size * 0.42f, paint);
			Fonts.text(c, day, dx, baseY, paint);
		} else if ("date".equals(type)) {
			Date pn2 = PhoneClock.now(getContext());
			String d = PhoneClock.pattern(getContext(), "d", pn2);
			String my = PhoneClock.pattern(getContext(), "EEEE, MMMM", pn2);
			float size = card.height() * 0.7f;
			Fonts.wide(paint, getContext());
			paint.setTextSize(size);
			float baseY = card.bottom - (card.height() - size * 0.72f) / 2f;
			Fonts.text(c, d, tx, baseY, paint);
			float tw = paint.measureText(d);
			Fonts.plain(paint, getContext(), false);
			paint.setTextSize(Math.min(u * 0.05f, card.height() * 0.3f));
			Fonts.text(c, my, tx + tw + card.width() * 0.04f, baseY, paint);
		} else if ("battery".equals(type)) {
			Fonts.plain(paint, getContext(), true);
			paint.setTextSize(Math.min(u * 0.06f, card.height() * 0.38f));
			Fonts.text(c, "Battery " + batteryPct + "%", tx, card.centerY() - card.height() * 0.05f, paint);
			float bw = card.width() * 0.9f, bh = card.height() * 0.14f, by2 = card.centerY() + card.height() * 0.12f;
			paint.setColor(0x55FFFFFF);
			rect.set(card.left + card.width() * 0.05f, by2, card.left + card.width() * 0.05f + bw, by2 + bh);
			c.drawRoundRect(rect, bh / 2f, bh / 2f, paint);
			paint.setColor(batteryPct <= 15 ? 0xFFE53935 : 0xFF3CC24A);
			rect.right = rect.left + bw * Math.max(0, Math.min(100, batteryPct)) / 100f;
			c.drawRoundRect(rect, bh / 2f, bh / 2f, paint);
		} else if ("weather".equals(type)) {
			String wx = Weather.text(getContext());
			Fonts.plain(paint, getContext(), true);
			if (wx.isEmpty()) {
				paint.setTextSize(Math.min(u * 0.05f, card.height() * 0.32f));
				Fonts.text(c, "Weather: turn on in Phone settings", tx, card.centerY() + paint.getTextSize() * 0.35f, paint);
			} else {
				float size = card.height() * 0.6f;
				paint.setTextSize(size);
				Fonts.text(c, wx, tx, card.centerY() + size * 0.35f, paint);
			}
		} else if ("recent".equals(type)) {
			HomeData.refresh(getContext());
			float ic = card.height() * 0.72f;
			float x0 = tx;
			if (HomeData.recentIcon != null) {
				rect.set(tx, card.centerY() - ic / 2f, tx + ic, card.centerY() + ic / 2f);
				c.drawBitmap(HomeData.recentIcon, null, rect, null);
				x0 = tx + ic + card.width() * 0.03f;
			}
			Fonts.plain(paint, getContext(), false);
			paint.setTextSize(Math.min(u * 0.04f, card.height() * 0.26f));
			Fonts.text(c, "Last played", x0, card.centerY() - card.height() * 0.08f, paint);
			Fonts.plain(paint, getContext(), true);
			paint.setTextSize(Math.min(u * 0.06f, card.height() * 0.36f));
			String t = HomeData.recentTitle.isEmpty() ? "No game yet" : HomeData.recentTitle;
			float maxW = card.right - x0 - card.width() * 0.04f;
			while (paint.measureText(t) > maxW && t.length() > 4) t = t.substring(0, t.length() - 2);
			Fonts.text(c, t, x0, card.centerY() + paint.getTextSize() * 0.95f, paint);
		} else if ("streak".equals(type)) {
			HomeData.refresh(getContext());
			Fonts.wide(paint, getContext());
			float size = card.height() * 0.55f;
			paint.setTextSize(size);
			String big = "\uD83D\uDD25 " + HomeData.bestStreak;
			paint.setColor(HomeData.activeCount > 0 ? idleColor() : 0xFF9A9A9A);
			Fonts.text(c, big, tx, card.centerY() + size * 0.35f, paint);
			float bw = paint.measureText(big);
			Fonts.plain(paint, getContext(), false);
			paint.setColor(idleColor());
			paint.setTextSize(Math.min(u * 0.045f, card.height() * 0.28f));
			Fonts.text(c, HomeData.bestStreak == 0 ? "Open a game to start"
					: HomeData.activeCount == 0 ? "Open a game today to keep it"
					: "best streak \u00B7 " + HomeData.activeCount + " active", tx + bw + card.width() * 0.04f,
					card.centerY() + paint.getTextSize() * 0.35f, paint);
		} else if ("music".equals(type)) {
			Fonts.plain(paint, getContext(), true);
			paint.setTextSize(Math.min(u * 0.06f, card.height() * 0.4f));
			String t = ticker != null ? "\u266B " + ticker : "\u266B " + getContext().getString(R.string.menu_music_player);
			float maxW = card.width() * 0.9f;
			while (paint.measureText(t) > maxW && t.length() > 4) t = t.substring(0, t.length() - 2);
			Fonts.text(c, t, tx, card.centerY() + paint.getTextSize() * 0.35f, paint);
		}
		Fonts.plain(paint, getContext(), false);
		paint.setColor(idleColor());
	}

	private android.graphics.RadialGradient glow;
	private int glowColor;
	private float glowR;

	/** Optional slow drifting light and a large faint clock behind the widgets and tiles. */
	private void backdrop(Canvas c, float w, float h) {
		android.content.SharedPreferences bp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(getContext());
		boolean anim = bp.getBoolean("home_anim", false);
		boolean big = bp.getBoolean("home_bigclock", false);
		if (anim) {
			float t = (System.currentTimeMillis() % 60000L) / 60000f * (float) (Math.PI * 2);
			int base = ru.playsoftware.j2meloader.util.Theme.cur != null ? ru.playsoftware.j2meloader.util.Theme.cur.hi() : 0xFF3C8DFF;
			int soft = (base & 0x00FFFFFF) | 0x38000000;
			int none = base & 0x00FFFFFF;
			float r = Math.max(w, h) * 0.55f;
			if (glow == null || glowColor != soft || glowR != r) {
				glow = new android.graphics.RadialGradient(0, 0, r, soft, none, android.graphics.Shader.TileMode.CLAMP);
				glowColor = soft;
				glowR = r;
			}
			paint.setStyle(Paint.Style.FILL);
			paint.setShader(glow);
			for (int i = 0; i < 3; i++) {
				float ph = t + i * 2.1f;
				float cx = w * (0.5f + 0.35f * (float) Math.sin(ph + i));
				float cy = h * (0.5f + 0.35f * (float) Math.cos(ph * (i % 2 == 0 ? 1f : 2f)));
				c.save();
				c.translate(cx, cy);
				c.drawRect(-cx, -cy, w - cx, h - cy, paint);
				c.restore();
			}
			paint.setShader(null);
			postInvalidateOnAnimation();
		}
		if (big) {
			Date pn = PhoneClock.now(getContext());
			String time = PhoneClock.time(getContext(), pn);
			Fonts.wide(paint, getContext());
			paint.setStyle(Paint.Style.FILL);
			paint.setTextAlign(Paint.Align.CENTER);
			paint.setColor((idleColor() & 0x00FFFFFF) | 0x30000000);
			paint.setTextSize(Math.min(w * 0.42f, h * 0.3f));
			Fonts.text(c, time, w / 2f, h * 0.56f, paint);
			Fonts.plain(paint, getContext(), false);
		}
	}

	@Override
	protected void onDraw(Canvas c) {
		float w = getWidth();
		float h = getHeight();
		float u = Math.min(w, h * 0.9f);
		ru.playsoftware.j2meloader.util.MyTheme.ensure(getContext());
		android.graphics.drawable.Drawable myHome = ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.HOME);
		if (myHome != null) {
			if (ru.playsoftware.j2meloader.util.MyTheme.cover(c, myHome, w, h, 255)) postInvalidateOnAnimation();
			ru.playsoftware.j2meloader.util.MyTheme.shade(c, w, h);
		}
		Date now = new Date();
		backdrop(c, w, h);
		paint.setShadowLayer(3, 0, 1, 0x99000000);
		paint.setColor(idleColor());
		paint.setStyle(Paint.Style.FILL);
		if (!profileLabel.isEmpty()) {
			Fonts.plain(paint, getContext(), true);
			paint.setTextAlign(Paint.Align.LEFT);
			paint.setTextSize(Math.min(hdr() * 0.75f, Fonts.px(getContext()) * 0.85f));
			paint.setColor(idleColor());
			Fonts.text(c, profileLabel, w * 0.03f, hdr() * 0.82f, paint);
		}
		RectF card = new RectF();
		for (java.util.Map.Entry<String, Integer> e : widgets.entrySet()) {
			if (e.getKey().equals(dragWidget)) continue;
			widgetRect(e.getValue(), card);
			drawWidget(c, e.getKey(), card, u, now);
		}
		if (dragWidget != null) {
			widgetRect(0, card);
			float cw = card.width(), ch = card.height();
			card.set(dragX - cw / 2f, dragY - ch / 2f, dragX + cw / 2f, dragY + ch / 2f);
			drawWidget(c, dragWidget, card, u, now);
		}
		paint.clearShadowLayer();
		// tiles: transparent icons on an invisible 4x6 grid, label underneath
		for (int i = 0; i < CAP; i++) {
			tileRect(i, rect);
			if (i == focus) {
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(0x553C8DFF);
				c.drawRoundRect(rect, rect.width() * 0.14f, rect.width() * 0.14f, paint);
			}
			if (dragging && i == dragTarget && indexAt(i) != dragFrom) {
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(0x44FFFFFF);
				c.drawRoundRect(rect, rect.width() * 0.14f, rect.width() * 0.14f, paint);
			}
			int ix = indexAt(i);
			if (shortcuts != null && i >= BAR) continue;
			if (ix >= 0 && icons.get(ix) != null && !(dragging && ix == dragFrom)) {
				float s = Math.min(rect.width() * 0.72f, rect.height() * 0.6f);
				float top = rect.top + rect.height() * 0.06f;
				RectF dst = new RectF(rect.centerX() - s / 2f, top, rect.centerX() + s / 2f, top + s);
				paint.setStyle(Paint.Style.FILL);
				paint.setColor(idleColor());
				c.drawBitmap(icons.get(ix), null, dst, paint);
				if (ix < labels.size()) {
					Fonts.condensed(paint, getContext(), false);
					paint.setTextAlign(Paint.Align.CENTER);
					paint.setTextSize(Math.min(Fonts.px(getContext()) * 0.78f, rect.width() * 0.2f));
					paint.setColor(idleColor());
					paint.setShadowLayer(3f, 1f, 1f, 0xFF000000);
					String t = labels.get(ix);
					float ty = dst.bottom + paint.getTextSize() * 1.1f;
					float pad = rect.width() * 0.01f;
					if (ru.playsoftware.j2meloader.util.Marquee.draw(c, paint, t, rect.left + pad, rect.right - pad,
							ty, rect.top, rect.bottom + 4)) {
						postInvalidateOnAnimation();
					}
					paint.clearShadowLayer();
					Fonts.plain(paint, getContext(), false);
				}
			}
		}
		if (shortcuts != null) drawBar(c);
		paint.setStyle(Paint.Style.FILL);
		if (dragging && dragFrom >= 0 && dragFrom < icons.size() && icons.get(dragFrom) != null) {
			tileRect(0, rect);
			float s = rect.height() * 0.9f;
			RectF dst = new RectF(dragX - s / 2f, dragY - s / 2f, dragX + s / 2f, dragY + s / 2f);
			paint.setAlpha(200);
			c.drawBitmap(icons.get(dragFrom), null, dst, paint);
			paint.setAlpha(255);
		}
	}

	private void drawBar(Canvas c) {
		RectF a = new RectF(), b = new RectF();
		tileRect(BAR, a);
		tileRect(CAP - 1, b);
		paint.setStyle(Paint.Style.FILL);
		paint.setColor(0x66000000);
		c.drawRect(0, a.top + a.height() * 0.05f, getWidth(), a.bottom - a.height() * 0.05f, paint);
		for (int k = 0; k < 4; k++) {
			tileRect(BAR + k, rect);
			if (BAR + k == focus) {
				paint.setColor(0x883C8DFF);
				c.drawRoundRect(rect.left + 3, rect.top + 3, rect.right - 3, rect.bottom - 3, rect.width() * 0.14f, rect.width() * 0.14f, paint);
			}
			int id = shortcuts[k];
			MenuModel.Item it = MenuModel.item(id);
			if (it == null) continue;
			Bitmap bm = scIcons.get(it.icon);
			if (bm == null) {
				bm = android.graphics.BitmapFactory.decodeResource(getResources(), it.icon);
				scIcons.put(it.icon, bm);
			}
			float s = Math.min(rect.width() * 0.7f, rect.height() * 0.8f);
			RectF dst = new RectF(rect.centerX() - s / 2f, rect.centerY() - s / 2f, rect.centerX() + s / 2f, rect.centerY() + s / 2f);
			paint.setColor(0xFFFFFFFF);
			c.drawBitmap(bm, null, dst, paint);
		}
	}

	private int tileAt(float x, float y) {
		for (int i = 0; i < CAP; i++) {
			tileRect(i, rect);
			if (rect.contains(x, y)) return i;
		}
		return -1;
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				downTile = tileAt(e.getX(), e.getY());
				downX = e.getX();
				downY = e.getY();
				dragging = false;
				handler.postDelayed(longPress, 450);
				return true;
			case MotionEvent.ACTION_MOVE:
				if (dragWidget != null) {
					dragX = e.getX();
					dragY = e.getY();
					invalidate();
					return true;
				}
				if (dragging) {
					dragX = e.getX();
					dragY = e.getY();
					dragTarget = tileAt(dragX, dragY);
					invalidate();
				}
				return true;
			case MotionEvent.ACTION_CANCEL:
				handler.removeCallbacks(longPress);
				dragging = false;
				dragWidget = null;
				invalidate();
				return true;
			case MotionEvent.ACTION_UP:
				handler.removeCallbacks(longPress);
				if (dragWidget != null) {
					String wt = dragWidget;
					dragWidget = null;
					int row = (int) ((e.getY() - hdr()) / cellH());
					row = Math.max(0, Math.min(5, row));
					if (!rowHasIcons(row) && !rowHasWidget(row, wt)) {
						widgets.put(wt, row);
						if (widgetListener != null) widgetListener.onWidgets(widgetsString());
					}
					invalidate();
					return true;
				}
				if (dragging) {
					int to = tileAt(e.getX(), e.getY());
					int from = dragFrom;
					dragging = false;
					dragFrom = -1;
					invalidate();
					if (to >= 0 && from >= 0 && !rowHasWidget(to / 4, null) && reorderListener != null) {
						reorderListener.onReorder(from, to);
					}
					return true;
				}
				int i = tileAt(e.getX(), e.getY());
				if (i >= 0) {
					focus = i;
					invalidate();
					if (listener != null) listener.onTile(i);
				}
				return true;
			default:
				return true;
		}
	}
}
