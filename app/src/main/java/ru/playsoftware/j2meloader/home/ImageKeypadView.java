package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseIntArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import androidx.preference.PreferenceManager;

/** The lower half of an image phone: every key has a hit box, multi-touch, hold-repeat and a press animation. */
public class ImageKeypadView extends View {
	Chassis ch;
	private PhoneKeypadView.KeyListener listener;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	final Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Rect src = new Rect();
	private final RectF dst = new RectF();
	private float[] level = new float[0];
	private boolean[] down = new boolean[0];
	private final SparseIntArray ptrKey = new SparseIntArray(); // pointer id -> key index
	private final SparseIntArray ptrCode = new SparseIntArray(); // pointer id -> emitted code
	private final Handler handler = new Handler(Looper.getMainLooper());
	private float s, ox, oy;
	// modifiers: shift 0 off / 1 once / 2 caps
	private int shift;
	private boolean fn, sym, ctrl;
	private long lastShift;

	private final Runnable repeater = new Runnable() {
		@Override
		public void run() {
			boolean any = false;
			for (int i = 0; i < ptrKey.size(); i++) {
				int k = ptrKey.valueAt(i);
				if (k >= 0 && k < XB && ch.keys.get(k).repeat && cod[k] == 0) {
					emit(ptrCode.get(ptrKey.keyAt(i)), PhoneKeypadView.ACTION_REPEAT);
					any = true;
				}
			}
			if (any) handler.postDelayed(this, 80);
		}
	};

	public ImageKeypadView(Context c) {
		super(c);
	}

	// ------------------------------------------------ edit layout: move / reshape / fade every key
	float[] cdx = new float[0], cdy = new float[0], csx = new float[0], csy = new float[0], cal = new float[0];
	boolean editing;
	int selItem = -1;
	private float lastX, lastY;
	private Runnable editListener;
	private final Paint kp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	private boolean snap, symmetric, align = true, moved, resizing;
	float guideX = Float.NaN, guideY = Float.NaN;
	private final java.util.ArrayDeque<float[][]> undo = new java.util.ArrayDeque<>();
	private final java.util.ArrayDeque<float[][]> redo = new java.util.ArrayDeque<>();
	private String[] clab = new String[0];
	int[] ctint = new int[0];
	boolean[] msel = new boolean[0];
	private boolean multi, preview, pinchDone;
	private float pinchD;
	private static final int[] TINTS = {0, 0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFFFDD835, 0xFF8E24AA};
	// per-key behaviour: remap, hold, double tap, auto-fire, shape, colours, feedback, combo, picture skin, hidden
	static final int XB = 5000, MAXX = 16;
	public static boolean tester;
	private int nx;
	int[] cod = new int[0], hld = new int[0], dtc = new int[0], trb = new int[0], shp = new int[0],
			bgc = new int[0], hap = new int[0];
	int[] fgc = new int[0];
	int[] typ = new int[0];
	String[] mac = new String[0], skn = new String[0];
	boolean[] hid = new boolean[0], latch = new boolean[0];
	private long[] lastUp = new long[0];
	private final boolean[] xdown = new boolean[MAXX];
	private final android.util.SparseArray<Runnable> holdRun = new android.util.SparseArray<>();
	private final android.util.SparseArray<Runnable> turboRun = new android.util.SparseArray<>();
	private final android.util.SparseArray<Runnable> latchRun = new android.util.SparseArray<>();
	private final android.util.SparseIntArray ptrDir = new android.util.SparseIntArray();
	private final android.util.SparseArray<int[]> ptrChord = new android.util.SparseArray<>();
	private final android.util.SparseArray<float[]> ptrStart = new android.util.SparseArray<>();
	private float knobX, knobY;
	private int knobItem = -1;
	private String lastSent = "";
	private long lastSentAt;
	private final java.util.HashMap<String, Bitmap> skins = new java.util.HashMap<>();

	public boolean toggleSnap() {
		snap = !snap;
		return snap;
	}

	public boolean toggleSymmetric() {
		symmetric = !symmetric;
		return symmetric;
	}

	public boolean toggleAlign() {
		align = !align;
		return align;
	}

	private float[][] snap() {
		return new float[][]{cdx.clone(), cdy.clone(), csx.clone(), csy.clone(), cal.clone()};
	}

	public void editRedo() {
		if (redo.isEmpty()) return;
		float[][] u = redo.pop();
		if (u[0].length != cdx.length) return;
		undo.push(snap());
		cdx = u[0];
		cdy = u[1];
		csx = u[2];
		csy = u[3];
		cal = u[4];
		saveCustom();
		invalidate();
	}

	public boolean toggleMulti() {
		multi = !multi;
		if (!multi) java.util.Arrays.fill(msel, false);
		invalidate();
		return multi;
	}

	public boolean togglePreview() {
		preview = !preview;
		invalidate();
		return preview;
	}

	private java.util.List<Integer> targets() {
		java.util.List<Integer> r = new java.util.ArrayList<>();
		if (multi) for (int i = 0; i < msel.length; i++) if (msel[i]) r.add(i);
		if (r.isEmpty() && selItem >= 0 && selItem < csx.length) r.add(selItem);
		return r;
	}

	/** Cycles the tint of the selected key(s). */
	public void editTint() {
		if (!editing) return;
		java.util.List<Integer> t = targets();
		if (t.isEmpty()) return;
		int cur = ctint[t.get(0)], nx = TINTS[0];
		for (int i = 0; i < TINTS.length; i++) if (TINTS[i] == cur) nx = TINTS[(i + 1) % TINTS.length];
		for (int i : t) ctint[i] = nx;
		saveCustom();
		invalidate();
	}

	public boolean hasSelection() {
		return editing && !targets().isEmpty();
	}

	// ---- key settings (all act on the selected key, or on every multi-selected key)
	private int first() {
		java.util.List<Integer> t = targets();
		return t.isEmpty() ? -1 : t.get(0);
	}

	public boolean isExtra() {
		int i = first();
		return i > ch.keys.size();
	}

	public boolean isHiddenKey() {
		int i = first();
		return i >= 0 && hid[i];
	}

	/** Effective code the selected key sends. */
	public int codeOfSelected() {
		int i = first();
		return i < 0 ? 0 : effCode(i);
	}

	public int getProp(String p) {
		int i = first();
		if (i < 0) return 0;
		switch (p) {
			case "code": return cod[i];
			case "hold": return hld[i];
			case "dbl": return dtc[i];
			case "turbo": return trb[i];
			case "shape": return shp[i];
			case "bg": return bgc[i];
			case "fg": return fgc[i];
			case "hap": return hap[i];
			default: return 0;
		}
	}

	public void setProp(String p, int v) {
		for (int i : targets()) {
			switch (p) {
				case "code": cod[i] = v; break;
				case "hold": hld[i] = v; break;
				case "dbl": dtc[i] = v; break;
				case "turbo": trb[i] = v; break;
				case "shape": shp[i] = v; break;
				case "bg": bgc[i] = v; break;
				case "fg": fgc[i] = v; break;
				case "hap": hap[i] = v; break;
				case "hidden": hid[i] = v != 0; break;
				default: break;
			}
		}
		saveCustom();
		invalidate();
	}

	public String getCombo() {
		int i = first();
		return i < 0 || mac[i] == null ? "" : mac[i];
	}

	public void setCombo(String v) {
		for (int i : targets()) mac[i] = v == null || v.isEmpty() ? null : v;
		saveCustom();
		invalidate();
	}

	public boolean hasSkin() {
		int i = first();
		return i >= 0 && skn[i] != null;
	}

	public void setSkin(String name) {
		for (int i : targets()) skn[i] = name;
		saveCustom();
		invalidate();
	}

	/** Adds a button (type 0), an analog stick (1) or a swipe zone (2). */
	public boolean addExtra(int type) {
		if (ch == null || !canEdit() || nx >= MAXX) return false;
		int n = ch.keys.size();
		float[] a = cdx, b = cdy, c = csx, d = csy, e = cal;
		String[] f = clab, g = mac, h = skn;
		int[] i1 = ctint, i2 = cod, i3 = hld, i4 = dtc, i5 = trb, i6 = shp, i7 = bgc, i8 = fgc, i9 = hap, i10 = typ;
		boolean[] hh = hid;
		int old = a.length;
		nx++;
		alloc(old + 1);
		System.arraycopy(a, 0, cdx, 0, old);
		System.arraycopy(b, 0, cdy, 0, old);
		System.arraycopy(c, 0, csx, 0, old);
		System.arraycopy(d, 0, csy, 0, old);
		System.arraycopy(e, 0, cal, 0, old);
		System.arraycopy(f, 0, clab, 0, old);
		System.arraycopy(g, 0, mac, 0, old);
		System.arraycopy(h, 0, skn, 0, old);
		System.arraycopy(i1, 0, ctint, 0, old);
		System.arraycopy(i2, 0, cod, 0, old);
		System.arraycopy(i3, 0, hld, 0, old);
		System.arraycopy(i4, 0, dtc, 0, old);
		System.arraycopy(i5, 0, trb, 0, old);
		System.arraycopy(i6, 0, shp, 0, old);
		System.arraycopy(i7, 0, bgc, 0, old);
		System.arraycopy(i8, 0, fgc, 0, old);
		System.arraycopy(i9, 0, hap, 0, old);
		System.arraycopy(i10, 0, typ, 0, old);
		System.arraycopy(hh, 0, hid, 0, old);
		int ni = old;
		typ[ni] = type;
		shp[ni] = type == 0 ? 1 : 0;
		undo.clear();
		redo.clear();
		java.util.Arrays.fill(msel, false);
		selItem = ni;
		saveCustom();
		if (editListener != null) editListener.run();
		invalidate();
		return true;
	}

