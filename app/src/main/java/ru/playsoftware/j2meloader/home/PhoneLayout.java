package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.preference.PreferenceManager;

/**
 * Arranges a screen and the shared phone keypad: portrait puts the whole keypad under the
 * screen; landscape splits it into number keys and a D-pad block on either side of the screen.
 * Used by both the game menu and the game itself.
 */
public class PhoneLayout {
	private final Context context;
	private final LinearLayout body;
	private final View screen;
	private final PhoneKeypadView full;
	private final PhoneKeypadView numbers;
	private final PhoneKeypadView dpad;
	private final boolean hasKeypad;
	private boolean hidden;
	private boolean gamepad;
	private boolean land;
	private Chassis chassis;
	private boolean chassisSet;
	private final ImageKeypadView img;
	private final ImageKeypadView imgNum;
	private final ImageKeypadView imgCtl;
	private boolean bodyDrawn;
	private final LandscapePadView landPad;
	private final android.widget.FrameLayout landWrap;

	public PhoneLayout(Context context, LinearLayout body, View screen,
					   PhoneKeypadView.KeyListener listener, boolean hasKeypad) {
		this.context = context;
		this.body = body;
		this.screen = screen;
		this.hasKeypad = hasKeypad;
		full = new PhoneKeypadView(context);
		numbers = new PhoneKeypadView(context);
		dpad = new PhoneKeypadView(context);
		numbers.setMode(PhoneKeypadView.MODE_NUMBERS);
		dpad.setMode(PhoneKeypadView.MODE_DPAD);
		numbers.setTransparentPanel(true);
		dpad.setTransparentPanel(true);
		full.setKeyListener(listener);
		numbers.setKeyListener(listener);
		dpad.setKeyListener(listener);
		img = new ImageKeypadView(context);
		img.setKeyListener(listener);
		imgNum = new ImageKeypadView(context);
		imgNum.setKeyListener(listener);
		imgCtl = new ImageKeypadView(context);
		imgCtl.setKeyListener(listener);
		landPad = new LandscapePadView(context);
		landPad.setKeyListener(listener);
		landWrap = new android.widget.FrameLayout(context);
	}

	/** Which side the D-pad / stick is on in landscape ("right" or "left"). */
	private String side() {
		return PadPrefs.get(context).getString("land_side", PreferenceManager
				.getDefaultSharedPreferences(context).getString("pref_land_dpad_side", "right"));
	}

	/** One-press left/right-handed switch; returns true if now left-handed. */
	public boolean toggleHanded() {
		boolean left = !"left".equals(side());
		PadPrefs.get(context).edit().putString("land_side", left ? "left" : "right").apply();
		apply(land);
		return left;
	}

	public boolean hasKeypad() {
		return hasKeypad;
	}

	public boolean isGamepad() {
		return gamepad;
	}

	/** Switches between the T9 keypad and the gamepad (analog stick + A/B/X/Y). */
	public void setGamepad(boolean g) {
		gamepad = g;
		apply(land);
	}

