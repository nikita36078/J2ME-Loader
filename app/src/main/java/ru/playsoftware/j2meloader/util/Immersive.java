package ru.playsoftware.j2meloader.util;

import android.app.Activity;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** True edge-to-edge fullscreen: no status bar, no navigation bar, content under the notch. */
public final class Immersive {
	private Immersive() {}

	public static void cutout(Activity a) {
		Window w = a.getWindow();
		WindowCompat.setDecorFitsSystemWindows(w, false);
		if (Build.VERSION.SDK_INT >= 28) {
			w.getAttributes().layoutInDisplayCutoutMode =
					WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
		}
	}

	public static void apply(Activity a) {
		Window w = a.getWindow();
		cutout(a);
		WindowInsetsControllerCompat c = WindowCompat.getInsetsController(w, w.getDecorView());
		c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
		c.hide(WindowInsetsCompat.Type.systemBars());
		// Never leave room for system bars or the notch: the phone fills the whole display.
		androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(w.getDecorView(),
				(v, insets) -> WindowInsetsCompat.CONSUMED);
		androidx.core.view.ViewCompat.requestApplyInsets(w.getDecorView());
	}
}
