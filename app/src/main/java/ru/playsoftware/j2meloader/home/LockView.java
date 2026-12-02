package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;

/** Cover over the phone screen while the keypad is locked. */
public final class LockView extends FrameLayout {
	public interface Keys {
		void key(int code);

		void tapped();
	}

	private final TextView clock, hint, menu, star;
	private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			refresh();
			h.postDelayed(this, 1000);
		}
	};

	public LockView(Context c, final Keys k) {
		super(c);
		setBackgroundColor(0xF2000000);
		setClickable(true);
		LinearLayout col = new LinearLayout(c);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setGravity(Gravity.CENTER);
		clock = new TextView(c);
		clock.setTextColor(0xFFFFFFFF);
		clock.setGravity(Gravity.CENTER);
		ru.playsoftware.j2meloader.util.Fonts.apply(clock, 3f);
		hint = new TextView(c);
		hint.setTextColor(0xFFBBBBBB);
		hint.setGravity(Gravity.CENTER);
		ru.playsoftware.j2meloader.util.Fonts.apply(hint, 1f);
		col.addView(clock, new LinearLayout.LayoutParams(-1, -2));
		col.addView(hint, new LinearLayout.LayoutParams(-1, -2));
		LinearLayout row = new LinearLayout(c);
		row.setGravity(Gravity.CENTER);
		menu = button(c, "Menu", () -> k.key(PhoneKeypadView.SOFT_LEFT));
		star = button(c, "*", () -> k.key(PhoneKeypadView.STAR));
		row.addView(menu);
		row.addView(star);
		LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
		rp.topMargin = 28;
		col.addView(row, rp);
		addView(col, new LayoutParams(-1, -1));
		setOnClickListener(v -> k.tapped());
		refresh();
	}

	private TextView button(Context c, String t, Runnable r) {
		TextView b = new TextView(c);
		b.setText(t);
		b.setGravity(Gravity.CENTER);
		b.setTextColor(0xFFFFFFFF);
		b.setPadding(36, 18, 36, 18);
		android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
		g.setColor(0x44FFFFFF);
		g.setCornerRadius(12f);
		b.setBackground(g);
		ru.playsoftware.j2meloader.util.Fonts.apply(b, 1f);
		b.setOnClickListener(v -> r.run());
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
		lp.setMargins(10, 0, 10, 0);
		b.setLayoutParams(lp);
		return b;
	}

	public void refresh() {
		Date d = PhoneClock.now(getContext());
		clock.setText(PhoneClock.time(getContext(), d));
		if (PhoneState.codeStage) {
			StringBuilder dots = new StringBuilder();
			for (int i = 0; i < PhoneState.entered.length(); i++) dots.append("• ");
			hint.setText("Enter lock code\n" + dots + "\n(OK to confirm, right key = delete)");
			menu.setVisibility(View.GONE);
			star.setVisibility(View.GONE);
		} else {
			hint.setText("Keypad locked\nPress Menu, then *");
			menu.setVisibility(View.VISIBLE);
			star.setVisibility(View.VISIBLE);
		}
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		h.post(tick);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		h.removeCallbacks(tick);
	}
}