	/** Removes the selected extra button / stick / swipe zone. */
	public boolean deleteSelected() {
		int i = selItem;
		if (!editing || ch == null || i <= ch.keys.size() || i >= items()) return false;
		float[][] f = {cdx, cdy, csx, csy, cal};
		String[][] st = {clab, mac, skn};
		int[][] in = {ctint, cod, hld, dtc, trb, shp, bgc, fgc, hap, typ};
		boolean[] hh = hid;
		int old = cdx.length;
		nx--;
		alloc(old - 1);
		float[][] nf = {cdx, cdy, csx, csy, cal};
		String[][] ns = {clab, mac, skn};
		int[][] ni = {ctint, cod, hld, dtc, trb, shp, bgc, fgc, hap, typ};
		for (int a = 0; a < f.length; a++) copyWithout(f[a], nf[a], i);
		for (int a = 0; a < st.length; a++) copyWithout(st[a], ns[a], i);
		for (int a = 0; a < in.length; a++) copyWithout(in[a], ni[a], i);
		copyWithout(hh, hid, i);
		undo.clear();
		redo.clear();
		selItem = -1;
		saveCustom();
		if (editListener != null) editListener.run();
		invalidate();
		return true;
	}

	private static void copyWithout(Object src, Object dst, int skip) {
		int len = java.lang.reflect.Array.getLength(src);
		for (int i = 0, j = 0; i < len; i++) {
			if (i == skip) continue;
			java.lang.reflect.Array.set(dst, j++, java.lang.reflect.Array.get(src, i));
		}
	}

	/** Makes a whole group bigger or smaller: "dpad", "nums", "soft" or "all". */
	public void scaleGroup(String g, float f) {
		if (ch == null || !canEdit()) return;
		pushUndo();
		int n = ch.keys.size();
		for (int i = 0; i < items(); i++) {
			boolean in;
			if ("all".equals(g)) in = true;
			else if ("dpad".equals(g)) in = i == n;
			else {
				int c = i < n ? ch.keys.get(i).code : 0;
				boolean num = c >= PhoneKeypadView.NUM0 && c <= PhoneKeypadView.NUM0 + 9 || c == PhoneKeypadView.STAR || c == PhoneKeypadView.POUND;
				boolean soft = c == PhoneKeypadView.SOFT_LEFT || c == PhoneKeypadView.SOFT_RIGHT || c == PhoneKeypadView.SEND || c == PhoneKeypadView.END;
				in = i < n && (("nums".equals(g) && num) || ("soft".equals(g) && soft));
			}
			if (!in || !live(i)) continue;
			csx[i] = Math.max(0.4f, Math.min(3f, csx[i] * f));
			csy[i] = Math.max(0.4f, Math.min(3f, csy[i] * f));
		}
		saveCustom();
		invalidate();
	}

	/** Copies this layout to the other orientation (portrait <-> landscape). */
	public boolean copyToOtherOrientation() {
		try {
			String k = cKey();
			int p = k.lastIndexOf("_p_"), l = k.lastIndexOf("_l_");
			String other;
			if (p > l) other = k.substring(0, p) + "_l_" + k.substring(p + 3);
			else if (l >= 0) other = k.substring(0, l) + "_p_" + k.substring(l + 3);
			else return false;
			saveCustom();
			SharedPreferences pp = PadPrefs.get(getContext());
			pp.edit().putString(other, pp.getString(k, "")).putString("kx_" + other.substring(3), pp.getString(kxKey(), ""))
					.apply();
			return true;
		} catch (Throwable e) {
			return false;
		}
	}

	public String selectedLabel() {
		java.util.List<Integer> t = targets();
		return t.isEmpty() || clab[t.get(0)] == null ? "" : clab[t.get(0)];
	}

	public void editLabel(String l) {
		l = l == null ? "" : l.replaceAll("[,;\\n]", "").trim();
		if (l.length() > 6) l = l.substring(0, 6);
		for (int i : targets()) clab[i] = l.isEmpty() ? null : l;
		saveCustom();
		invalidate();
	}

	/** Built-in style: sizes and fading chosen per key. */
	public void applyPreset(String name) {
		if (ch == null || !canEdit()) return;
		loadCustom();
		int n = items();
		java.util.Arrays.fill(cdx, 0f);
		java.util.Arrays.fill(cdy, 0f);
		java.util.Arrays.fill(csx, 1f);
		java.util.Arrays.fill(csy, 1f);
		java.util.Arrays.fill(cal, 1f);
		for (int i = 0; i < n; i++) {
			boolean dp = i == ch.keys.size();
			int code = dp ? -1 : ch.keys.get(i).code;
			boolean dirKey = code == PhoneKeypadView.NUM0 + 2 || code == PhoneKeypadView.NUM0 + 4
					|| code == PhoneKeypadView.NUM0 + 6 || code == PhoneKeypadView.NUM0 + 8
					|| code == PhoneKeypadView.NUM0 + 5;
			float sc = 1f, al = 1f;
			switch (name) {
				case "Big keys": sc = 1.2f; break;
				case "Compact": sc = 0.85f; break;
				case "Racing": sc = dp ? 1.4f : dirKey ? 1.3f : 1f; al = dp || dirKey ? 1f : 0.6f; break;
				case "RPG": sc = dp ? 1.25f : code == PhoneKeypadView.NUM0 + 5 ? 1.2f : 1f; break;
				case "Platformer": sc = dp ? 1.3f : dirKey ? 1.3f : 0.85f; al = dp || dirKey ? 1f : 0.8f; break;
				default: break;
			}
			csx[i] = csy[i] = sc;
			cal[i] = al;
		}
		saveCustom();
		invalidate();
	}

	/** Re-reads the saved layout (after a saved style was applied). */
	public void reloadCustom() {
		if (ch != null) {
			loadCustom();
			checkStyle();
		}
		invalidate();
	}

	/** A built-in style chosen for this layout slot is applied once per keypad and orientation. */
	private void checkStyle() {
		try {
			Context c = getContext();
			int slot = PhoneKeypadView.currentLayoutSlot();
			String pre = PadPrefs.get(c).getString("preset_" + slot, "");
			if (pre.isEmpty()) return;
			String mark = "pa_" + cKey();
			if (PadPrefs.get(c).getBoolean(mark, false)) return;
			PadPrefs.get(c).edit().putBoolean(mark, true).apply();
			applyPreset(pre);
		} catch (Throwable ignored) {
		}
	}

	private void pushUndo() {
		redo.clear();
		undo.push(new float[][]{cdx.clone(), cdy.clone(), csx.clone(), csy.clone(), cal.clone()});
		while (undo.size() > 30) undo.removeLast();
	}

	public void editUndo() {
		if (undo.isEmpty()) return;
		float[][] u = undo.pop();
		if (u[0].length != cdx.length) return;
		redo.push(snap());
		cdx = u[0];
		cdy = u[1];
		csx = u[2];
		csy = u[3];
		cal = u[4];
		saveCustom();
		invalidate();
	}

	/** Every picture except the T9 landscape copy can be rearranged (T9 keypad and the QWERTY phone). */
	public boolean canEdit() {
		return ch != null && !ch.land;
	}

	private boolean flatMode() {
		return ch != null && ch.keypadOnly && !ch.land;
	}

	int items() {
		return ch == null ? 0 : ch.keys.size() + 1 + nx; // the D-pad block follows the keys, then the extra buttons
	}

	private boolean custom(int i) {
		return i >= 0 && i < shp.length && (hid[i] || shp[i] != 0 || skn[i] != null);
	}

	boolean live(int i) {
		if (i < 0 || i >= items()) return false;
		if (i > ch.keys.size()) return part != PART_NUMBERS;
		if (i == ch.keys.size()) return ch.dpad != null && !cut(ch.dpad);
		RectF kr = ch.keys.get(i).r;
		return !cut(kr) && !(ch.dpad != null && ch.dpad.contains(kr.centerX(), kr.centerY()));
	}

	private RectF extraBase(int i) {
		int t = i < typ.length ? typ[i] : 0;
		float hw = dp(t == 0 ? 28 : t == 1 ? 55 : 70), hh = dp(t == 0 ? 28 : t == 1 ? 55 : 60);
		float cx = getWidth() / 2f, cy = getHeight() / 2f;
		return new RectF(cx - hw, cy - hh, cx + hw, cy + hh);
	}

	RectF baseRect(int i) {
		if (i > ch.keys.size()) return extraBase(i);
		return i == ch.keys.size() ? keyRect(ch.dpad) : keyRect(ch.keys.get(i).r);
	}

