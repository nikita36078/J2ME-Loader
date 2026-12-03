package ru.playsoftware.j2meloader.util;

import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;

import java.lang.ref.WeakReference;

/** Keeps dialogs inside the virtual phone screen instead of covering the whole device display. */
public final class ScreenBounds {
	private static WeakReference<View> ref;

	private ScreenBounds() {
	}

	/** The view that is the virtual display; dialogs are fitted into its rectangle. */
	public static void set(View screen) {
		ref = new WeakReference<>(screen);
	}

	public static AlertDialog showContained(AlertDialog d) {
		d.show();
		contain(d);
		return d;
	}

	/** Like contain(), but the dialog fills the whole phone screen like a built-in installer page. */
	public static void fill(Dialog d) {
		contain(d);
		if (d == null || ref == null || d.getWindow() == null) return;
		final View screen = ref.get();
		final Window w = d.getWindow();
		if (screen == null || screen.getWidth() == 0) return;
		w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
				0xFF000000 | ru.playsoftware.j2meloader.home.Brand.bg()));
		w.getDecorView().post(() -> {
			int[] loc = new int[2];
			screen.getLocationOnScreen(loc);
			WindowManager.LayoutParams p = w.getAttributes();
			p.height = screen.getHeight();
			p.y = loc[1];
			w.setAttributes(p);
		});
	}

	public static void contain(Dialog d) {
		if (d == null || ref == null) return;
		final View screen = ref.get();
		final Window w = d.getWindow();
		if (screen == null || w == null || screen.getWidth() == 0) return;
		int[] loc = new int[2];
		screen.getLocationOnScreen(loc);
		final int sx = loc[0], sy = loc[1], sw = screen.getWidth(), sh = screen.getHeight();
		w.setSoftInputMode(ru.playsoftware.j2meloader.home.MultiTap.imeAllowed
				? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
				: WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
		WindowManager.LayoutParams lp = w.getAttributes();
		lp.dimAmount = 0f;
		lp.width = sw;
		lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
		lp.gravity = Gravity.TOP | Gravity.START;
		lp.x = sx;
		lp.y = sy;
		w.setAttributes(lp);
		w.getDecorView().post(() -> {
			WindowManager.LayoutParams p = w.getAttributes();
			int h = w.getDecorView().getHeight();
			if (h > sh) {
				p.height = sh;
				p.y = sy;
			} else if (h > 0) {
				p.y = sy + (sh - h) / 2;
			}
			w.setAttributes(p);
		});
	}
}
