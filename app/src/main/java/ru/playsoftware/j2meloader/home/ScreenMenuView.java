package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.IntConsumer;

/** Nokia-style list or confirm screen drawn inside the phone display; driven by the keypad. */
public class ScreenMenuView extends View {
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
	private String title = "";
	private String[] items;
	private String message;
	private String leftLabel = "Select", rightLabel = "Back";
	private int sel;
	private int scroll;
	private IntConsumer onPick;
	private Runnable onYes;
	private Runnable onHide;
	private boolean drawBar = true;
	private boolean ackOnCancel;
	private IntConsumer leftAct;
	private int[] icons, pendingIcons;
	private final Paint iconPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final android.util.SparseArray<android.graphics.Bitmap> iconCache = new android.util.SparseArray<>();

	/** Icons (drawable ids) for the next list shown; 0 entries draw no icon. */
	public void setIcons(int[] ids) {
		pendingIcons = ids;
	}

	private android.graphics.Bitmap iconBmp(int id) {
		android.graphics.Bitmap b = iconCache.get(id);
		if (b == null) {
			b = android.graphics.BitmapFactory.decodeResource(getResources(), id);
			if (b == null) {
				// vector icons cannot be decoded as bitmaps: draw them
				try {
					android.graphics.drawable.Drawable d = androidx.core.content.res.ResourcesCompat.getDrawable(getResources(), id, null);
					if (d != null) {
						b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
						android.graphics.Canvas cv = new android.graphics.Canvas(b);
						d.setBounds(0, 0, 96, 96);
						d.draw(cv);
					}
				} catch (Throwable ignored) {
				}
			}
			iconCache.put(id, b);
		}
		return b;
	}

	public ScreenMenuView(Context context) {
		this(context, null);
	}

	public ScreenMenuView(Context context, AttributeSet attrs) {
		super(context, attrs);
		setVisibility(GONE);
		setClickable(true);
	}

	/** In the game menu the real soft bar is below the screen, so no bar is drawn here. */
	public void setDrawBar(boolean b) {
		drawBar = b;
	}

	/** Extra hide listener (set by the game screen to restore its edit bar). */
	public Runnable onHideAside;

	public void setOnHide(Runnable r) {
		onHide = r;
	}

	public boolean isShowing() {
		return getVisibility() == VISIBLE;
	}

	public void showList(String t, String[] list, int selected, IntConsumer pick) {
		backAction = null;
		title = t;
		items = list;
		icons = pendingIcons;
		pendingIcons = null;
		message = null;
		sel = Math.max(0, Math.min(list.length - 1, selected));
		scroll = 0;
		onPick = pick;
		onYes = null;
		leftAct = null;
		leftLabel = "Select";
		rightLabel = "Back";
		open();
	}

	/** Makes the left soft key run act(selected row) instead of selecting (call right after showList). */
	public void setLeftAction(String label, IntConsumer act) {
		leftLabel = label;
		leftAct = act;
	}

	/** Left soft key pressed. */
	public void leftSoft() {
		if (leftAct != null && items != null) leftAct.accept(sel);
		else accept();
	}

	public void showConfirm(String t, String msg, Runnable yes) {
		icons = null;
		title = t;
		items = null;
		message = msg;
		onYes = yes;
		onPick = null;
		leftAct = null;
		leftLabel = "Yes";
		rightLabel = "No";
		open();
	}

	public void showMessage(String t, String msg) {
		showConfirm(t, msg, null);
		leftLabel = "OK";
		rightLabel = "";
	}

	/** A notice that must be acknowledged; Back also acknowledges it. */
	public void showNotice(String t, String msg, Runnable ok) {
		showConfirm(t, msg, ok);
		leftLabel = "OK";
		rightLabel = "";
		ackOnCancel = true;
	}

	/** Back/End: closes the screen (a notice is acknowledged instead). */
	/** When set, Back runs this (go up one menu) instead of closing the menu. */
	public Runnable backAction;

	public void cancel() {
		if (backAction != null && items != null) {
			Runnable r = backAction;
			backAction = null;
			r.run();
			return;
		}
		if (ackOnCancel && items == null) accept();
		else hide();
	}

	private void open() {
		ackOnCancel = false;
		setVisibility(VISIBLE);
		invalidate();
	}