	private String cKey() {
		boolean land = getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		return "kc_" + ch.id + (land ? "_l" : "_p") + "_" + PhoneKeypadView.currentLayoutSlot();
	}

	private String kxKey() {
		return "kx_" + cKey().substring(3);
	}

	private void alloc(int n) {
		cdx = new float[n];
		cdy = new float[n];
		csx = new float[n];
		csy = new float[n];
		cal = new float[n];
		java.util.Arrays.fill(csx, 1f);
		java.util.Arrays.fill(csy, 1f);
		java.util.Arrays.fill(cal, 1f);
		clab = new String[n];
		ctint = new int[n];
		msel = new boolean[n];
		cod = new int[n];
		hld = new int[n];
		dtc = new int[n];
		trb = new int[n];
		shp = new int[n];
		bgc = new int[n];
		fgc = new int[n];
		hap = new int[n];
		typ = new int[n];
		mac = new String[n];
		skn = new String[n];
		hid = new boolean[n];
		latch = new boolean[n];
		lastUp = new long[n];
	}

	private static int pi(String v) {
		try {
			return Integer.parseInt(v.trim());
		} catch (Exception e) {
			return 0;
		}
	}

	private void loadCustom() {
		nx = 0;
		int[] xt = new int[MAXX];
		if (ch != null) {
			try {
				String xv = PadPrefs.get(getContext()).getString(kxKey(), "");
				if (xv != null && !xv.isEmpty()) {
					for (String t : xv.split(",")) {
						if (nx >= MAXX) break;
						xt[nx++] = pi(t);
					}
				}
			} catch (Throwable ignored) {
			}
		}
		int n = items();
		alloc(n);
		if (ch == null) return;
		for (int j = 0; j < nx; j++) typ[ch.keys.size() + 1 + j] = xt[j];
		String v;
		try {
			v = PadPrefs.get(getContext()).getString(cKey(), "");
		} catch (Throwable e) {
			return;
		}
		if (v == null || v.isEmpty()) return;
		String[] it = v.split(";");
		for (int i = 0; i < it.length && i < n; i++) {
			String[] f = it[i].split(",", -1);
			try {
				if (f.length == 4) {
					cdx[i] = Float.parseFloat(f[0]);
					cdy[i] = Float.parseFloat(f[1]);
					csx[i] = csy[i] = Float.parseFloat(f[2]);
					cal[i] = Float.parseFloat(f[3]);
				} else if (f.length >= 5) {
					cdx[i] = Float.parseFloat(f[0]);
					cdy[i] = Float.parseFloat(f[1]);
					csx[i] = Float.parseFloat(f[2]);
					csy[i] = Float.parseFloat(f[3]);
					cal[i] = Float.parseFloat(f[4]);
					if (f.length >= 7) {
						ctint[i] = pi(f[5]);
						clab[i] = f[6].isEmpty() ? null : f[6];
					}
					if (f.length >= 18) {
						cod[i] = pi(f[7]);
						hld[i] = pi(f[8]);
						dtc[i] = pi(f[9]);
						trb[i] = pi(f[10]);
						shp[i] = pi(f[11]);
						bgc[i] = pi(f[12]);
						fgc[i] = pi(f[13]);
						hap[i] = pi(f[14]);
						mac[i] = f[15].isEmpty() ? null : f[15];
						skn[i] = f[16].isEmpty() ? null : f[16];
						hid[i] = "1".equals(f[17]);
					}
				}
				if (Float.isNaN(cdx[i]) || Float.isInfinite(cdx[i])) cdx[i] = 0;
				if (Float.isNaN(cdy[i]) || Float.isInfinite(cdy[i])) cdy[i] = 0;
				if (Float.isNaN(csx[i]) || Float.isInfinite(csx[i])) csx[i] = 1f;
				if (Float.isNaN(csy[i]) || Float.isInfinite(csy[i])) csy[i] = 1f;
			} catch (NumberFormatException ignored) {
			}
		}
	}

