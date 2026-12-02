package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.config.Profile;
import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.PhoneStates;

/** Change phones: a live grid, one portrait tile per phone showing what it is doing right now. */
final class PhonesApp extends MiniApps.App {
	private static final int COLS = 2;
	private final List<Profile> phones = new ArrayList<>();
	private final List<View> tiles = new ArrayList<>();
	private final List<ImageView> shots = new ArrayList<>();
	private final List<TextView> states = new ArrayList<>();
	private final LinearLayout col;
	private final Handler h = new Handler(Looper.getMainLooper());
	private final String active;
	private int focus;

	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			refresh();
			h.postDelayed(this, 1500);
		}
	};

	PhonesApp(Context c, MiniApps.Host host) {
		super(c, host);
		phones.addAll(PhoneProfiles.list());
		active = PhoneProfiles.active(c).getName();
		for (int i = 0; i < phones.size(); i++) {
			if (phones.get(i).getName().equals(active)) focus = i;
		}
		ScrollView sv = new ScrollView(c);
		col = new LinearLayout(c);
		col.setOrientation(LinearLayout.VERTICAL);
		int p = Fonts.u(6);
		col.setPadding(p, p, p, p);
		sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
		addView(sv, new FrameLayout.LayoutParams(-1, -1));
		build();
		h.post(tick);
	}

	private void build() {
		Context c = getContext();
		col.removeAllViews();
		tiles.clear();
		shots.clear();
		states.clear();
		LinearLayout row = null;
		for (int i = 0; i < phones.size(); i++) {
			if (i % COLS == 0) {
				row = new LinearLayout(c);
				col.addView(row, new LinearLayout.LayoutParams(-1, -2));
			}
			row.addView(tile(i), new LinearLayout.LayoutParams(0, -2, 1f));
		}
		// trailing actions
		LinearLayout acts = new LinearLayout(c);
		acts.addView(btn("New phone", () -> {
			if (getContext() instanceof MainActivity) ((MainActivity) getContext()).newPhone();
		}), weight(1f));
		acts.addView(btn("Phone settings", () -> {
			if (getContext() instanceof MainActivity) ((MainActivity) getContext()).phoneSettings();
		}), weight(1f));
		col.addView(acts, new LinearLayout.LayoutParams(-1, -2));
		refresh();
	}

	private View tile(int i) {
		Context c = getContext();
		Profile ph = phones.get(i);
		LinearLayout t = new LinearLayout(c);
		t.setOrientation(LinearLayout.VERTICAL);
		t.setGravity(Gravity.CENTER_HORIZONTAL);
		int m = Fonts.u(4);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
		lp.setMargins(m, m, m, m);
		t.setLayoutParams(lp);
		t.setPadding(m, m, m, m);
		ImageView iv = new ImageView(c);
		iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
		iv.setBackgroundColor(0xFF000000);
		// portrait: height = 4/3 of width, set when laid out
		iv.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
			int w = r - l;
			int hh = w * 4 / 3;
			if (w > 0 && v.getLayoutParams().height != hh) {
				v.getLayoutParams().height = hh;
				v.post(v::requestLayout);
			}
		});
		t.addView(iv, new LinearLayout.LayoutParams(-1, Fonts.u(120)));
		TextView name = tv(PhoneProfiles.label(ph), 0.95f, true);
		name.setGravity(Gravity.CENTER);
		name.setSingleLine(true);
		t.addView(name, new LinearLayout.LayoutParams(-1, -2));
		TextView st = tv("", 0.8f, false);
		st.setGravity(Gravity.CENTER);
		st.setSingleLine(true);
		t.addView(st, new LinearLayout.LayoutParams(-1, -2));
		t.addView(btn("Turn off", () -> turnOff(i)), new LinearLayout.LayoutParams(-1, -2));
		t.setOnClickListener(v -> {
			focus = i;
			onOk();
		});
		tiles.add(t);
		shots.add(iv);
		states.add(st);
		return t;
	}

	private void refresh() {
		Context c = getContext();
		for (int i = 0; i < phones.size(); i++) {
			String n = phones.get(i).getName();
			String game = PhoneStates.game(c, n);
			String music = sp.getString("phone_music_" + n, null);
			boolean cur = n.equals(active);
			if (cur) {
				String r = RadioApp.nowPlaying();
				music = r;
			} else if (music != null && RadioApp.nowPlaying() == null) {
				music = null;
			}
			String text;
			if (game != null) text = "▶ " + game;
			else if (music != null) text = "♫ " + music;
			else text = cur ? "In use" : "Idle";
			states.get(i).setText(text);
			Bitmap b = game != null ? PhoneStates.load(PhoneStates.gameShot(c, n)) : null;
			if (b == null) b = PhoneStates.load(PhoneStates.homeShot(c, n));
			if (b != null) shots.get(i).setImageBitmap(b);
			else shots.get(i).setImageDrawable(null);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(Fonts.u(8));
			g.setColor(i == focus ? Brand.cur().title : (cur ? 0x33FFFFFF & Brand.fg() | 0x22000000 : Color.TRANSPARENT));
			g.setStroke(Fonts.u(cur ? 2 : 1), cur ? Brand.cur().title : 0x44888888);
			tiles.get(i).setBackground(g);
		}
	}

	private void turnOff(int i) {
		if (i < 0 || i >= phones.size()) return;
		if (getContext() instanceof MainActivity) {
			((MainActivity) getContext()).turnOffPhone(phones.get(i).getName());
		}
	}

	@Override
	public String optionsLabel() {
		return "Turn off";
	}

	@Override
	public void onOptions() {
		turnOff(focus);
	}

	@Override
	public void onMove(int dRow, int dCol) {
		int n = phones.size();
		if (n == 0) return;
		int f = focus + dCol + dRow * COLS;
		if (f < 0 || f >= n) return;
		focus = f;
		refresh();
	}

	@Override
	public void onOk() {
		if (focus < 0 || focus >= phones.size()) return;
		if (getContext() instanceof MainActivity) {
			((MainActivity) getContext()).switchPhone(phones.get(focus).getName());
		}
	}

	@Override
	public void onClose() {
		h.removeCallbacksAndMessages(null);
	}
}
