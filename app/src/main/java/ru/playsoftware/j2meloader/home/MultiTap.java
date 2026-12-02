package ru.playsoftware.j2meloader.home;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.Toast;

/** Authentic multi-tap text entry on the number keys (2 x 3 = 'c'), with a * key that cycles abc / Abc / ABC / 123. */
public final class MultiTap {
	private static final String[] MAP = {" 0", ".,!?1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"};
	private static final String[] MODES = {"abc", "Abc", "ABC", "123"};
	private static int mode = 1;
	private static int lastDigit = -1, idx;
	private static long lastTime;
	private static boolean capNext = true;

	/** True when the phone has no number keys on screen (C7-00 or fullscreen): the Android keyboard may pop up. */
	public static boolean imeAllowed;

	private MultiTap() {}

	private static void send(Activity a, char c) {
		QwertyKeys.dispatch(a, QwertyKeys.CHAR + c, PhoneKeypadView.ACTION_DOWN);
		QwertyKeys.dispatch(a, QwertyKeys.CHAR + c, PhoneKeypadView.ACTION_UP);
	}

	public static void hideIme(Activity a) {
		if (imeAllowed) return;
		try {
			InputMethodManager imm = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
			View f = a.getCurrentFocus();
			if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
		} catch (Throwable ignored) {
		}
	}

	private static EditText findEdit(View v) {
		if (v instanceof EditText && v.getVisibility() == View.VISIBLE) return (EditText) v;
		if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup) v;
			for (int i = 0; i < g.getChildCount(); i++) {
				EditText e = findEdit(g.getChildAt(i));
				if (e != null) return e;
			}
		}
		return null;
	}

	/** Makes sure a visible text field has focus so the keypad can type into it. Returns it, or null. */
	public static EditText ensureFocus(Activity a) {
		View f = a.getCurrentFocus();
		if (f instanceof EditText) return (EditText) f;
		EditText e = findEdit(a.findViewById(android.R.id.content));
		if (e != null) e.requestFocus();
		return e;
	}

	/** Handles a number key or * while a text field has focus. Returns true when consumed. */
	public static boolean handle(Activity a, int key, int action) {
		View f = ensureFocus(a);
		if (f == null) return false;
		boolean digit = key >= PhoneKeypadView.NUM0 && key <= PhoneKeypadView.NUM0 + 9;
		if (!digit && key != PhoneKeypadView.STAR) return false;
		if (action != PhoneKeypadView.ACTION_DOWN) return true;
		int cls = ((EditText) f).getInputType() & InputType.TYPE_MASK_CLASS;
		boolean numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE;
		if (key == PhoneKeypadView.STAR) {
			if (numeric) {
				send(a, '*');
			} else {
				mode = (mode + 1) % 4;
				capNext = mode == 1;
				lastDigit = -1;
				Toast.makeText(a, MODES[mode], Toast.LENGTH_SHORT).show();
			}
			hideIme(a);
			return true;
		}
		int n = key - PhoneKeypadView.NUM0;
		if (numeric || mode == 3) {
			send(a, (char) ('0' + n));
			hideIme(a);
			return true;
		}
		String set = MAP[n];
		long now = System.currentTimeMillis();
		if (n == lastDigit && now - lastTime < 1000) {
			idx = (idx + 1) % set.length();
			QwertyKeys.dispatch(a, QwertyKeys.CHAR + '\b', PhoneKeypadView.ACTION_DOWN);
			QwertyKeys.dispatch(a, QwertyKeys.CHAR + '\b', PhoneKeypadView.ACTION_UP);
		} else {
			if (lastDigit >= 0 && mode == 1) capNext = false;
			idx = 0;
		}
		char c = set.charAt(idx);
		boolean up = mode == 2 || (mode == 1 && capNext && Character.isLetter(c));
		send(a, up ? Character.toUpperCase(c) : c);
		lastDigit = n;
		lastTime = now;
		hideIme(a);
		return true;
	}

	/** Called when a typed letter is committed (another key, or the timeout) so the next one is lower case. */
	public static void commitIfIdle() {
		if (mode == 1 && lastDigit >= 0 && System.currentTimeMillis() - lastTime >= 1000) {
			capNext = false;
			lastDigit = -1;
		}
	}
}