	public void setEditing(boolean e) {
		full.setEditing(e);
		numbers.setEditing(e);
		dpad.setEditing(e);
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) v.setEditing(e);
		if (!e) selectionListener = null;
	}

	private Runnable selectionListener;

	/** Whether the image keypad on screen can be rearranged (the T9 phone). */
	public boolean canEditImage() {
		return img.canEdit();
	}

	public void setSelectionListener(Runnable r) {
		selectionListener = r;
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) v.setEditListener(r);
	}

	public String selectedKeyName() {
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) {
			String n = v.selectedName();
			if (n != null) return n;
		}
		return null;
	}

	public void editAdjust(float dW, float dH, float dAlpha) {
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) v.editAdjust(dW, dH, dAlpha);
	}

	public boolean editToggleAlign() {
		boolean r = false;
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) r = v.toggleAlign();
		return r;
	}

	private boolean anySnap, anySym;

	public boolean editToggleSnap() {
		boolean r = false;
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) r = v.toggleSnap();
		return r;
	}

	public boolean editToggleSymmetric() {
		boolean r = false;
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) r = v.toggleSymmetric();
		return r;
	}

	public void editUndo() {
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) v.editUndo();
	}

	/** The picture keypad that has a selected key (null when none). */
	public ImageKeypadView selectedPad() {
		for (ImageKeypadView v : imgPads()) if (v.hasSelection()) return v;
		return null;
	}

	/** The picture keypad that new extra buttons are added to. */
	public ImageKeypadView padForAdd() {
		return img.getParent() != null ? img : imgCtl.getParent() != null ? imgCtl : img;
	}

	public void editScaleGroup(String g, float f) {
		for (ImageKeypadView v : imgPads()) v.scaleGroup(g, f);
	}

	public boolean editCopyOrientation() {
		return padForAdd().copyToOtherOrientation();
	}

	private ImageKeypadView[] imgPads() {
		return new ImageKeypadView[]{img, imgNum, imgCtl};
	}

	public void editRedo() {
		for (ImageKeypadView v : imgPads()) v.editRedo();
	}

	public boolean editToggleMulti() {
		boolean r = false;
		for (ImageKeypadView v : imgPads()) r = v.toggleMulti();
		return r;
	}

	public boolean editTogglePreview() {
		boolean r = false;
		for (ImageKeypadView v : imgPads()) r = v.togglePreview();
		return r;
	}

	public void editTint() {
		for (ImageKeypadView v : imgPads()) v.editTint();
	}

	public boolean editHasSelection() {
		for (ImageKeypadView v : imgPads()) if (v.hasSelection()) return true;
		return false;
	}

	public String editLabelText() {
		for (ImageKeypadView v : imgPads()) if (v.hasSelection()) return v.selectedLabel();
		return "";
	}

	public void editLabel(String l) {
		for (ImageKeypadView v : imgPads()) if (v.hasSelection()) v.editLabel(l);
	}

	public void editPreset(String name) {
		for (ImageKeypadView v : imgPads()) v.applyPreset(name);
	}

	public void editTutorial() {
		for (ImageKeypadView v : imgPads()) v.showTutorial(6000);
	}

	public void editReloadStyles() {
		for (ImageKeypadView v : imgPads()) v.reloadCustom();
	}

	public void editResetImages() {
		for (ImageKeypadView v : new ImageKeypadView[]{img, imgNum, imgCtl}) v.editReset();
	}

	public boolean isHidden() {
		return hidden;
	}

	public void setHidden(boolean h) {
		hidden = h;
		apply(land);
	}

	/** Forces the phone body (used by games, which follow their own phone). */
	public void setChassisId(String id) {
		chassis = Chassis.byId(id);
		chassisSet = true;
	}

	private void syncChassis() {
		if (chassisSet) return;
		try {
			chassis = Chassis.byId(ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(context)).chassis);
		} catch (Exception e) {
			chassis = null;
		}
	}

	private boolean chassisOn() {
		return chassis != null && hasKeypad && !gamepad
				&& !(land && PadPrefs.get(context).getBoolean("land_classic", true));
	}

	public int panelColor() {
		if (chassisOn() && !chassis.keypadOnly) return Chassis.panel();
		return full.panelColor();
	}

	/** Re-reads theme, size and side settings and rebuilds the arrangement. */
	/** The keypad views that are on screen right now (for the slide animation). */
	public View[] pads() {
		java.util.ArrayList<View> l = new java.util.ArrayList<>();
		for (View v : new View[]{full, numbers, dpad, landPad, img, imgNum, imgCtl}) {
			if (v.getParent() != null) l.add(v);
		}
		return l.toArray(new View[0]);
	}

	public void refresh() {
		full.applySize();
		numbers.applySize();
		dpad.applySize();
		apply(land);
	}

	public void apply(boolean landscape) {
		land = landscape;
		syncChassis();
		final boolean split = chassisOn() && landscape && chassis.keypadOnly;
		Chassis cz = chassisOn() ? (landscape && !split ? chassis.rot() : chassis) : null;
		if (screen instanceof SkinFrame) {
			((SkinFrame) screen).setChassis(cz != null && !cz.keypadOnly ? cz : null);
			((SkinFrame) screen).setMatch(cz != null && cz.keypadOnly && !cz.land && !split);
		}
		full.setMode(gamepad ? PhoneKeypadView.MODE_GAMEPAD : PhoneKeypadView.MODE_FULL);
		numbers.setMode(gamepad ? PhoneKeypadView.MODE_FACE : PhoneKeypadView.MODE_NUMBERS);
		dpad.setMode(gamepad ? PhoneKeypadView.MODE_STICK : PhoneKeypadView.MODE_DPAD);
		body.removeAllViews();
		landWrap.removeAllViews();
		body.setBackgroundColor(panelColor());
		bodyDrawn = false;
		img.setNavOnly(hidden);
		MultiTap.imeAllowed = hidden;
		if (cz != null) {
			// only one orientation's picture stays in memory
			(cz.land ? chassis : chassis.rot()).release();
		}
		if (cz != null && cz.land) {
			img.setChassis(cz);
			body.setOrientation(LinearLayout.HORIZONTAL);
			body.addView(screen, new LinearLayout.LayoutParams(
					0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			body.addView(img, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
			return;
		}
		if (split) {
			// landscape: screen in the middle, number keys on one side, D-pad / soft keys / call-end on the other
			imgNum.setChassis(chassis);
			imgNum.setPart(ImageKeypadView.PART_NUMBERS);
			imgCtl.setChassis(chassis);
			imgCtl.setPart(ImageKeypadView.PART_CONTROLS);
			body.setOrientation(LinearLayout.HORIZONTAL);
			final LinearLayout bd = body;
			body.setBackground(new android.graphics.drawable.Drawable() {
				@Override
				public void draw(android.graphics.Canvas c) {
					int w = getBounds().width(), h = getBounds().height();
					c.drawColor(0xFF1A2330);
					float in = 6 * context.getResources().getDisplayMetrics().density;
					android.graphics.Path pp = new android.graphics.Path();
					float rr = Math.min(w, h) * 0.07f;
					pp.addRoundRect(in, in, w - in, h - in, rr, rr, android.graphics.Path.Direction.CW);
					c.save();
					c.clipPath(pp);
					BodyFill.paint(bd, c);
					c.restore();
					android.graphics.Paint st = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
					st.setStyle(android.graphics.Paint.Style.STROKE);
					st.setStrokeWidth(2 * context.getResources().getDisplayMetrics().density);
					st.setColor(0x66000000);
					c.drawPath(pp, st);
				}

				@Override
				public void setAlpha(int a) {
				}

				@Override
				public void setColorFilter(android.graphics.ColorFilter f) {
				}

				@Override
				public int getOpacity() {
					return android.graphics.PixelFormat.OPAQUE;
				}
			});
			DisplayMetrics dmS = context.getResources().getDisplayMetrics();
			int longS = Math.max(dmS.widthPixels, dmS.heightPixels);
			int shortS = Math.min(dmS.widthPixels, dmS.heightPixels);
			float fS = PhoneKeypadView.sizeFactor(context) / 0.9f;
			int wb = (int) Math.min(longS * 0.30f * Math.max(1f, fS), longS * 0.36f);
			boolean right = !"left".equals(side());
			LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(wb, ViewGroup.LayoutParams.MATCH_PARENT);
			LinearLayout.LayoutParams lpb2 = new LinearLayout.LayoutParams(wb, ViewGroup.LayoutParams.MATCH_PARENT);
			LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
			if (hidden) {
				// fullscreen: only the D-pad, soft keys and call/end keys stay
				if (!right) body.addView(imgCtl, lpb);
				body.addView(screen, lps);
				if (right) body.addView(imgCtl, lpb);
			} else {
				ImageKeypadView first = right ? imgNum : imgCtl;
				ImageKeypadView last = right ? imgCtl : imgNum;
				body.addView(first, lpb);
				body.addView(screen, lps);
				body.addView(last, lpb2);
			}
			return;
		}
		if (cz != null) {
			img.setChassis(cz);
			body.setOrientation(LinearLayout.VERTICAL);
			body.addView(screen, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			body.addView(img, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			return;
		}
		if (hasKeypad && !hidden && land && gamepad) {
			// landscape gamepad: the screen fills the display and the controls float over it
			body.setOrientation(LinearLayout.HORIZONTAL);
			landWrap.addView(screen, new android.widget.FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			landWrap.addView(landPad, new android.widget.FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			body.addView(landWrap, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			return;
		}
		if (hasKeypad && hidden) {
			// Folded slider: the screen grows (and takes touch) but the soft keys, call/end
			// keys and the navigation pad stay on the chassis.
			if (!land) {
				full.setMode(PhoneKeypadView.MODE_NAV);
				body.setOrientation(LinearLayout.VERTICAL);
				body.addView(screen, new LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
				body.addView(full, new LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			} else {
				body.setOrientation(LinearLayout.HORIZONTAL);
				DisplayMetrics dm0 = context.getResources().getDisplayMetrics();
				int ls = Math.max(dm0.widthPixels, dm0.heightPixels);
				int ss = Math.min(dm0.widthPixels, dm0.heightPixels);
				int wd0 = (int) Math.min(ls * 0.17f * PhoneKeypadView.sizeFactor(context) / 0.9f, ss * 0.68f);
				boolean right = !"left".equals(side());
				LinearLayout.LayoutParams lpd = new LinearLayout.LayoutParams(
						wd0, ViewGroup.LayoutParams.WRAP_CONTENT);
				lpd.gravity = Gravity.CENTER_VERTICAL;
				LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(
						0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
				if (!right) body.addView(dpad, lpd);
				body.addView(screen, lps);
				if (right) body.addView(dpad, lpd);
			}
			return;
		}
		if (!hasKeypad) {
			body.setOrientation(LinearLayout.VERTICAL);
			body.addView(screen, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			return;
		}
		if (!land) {
			body.setOrientation(LinearLayout.VERTICAL);
			body.addView(screen, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			body.addView(full, new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			return;
		}
		body.setOrientation(LinearLayout.HORIZONTAL);
		DisplayMetrics dm = context.getResources().getDisplayMetrics();
		int longSide = Math.max(dm.widthPixels, dm.heightPixels);
		int shortSide = Math.min(dm.widthPixels, dm.heightPixels);
		float f = PhoneKeypadView.sizeFactor(context) / 0.9f;
		int wn = (int) Math.min(longSide * 0.20f * f, shortSide * 0.68f);
		int wd = (int) Math.min(longSide * 0.17f * f, shortSide * 0.68f);
		String side = side();
		boolean dpadRight = !"left".equals(side);
		PhoneKeypadView first = dpadRight ? numbers : dpad;
		PhoneKeypadView last = dpadRight ? dpad : numbers;
		int wFirst = dpadRight ? wn : wd;
		int wLast = dpadRight ? wd : wn;
		LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
				wFirst, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp1.gravity = Gravity.CENTER_VERTICAL;
		LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
				wLast, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp2.gravity = Gravity.CENTER_VERTICAL;
		body.addView(first, lp1);
		body.addView(screen, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
		body.addView(last, lp2);
	}
}