	public void hide() {
		backAction = null;
		if (!isShowing()) return;
		setVisibility(GONE);
		if (onHide != null) onHide.run();
		if (onHideAside != null) onHideAside.run();
	}

	public String getLeftLabel() {
		return leftLabel;
	}

	public String getRightLabel() {
		return rightLabel;
	}

	private float rowH() {
		return Math.max(Math.max(getResources().getDisplayMetrics().density * 38, getHeight() / 9f),
				ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 2.5f);
	}

	private float titleH() {
		return rowH() * 0.95f;
	}

	private float barH() {
		return drawBar ? rowH() * 0.9f : 0;
	}

	private float dragY;
	private boolean dragged;
	private android.view.VelocityTracker vt;

	/** Keeps the list gliding after a quick swipe. */
	private void fling(float vy) {
		final int rows = (int) (-vy / (rowH() * 6f));
		if (rows == 0 || items == null) return;
		final int dir = rows > 0 ? 1 : -1;
		final int[] left = {Math.abs(rows)};
		post(new Runnable() {
			@Override
			public void run() {
				int max = Math.max(0, items.length - visibleRows());
				int ns = Math.max(0, Math.min(max, scroll + dir));
				if (left[0]-- <= 0 || ns == scroll) return;
				scroll = ns;
				invalidate();
				postDelayed(this, 35);
			}
		});
	}

	private int visibleRows() {
		return Math.max(1, (int) ((getHeight() - titleH() - barH()) / rowH()));
	}

	private void ensureVisible() {
		int vr = visibleRows();
		if (sel < scroll) scroll = sel;
		if (sel >= scroll + vr) scroll = sel - vr + 1;
	}

	private void accept() {
		if (items != null) {
			IntConsumer cb = onPick;
			int i = sel;
			hide();
			if (cb != null) cb.accept(i);
		} else {
			Runnable y = onYes;
			hide();
			if (y != null) y.run();
		}
	}

	/** Returns true when the key was consumed (always, while shown). */
	public boolean handleKey(int key, int action) {
		if (!isShowing()) return false;
		if (action == PhoneKeypadView.ACTION_UP) return true;
		switch (key) {
			case PhoneKeypadView.UP:
				if (items != null && sel > 0) sel--;
				break;
			case PhoneKeypadView.DOWN:
				if (items != null && sel < items.length - 1) sel++;
				break;
			case PhoneKeypadView.SOFT_LEFT:
				if (action != PhoneKeypadView.ACTION_REPEAT) leftSoft();
				return true;
			case PhoneKeypadView.FIRE:
			case PhoneKeypadView.SEND:
				if (action != PhoneKeypadView.ACTION_REPEAT) accept();
				return true;
			case PhoneKeypadView.SOFT_RIGHT:
			case PhoneKeypadView.END:
				if (action != PhoneKeypadView.ACTION_REPEAT) cancel();
				return true;
			default:
				if (items != null && key > PhoneKeypadView.NUM0 && key <= PhoneKeypadView.NUM0 + 9
						&& action == PhoneKeypadView.ACTION_DOWN) {
					int i = key - PhoneKeypadView.NUM0 - 1;
					if (i < items.length) {
						sel = i;
						accept();
						return true;
					}
				}
				break;
		}
		ensureVisible();
		invalidate();
		return true;
	}

