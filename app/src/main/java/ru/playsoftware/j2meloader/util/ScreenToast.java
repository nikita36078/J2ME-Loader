package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.ContextWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import ru.playsoftware.j2meloader.home.ScreenHost;

/** Notices drawn inside the virtual phone screen that fade out after one second. */
public final class ScreenToast {
	private static final int ID = View.generateViewId();

	private ScreenToast() {
	}

	public static void show(Context ctx, int res) {
		show(ctx, ctx.getString(res));
	}

	public static void show(Context ctx, CharSequence text) {
		Context c = ctx;
		while (c instanceof ContextWrapper && !(c instanceof ScreenHost)) c = ((ContextWrapper) c).getBaseContext();
		if (c instanceof ScreenHost && ((ScreenHost) c).toast(text)) return;
		Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show();
	}

	public static void showIn(ViewGroup frame, CharSequence text) {
		if (frame == null) return;
		TextView t = (TextView) frame.findViewById(ID);
		if (t == null) {
			t = new TextView(frame.getContext());
			t.setId(ID);
			t.setTextColor(0xFFFFFFFF);
			t.setBackgroundColor(0xCC000000);
			int p = (int) (frame.getResources().getDisplayMetrics().density * 12);
			t.setPadding(p, p / 2, p, p / 2);
			frame.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
		}
		final TextView tv = t;
		tv.animate().cancel();
		tv.setText(text);
		tv.setAlpha(1f);
		tv.setVisibility(View.VISIBLE);
		final long token = System.nanoTime();
		tv.setTag(token);
		tv.postDelayed(() -> {
			if (tv.getTag() instanceof Long && (Long) tv.getTag() == token) {
				tv.animate().alpha(0f).setDuration(300).withEndAction(() -> tv.setVisibility(View.GONE)).start();
			}
		}, 1000);
	}
}
