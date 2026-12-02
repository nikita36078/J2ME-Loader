package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.SparseIntArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import androidx.preference.PreferenceManager;

import ru.playsoftware.j2meloader.config.VkThemes;

/**
 * The one phone keypad of arigatoMe. The game menu and the game screen both use this class.
 * FULL is the portrait keypad. In landscape it is split in two: NUMBERS and DPAD.
 */
public class PhoneKeypadView extends View {
	public static final int UP = 1, DOWN = 2, LEFT = 3, RIGHT = 4, FIRE = 5;
	public static final int SOFT_LEFT = 6, SOFT_RIGHT = 7, SEND = 8, END = 9;
	public static final int NUM0 = 10; // NUM0 + n for digits 0-9 (10..19)
	public static final int STAR = 20, POUND = 21;

	public static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_REPEAT = 2;
	public static final int MODE_FULL = 0, MODE_NUMBERS = 1, MODE_DPAD = 2;
	public static final int MODE_GAMEPAD = 3, MODE_STICK = 4, MODE_FACE = 5, MODE_NAV = 6;
	private static final int TOP_ID = 100, PAD_ID = 101, STICK_ID = 102;

	public interface KeyListener {
		void onKey(int key, int action);
	}

	private static final String PREF_SIZE = "pref_keypad_size";
	private static final float[] SIZE_FACTORS = {0.6f, 0.7f, 0.8f, 0.9f, 1.0f};
	private static final int DEFAULT_STEP = 3;

	// FULL layout (1080 x 823)
	private static final float FW = 1080f, FH = 781f, NAV_H = 385f;
	private static final RectF TOP = new RectF(78, 37, 1002, 332);
	private static final RectF PAD = new RectF(360, 45, 720, 405);
	private static final float[] COL_X = {0, 360, 720};
	private static final float KEY_W = 360;
	private static final float[] ROW_Y = {405, 499, 593, 687};
	private static final float KEY_H = 94;
	private static final RectF NAV = new RectF(360, 45, 720, 405);

	// NUMBERS layout (1000 x 1339): square keys
	private static final float NW = 1000f, NH = 1334f, NK = 333.33f, NG = 0f;

	// DPAD layout (490 x 670)
	private static final float DW = 490f, DH = 670f;
	private static final RectF D_SOFT_L = new RectF(0, 0, 235, 100);
	private static final RectF D_SOFT_R = new RectF(255, 0, 490, 100);
	private static final RectF D_PAD = new RectF(45, 135, 445, 535);
	private static final RectF D_SEND = new RectF(0, 570, 235, 670);
	private static final RectF D_END = new RectF(255, 570, 490, 670);