	@Override
	protected void onDraw(Canvas c) {
		float w = getWidth(), h = getHeight();
		float rh = rowH(), th = titleH(), bh = barH();
		paint.setStyle(Paint.Style.FILL);
		ru.playsoftware.j2meloader.util.Theme th0 = ru.playsoftware.j2meloader.util.Theme.cur;
		Brand.paintBg(c, w, h);
		// title bar
		if (th0 == null || !th0.stretch(c, th0.statusBar, 0, 0, w, th)) {
			paint.setColor(Brand.cur().title);
			c.drawRect(0, 0, w, th, paint);
		}
		paint.setColor(th0 != null ? th0.titleFg() : 0xFFFFFFFF);
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 1.1f);
		ru.playsoftware.j2meloader.util.Fonts.plain(paint, getContext(), true);
		paint.setTextAlign(Paint.Align.LEFT);
		ru.playsoftware.j2meloader.util.Fonts.text(c, title, rh * 0.3f, th * 0.68f, paint);
		ru.playsoftware.j2meloader.util.Fonts.plain(paint, getContext(), false);
		if (items != null) {
			int vr = visibleRows();
			for (int r = 0; r < vr; r++) {
				int i = scroll + r;
				if (i >= items.length) break;
				float top = th + r * rh;
				if (i == sel) {
					if (th0 == null || !th0.stretch(c, th0.listSel, 0, top, w, top + rh)) {
						paint.setColor(Brand.cur().hi);
						c.drawRect(0, top, w, top + rh, paint);
					}
				}
				paint.setColor(i == sel ? (th0 != null ? th0.selFg() : 0xFFFFFFFF) : Brand.fg());
				paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
				String s = items[i];
				float tx = rh * 0.3f;
				if (icons != null && i < icons.length && icons[i] != 0) {
					float isz = rh * 0.8f;
					android.graphics.RectF dst = new android.graphics.RectF(tx, top + (rh - isz) / 2f, tx + isz, top + (rh + isz) / 2f);
					paint.setFilterBitmap(true);
					android.graphics.Bitmap ib = iconBmp(icons[i]);
					if (ib != null) c.drawBitmap(ib, null, dst, iconPaint);
					tx += isz + rh * 0.25f;
				}
				float max = w - tx - rh * 0.3f;
				while (s.length() > 1 && paint.measureText(s) > max) s = s.substring(0, s.length() - 1);
				ru.playsoftware.j2meloader.util.Fonts.text(c, s, tx, top + rh * 0.66f, paint);
			}
		} else if (message != null) {
			tp.setColor(Brand.fg());
			tp.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
			StaticLayout sl = new StaticLayout(message, tp, (int) (w - rh * 0.6f),
					Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
			c.save();
			c.translate(rh * 0.3f, th + rh * 0.4f);
			sl.draw(c);
			c.restore();
		}
		if (drawBar) {
			if (th0 == null || !th0.stretch(c, th0.softArea, 0, h - bh, w, h)) {
				paint.setColor(th0 != null ? th0.title() : 0xFF404040);
				c.drawRect(0, h - bh, w, h, paint);
			}
			paint.setColor(th0 != null && th0.softkeyFont != 0 ? th0.softkeyFont : 0xFFFFFFFF);
			paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 0.95f);
			paint.setTextAlign(Paint.Align.LEFT);
			ru.playsoftware.j2meloader.util.Fonts.text(c, leftLabel, rh * 0.3f, h - bh * 0.3f, paint);
			paint.setTextAlign(Paint.Align.RIGHT);
			ru.playsoftware.j2meloader.util.Fonts.text(c, rightLabel, w - rh * 0.3f, h - bh * 0.3f, paint);
			paint.setTextAlign(Paint.Align.LEFT);
		}
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		int act = e.getActionMasked();
		if (act == MotionEvent.ACTION_DOWN) {
			dragY = e.getY();
			dragged = false;
			vt = android.view.VelocityTracker.obtain();
			vt.addMovement(e);
			return true;
		}
		if (vt != null) vt.addMovement(e);
		if (act == MotionEvent.ACTION_MOVE && items != null) {
			float dy = e.getY() - dragY;
			if (Math.abs(dy) > rowH() * 0.5f) {
				dragged = true;
				int step = (int) (-dy / rowH());
				if (step != 0) {
					scroll = Math.max(0, Math.min(Math.max(0, items.length - visibleRows()), scroll + step));
					dragY += -step * rowH();
					invalidate();
				}
			}
			return true;
		}
		if (act != MotionEvent.ACTION_UP) return true;
		if (dragged) {
			dragged = false;
			if (vt != null) {
				vt.computeCurrentVelocity(1000);
				fling(vt.getYVelocity());
			}
			if (vt != null) vt.recycle();
			vt = null;
			return true;
		}
		if (vt != null) vt.recycle();
		vt = null;
		float y = e.getY(), x = e.getX();
		if (drawBar && y > getHeight() - barH()) {
			if (x < getWidth() / 2f) leftSoft();
			else if (!rightLabel.isEmpty()) hide();
			return true;
		}
		if (items != null && y > titleH()) {
			int i = scroll + (int) ((y - titleH()) / rowH());
			if (i >= 0 && i < items.length) {
				sel = i;
				accept();
			}
		}
		return true;
	}
}