	private void saveCustom() {
		try {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < cdx.length; i++) {
				if (i > 0) sb.append(';');
				sb.append(cdx[i]).append(',').append(cdy[i]).append(',').append(csx[i]).append(',')
						.append(csy[i]).append(',').append(cal[i]).append(',')
						.append(ctint[i]).append(',').append(clab[i] == null ? "" : clab[i]).append(',')
						.append(cod[i]).append(',').append(hld[i]).append(',').append(dtc[i]).append(',')
						.append(trb[i]).append(',').append(shp[i]).append(',').append(bgc[i]).append(',')
						.append(fgc[i]).append(',').append(hap[i]).append(',').append(mac[i] == null ? "" : mac[i])
						.append(',').append(skn[i] == null ? "" : skn[i]).append(',').append(hid[i] ? 1 : 0);
			}
			StringBuilder xs = new StringBuilder();
			for (int j = 0; j < nx; j++) {
				if (j > 0) xs.append(',');
				xs.append(typ[ch.keys.size() + 1 + j]);
			}
			PadPrefs.get(getContext()).edit().putString(cKey(), sb.toString()).putString(kxKey(), xs.toString()).apply();
		} catch (Throwable ignored) {
		}
	}

	private boolean customized() {
		for (int i = 0; i < cdx.length; i++) {
			if (cdx[i] != 0 || cdy[i] != 0 || csx[i] != 1f || csy[i] != 1f || cal[i] != 1f || custom(i)) return true;
		}
		return false;
	}

	public void setEditing(boolean e) {
		editing = e && canEdit();
		if (!editing) {
			multi = false;
			preview = false;
			java.util.Arrays.fill(msel, false);
			selItem = -1;
			guideX = guideY = Float.NaN;
		}
		invalidate();
	}

	public void setEditListener(Runnable r) {
		editListener = r;
	}

	/** Name of the item being edited, or null. */
	public String selectedName() {
		if (!editing || selItem < 0 || ch == null) return null;
		if (selItem == ch.keys.size()) return "D-pad";
		if (selItem > ch.keys.size()) {
			int t = selItem < typ.length ? typ[selItem] : 0;
			return t == 1 ? "Analog stick" : t == 2 ? "Swipe zone" : "Extra button";
		}
		Chassis.Key k = ch.keys.get(selItem);
		int c = k.code;
		if (c == PhoneKeypadView.SOFT_LEFT) return "Left soft key";
		if (c == PhoneKeypadView.SOFT_RIGHT) return "Right soft key";
		if (c == PhoneKeypadView.SEND) return "Green key";
		if (c == PhoneKeypadView.END) return "Red key";
		if (c == PhoneKeypadView.STAR) return "*";
		if (c == PhoneKeypadView.POUND) return "#";
		if (c >= PhoneKeypadView.NUM0 && c <= PhoneKeypadView.NUM0 + 9) return "Key " + (c - PhoneKeypadView.NUM0);
		if (k.base != 0) return k.base == ' ' ? "Space" : "Key " + k.base;
		if (k.mod != 0) return "Modifier key";
		return "Key";
	}

	/** Buttons: grow/shrink width and height by their own amounts, and fade. */
	public void editAdjust(float dW, float dH, float dAlpha) {
		if (!editing) return;
		java.util.List<Integer> t = targets();
		if (t.isEmpty()) return;
		pushUndo();
		for (int i : t) {
			csx[i] = Math.max(0.4f, Math.min(3f, csx[i] + dW));
			csy[i] = Math.max(0.4f, Math.min(3f, csy[i] + dH));
			cal[i] = Math.max(0.1f, Math.min(1f, cal[i] + dAlpha));
		}
		int pt = symmetric && t.size() == 1 ? partner(t.get(0)) : -1;
		if (pt >= 0) {
			csx[pt] = csx[t.get(0)];
			csy[pt] = csy[t.get(0)];
			cal[pt] = cal[t.get(0)];
		}
		saveCustom();
		invalidate();
	}

	public void editReset() {
		loadCustom();
		pushUndo();
		nx = 0;
		alloc(items());
		saveCustom();
		invalidate();
	}

	/** On-screen rectangle of key i (or of the D-pad block for i == keys.size()) with its changes applied. */
	RectF itemRect(int i) {
		RectF r = baseRect(i);
		if (i >= cdx.length) return r;
		float cx = r.centerX() + cdx[i] * s, cy = r.centerY() + cdy[i] * s;
		float hw = r.width() / 2f * csx[i], hh = r.height() / 2f * csy[i];
		return new RectF(cx - hw, cy - hh, cx + hw, cy + hh);
	}

	private int itemAt(float x, float y) {
		int n = ch.keys.size();
		for (int i = items() - 1; i > n; i--) {
			if (live(i) && itemRect(i).contains(x, y)) return i;
		}
		for (int i = n - 1; i >= 0; i--) {
			if (live(i) && itemRect(i).contains(x, y)) return i;
		}
		if (live(n) && itemRect(n).contains(x, y)) return n;
		return -1;
	}

	/** The key on the opposite side of the keypad (same height, mirrored across the middle), or -1. */
	private int partner(int i) {
		if (!live(i)) return -1;
		RectF r = baseRect(i);
		float mx = getWidth() - r.centerX(), my = r.centerY();
		int best = -1;
		float bd = dp(30);
		for (int j = 0; j <= ch.keys.size(); j++) {
			if (j == i || !live(j)) continue;
			RectF q = baseRect(j);
			float d = (float) Math.hypot(q.centerX() - mx, q.centerY() - my);
			if (d < bd) {
				bd = d;
				best = j;
			}
		}
		return best;
	}

	private RectF handleRect(RectF r) {
		float h = dp(14);
		return new RectF(r.right - h, r.bottom - h, r.right + h, r.bottom + h);
	}

	/** While dragging: snap the key's centre / edges to the middle of the pad and to the other keys, and remember the guide lines. */
	private void autoAlign() {
		guideX = guideY = Float.NaN;
		if (!align || selItem < 0 || !live(selItem)) return;
		RectF r = itemRect(selItem);
		float th = dp(6);
		float bestDx = th + 1, bestDy = th + 1, gx = Float.NaN, gy = Float.NaN;
		float[] mine = {r.left, r.centerX(), r.right};
		float[] mineY = {r.top, r.centerY(), r.bottom};
		java.util.ArrayList<float[]> xs = new java.util.ArrayList<>(), ys = new java.util.ArrayList<>();
		xs.add(new float[]{getWidth() / 3f, getWidth() / 2f, getWidth() * 2f / 3f});
		ys.add(new float[]{getHeight() / 3f, getHeight() / 2f, getHeight() * 2f / 3f});
		for (int j = 0; j < items(); j++) {
			if (j == selItem || !live(j)) continue;
			RectF q = itemRect(j);
			xs.add(new float[]{q.left, q.centerX(), q.right});
			ys.add(new float[]{q.top, q.centerY(), q.bottom});
		}
		for (float[] cand : xs) for (float c : cand) for (float m : mine) {
			if (Math.abs(c - m) < Math.abs(bestDx)) {
				bestDx = c - m;
				gx = c;
			}
		}
		for (float[] cand : ys) for (float c : cand) for (float m : mineY) {
			if (Math.abs(c - m) < Math.abs(bestDy)) {
				bestDy = c - m;
				gy = c;
			}
		}
		if (Math.abs(bestDx) <= th) {
			cdx[selItem] += bestDx / s;
			guideX = gx;
		}
		if (Math.abs(bestDy) <= th) {
			cdy[selItem] += bestDy / s;
			guideY = gy;
		}
	}

	public void setKeyListener(PhoneKeypadView.KeyListener l) {
		listener = l;
	}

	public static final int PART_ALL = 0, PART_CONTROLS = 1, PART_NUMBERS = 2;
	private int part;
	private float oyp;

	/** Landscape split: show only the control cluster or only the number keys of a portrait chassis. */
	public void setPart(int p) {
		part = p;
		requestLayout();
		invalidate();
	}

	private float top0() {
		return part == PART_NUMBERS ? ch.navY : ch.slice;
	}

	private float bot0() {
		return part == PART_CONTROLS ? ch.navY : part == PART_NUMBERS ? ch.cy1 : end();
	}

	private boolean nav;

	/** Folded: only the soft keys, call/end keys and D-pad stay on the phone. */
	public void setNavOnly(boolean n) {
		if (nav == n) return;
		nav = n;
		requestLayout();
		invalidate();
	}

	private float end() {
		if (nav) return ch.navY;
		return ch.land ? ch.cx1 : ch.cy1;
	}

	private boolean cut(RectF r) {
		if (part == PART_CONTROLS && r.top >= ch.navY - 0.002f) return true;
		if (part == PART_NUMBERS && r.top < ch.navY - 0.002f) return true;
		return nav && (ch.land ? r.left >= ch.navY : r.top >= ch.navY - 0.002f);
	}

	public void setChassis(Chassis c) {
		ch = c;
		level = new float[c == null ? 0 : c.keys.size()];
		down = new boolean[level.length];
		ptrKey.clear();
		ptrCode.clear();
		if (c != null) {
			loadCustom();
			checkStyle();
		}
		requestLayout();
		invalidate();
	}

	@Override
	protected void onMeasure(int wSpec, int hSpec) {
		int w = MeasureSpec.getSize(wSpec);
		if (ch == null) {
			setMeasuredDimension(w, 0);
			return;
		}
		Bitmap b = ch.bitmap(getContext());
		if (ch.land) {
			int h = MeasureSpec.getSize(hSpec);
			s = ch.scale(getContext(), h);
			oy = ch.originY(getContext(), h, s);
			setMeasuredDimension(Math.round((end() - ch.slice) * b.getWidth() * s), h);
			return;
		}
		if (part != PART_ALL) {
			int h = MeasureSpec.getSize(hSpec);
			float vw = (ch.cx1 - ch.cx0) * b.getWidth(), vh = (bot0() - top0()) * b.getHeight();
			s = Math.min(w / vw, h / vh);
			ox = (w - vw * s) / 2f - ch.cx0 * b.getWidth() * s;
			oyp = (h - vh * s) / 2f;
			setMeasuredDimension(w, h);
			return;
		}
		oyp = 0;
		s = ch.scale(getContext(), w);
		ox = ch.originX(getContext(), w, s);
		setMeasuredDimension(w, Math.round((end() - ch.slice) * b.getHeight() * s));
	}

	@Override
	protected void onDraw(Canvas c) {
		if (ch == null) return;
		Bitmap b = ch.bitmap(getContext());
		boolean flat = ch.keypadOnly && !ch.land;
		if (flat && part == PART_ALL) {
			// lower part of the phone body, lined up with the bezel above
			c.drawColor(0xFF1A2330);
			float bx0 = getWidth() * 0.0156f, bx1 = getWidth() * 0.984f, br = getWidth() * 0.07f;
			android.graphics.Path bp = new android.graphics.Path();
			bp.addRoundRect(bx0, -br, bx1, getHeight() - dp(1), br, br, android.graphics.Path.Direction.CW);
			c.save();
			c.clipPath(bp);
			BodyFill.paint(this, c);
			c.restore();
			fx.setStyle(Paint.Style.STROKE);
			fx.setStrokeWidth(dp(2));
			fx.setColor(0x66000000);
			fx.setAlpha(0x66);
			c.drawPath(bp, fx);
			fx.setStyle(Paint.Style.FILL);
		} else if (!flat) c.drawColor(0xFF1A2330);
		paint.setColorFilter(null);
		c.save();

		int bw = b.getWidth(), bh = b.getHeight();
		if (ch.land) {
			int left = Math.round(ch.slice * bw);
			int right = Math.round(end() * bw);
			src.set(left, 0, right, bh);
			dst.set(0, oy, (right - left) * s, oy + bh * s);
		} else {
			int top = Math.round(ch.slice * bh);
			int bot = Math.round(end() * bh);
			src.set(0, top, bw, bot);
			dst.set(ox, 0, ox + bw * s, (bot - top) * s);
		}
		if (flat) {
			// only the keys: the body behind them is the theme colour
			for (int i = 0; i < ch.keys.size(); i++) {
				Chassis.Key k = ch.keys.get(i);
				if (cut(k.r)) continue;
				if (ch.dpad != null && ch.dpad.contains(k.r.centerX(), k.r.centerY())) continue;
				if (custom(i)) continue;
				RectF kr = itemRect(i);
				src.set(Math.round(k.r.left * bw), Math.round(k.r.top * bh),
						Math.round(k.r.right * bw), Math.round(k.r.bottom * bh));
				kp.setColorFilter(paint.getColorFilter());
				kp.setAlpha(Math.round(255 * (i < cal.length ? cal[i] : 1f)));
				c.drawBitmap(b, src, kr, kp);
			}
			if (ch.dpad != null && !cut(ch.dpad) && !custom(ch.keys.size())) {
				Bitmap dp = dpadBmp();
				if (dp != null) {
					int di = ch.keys.size();
					kp.setColorFilter(null);
					kp.setAlpha(Math.round(255 * (di < cal.length ? cal[di] : 1f)));
					c.drawBitmap(dp, null, itemRect(di), kp);
				}
			}
		} else {
			c.drawBitmap(b, src, dst, paint);
			if (canEdit() && customized()) drawMovedPieces(c, b, bw, bh);
		}
		drawCustomKeys(c);
		PadDraw.decor(this, c);
		if (editing && !preview) PadDraw.editOverlay(this, c);
		c.restore();
		if (javax.microedition.util.GameFx.probe) {
			fx.setStyle(Paint.Style.FILL);
			fx.setTextSize(dp(11));
			String pt = javax.microedition.util.GameFx.probeText();
			fx.setColor(0xCC000000);
			c.drawRect(0, getHeight() - dp(20), Math.min(getWidth(), fx.measureText(pt) + dp(12)), getHeight(), fx);
			fx.setColor(0xFF7CFC00);
			fx.setAlpha(255);
			c.drawText(pt, dp(6), getHeight() - dp(6), fx);
			postInvalidateDelayed(500);
		}
		if (tutorial.active()) {
			tutorial.draw(this, c);
			postInvalidateDelayed(400);
		}
		if (tester && !lastSent.isEmpty() && System.currentTimeMillis() - lastSentAt < 1500) {
			fx.setStyle(Paint.Style.FILL);
			fx.setTextAlign(Paint.Align.CENTER);
			fx.setTextSize(dp(15));
			fx.setColor(0xCC000000);
			c.drawRoundRect(getWidth() / 2f - dp(90), dp(4), getWidth() / 2f + dp(90), dp(30), dp(8), dp(8), fx);
			fx.setColor(0xFFFFFFFF);
			fx.setAlpha(255);
			c.drawText("Sent: " + lastSent, getWidth() / 2f, dp(22), fx);
			fx.setTextAlign(Paint.Align.LEFT);
			postInvalidateDelayed(300);
		}
		boolean busy = false;
		for (int i = 0; i < level.length; i++) {
			float target = down[i] ? 1f : 0f;
			if (level[i] != target) {
				level[i] = down[i] ? Math.min(1f, level[i] + 0.35f) : Math.max(0f, level[i] - 0.12f);
				busy = true;
			}
			if (level[i] <= 0.01f || custom(i)) continue;
			Chassis.Key k = ch.keys.get(i);
			float l = level[i];
			RectF r = canEdit() ? itemRect(i) : keyRect(k.r);
			if (flat && ch.dpad != null && ch.dpad.contains(k.r.centerX(), k.r.centerY())) {
				RectF dr = itemRect(ch.keys.size());
				float tw = dr.width() / 3f, th = dr.height() / 3f;
				int cd = k.code;
				r = cd == PhoneKeypadView.UP ? new RectF(dr.left + tw, dr.top, dr.right - tw, dr.top + th)
						: cd == PhoneKeypadView.DOWN ? new RectF(dr.left + tw, dr.bottom - th, dr.right - tw, dr.bottom)
						: cd == PhoneKeypadView.LEFT ? new RectF(dr.left, dr.top + th, dr.left + tw, dr.bottom - th)
						: cd == PhoneKeypadView.RIGHT ? new RectF(dr.right - tw, dr.top + th, dr.right, dr.bottom - th)
						: new RectF(dr.left + tw, dr.top + th, dr.right - tw, dr.bottom - th);
				fx.setStyle(Paint.Style.FILL);
				fx.setColor(0xFFFFFFFF);
				fx.setAlpha((int) (70 * l));
				c.drawRoundRect(r, dp(8), dp(8), fx);
				continue;
			}
			// the key sinks: a dark well, the key picture a little smaller and brighter
			fx.setStyle(Paint.Style.FILL);
			fx.setColor(0xFF000000);
			fx.setAlpha((int) (150 * l));
			c.drawRoundRect(r, dp(5), dp(5), fx);
			float in = Math.min(r.width(), r.height()) * 0.06f * l;
			RectF d = new RectF(r.left + in, r.top + in, r.right - in, r.bottom - in);
			src.set(Math.round(k.r.left * bw), Math.round(k.r.top * bh),
					Math.round(k.r.right * bw), Math.round(k.r.bottom * bh));
			c.save();
			c.clipRect(r);
			c.drawBitmap(b, src, d, paint);
			c.restore();
			fx.setColor(0xFFFFFFFF);
			fx.setAlpha((int) (70 * l));
			c.drawRoundRect(d, dp(5), dp(5), fx);
			fx.setStyle(Paint.Style.STROKE);
			fx.setStrokeWidth(dp(1.5f));
			fx.setAlpha((int) (200 * l));
			c.drawRoundRect(d, dp(5), dp(5), fx);
		}
		// modifier lamps
		for (int i = 0; i < level.length; i++) {
			Chassis.Key k = ch.keys.get(i);
			boolean on = k.mod == 1 && shift > 0 || k.mod == 2 && sym || k.mod == 3 && ctrl || k.mod == 4 && fn;
			if (!on) continue;
			RectF r = canEdit() ? itemRect(i) : keyRect(k.r);
			fx.setStyle(Paint.Style.FILL);
			fx.setColor(k.mod == 1 && shift == 2 ? 0xFFFFB300 : 0xFF4CAF50);
			fx.setAlpha(255);
			c.drawCircle(r.right - dp(7), r.top + dp(7), dp(3.5f), fx);
		}
		if (busy) postInvalidateOnAnimation();
	}

	private int[] patch;

	/** Colour of the body just outside a key, to cover the place the key used to be in. */
	private int patchColor(Bitmap b, int i) {
		if (patch == null || patch.length != items()) patch = new int[items()];
		if (patch[i] == 0) {
			RectF r = i == ch.keys.size() ? ch.dpad : ch.keys.get(i).r;
			float[][] pts = {{r.left, r.top}, {r.right, r.top}, {r.left, r.bottom}, {r.right, r.bottom},
					{r.centerX(), r.top}, {r.centerX(), r.bottom}, {r.left, r.centerY()}, {r.right, r.centerY()}};
			int rr = 0, gg = 0, bb = 0, n = 0;
			for (float[] pt : pts) {
				int x = Math.max(0, Math.min(b.getWidth() - 1, Math.round(pt[0] * b.getWidth()) + (pt[0] == r.left ? -2 : pt[0] == r.right ? 2 : 0)));
				int y = Math.max(0, Math.min(b.getHeight() - 1, Math.round(pt[1] * b.getHeight()) + (pt[1] == r.top ? -2 : pt[1] == r.bottom ? 2 : 0)));
				int px = b.getPixel(x, y);
				rr += (px >> 16) & 255;
				gg += (px >> 8) & 255;
				bb += px & 255;
				n++;
			}
			patch[i] = 0xFF000000 | (rr / n << 16) | (gg / n << 8) | (bb / n);
		}
		return patch[i];
	}

	/** Full-picture phones (QWERTY): moved keys are painted over their old place and drawn again where they now are. */
	private void drawMovedPieces(Canvas c, Bitmap b, int bw, int bh) {
		for (int i = 0; i <= ch.keys.size(); i++) {
			if (!live(i) || i >= cdx.length) continue;
			if (cdx[i] == 0 && cdy[i] == 0 && csx[i] == 1f && csy[i] == 1f && cal[i] == 1f && !custom(i)) continue;
			RectF base = baseRect(i);
			fx.setStyle(Paint.Style.FILL);
			fx.setColor(patchColor(b, i));
			fx.setAlpha(255);
			c.drawRect(base, fx);
		}
		for (int i = 0; i <= ch.keys.size(); i++) {
			if (!live(i) || i >= cdx.length || custom(i)) continue;
			if (cdx[i] == 0 && cdy[i] == 0 && csx[i] == 1f && csy[i] == 1f && cal[i] == 1f) continue;
			RectF nr = i == ch.keys.size() ? ch.dpad : ch.keys.get(i).r;
			src.set(Math.round(nr.left * bw), Math.round(nr.top * bh), Math.round(nr.right * bw), Math.round(nr.bottom * bh));
			kp.setColorFilter(paint.getColorFilter());
			kp.setAlpha(Math.round(255 * cal[i]));
			c.drawBitmap(b, src, itemRect(i), kp);
		}
	}

	private int effCode(int i) {
		if (i < cod.length && cod[i] != 0) return cod[i];
		if (i < ch.keys.size()) return ch.keys.get(i).code;
		return i > ch.keys.size() ? PhoneKeypadView.FIRE : 0;
	}

	String labelFor(int i) {
		if (i < clab.length && clab[i] != null) return clab[i];
		boolean shaped = i < shp.length && shp[i] != 0 && skn[i] == null;
		boolean extraBtn = i > ch.keys.size() && typ[i] == 0 && skn[i] == null;
		if (!shaped && !extraBtn) return null;
		if (i < ch.keys.size() && cod[i] == 0 && ch.keys.get(i).base != 0) {
			return String.valueOf(Character.toUpperCase(ch.keys.get(i).base));
		}
		String sn = PadCodes.shortName(effCode(i));
		return sn.isEmpty() ? null : sn;
	}

	private Bitmap skin(String name) {
		Bitmap b = skins.get(name);
		if (b == null) {
			try {
				b = BitmapFactory.decodeFile(new java.io.File(getContext().getFilesDir(), "pad_skins/" + name + ".png").getPath());
			} catch (Throwable ignored) {
			}
			if (b != null) skins.put(name, b);
		}
		return b;
	}

	/** Copies a picked picture to a small PNG for use as a button face; returns its name or null. */
	public static String saveSkin(Context c, android.net.Uri uri) {
		try {
			BitmapFactory.Options o = new BitmapFactory.Options();
			o.inJustDecodeBounds = true;
			try (java.io.InputStream in = c.getContentResolver().openInputStream(uri)) {
				BitmapFactory.decodeStream(in, null, o);
			}
			int sample = 1;
			while (Math.max(o.outWidth, o.outHeight) / sample > 512) sample *= 2;
			o = new BitmapFactory.Options();
			o.inSampleSize = sample;
			Bitmap b;
			try (java.io.InputStream in = c.getContentResolver().openInputStream(uri)) {
				b = BitmapFactory.decodeStream(in, null, o);
			}
			if (b == null) return null;
			java.io.File d = new java.io.File(c.getFilesDir(), "pad_skins");
			//noinspection ResultOfMethodCallIgnored
			d.mkdirs();
			String name = Long.toHexString(System.currentTimeMillis());
			try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(d, name + ".png"))) {
				b.compress(Bitmap.CompressFormat.PNG, 100, out);
			}
			return name;
		} catch (Throwable e) {
			return null;
		}
	}

	private void shapeRect(Canvas c, RectF r, int shape, Paint p) {
		if (shape == 1) c.drawOval(r, p);
		else if (shape == 2) c.drawRect(r, p);
		else c.drawRoundRect(r, dp(10), dp(10), p);
	}

	/** Keys with their own shape, colour or picture, extra buttons, sticks and swipe zones. */
	private void drawCustomKeys(Canvas c) {
		try {
			int n = ch.keys.size();
			for (int i = 0; i < items() && i < shp.length; i++) {
				if (!live(i)) continue;
				boolean extra = i > n;
				if (!extra && !(shp[i] != 0 || skn[i] != null)) continue;
				if (hid[i] && !editing) continue;
				RectF r = itemRect(i);
				boolean pr = extra ? xdown[i - n - 1] : i < n && down[i];
				int a = Math.round(255 * cal[i]);
				if (extra && typ[i] != 0) {
					drawZone(c, i, r, a, pr);
					continue;
				}
				Bitmap sk = skn[i] != null ? skin(skn[i]) : null;
				if (sk != null) {
					kp.setColorFilter(null);
					kp.setAlpha(a);
					c.drawBitmap(sk, null, r, kp);
					if (pr) {
						fx.setStyle(Paint.Style.FILL);
						fx.setColor(0x66000000);
						shapeRect(c, r, 3, fx);
					}
					continue;
				}
				int shape = shp[i] == 0 ? (extra ? 1 : 3) : shp[i];
				fx.setStyle(Paint.Style.FILL);
				fx.setColor(bgc[i] != 0 ? bgc[i] : 0xFF37474F);
				fx.setAlpha(a);
				shapeRect(c, r, shape, fx);
				if (pr) {
					fx.setColor(0xFFFFFFFF);
					fx.setAlpha(Math.round(80 * cal[i]));
					shapeRect(c, r, shape, fx);
				}
				fx.setStyle(Paint.Style.STROKE);
				fx.setStrokeWidth(dp(1.5f));
				fx.setColor(0xFFFFFFFF);
				fx.setAlpha(Math.round(110 * cal[i]));
				shapeRect(c, r, shape, fx);
				fx.setStyle(Paint.Style.FILL);
			}
		} catch (Throwable ignored) {
		}
	}

	private void drawZone(Canvas c, int i, RectF r, int a, boolean pr) {
		fx.setStyle(Paint.Style.FILL);
		fx.setColor(bgc[i] != 0 ? bgc[i] : 0xFFFFFFFF);
		fx.setAlpha(Math.round(a * (pr ? 0.22f : 0.12f)));
		if (typ[i] == 1) c.drawOval(r, fx);
		else c.drawRoundRect(r, dp(14), dp(14), fx);
		fx.setStyle(Paint.Style.STROKE);
		fx.setStrokeWidth(dp(1.5f));
		fx.setColor(0xFFFFFFFF);
		fx.setAlpha(Math.round(a * 0.45f));
		if (typ[i] == 1) c.drawOval(r, fx);
		else c.drawRoundRect(r, dp(14), dp(14), fx);
		fx.setStyle(Paint.Style.FILL);
		if (typ[i] == 1) {
			float kr = Math.min(r.width(), r.height()) * 0.22f;
			float kx = r.centerX() + (knobItem == i ? knobX : 0), ky = r.centerY() + (knobItem == i ? knobY : 0);
			fx.setColor(0xFFFFFFFF);
			fx.setAlpha(Math.round(a * (pr ? 0.8f : 0.5f)));
			c.drawCircle(kx, ky, kr, fx);
		}
	}





	private static Bitmap dpadBmp;

	private Bitmap dpadBmp() {
		if (dpadBmp == null) {
			try (java.io.InputStream in = getContext().getAssets().open("chassis/dpad.png")) {
				dpadBmp = android.graphics.BitmapFactory.decodeStream(in);
			} catch (Exception ignored) {
			}
		}
		return dpadBmp;
	}

	private RectF keyRect(RectF f) {
		Bitmap b = ch.bitmap(getContext());
		if (ch.land) {
			float left = ch.slice * b.getWidth() * s;
			return new RectF(f.left * b.getWidth() * s - left, oy + f.top * b.getHeight() * s,
					f.right * b.getWidth() * s - left, oy + f.bottom * b.getHeight() * s);
		}
		float top = top0() * b.getHeight() * s;
		return new RectF(ox + f.left * b.getWidth() * s, f.top * b.getHeight() * s - top + oyp,
				ox + f.right * b.getWidth() * s, f.bottom * b.getHeight() * s - top + oyp);
	}

	float dp(float v) {
		return v * getResources().getDisplayMetrics().density;
	}

	/** Key index under a point, or -1. */
	private int hit(float x, float y) {
		if (ch == null) return -1;
		if (canEdit()) return hitCustom(x, y);
		Bitmap b = ch.bitmap(getContext());
		float fx0, fy0;
		if (ch.land) {
			fx0 = ch.slice + x / (b.getWidth() * s);
			fy0 = (y - oy) / (b.getHeight() * s);
		} else {
			fx0 = (x - ox) / (b.getWidth() * s);
			fy0 = top0() + (y - oyp) / (b.getHeight() * s);
		}
		if (ch.dpad != null && ch.dpad.contains(fx0, fy0)) {
			float cx = ch.dpad.centerX(), cy = ch.dpad.centerY();
			float dx = (fx0 - cx) / (ch.dpad.width() / 2f), dy = (fy0 - cy) / (ch.dpad.height() / 2f);
			if (ch.land) {
				// the pad is turned a quarter: map back to its own up/down/left/right
				float t = dx;
				dx = -dy;
				dy = t;
			}
			int code = PadLogic.dpadCode(dx, dy, dead());
			for (int i = 0; i < ch.keys.size(); i++) if (ch.keys.get(i).code == code) return i;
		}
		int best = -1;
		float bd = Float.MAX_VALUE;
		for (int i = 0; i < ch.keys.size(); i++) {
			RectF r = ch.keys.get(i).r;
			if (cut(r)) continue;
			if (ch.dpad != null && ch.dpad.contains(r.centerX(), r.centerY())) continue;
			if (r.contains(fx0, fy0)) return i;
			// generous slop so a touch on a gap or curved edge lands on the nearest key
			float dx = Math.max(Math.max(r.left - fx0, fx0 - r.right), 0);
			float dy = Math.max(Math.max(r.top - fy0, fy0 - r.bottom), 0);
			float d = dx * dx + dy * dy;
			if (d < bd && d < 0.0008f) {
				bd = d;
				best = i;
			}
		}
		return best;
	}

	/** Hit test in screen pixels: every key is at least 48 dp to hit; where those areas overlap the nearest centre wins. */
	private int hitCustom(float x, float y) {
		int n = ch.keys.size();
		for (int i = items() - 1; i > n; i--) {
			if (live(i) && itemRect(i).contains(x, y)) return XB + (i - n - 1);
		}
		for (int i = n - 1; i >= 0; i--) {
			if (!live(i) || hid[i]) continue;
			if (itemRect(i).contains(x, y)) return i;
		}
		if (live(n) && !hid[n]) {
			RectF r = itemRect(n);
			if (r.contains(x, y)) {
				float dx = (x - r.centerX()) / (r.width() / 2f), dy = (y - r.centerY()) / (r.height() / 2f);
				int code = PadLogic.dpadCode(dx, dy, dead());
				for (int i = 0; i < n; i++) if (ch.keys.get(i).code == code) return i;
			}
		}
		int best = -1;
		float bd = Float.MAX_VALUE, min = dp(new int[]{48, 60, 72}[Math.max(0, Math.min(2, pi("pad_touch", 0)))]);
		for (int i = 0; i < n; i++) {
			if (!live(i) || hid[i]) continue;
			RectF r = new RectF(itemRect(i));
			r.inset(-Math.max(0, min - r.width()) / 2f, -Math.max(0, min - r.height()) / 2f);
			if (!r.contains(x, y)) continue;
			float d = (float) Math.hypot(r.centerX() - x, r.centerY() - y);
			if (d < bd) {
				bd = d;
				best = i;
			}
		}
		return best;
	}

	private boolean editTouch(MotionEvent e) {
		try {
			int act = e.getActionMasked();
			if (act == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2 && !targets().isEmpty()) {
				pinchD = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
				pinchDone = true;
				pushUndo();
				return true;
			}
			if (act == MotionEvent.ACTION_MOVE && pinchDone) {
				if (e.getPointerCount() == 2 && pinchD > 1f) {
					float d = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
					float f = d / pinchD;
					for (int i : targets()) {
						csx[i] = Math.max(0.4f, Math.min(3f, csx[i] * f));
						csy[i] = Math.max(0.4f, Math.min(3f, csy[i] * f));
					}
					pinchD = d;
					invalidate();
				}
				return true;
			}
			if (act == MotionEvent.ACTION_POINTER_UP) {
				saveCustom();
				return true;
			}
			if (act == MotionEvent.ACTION_DOWN) pinchDone = false;
			switch (act) {
				case MotionEvent.ACTION_DOWN: {
					lastX = e.getX();
					lastY = e.getY();
					moved = false;
					resizing = false;
					// the corner handle of the selected key reshapes it
					if (selItem >= 0 && live(selItem) && handleRect(itemRect(selItem)).contains(lastX, lastY)) {
						resizing = true;
					} else if (multi) {
						int hit = itemAt(lastX, lastY);
						if (hit >= 0 && hit < msel.length) msel[hit] = !msel[hit];
						selItem = hit;
					} else {
						selItem = itemAt(lastX, lastY);
					}
					if (editListener != null) editListener.run();
					invalidate();
					break;
				}
				case MotionEvent.ACTION_MOVE:
					if (selItem >= 0 && selItem < cdx.length && s > 0) {
						if (!moved) {
							pushUndo();
							moved = true;
						}
						float mx = e.getX() - lastX, my = e.getY() - lastY;
						int pt = symmetric ? partner(selItem) : -1;
						if (resizing) {
							RectF base = baseRect(selItem);
							float bw = Math.max(1f, base.width()), bh = Math.max(1f, base.height());
							// the far corner stays put: growing by d moves the centre by d/2
							csx[selItem] = Math.max(0.4f, Math.min(3f, csx[selItem] + mx / bw));
							csy[selItem] = Math.max(0.4f, Math.min(3f, csy[selItem] + my / bh));
							cdx[selItem] += mx / 2f / s;
							cdy[selItem] += my / 2f / s;
							if (pt >= 0) {
								csx[pt] = csx[selItem];
								csy[pt] = csy[selItem];
							}
						} else if (multi && !targets().isEmpty() && targets().size() > 1) {
							for (int i : targets()) {
								cdx[i] += mx / s;
								cdy[i] += my / s;
							}
						} else {
							cdx[selItem] += mx / s;
							cdy[selItem] += my / s;
							if (pt >= 0) {
								cdx[pt] -= mx / s;
								cdy[pt] += my / s;
							}
							autoAlign();
						}
						lastX = e.getX();
						lastY = e.getY();
						invalidate();
					}
					break;
				case MotionEvent.ACTION_UP:
				case MotionEvent.ACTION_CANCEL:
					if (selItem >= 0 && selItem < cdx.length && s > 0) {
						if (snap && moved && !resizing) {
							float g = dp(6) / s;
							int pt = symmetric ? partner(selItem) : -1;
							cdx[selItem] = Math.round(cdx[selItem] / g) * g;
							cdy[selItem] = Math.round(cdy[selItem] / g) * g;
							if (pt >= 0) {
								cdx[pt] = Math.round(cdx[pt] / g) * g;
								cdy[pt] = Math.round(cdy[pt] / g) * g;
							}
						}
						saveCustom();
					}
					guideX = guideY = Float.NaN;
					resizing = false;
					invalidate();
					break;
				default:
					break;
			}
		} catch (Throwable t) {
			guideX = guideY = Float.NaN;
		}
		return true;
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (ch == null) return false;
		evTime = e.getEventTime();
		if (editing) return editTouch(e);
		int a = e.getActionMasked();
		touched();
		switch (a) {
			case MotionEvent.ACTION_DOWN:
			case MotionEvent.ACTION_POINTER_DOWN: {
				int i = e.getActionIndex();
				int hk = hit(e.getX(i), e.getY(i));
				if (follow.key(hk)) {
					follow.start(e.getPointerId(i), e.getX(i), e.getY(i));
					break;
				}
				press(e.getPointerId(i), hk, e.getX(i), e.getY(i));
				break;
			}
			case MotionEvent.ACTION_MOVE:
				for (int i = 0; i < e.getPointerCount(); i++) {
					int id = e.getPointerId(i);
					if (follow.tracking(id)) {
						follow.move(id, e.getX(i), e.getY(i));
						continue;
					}
					int cur = ptrKey.get(id, -1);
					if (cur >= XB && cur - XB < nx && typ[ch.keys.size() + 1 + cur - XB] != 0) {
						drag(id, cur, e.getX(i), e.getY(i));
						continue;
					}
					int k = hit(e.getX(i), e.getY(i));
					if (k != cur) {
						release(id);
						press(id, k, e.getX(i), e.getY(i));
					}
				}
				break;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_POINTER_UP:
				follow.end(e.getPointerId(e.getActionIndex()));
				release(e.getPointerId(e.getActionIndex()));
				break;
			case MotionEvent.ACTION_CANCEL:
				follow.endAll();
				for (int i = ptrKey.size() - 1; i >= 0; i--) release(ptrKey.keyAt(i));
				break;
			default:
				break;
		}
		return true;
	}

	int itemOf(int k) {
		return k >= XB ? ch.keys.size() + 1 + (k - XB) : k;
	}

	private void press(int id, int k, float x, float y) {
		ptrKey.put(id, k);
		if (k < 0) return;
		final int n = ch.keys.size();
		final int idx = itemOf(k);
		if (idx >= cdx.length) return;
		if (k >= XB && typ[idx] != 0) {
			// analog stick / swipe zone: directions follow the finger
			ptrStart.put(id, new float[]{x, y});
			ptrDir.put(id, 0);
			xdown[k - XB] = true;
			knobItem = idx;
			knobX = knobY = 0;
			feedbackFor(idx, null);
			invalidate();
			return;
		}
		Chassis.Key key = k >= XB ? null : ch.keys.get(k);
		if (key != null) down[k] = true;
		else xdown[k - XB] = true;
		feedbackFor(idx, key);
		invalidate();
		if (key != null && key.mod != 0 && cod[idx] == 0) {
			toggle(key.mod);
			return;
		}
		long now = System.currentTimeMillis();
		boolean dbl = dtc[idx] != 0 && now - lastUp[idx] < 300;
		int code;
		if (dbl && dtc[idx] == -1) {
			latch[idx] = !latch[idx];
			startLatch(idx, key);
			return;
		}
		if (dbl) code = dtc[idx];
		else code = cod[idx] != 0 ? cod[idx] : key != null ? resolve(key) : PhoneKeypadView.FIRE;
		String mc = dbl ? null : mac[idx];
		if (mc != null && !mc.isEmpty()) {
			runMacro(id, mc);
			return;
		}
		if (code != 0) {
			ptrCode.put(id, code);
			emit(code, PhoneKeypadView.ACTION_DOWN);
		}
		if (key != null && key.repeat && cod[idx] == 0) {
			handler.removeCallbacks(repeater);
			handler.postDelayed(repeater, pi("pad_rep_ms", 420));
		}
		final int fk = k;
		if (hld[idx] != 0) {
			Runnable h = () -> {
				if (ptrKey.get(id, -2) != fk) return;
				int cur = ptrCode.get(id, 0);
				if (cur != 0) emit(cur, PhoneKeypadView.ACTION_UP);
				ptrCode.put(id, hld[idx]);
				emit(hld[idx], PhoneKeypadView.ACTION_DOWN);
			};
			holdRun.put(id, h);
			handler.postDelayed(h, pi("pad_hold_ms", 450));
		}
		if (trb[idx] > 0 && code != 0) {
			final long period = 1000L / Math.max(1, trb[idx]);
			Runnable t = new Runnable() {
				@Override
				public void run() {
					if (ptrKey.get(id, -2) != fk) return;
					final int cc = ptrCode.get(id, 0);
					if (cc == 0) return;
					emit(cc, PhoneKeypadView.ACTION_UP);
					handler.postDelayed(() -> {
						if (ptrKey.get(id, -2) == fk) emit(cc, PhoneKeypadView.ACTION_DOWN);
					}, 25);
					handler.postDelayed(this, period);
				}
			};
			turboRun.put(id, t);
			handler.postDelayed(t, period);
		}
	}

	private void startLatch(final int idx, final Chassis.Key key) {
		Runnable old = latchRun.get(idx);
		if (old != null) handler.removeCallbacks(old);
		latchRun.remove(idx);
		if (!latch[idx]) return;
		final int code = cod[idx] != 0 ? cod[idx] : key != null ? key.code : PhoneKeypadView.FIRE;
		final long period = 1000L / Math.max(1, trb[idx] > 0 ? trb[idx] : 10);
		Runnable r = new Runnable() {
			@Override
			public void run() {
				if (!latch[idx]) return;
				emit(code, PhoneKeypadView.ACTION_UP);
				handler.postDelayed(() -> {
					if (latch[idx]) emit(code, PhoneKeypadView.ACTION_DOWN);
				}, 25);
				handler.postDelayed(this, period);
			}
		};
		latchRun.put(idx, r);
		handler.post(r);
	}

	private void runMacro(int id, String mc) {
		boolean seq = mc.startsWith("s:");
		java.util.ArrayList<Integer> l = new java.util.ArrayList<>();
		for (String p : mc.replace("s:", "").split("\\+")) {
			int c = pi(p);
			if (c != 0) l.add(c);
		}
		if (l.isEmpty()) return;
		if (seq) {
			for (int i = 0; i < l.size(); i++) {
				final int c = l.get(i);
				handler.postDelayed(() -> emit(c, PhoneKeypadView.ACTION_DOWN), i * 130L);
				handler.postDelayed(() -> emit(c, PhoneKeypadView.ACTION_UP), i * 130L + 80);
			}
		} else {
			int[] arr = new int[l.size()];
			for (int i = 0; i < arr.length; i++) {
				arr[i] = l.get(i);
				emit(arr[i], PhoneKeypadView.ACTION_DOWN);
			}
			ptrChord.put(id, arr);
		}
	}

	private static final int[] DIR_CODES = {PhoneKeypadView.UP, PhoneKeypadView.DOWN, PhoneKeypadView.LEFT, PhoneKeypadView.RIGHT};

	private void emitDirs(int oldBits, int newBits) {
		for (int b = 0; b < 4; b++) {
			boolean was = (oldBits & (1 << b)) != 0, now = (newBits & (1 << b)) != 0;
			if (was && !now) emit(DIR_CODES[b], PhoneKeypadView.ACTION_UP);
			if (!was && now) emit(DIR_CODES[b], PhoneKeypadView.ACTION_DOWN);
		}
	}

	private void drag(int id, int k, float x, float y) {
		int idx = itemOf(k);
		float[] st = ptrStart.get(id);
		if (st == null) return;
		RectF r = itemRect(idx);
		float cx, cy, dead, radius;
		if (typ[idx] == 1) {
			cx = r.centerX();
			cy = r.centerY();
			radius = Math.min(r.width(), r.height()) / 2f;
			dead = radius * 0.3f;
		} else {
			cx = st[0];
			cy = st[1];
			radius = dp(50);
			dead = dp(16);
		}
		float dx = x - cx, dy = y - cy;
		int bits = 0;
		if (typ[idx] == 1) {
			if (dx > dead) bits |= 8;
			else if (dx < -dead) bits |= 4;
			if (dy > dead) bits |= 2;
			else if (dy < -dead) bits |= 1;
			float d = (float) Math.hypot(dx, dy);
			float f = d > radius ? radius / d : 1f;
			knobX = dx * f;
			knobY = dy * f;
		} else if (Math.hypot(dx, dy) > dead) {
			if (Math.abs(dx) > Math.abs(dy)) bits = dx > 0 ? 8 : 4;
			else bits = dy > 0 ? 2 : 1;
		}
		int old = ptrDir.get(id, 0);
		if (bits != old) {
			emitDirs(old, bits);
			ptrDir.put(id, bits);
		}
		invalidate();
	}

	private void release(int id) {
		int k = ptrKey.get(id, -1);
		ptrKey.delete(id);
		Runnable h = holdRun.get(id);
		if (h != null) handler.removeCallbacks(h);
		holdRun.remove(id);
		Runnable t = turboRun.get(id);
		if (t != null) handler.removeCallbacks(t);
		turboRun.remove(id);
		if (k < 0) return;
		int idx = itemOf(k);
		if (idx >= cdx.length) return;
		if (k >= XB && typ[idx] != 0) {
			emitDirs(ptrDir.get(id, 0), 0);
			ptrDir.delete(id);
			ptrStart.delete(id);
			xdown[k - XB] = false;
			knobItem = -1;
			invalidate();
			return;
		}
		boolean still = false;
		for (int i = 0; i < ptrKey.size(); i++) if (ptrKey.valueAt(i) == k) still = true;
		if (!still) {
			if (k >= XB) xdown[k - XB] = false;
			else down[k] = false;
		}
		lastUp[idx] = System.currentTimeMillis();
		invalidate();
		int[] chord = ptrChord.get(id);
		if (chord != null) {
			for (int c : chord) emit(c, PhoneKeypadView.ACTION_UP);
			ptrChord.delete(id);
			return;
		}
		if (k < XB && ch.keys.get(k).mod != 0 && cod[k] == 0) return;
		int code = ptrCode.get(id, 0);
		ptrCode.delete(id);
		if (code != 0) emit(code, PhoneKeypadView.ACTION_UP);
	}

	private long evTime;
	private final PadTutorial tutorial = new PadTutorial();
	private final PadFollow follow = new PadFollow(this);

	/** Labels every key with what it sends for a few seconds. */
	public void showTutorial(long ms) {
		tutorial.show(this, ms);
	}

	int pi(String k, int def) {
		try {
			return PadPrefs.get(getContext()).getInt(k, def);
		} catch (Throwable t) {
			return def;
		}
	}

	/** Size of the D-pad's centre (fire) zone, from the Control feel settings. */
	private float dead() {
		return pi("pad_dead", 32) / 100f;
	}

	private void feedbackFor(int idx, Chassis.Key key) {
		int g = pi("pad_haptic", -1);
		if (g >= 0) {
			if (g > 0) {
				try {
					android.os.Vibrator v = (android.os.Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
					if (v != null) v.vibrate(new int[]{0, 8, 16, 40}[Math.min(3, g)]);
				} catch (Throwable ignored) {
				}
			}
			return;
		}
		int h = idx < hap.length ? hap[idx] : 0;
		if (h == 1) return;
		if (h >= 2) {
			try {
				android.os.Vibrator v = (android.os.Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
				if (v != null) v.vibrate(h == 2 ? 12 : 40);
			} catch (Throwable ignored) {
			}
			return;
		}
		haptic(key != null && key.code != 0 ? key.code : PhoneKeypadView.NUM0);
	}

	private final Runnable fader = new Runnable() {
		@Override
		public void run() {
			animate().alpha(0.25f).setDuration(600).start();
		}
	};

	/** The keypad fades after a few seconds of not being used (setting "pad_fade") and returns on touch. */
	private void touched() {
		try {
			int sec = PadPrefs.get(getContext()).getInt("pad_fade", 0);
			handler.removeCallbacks(fader);
			if (sec > 0) {
				animate().cancel();
				setAlpha(1f);
				handler.postDelayed(fader, sec * 1000L);
			} else if (getAlpha() < 1f) {
				setAlpha(1f);
			}
		} catch (Throwable ignored) {
		}
	}

	private void toggle(int m) {
		if (m == 1) {
			long now = System.currentTimeMillis();
			if (shift == 1 && now - lastShift < 450) shift = 2;
			else shift = shift == 0 ? 1 : 0;
			lastShift = now;
		} else if (m == 2) sym = !sym;
		else if (m == 3) ctrl = !ctrl;
		else fn = !fn;
	}

	/** Turns a key into the code sent to the phone (a plain key, or a typed character). */
	int resolve(Chassis.Key k) {
		if (k.base == 0) return k.code;
		char c = k.base;
		if (sym) {
			switch (c) {
				case 'q': c = '"'; break;
				case 'w': c = '('; break;
				case 'e': c = ')'; break;
				case 'i': c = '+'; break;
				case 'o': c = '='; break;
				case ',': c = ';'; break;
				case '.': c = ':'; break;
				case '@': c = '/'; break;
				case '?': c = '!'; break;
				default: break;
			}
		} else if (fn) {
			switch (c) {
				case 'r': c = '1'; break;
				case 't': c = '2'; break;
				case 'y': c = '3'; break;
				case 'u': c = '*'; break;
				case 'f': c = '4'; break;
				case 'g': c = '5'; break;
				case 'h': c = '6'; break;
				case 'j': c = '#'; break;
				case 'v': c = '7'; break;
				case 'b': c = '8'; break;
				case 'n': c = '9'; break;
				case 'm': c = '0'; break;
				default: break;
			}
		} else if (shift > 0 && c >= 'a' && c <= 'z') {
			c = Character.toUpperCase(c);
		}
		int code = (ctrl ? QwertyKeys.CTRL : QwertyKeys.CHAR) + c;
		if (shift == 1) shift = 0;
		sym = false;
		ctrl = false;
		return code;
	}

	void emit(int code, int action) {
		if (code != 0) {
			long age = android.os.SystemClock.uptimeMillis() - evTime;
			boolean fresh = age >= 0 && age < 250;
			if (action == PhoneKeypadView.ACTION_DOWN && fresh) javax.microedition.util.GameFx.recordIn(age);
			if (action == PhoneKeypadView.ACTION_DOWN || action == PhoneKeypadView.ACTION_UP)
				javax.microedition.util.GameFx.logKey(PadCodes.name(code), action == PhoneKeypadView.ACTION_DOWN, fresh ? age : 0);
		}
		if (tester && action == PhoneKeypadView.ACTION_DOWN && code != 0) {
			lastSent = PadCodes.name(code) + " (" + code + ")";
			lastSentAt = System.currentTimeMillis();
			postInvalidate();
		}
		if (listener != null && code != 0) listener.onKey(code, action);
	}

	private PhoneKeypadView fb;

	void haptic(int code) {
		if (fb == null) fb = new PhoneKeypadView(getContext());
		fb.feedback(code);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		handler.removeCallbacks(repeater);
		handler.removeCallbacks(fader);
		for (int i = 0; i < latch.length; i++) latch[i] = false;
	}
}