	private static final String[] DIGITS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
	private static final String[] LETTERS = {".,?", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz", "a+", "", ""};

	private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Path path = new Path();
	private final RectF tmp = new RectF();
	private final SparseIntArray pointers = new SparseIntArray();
	private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
	private KeyListener listener;
	private int mode = MODE_FULL;
	private int[] colors = VkThemes.colors(0);
	private int panel = VkThemes.panel(0);
	private String animMode = "pop";
	private boolean transparentPanel;
	private android.media.ToneGenerator tone;
	private float scale = 1f;
	private float offX;
	private boolean draggingHandle;
	private final android.util.SparseArray<float[]> offs = new android.util.SparseArray<>();
	private boolean editing;
	private int dragId;
	private float dragLastX, dragLastY;
	private int stickMask;
	private float stickDx, stickDy;
	private final RectF rr = new RectF();
	private final RectF rr3 = new RectF();
	private static boolean layoutsEnabled;
	private static String soundOverride;

	/** Key sound pack of the active phone (null = use the global setting). */
	public static void setSoundPack(String pack) {
		soundOverride = pack == null || pack.isEmpty() ? null : pack;
	}
	private static int layoutSlot;

	public static int currentLayoutSlot() {
		return layoutSlot;
	}
	private float stickScale = 1f, faceScale = 1f;

	/** The game screen lets users move keys; the launcher keypad always uses the default places. */
	public static void setLayouts(boolean enabled, int slot) {
		layoutsEnabled = enabled;
		layoutSlot = slot;
	}
	private final RectF rr2 = new RectF();
	private float dragStartY;
	private int dragStartStep;

	public PhoneKeypadView(Context context) {
		this(context, null);
	}

	public PhoneKeypadView(Context context, AttributeSet attrs) {
		super(context, attrs);
		stroke.setStyle(Paint.Style.STROKE);
		stroke.setStrokeWidth(4);
		icon.setStyle(Paint.Style.STROKE);
		icon.setStrokeCap(Paint.Cap.ROUND);
		icon.setStrokeJoin(Paint.Join.ROUND);
		icon.setStrokeWidth(9);
		text.setTextAlign(Paint.Align.LEFT);
		applySize();
		loadOffsets();
	}

	public void setKeyListener(KeyListener l) {
		listener = l;
	}

	public void setMode(int m) {
		mode = m;
		loadOffsets();
		requestLayout();
		invalidate();
	}

	public int getMode() {
		return mode;
	}

	public void setEditing(boolean e) {
		editing = e;
		invalidate();
	}

	private boolean isFullSize() {
		return mode == MODE_FULL || mode == MODE_GAMEPAD;
	}

	private float vw() {
		switch (mode) {
			case MODE_NUMBERS: return NW;
			case MODE_DPAD: return DW;
			case MODE_STICK:
			case MODE_FACE: return 500f;
			default: return FW;
		}
	}

	private float vh() {
		switch (mode) {
			case MODE_NUMBERS: return NH;
			case MODE_DPAD: return DH;
			case MODE_STICK:
			case MODE_FACE: return 700f;
			case MODE_NAV: return NAV_H;
			default: return FH;
		}
	}

	// ---- movable controls: every control has an offset saved per layout ----

	private String posKey() {
		return layoutSlot == 0 ? "padpos_" + mode : "padpos" + layoutSlot + "_" + mode;
	}

	/** Raw saved positions of one layout slot and mode (used to copy layouts between games). */
	public static String slotKey(int slot, int m) {
		return slot == 0 ? "padpos_" + m : "padpos" + slot + "_" + m;
	}

	private void loadOffsets() {
		offs.clear();
		if (!layoutsEnabled) return;
		SharedPreferences pp = PadPrefs.get(getContext());
		stickScale = pp.getInt("pad_stick_scale", 100) / 100f;
		faceScale = pp.getInt("pad_face_scale", 100) / 100f;
		String v = pp.getString(posKey(), "");
		if (v == null || v.isEmpty()) return;
		for (String part : v.split(";")) {
			String[] p = part.split(",");
			if (p.length == 3) {
				try {
					offs.put(Integer.parseInt(p[0]), new float[]{Float.parseFloat(p[1]), Float.parseFloat(p[2])});
				} catch (NumberFormatException ignored) {
				}
			}
		}
	}

	private void saveOffsets() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < offs.size(); i++) {
			float[] o = offs.valueAt(i);
			if (sb.length() > 0) sb.append(';');
			sb.append(offs.keyAt(i)).append(',').append(o[0]).append(',').append(o[1]);
		}
		PadPrefs.get(getContext()).edit().putString(posKey(), sb.toString()).apply();
	}

	/** Puts every control of every layout back to its default place. */
	public static void resetPositions(Context context) {
		SharedPreferences.Editor ed = PadPrefs.get(context).edit();
		for (int m = 0; m <= MODE_NAV; m++) ed.remove(slotKey(layoutSlot, m));
		ed.apply();
	}

	private float ox(int id) {
		float[] o = offs.get(id);
		return o == null ? 0 : o[0];
	}

	private float oy(int id) {
		float[] o = offs.get(id);
		return o == null ? 0 : o[1];
	}

	private int[] ids() {
		switch (mode) {
			case MODE_NUMBERS: {
				int[] r = new int[12];
				for (int i = 0; i < 12; i++) r[i] = keyFor(i);
				return r;
			}
			case MODE_DPAD:
				return new int[]{SOFT_LEFT, SOFT_RIGHT, PAD_ID, SEND, END};
			case MODE_GAMEPAD:
				return new int[]{SOFT_LEFT, SEND, END, SOFT_RIGHT, STICK_ID, FIRE, NUM0, NUM0 + 1, NUM0 + 3, STAR, POUND};
			case MODE_NAV:
				return new int[]{SOFT_LEFT, SOFT_RIGHT, SEND, END, PAD_ID};
			case MODE_STICK:
				return new int[]{SOFT_LEFT, SEND, STICK_ID};
			case MODE_FACE:
				return new int[]{SOFT_RIGHT, END, FIRE, NUM0, NUM0 + 1, NUM0 + 3, STAR, POUND};
			default: {
				int[] r = new int[17];
				r[0] = SOFT_LEFT;
				r[1] = SOFT_RIGHT;
				r[2] = SEND;
				r[3] = END;
				r[4] = PAD_ID;
				for (int i = 0; i < 12; i++) r[5 + i] = keyFor(i);
				return r;
			}
		}
	}

	private static int indexOfKey(int key) {
		return key == STAR ? 9 : (key == POUND ? 11 : (key == NUM0 ? 10 : key - NUM0 - 1));
	}

	/** Default (unmoved) place of a control in the current layout's virtual space. */
	private void baseRect(int id, RectF out) {
		baseRectRaw(id, out);
		float f = id == STICK_ID ? stickScale : ((id == FIRE || id == NUM0 || id == NUM0 + 1 || id == NUM0 + 3)
				&& (mode == MODE_GAMEPAD || mode == MODE_FACE) ? faceScale : 1f);
		if (f != 1f) {
			float cx = out.centerX(), cy = out.centerY();
			float hw = out.width() / 2f * f, hh = out.height() / 2f * f;
			out.set(cx - hw, cy - hh, cx + hw, cy + hh);
		}
	}

	private void baseRectRaw(int id, RectF out) {
		switch (mode) {
			case MODE_NUMBERS:
				numberRect(indexOfKey(id), out);
				return;
			case MODE_DPAD:
				out.set(id == SOFT_LEFT ? D_SOFT_L : id == SOFT_RIGHT ? D_SOFT_R : id == SEND ? D_SEND
						: id == END ? D_END : D_PAD);
				return;
			case MODE_GAMEPAD:
				switch (id) {
					case SOFT_LEFT: out.set(25, 22, 260, 122); return;
					case SEND: out.set(290, 22, 525, 122); return;
					case END: out.set(555, 22, 790, 122); return;
					case SOFT_RIGHT: out.set(820, 22, 1055, 122); return;
					case STICK_ID: out.set(50, 215, 450, 615); return;
					case FIRE: out.set(755, 510, 925, 680); return;
					case NUM0: out.set(765, 215, 915, 365); return;
					case NUM0 + 1: out.set(620, 355, 770, 505); return;
					case NUM0 + 3: out.set(910, 355, 1060, 505); return;
					case STAR: out.set(380, 700, 530, 780); return;
					default: out.set(560, 700, 710, 780); return;
				}
			case MODE_STICK:
				switch (id) {
					case SOFT_LEFT: out.set(0, 0, 240, 100); return;
					case SEND: out.set(260, 0, 500, 100); return;
					default: out.set(30, 190, 470, 630); return;
				}
			case MODE_FACE:
				switch (id) {
					case SOFT_RIGHT: out.set(0, 0, 240, 100); return;
					case END: out.set(260, 0, 500, 100); return;
					case NUM0: out.set(175, 150, 325, 300); return;
					case NUM0 + 1: out.set(40, 285, 190, 435); return;
					case NUM0 + 3: out.set(310, 285, 460, 435); return;
					case FIRE: out.set(165, 420, 335, 590); return;
					case STAR: out.set(40, 620, 230, 700); return;
					default: out.set(270, 620, 460, 700); return;
				}
			default:
				if (id == SOFT_LEFT) {
					out.set(0, 45, 360, 225);
				} else if (id == SOFT_RIGHT) {
					out.set(720, 45, 1080, 225);
				} else if (id == SEND) {
					out.set(0, 225, 360, 405);
				} else if (id == END) {
					out.set(720, 225, 1080, 405);
				} else if (id == PAD_ID) {
					out.set(NAV);
				} else {
					int i = indexOfKey(id);
					int col = i % 3, row = i / 3;
					out.set(COL_X[col], ROW_Y[row], COL_X[col] + KEY_W, ROW_Y[row] + KEY_H);
				}
		}
	}

	private int elementAt(float x, float y) {
		int[] ids = ids();
		for (int k = ids.length - 1; k >= 0; k--) {
			int id = ids[k];
			baseRect(id, rr2);
			float dx = ox(id), dy = oy(id);
			if (x >= rr2.left + dx - 6 && x <= rr2.right + dx + 6
					&& y >= rr2.top + dy - 6 && y <= rr2.bottom + dy + 6) {
				return id;
			}
		}
		return 0;
	}

	/** Split keypads (landscape) do not paint their own background. */
	public void setTransparentPanel(boolean t) {
		transparentPanel = t;
		invalidate();
	}

	public static float sizeFactor(Context context) {
		int i = DEFAULT_STEP;
		try {
			i = Integer.parseInt(PreferenceManager.getDefaultSharedPreferences(context)
					.getString(PREF_SIZE, String.valueOf(DEFAULT_STEP)));
		} catch (Exception ignored) {
		}
		if (i < 0 || i >= SIZE_FACTORS.length) {
			i = DEFAULT_STEP;
		}
		return SIZE_FACTORS[i];
	}

	/** Height of a split keypad for a given width. */
	public static float aspect(int mode) {
		switch (mode) {
			case MODE_NUMBERS: return NH / NW;
			case MODE_DPAD: return DH / DW;
			case MODE_STICK:
			case MODE_FACE: return 700f / 500f;
			case MODE_NAV: return NAV_H / FW;
			default: return FH / FW;
		}
	}

	private SharedPreferences prefs() {
		return PreferenceManager.getDefaultSharedPreferences(getContext());
	}

	private int currentStep() {
		try {
			int i = Integer.parseInt(prefs().getString(PREF_SIZE, String.valueOf(DEFAULT_STEP)));
			if (i >= 0 && i < SIZE_FACTORS.length) {
				return i;
			}
		} catch (Exception ignored) {
		}
		return DEFAULT_STEP;
	}

	/** Re-reads the keypad size and theme. */
	public void applySize() {
		ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		if (th != null) {
			int pan = ru.playsoftware.j2meloader.util.Theme.mix(th.bg() | 0xFF000000, th.title() | 0xFF000000, 0.25f);
			boolean dark = ru.playsoftware.j2meloader.util.Theme.lum(pan) < 128;
			int key = ru.playsoftware.j2meloader.util.Theme.mix(pan, dark ? 0xFFFFFFFF : 0xFF000000, dark ? 0.14f : 0.07f);
			int fg = dark ? 0xFFF2F4FF : 0xFF111827;
			int acc = th.hi() | 0xFF000000;
			int accFg = ru.playsoftware.j2meloader.util.Theme.lum(acc) > 150 ? 0xFF111111 : 0xFFFFFFFF;
			int line = ru.playsoftware.j2meloader.util.Theme.mix(pan, fg, 0.35f);
			colors = new int[]{key & 0xFFFFFF, fg & 0xFFFFFF, acc & 0xFFFFFF, accFg & 0xFFFFFF, line & 0xFFFFFF};
			panel = pan & 0xFFFFFF;
		} else {
			colors = VkThemes.colors(0);
			panel = VkThemes.panel(0);
		}
		animMode = prefs().getString("pref_key_anim", "pop");
		int alpha = 100;
		try {
			alpha = Integer.parseInt(prefs().getString("pref_keypad_alpha", "100"));
		} catch (Exception ignored) {
		}
		setAlpha(Math.max(0.2f, Math.min(1f, alpha / 100f)));
		loadOffsets();
		requestLayout();
		invalidate();
	}

	/** Colour behind the keypad (so the window background can match it). */
	public int panelColor() {
		return 0xFF000000 | panel;
	}

	private static int hex(String s, int def) {
		try {
			return Integer.parseInt(s, 16);
		} catch (Exception e) {
			return def;
		}
	}

	@Override
	protected void onMeasure(int widthSpec, int heightSpec) {
		int w = MeasureSpec.getSize(widthSpec);
		int h;
		if (isFullSize()) {
			h = Math.round(w * (FH / FW) * SIZE_FACTORS[currentStep()]);
		} else {
			h = Math.round(w * aspect(mode));
		}
		setMeasuredDimension(w, h);
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		scale = Math.min(w / vw(), h / vh());
		offX = (w - vw() * scale) / 2f;
	}

	private int argb(int rgb) {
		return 0xFF000000 | rgb;
	}

	@Override
	protected void onDraw(Canvas c) {
		ru.playsoftware.j2meloader.util.Fonts.plain(text, getContext(), true);
		onSizeChanged(getWidth(), getHeight(), 0, 0);
		if (!transparentPanel) {
			c.drawColor(argb(panel));
		}
		c.save();
		c.translate(offX, 0);
		c.scale(scale, scale);
		if (mode == MODE_NUMBERS) {
			drawNumbersMode(c);
		} else if (mode == MODE_DPAD) {
			drawDpadMode(c);
		} else if (mode == MODE_GAMEPAD || mode == MODE_STICK || mode == MODE_FACE) {
			drawGamepad(c);
		} else {
			drawFull(c);
		}
		if (editing) {
			drawEditHints(c);
		}
		c.restore();
	}

	// ---- drawing helpers ----

	private static int mixc(int a, int b, float t) {
		int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
		int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
		return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
	}

	/** A raised, press-able button: lit top edge and drop shadow; pressed buttons look pushed in. */
	private void raisedRgb(Canvas c, RectF r, float radius, int rgb, boolean pressed) {
		float depth = Math.max(4f, Math.min(10f, r.height() * 0.08f));
		fill.setStyle(Paint.Style.FILL);
		fill.setShader(null);
		if (!pressed && !flat) {
			fill.setColor(0x55000000);
			rr3.set(r.left, r.top + depth, r.right, r.bottom + depth);
			c.drawRoundRect(rr3, radius, radius, fill);
		}
		int top = pressed ? mixc(rgb, 0x000000, 0.22f) : mixc(rgb, 0xFFFFFF, 0.28f);
		int bot = pressed ? mixc(rgb, 0xFFFFFF, 0.06f) : mixc(rgb, 0x000000, 0.14f);
		fill.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.bottom, top, bot,
				android.graphics.Shader.TileMode.CLAMP));
		c.drawRoundRect(r, radius, radius, fill);
		fill.setShader(null);
		stroke.setColor(argb(mixc(colors[4], 0x000000, 0.1f) & 0xFFFFFF));
		stroke.setStrokeWidth(3);
		c.drawRoundRect(r, radius, radius, stroke);
		if (!pressed) {
			stroke.setColor(0x80FFFFFF);
			stroke.setStrokeWidth(3);
			c.drawLine(r.left + radius * 0.7f, r.top + 4, r.right - radius * 0.7f, r.top + 4, stroke);
		} else {
			// backlight glow while held
			stroke.setColor(0x30FFFFFF);
			stroke.setStrokeWidth(8);
			c.drawRoundRect(r, radius, radius, stroke);
		}
		stroke.setStrokeWidth(4);
	}

	private void raised(Canvas c, RectF r, float radius, boolean pressed) {
		raisedRgb(c, r, radius, pressed ? colors[2] : colors[0], pressed);
	}

	private void box(Canvas c, RectF r, float radius, boolean pressed) {
		raised(c, r, radius, pressed);
	}

	private void dash(Canvas c, float cx, float cy) {
		icon.setColor(argb(colors[1]));
		icon.setStrokeWidth(9);
		c.drawLine(cx - 36, cy, cx + 36, cy, icon);
	}

	/** Call (green) or end (orange, with a power mark) glyph centred on (cx, cy). */
	private void handset(Canvas c, float cx, float cy, boolean end) {
		c.save();
		c.translate(cx, cy);
		icon.setStrokeWidth(9);
		icon.setColor(end ? 0xFFE07020 : 0xFF22A35A);
		path.reset();
		path.moveTo(-47, 16);
		path.lineTo(-42, -4);
		path.quadTo(-37, -16, -22, -16);
		path.lineTo(23, -16);
		path.quadTo(38, -16, 43, -4);
		path.lineTo(48, 16);
		c.drawPath(path, icon);
		if (end) {
			c.drawCircle(0, 10, 13, icon);
			c.drawLine(0, -6, 0, 8, icon);
		}
		c.restore();
	}

	private void chevron(Canvas c, float x, float y, int dx, int dy) {
		path.reset();
		if (dy != 0) {
			path.moveTo(x - 17, y - 8 * dy);
			path.lineTo(x, y + 8 * dy);
			path.lineTo(x + 17, y - 8 * dy);
		} else {
			path.moveTo(x - 8 * dx, y - 17);
			path.lineTo(x + 8 * dx, y);
			path.lineTo(x - 8 * dx, y + 17);
		}
		c.drawPath(path, icon);
	}

	/** The navigation key: a raised rounded square with a raised OK square in the middle. */
	private void dpad(Canvas c, RectF r) {
		c.save();
		c.translate(r.left, r.top);
		float sc = r.width() / 312f;
		c.scale(sc, sc);
		tmp.set(0, 0, 312, 312);
		raisedRgb(c, tmp, 96, colors[0], false);
		// pressed direction lights up one quarter of the ring
		int dirKey = isDown(UP) ? UP : isDown(DOWN) ? DOWN : isDown(LEFT) ? LEFT : isDown(RIGHT) ? RIGHT : 0;
		if (dirKey != 0) {
			c.save();
			path.reset();
			path.addRoundRect(tmp, 96, 96, Path.Direction.CW);
			c.clipPath(path);
			path.reset();
			path.moveTo(156, 156);
			if (dirKey == UP) {
				path.lineTo(0, 0);
				path.lineTo(312, 0);
			} else if (dirKey == DOWN) {
				path.lineTo(0, 312);
				path.lineTo(312, 312);
			} else if (dirKey == LEFT) {
				path.lineTo(0, 0);
				path.lineTo(0, 312);
			} else {
				path.lineTo(312, 0);
				path.lineTo(312, 312);
			}
			path.close();
			fill.setStyle(Paint.Style.FILL);
			fill.setColor((argb(colors[2]) & 0x00FFFFFF) | 0x99000000);
			c.drawPath(path, fill);
			c.restore();
		}
		// groove around the centre key
		stroke.setColor(0x55000000);
		stroke.setStrokeWidth(6);
		tmp.set(34, 34, 278, 278);
		c.drawRoundRect(tmp, 70, 70, stroke);
		stroke.setStrokeWidth(4);
		icon.setColor(argb(colors[1]));
		icon.setStrokeWidth(9);
		chevron(c, 156, 20, 0, -1);
		chevron(c, 156, 292, 0, 1);
		chevron(c, 20, 156, -1, 0);
		chevron(c, 292, 156, 1, 0);
		tmp.set(98, 98, 214, 214);
		raisedRgb(c, tmp, 34, isDown(FIRE) ? colors[2] : colors[0], isDown(FIRE));
		c.restore();
	}

	private void numberKeyFill(Canvas c, RectF r, boolean down) {
		raised(c, r, 10, down);
		if (down && "glow".equals(animMode)) {
			stroke.setColor(argb(colors[2]));
			stroke.setStrokeWidth(10);
			c.drawRoundRect(r, 10, 10, stroke);
			stroke.setStrokeWidth(4);
		}
	}

	private void spaceGlyph(Canvas c, float lx, float base) {
		icon.setColor(argb(colors[1]));
		icon.setStrokeWidth(5);
		path.reset();
		path.moveTo(lx, base - 14);
		path.lineTo(lx, base - 4);
		path.lineTo(lx + 28, base - 4);
		path.lineTo(lx + 28, base - 14);
		c.drawPath(path, icon);
	}

	private void shiftGlyph(Canvas c, float lx, float base) {
		icon.setColor(argb(colors[1]));
		icon.setStrokeWidth(5);
		path.reset();
		path.moveTo(lx, base - 4);
		path.lineTo(lx + 14, base - 22);
		path.lineTo(lx + 28, base - 4);
		path.close();
		c.drawPath(path, icon);
	}

	private boolean flat;

	private void drawFull(Canvas c) {
		flat = true;
		try {
			drawFullKeys(c);
		} finally {
			flat = false;
		}
	}

	private void drawFullKeys(Canvas c) {
		fill.setStyle(Paint.Style.FILL);
		fill.setColor(0xFFADB5C2);
		tmp.set(446, 0, 634, 20);
		c.drawRoundRect(tmp, 10, 10, fill);
		for (int id : ids()) {
			c.save();
			c.translate(ox(id), oy(id));
			baseRect(id, rr);
			boolean down = isDown(id);
			if (id == SOFT_LEFT || id == SOFT_RIGHT) {
				box(c, rr, 10, down);
				dash(c, rr.centerX(), rr.centerY());
			} else if (id == SEND || id == END) {
				box(c, rr, 10, down);
				handset(c, rr.centerX(), rr.centerY(), id == END);
			} else if (id == PAD_ID) {
				dpad(c, NAV);
			} else {
				drawNumberKey(c, rr, id, down);
			}
			c.restore();
		}
	}

	/** Digit with its letters; the right column mirrors the layout like the real keypad. */
	private void drawNumberKey(Canvas c, RectF r, int key, boolean down) {
		int i = indexOfKey(key);
		int col = i % 3;
		boolean pop = down && "pop".equals(animMode);
		if (pop) {
			c.save();
			c.scale(0.95f, 0.95f, r.centerX(), r.centerY());
		}
		numberKeyFill(c, r, down);
		String d = DIGITS[i];
		String l = i == 0 ? "\u221E" : LETTERS[i];
		text.setTextAlign(Paint.Align.LEFT);
		text.setColor(argb(down ? colors[3] : colors[1]));
		text.setTextSize(58);
		float dw = text.measureText(d);
		float lw;
		if (i == 10 || i == 11) {
			lw = 30;
		} else {
			text.setTextSize(34);
			lw = text.measureText(l);
		}
		float gap = 16;
		float total = dw + gap + lw;
		float start;
		if (col == 0) start = r.left + 40;
		else if (col == 1) start = r.centerX() - total / 2f;
		else start = r.right - 40 - total;
		float base = r.centerY() + 20;
		float dx, lx;
		if (col == 2) {
			lx = start;
			dx = start + lw + gap;
		} else {
			dx = start;
			lx = start + dw + gap;
		}
		text.setTextSize(58);
		c.drawText(d, dx, base, text);
		if (i == 10) {
			spaceGlyph(c, lx, base);
		} else if (i == 11) {
			shiftGlyph(c, lx, base);
		} else {
			text.setTextSize(34);
			text.setColor((argb(down ? colors[3] : colors[1]) & 0x00FFFFFF) | 0xB3000000);
			c.drawText(l, lx, base, text);
		}
		if (pop) {
			c.restore();
		}
	}

	private static int keyFor(int i) {
		return i == 9 ? STAR : (i == 11 ? POUND : NUM0 + (i == 10 ? 0 : i + 1));
	}

	private void arrowHint(Canvas c, float cx, float cy, int dx, int dy) {
		float n = (float) Math.sqrt(dx * dx + dy * dy);
		float ux = dx / n, uy = dy / n;
		float px = -uy, py = ux;
		float h = 14;
		icon.setColor((argb(colors[1]) & 0x00FFFFFF) | 0xB3000000);
		icon.setStrokeWidth(4);
		c.drawLine(cx - ux * h, cy - uy * h, cx + ux * h, cy + uy * h, icon);
		float tx = cx + ux * h, ty = cy + uy * h;
		c.drawLine(tx, ty, tx - ux * 10 + px * 7, ty - uy * 10 + py * 7, icon);
		c.drawLine(tx, ty, tx - ux * 10 - px * 7, ty - uy * 10 - py * 7, icon);
	}

	private void numberRect(int i, RectF out) {
		int col = i % 3, row = i / 3;
		float x = col * (NK + NG), y = row * (NK + NG);
		out.set(x, y, x + NK, y + NK);
	}

	private void drawNumbersMode(Canvas c) {
		flat = true;
		try {
			drawNumbersKeys(c);
		} finally {
			flat = false;
		}
	}

	private void drawNumbersKeys(Canvas c) {
		final float k = 1.8f;
		for (int i = 0; i < 12; i++) {
			int key = keyFor(i);
			c.save();
			c.translate(ox(key), oy(key));
			numberRect(i, tmp);
			boolean down = isDown(key);
			// same look as the portrait keypad: key drawn at 1/k size and scaled up
			c.save();
			c.scale(k, k);
			rr.set(tmp.left / k, tmp.top / k, tmp.right / k, tmp.bottom / k);
			drawNumberKey(c, rr, key, down);
			c.restore();
			if (i < 9 && i != 4) {
				arrowHint(c, tmp.right - 52, tmp.top + 52, (i % 3) - 1, (i / 3) - 1);
			}
			text.setTextAlign(Paint.Align.LEFT);
			c.restore();
		}
	}

	private void drawDpadMode(Canvas c) {
		int[] ids = ids();
		for (int id : ids) {
			c.save();
			c.translate(ox(id), oy(id));
			baseRect(id, rr);
			if (id == PAD_ID) {
				dpad(c, D_PAD);
			} else {
				box(c, rr, 34, isDown(id));
				if (id == SOFT_LEFT || id == SOFT_RIGHT) {
					dash(c, rr.centerX(), rr.centerY());
				} else {
					handset(c, rr.centerX(), rr.centerY(), id == END);
				}
			}
			c.restore();
		}
	}

	// ---- gamepad layouts ----

	private void drawGamepad(Canvas c) {
		if (mode == MODE_GAMEPAD) {
			fill.setStyle(Paint.Style.FILL);
			fill.setColor(0xFFADB5C2);
			tmp.set(446, 0, 634, 14);
			c.drawRoundRect(tmp, 8, 8, fill);
		}
		for (int id : ids()) {
			c.save();
			c.translate(ox(id), oy(id));
			baseRect(id, rr);
			switch (id) {
				case SOFT_LEFT:
				case SOFT_RIGHT:
					box(c, rr, 34, isDown(id));
					dash(c, rr.centerX(), rr.centerY());
					break;
				case SEND:
				case END:
					box(c, rr, 34, isDown(id));
					handset(c, rr.centerX(), rr.centerY(), id == END);
					break;
				case STICK_ID:
					drawStick(c, rr);
					break;
				case FIRE:
					faceButton(c, rr, "A", "OK", isDown(id), true);
					break;
				case NUM0:
					faceButton(c, rr, "Y", "0", isDown(id), false);
					break;
				case NUM0 + 1:
					faceButton(c, rr, "X", "1", isDown(id), false);
					break;
				case NUM0 + 3:
					faceButton(c, rr, "B", "3", isDown(id), false);
					break;
				default:
					numberKeyFill(c, rr, isDown(id));
					text.setTextAlign(Paint.Align.CENTER);
					text.setColor(argb(colors[1]));
					text.setTextSize(60);
					c.drawText(id == STAR ? "*" : "#", rr.centerX(), rr.centerY() + 20, text);
					text.setTextAlign(Paint.Align.LEFT);
					break;
			}
			c.restore();
		}
	}

	private void drawStick(Canvas c, RectF r) {
		float cx = r.centerX(), cy = r.centerY(), rad = r.width() / 2f;
		raisedRgb(c, r, rad, colors[0], false);
		icon.setColor(argb(colors[4]));
		icon.setStrokeWidth(8);
		chevron(c, cx, cy - rad + 28, 0, -1);
		chevron(c, cx, cy + rad - 28, 0, 1);
		chevron(c, cx - rad + 28, cy, -1, 0);
		chevron(c, cx + rad - 28, cy, 1, 0);
		float tr = rad * 0.38f;
		rr3.set(cx + stickDx - tr, cy + stickDy - tr, cx + stickDx + tr, cy + stickDy + tr);
		RectF thumb = new RectF(rr3);
		raisedRgb(c, thumb, tr, colors[2], stickMask != 0);
	}

	private void faceButton(Canvas c, RectF r, String letter, String sub, boolean down, boolean accent) {
		float cx = r.centerX(), cy = r.centerY(), rad = r.width() / 2f;
		raisedRgb(c, r, rad, down || accent ? colors[2] : colors[0], down);
		text.setTextAlign(Paint.Align.CENTER);
		text.setColor(argb(accent ? colors[3] : colors[1]));
		text.setTextSize(rad * 0.7f);
		c.drawText(letter, cx, cy + rad * 0.12f, text);
		text.setTextSize(rad * 0.27f);
		c.drawText(sub, cx, cy + rad * 0.62f, text);
		text.setTextAlign(Paint.Align.LEFT);
	}

	private void drawEditHints(Canvas c) {
		stroke.setStrokeWidth(5);
		stroke.setColor(0xFFFF3B30);
		stroke.setPathEffect(new DashPathEffect(new float[]{14, 10}, 0));
		for (int id : ids()) {
			baseRect(id, rr);
			rr.offset(ox(id), oy(id));
			c.drawRoundRect(rr, 20, 20, stroke);
		}
		stroke.setPathEffect(null);
	}

	private boolean isDown(int key) {
		if (key >= UP && key <= RIGHT && (stickMask & (1 << key)) != 0) {
			return true;
		}
		for (int i = 0; i < pointers.size(); i++) {
			if (pointers.valueAt(i) == key) {
				return true;
			}
		}
		return false;
	}

	private int dpadKey(float x, float y, float cx, float cy, float centerHalf) {
		float dx = x - cx;
		float dy = y - cy;
		if (Math.abs(dx) < centerHalf && Math.abs(dy) < centerHalf) {
			return FIRE;
		}
		if (Math.abs(dx) > Math.abs(dy)) {
			return dx < 0 ? LEFT : RIGHT;
		}
		return dy < 0 ? UP : DOWN;
	}

	/** Which key is at a point in the current layout's virtual coordinates (0 = none). */
	private int keyAt(float x, float y) {
		int id = elementAt(x, y);
		if (id == 0) {
			return 0;
		}
		float dx = ox(id), dy = oy(id);
		if (id == TOP_ID) {
			boolean left = x - dx < PAD.centerX();
			boolean upper = y - dy < 180;
			if (left) {
				return upper ? SOFT_LEFT : SEND;
			}
			return upper ? SOFT_RIGHT : END;
		}
		if (id == PAD_ID) {
			baseRect(id, rr);
			return dpadKey(x, y, rr.centerX() + dx, rr.centerY() + dy, 62 * rr.width() / 312f);
		}
		return id;
	}

	private float vx(float px) {
		return (px - offX) / scale;
	}

	private float vy(float py) {
		return py / scale;
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		int action = e.getActionMasked();
		if (editing) {
			return editTouch(e);
		}
		switch (action) {
			case MotionEvent.ACTION_DOWN:
				down(e, 0);
				return true;
			case MotionEvent.ACTION_POINTER_DOWN:
				down(e, e.getActionIndex());
				return true;
			case MotionEvent.ACTION_MOVE:
				for (int i = 0; i < e.getPointerCount(); i++) {
					int id = e.getPointerId(i);
					int old = pointers.get(id, 0);
					if (old == 0) continue;
					if (old == STICK_ID) {
						updateStick(vx(e.getX(i)), vy(e.getY(i)));
						continue;
					}
					int now = keyAt(vx(e.getX(i)), vy(e.getY(i)));
					if (now != old) {
						release(id, old);
						if (now != 0) press(id, now);
					}
				}
				return true;
			case MotionEvent.ACTION_POINTER_UP: {
				int id = e.getPointerId(e.getActionIndex());
				int old = pointers.get(id, 0);
				if (old != 0) release(id, old);
				return true;
			}
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				for (int i = pointers.size() - 1; i >= 0; i--) {
					release(pointers.keyAt(i), pointers.valueAt(i));
				}
				return true;
			default:
				return true;
		}
	}

	private void down(MotionEvent e, int index) {
		int key = keyAt(vx(e.getX(index)), vy(e.getY(index)));
		if (key == STICK_ID) {
			pointers.put(e.getPointerId(index), STICK_ID);
			updateStick(vx(e.getX(index)), vy(e.getY(index)));
		} else if (key != 0) {
			press(e.getPointerId(index), key);
		}
	}

	/** Analog stick: the drag direction presses the matching arrow keys (diagonals press two). */
	private void updateStick(float x, float y) {
		baseRect(STICK_ID, rr);
		float rad = rr.width() / 2f;
		float cx = rr.centerX() + ox(STICK_ID), cy = rr.centerY() + oy(STICK_ID);
		float dx = x - cx, dy = y - cy;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		float max = rad * 0.55f;
		if (len > max) {
			dx = dx * max / len;
			dy = dy * max / len;
		}
		stickDx = dx;
		stickDy = dy;
		int mask = 0;
		float thr = rad * 0.22f;
		if (dx < -thr) mask |= 1 << LEFT;
		if (dx > thr) mask |= 1 << RIGHT;
		if (dy < -thr) mask |= 1 << UP;
		if (dy > thr) mask |= 1 << DOWN;
		setStickMask(mask);
		invalidate();
	}

	private void setStickMask(int mask) {
		for (int k = UP; k <= RIGHT; k++) {
			boolean was = (stickMask & (1 << k)) != 0;
			boolean now = (mask & (1 << k)) != 0;
			if (was != now) {
				fire(k, now ? ACTION_DOWN : ACTION_UP);
			}
		}
		stickMask = mask;
	}

	private boolean editTouch(MotionEvent e) {
		float x = vx(e.getX()), y = vy(e.getY());
		switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				dragId = elementAt(x, y);
				dragLastX = x;
				dragLastY = y;
				return true;
			case MotionEvent.ACTION_MOVE:
				if (dragId != 0) {
					float[] o = offs.get(dragId);
					if (o == null) {
						o = new float[2];
						offs.put(dragId, o);
					}
					baseRect(dragId, rr);
					float nx = o[0] + x - dragLastX, ny = o[1] + y - dragLastY;
					nx = Math.max(-rr.left, Math.min(vw() - rr.right, nx));
					ny = Math.max(-rr.top, Math.min(vh() - rr.bottom, ny));
					o[0] = nx;
					o[1] = ny;
					dragLastX = x;
					dragLastY = y;
					invalidate();
				}
				return true;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				if (dragId != 0) saveOffsets();
				dragId = 0;
				return true;
			default:
				return true;
		}
	}

	private void press(int id, int key) {
		pointers.put(id, key);
		feedback(key);
		fire(key, ACTION_DOWN);
		if (repeats(key)) {
			scheduleRepeat(key, firstDelay());
		}
		invalidate();
	}

	/** Key vibration and click sound (also used by the image phone keypads). */
	public void feedback(int key) {
		SharedPreferences sp = prefs();
		if (sp.getBoolean("pref_key_vibrate", true) && !PhoneState.quiet(getContext())) {
			int ms = 50;
			try {
				ms = Integer.parseInt(sp.getString("pref_key_vibration_ms", "50"));
			} catch (Exception ignored) {
			}
			android.os.Vibrator vib = (android.os.Vibrator) getContext()
					.getSystemService(Context.VIBRATOR_SERVICE);
			if (vib != null && vib.hasVibrator()) {
				vib.vibrate(ms);
			} else {
				performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
			}
		}
		playKeySound(key);
	}

	private static android.media.SoundPool customPool;
	private static int customId = -1;
	private static boolean customReady;

	/** Forget the loaded custom sound (call after the user picks a new file). */
	public static void reloadCustomSound() {
		if (customPool != null) {
			customPool.release();
			customPool = null;
		}
		customId = -1;
		customReady = false;
	}

	private void playCustom() {
		try {
			if (customPool == null) {
				customPool = new android.media.SoundPool(4, android.media.AudioManager.STREAM_MUSIC, 0);
				customPool.setOnLoadCompleteListener((pool, id, status) -> customReady = status == 0);
				java.io.File f = new java.io.File(getContext().getFilesDir(), "key_custom.snd");
				if (f.isFile()) customId = customPool.load(f.getAbsolutePath(), 1);
			}
			if (customId >= 0 && customReady) customPool.play(customId, 1f, 1f, 1, 0, 1f);
		} catch (RuntimeException ignored) {
		}
	}

	private void playKeySound(int key) {
		if (PhoneState.quiet(getContext())) return;
		SharedPreferences sp = prefs();
		String m = soundOverride != null ? soundOverride
				: sp.getString("pref_key_sound", sp.getBoolean("pref_key_click", false) ? "tap" : "off");
		if ("off".equals(m)) {
			return;
		}
		if ("tap".equals(m)) {
			playSoundEffect(SoundEffectConstants.CLICK);
			return;
		}
		if ("custom".equals(m)) {
			playCustom();
			return;
		}
		if (KeyClicks.play(m)) return;
		try {
			if (tone == null) {
				tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 45);
			}
			if ("beep".equals(m)) {
				tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 40);
			} else if ("pip".equals(m)) {
				tone.startTone(android.media.ToneGenerator.TONE_SUP_PIP, 40);
			} else {
				int t = android.media.ToneGenerator.TONE_PROP_BEEP;
				if (key >= NUM0 && key <= NUM0 + 9) {
					t = android.media.ToneGenerator.TONE_DTMF_0 + (key - NUM0);
				} else if (key == STAR) {
					t = android.media.ToneGenerator.TONE_DTMF_S;
				} else if (key == POUND) {
					t = android.media.ToneGenerator.TONE_DTMF_P;
				}
				tone.startTone(t, 80);
			}
		} catch (RuntimeException ignored) {
		}
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		if (tone != null) {
			tone.release();
			tone = null;
		}
		KeyClicks.release();
	}

	private void release(int id, int key) {
		pointers.delete(id);
		if (key == STICK_ID) {
			stickDx = 0;
			stickDy = 0;
			setStickMask(0);
			invalidate();
			return;
		}
		handler.removeCallbacksAndMessages(key);
		fire(key, ACTION_UP);
		invalidate();
	}

	private void fire(int key, int action) {
		if (listener != null) {
			listener.onKey(key, action);
		}
	}

	private static boolean repeats(int key) {
		return key != SOFT_LEFT && key != SOFT_RIGHT && key != SEND && key != END;
	}

	private String mode() {
		return prefs().getString("pref_key_repeat", "normal");
	}

	private long firstDelay() {
		String m = mode();
		return "slow".equals(m) ? 600 : ("fast".equals(m) ? 250 : 400);
	}

	private long interval() {
		String m = mode();
		return "slow".equals(m) ? 250 : ("fast".equals(m) ? 60 : 128);
	}

	private void scheduleRepeat(final int key, long delay) {
		if ("off".equals(mode())) {
			return;
		}
		handler.postAtTime(new Runnable() {
			@Override
			public void run() {
				if (!isDown(key)) {
					return;
				}
				fire(key, ACTION_REPEAT);
				scheduleRepeat(key, interval());
			}
		}, key, android.os.SystemClock.uptimeMillis() + delay);
	}
}
