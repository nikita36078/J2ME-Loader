package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.GameStats;

/** Game assistant (playtime, favorites) and the game gallery (screenshots taken inside games). */
final class GameApps {
	private GameApps() {
	}

	static String titleOf(android.content.SharedPreferences sp, String key) {
		String t = sp.getString("gtitle_" + key, null);
		if (t != null) return t;
		int dot = key.lastIndexOf('.');
		return dot > 0 ? key.substring(0, dot) : key;
	}

	static Bitmap iconOf(android.content.SharedPreferences sp, String key) {
		String ip = sp.getString("gicon_" + key, null);
		if (ip == null) return null;
		try {
			return BitmapFactory.decodeFile(ip);
		} catch (Throwable e) {
			return null;
		}
	}

	/** The game's icon with its streak badge (none when there is no streak). */
	static Bitmap iconStreak(Context c, android.content.SharedPreferences sp, Properties st, String key) {
		Bitmap b = iconOf(sp, key);
		if (b == null) return null;
		int[] sk = GameStats.streakInfo(c, st, key);
		if (sk[0] < 1) return b;
		try {
			android.graphics.drawable.Drawable d = ru.playsoftware.j2meloader.applist.AppsListAdapter.badged(
					new android.graphics.drawable.BitmapDrawable(c.getResources(), b), "\uD83D\uDD25" + sk[0], sk[1] == 1);
			if (d instanceof android.graphics.drawable.BitmapDrawable) return ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
		} catch (Throwable ignored) {
		}
		return b;
	}

	static GradientDrawable card(int color) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(Ui.radius());
		return g;
	}

	static File shotsDir(Context c) {
		return new File(c.getApplicationContext().getFilesDir(), "game_shots");
	}

	static int shotCount(Context c) {
		int n = 0;
		File[] gs = shotsDir(c).listFiles();
		if (gs != null) for (File g : gs) {
			File[] fs = g.listFiles();
			if (fs != null) n += fs.length;
		}
		return n;
	}

	static final class Assistant extends MiniApps.App {
		private final ScrollView sv;
		private final LinearLayout col;
		private final android.view.GestureDetector gd;
		private String detail;
		private String listMode;

		Assistant(Context c, MiniApps.Host h) {
			super(c, h);
			sv = new ScrollView(c);
			col = new LinearLayout(c);
			col.setOrientation(LinearLayout.VERTICAL);
			int p = Fonts.f(8);
			col.setPadding(p, p, p, p);
			sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
			addView(sv, new FrameLayout.LayoutParams(-1, -1));
			gd = new android.view.GestureDetector(c, new android.view.GestureDetector.SimpleOnGestureListener() {
				@Override
				public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
					if (vx > 700 && Math.abs(vx) > Math.abs(vy) * 1.4f) {
						host.openApp(MenuGridView.GAMES);
						return true;
					}
					return false;
				}
			});
			build();
		}


		@Override
		protected void onSizeChanged(int w, int h, int ow, int oh) {
			super.onSizeChanged(w, h, ow, oh);
			// tablets and landscape: keep the column readable and centred
			try {
				int max = Fonts.f(560);
				FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) col.getLayoutParams();
				int want = w > max ? max : -1;
				if (lp.width != want) {
					lp.width = want;
					lp.gravity = Gravity.CENTER_HORIZONTAL;
					col.setLayoutParams(lp);
				}
			} catch (Throwable ignored) {
			}
		}

		@Override
		public boolean dispatchTouchEvent(android.view.MotionEvent e) {
			gd.onTouchEvent(e);
			return super.dispatchTouchEvent(e);
		}

		@Override
		public void onMove(int dRow, int dCol) {
			if (dCol < 0) host.openApp(MenuGridView.GAMES);
			else sv.smoothScrollBy(0, dRow * Fonts.f(60));
		}

		@Override
		public boolean onBack() {
			if (detail != null) {
				detail = null;
				build();
				return true;
			}
			if (listMode != null) {
				listMode = null;
				build();
				return true;
			}
			return false;
		}

		private void build() {
			col.removeAllViews();
			if (detail != null) buildDetail();
			else if (listMode != null) buildList();
			else buildMain();
			sv.scrollTo(0, 0);
		}

		private LinearLayout.LayoutParams mlp() {
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
			l.topMargin = Fonts.f(10);
			l.bottomMargin = Fonts.f(4);
			return l;
		}

		private TextView head(String t) {
			TextView h = tv(t, Ui.TEXT_BODY, true);
			h.setPadding(0, Ui.l(), 0, Ui.s());
			return h;
		}

		private TextView chip(String t, boolean on) {
			TextView x = tv(t, 0.75f, on);
			x.setTextColor(on ? Brand.fg() : Brand.fg2());
			x.setBackground(card((Brand.fg() & 0xFFFFFF) | (on ? 0x33000000 : 0x14000000)));
			x.setPadding(Ui.m(), Ui.s(), Ui.m(), Ui.s());
			return x;
		}

		private LinearLayout.LayoutParams chipLp() {
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
			l.rightMargin = Ui.s();
			l.bottomMargin = Ui.s();
			return l;
		}

		private LinearLayout wrapRow() {
			LinearLayout r = new LinearLayout(getContext());
			r.setOrientation(LinearLayout.HORIZONTAL);
			return r;
		}

		private TextView back(Runnable r) {
			TextView b = tv("\u2039 Back", 0.9f, true);
			b.setTextColor(Brand.fg2());
			b.setOnClickListener(v -> r.run());
			return b;
		}

		private List<String> tagsOf(String key) {
			List<String> r = new ArrayList<>();
			for (String t : sp.getString("gtags_" + key, "").split(",")) if (!t.trim().isEmpty()) r.add(t.trim());
			return r;
		}

		private void setTags(String key, List<String> t) {
			sp.edit().putString("gtags_" + key, android.text.TextUtils.join(",", t)).apply();
		}

		private String statusOf(String key) {
			return sp.getString("gstatus_" + key, "");
		}

		private static final String[] STATUSES = {"Playing", "Finished", "Backlog", "Dropped"};

		private long[] weeks(Properties st, String key, int n) {
			long[] w = new long[n];
			java.util.Calendar cal = java.util.Calendar.getInstance();
			for (int i = n - 1; i >= 0; i--) {
				for (int d = 0; d < 7; d++) {
					String dk = GameStats.dayKey(cal.getTimeInMillis());
					w[i] += key == null ? GameStats.day(st, dk) : GameStats.gameDay(st, key, dk);
					cal.add(java.util.Calendar.DAY_OF_YEAR, -1);
				}
			}
			return w;
		}

		private String[] weekLabels(int n) {
			String[] l = new String[n];
			java.util.Calendar cal = java.util.Calendar.getInstance();
			cal.add(java.util.Calendar.DAY_OF_YEAR, -7 * (n - 1));
			for (int i = 0; i < n; i++) {
				l[i] = new java.text.SimpleDateFormat("d/M", java.util.Locale.getDefault()).format(cal.getTime());
				cal.add(java.util.Calendar.DAY_OF_YEAR, 7);
			}
			return l;
		}

		/** Games matching a tag, a status or a search text. */
		private void buildList() {
			col.addView(back(() -> onBack()));
			final String mode = listMode;
			if ("book".equals(mode)) {
				buildBook();
				return;
			}
			String title = mode.startsWith("tag:") ? "#" + mode.substring(4)
					: mode.startsWith("status:") ? mode.substring(7) : "Search: " + mode.substring(2);
			col.addView(head(title));
			int n = 0;
			for (final String[] g : host.games()) {
				boolean ok;
				if (mode.startsWith("tag:")) ok = tagsOf(g[0]).contains(mode.substring(4));
				else if (mode.startsWith("status:")) ok = statusOf(g[0]).equals(mode.substring(7));
				else {
					String q = mode.substring(2).toLowerCase();
					ok = g[1].toLowerCase().contains(q) || sp.getString("gtags_" + g[0], "").toLowerCase().contains(q)
							|| statusOf(g[0]).toLowerCase().contains(q);
				}
				if (!ok) continue;
				n++;
				TextView x = tv("\u25B7 " + g[1] + (statusOf(g[0]).isEmpty() ? "" : "  \u00B7 " + statusOf(g[0])), 0.9f, false);
				x.setPadding(0, Fonts.f(5), 0, Fonts.f(5));
				x.setOnClickListener(v -> {
					detail = g[0];
					build();
				});
				col.addView(x);
			}
			if (n == 0) col.addView(tv("No games here yet.", 0.85f, false));
		}


		/** Every game in the library as a page of a book: opened games are stamped with their numbers, new ones wait to be collected. */
		private void buildBook() {
			final Properties st = GameStats.snapshot(getContext());
			final List<String[]> all = new ArrayList<>(host.games());
			final List<String[]> got = new ArrayList<>(), missing = new ArrayList<>();
			for (String[] g : all) (GameStats.plays(st, g[0]) > 0 ? got : missing).add(g);
			Collections.sort(got, (a, b) -> Long.compare(GameStats.time(st, b[0]), GameStats.time(st, a[0])));
			col.addView(head("\uD83D\uDCD6 Collection book  " + got.size() + " of " + all.size()));
			for (String m : Progress.update(getContext())) host.toast(m);
			TextView hint = tv(missing.isEmpty() && !all.isEmpty() ? "You have opened every game. Well done!"
					: "Open a game to add it to your book.", 0.75f, false);
			hint.setTextColor(Brand.fg2());
			col.addView(hint);
			for (final String[] g : got) col.addView(bookLine(st, g, true));
			for (final String[] g : missing) col.addView(bookLine(st, g, false));
			if (all.isEmpty()) col.addView(tv("No games yet.", 0.85f, false));
		}

		private View bookLine(Properties st, final String[] g, final boolean collected) {
			LinearLayout line = wrapRow();
			line.setGravity(Gravity.CENTER_VERTICAL);
			line.setPadding(0, Fonts.f(4), 0, Fonts.f(4));
			Bitmap ib = iconOf(sp, g[0]);
			if (ib != null) {
				ImageView iv = new ImageView(getContext());
				iv.setImageBitmap(ib);
				iv.setAlpha(collected ? 1f : 0.3f);
				LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Fonts.f(30), Fonts.f(30));
				il.rightMargin = Fonts.f(8);
				line.addView(iv, il);
			}
			int n = GameStats.plays(st, g[0]);
			int sk = GameStats.streak(st, g[0]);
			String info = !collected ? "Not opened yet" : n + (n == 1 ? " play" : " plays") + " \u00B7 "
					+ GameStats.format(GameStats.time(st, g[0])) + (sk > 0 ? " \u00B7 \uD83D\uDD25 " + sk : "");
			TextView x = tv(g[1] + "\n" + info, 0.85f, false);
			if (!collected) x.setTextColor(Brand.fg2());
			line.addView(x);
			line.setOnClickListener(v -> {
				if (collected) {
					detail = g[0];
					build();
				} else {
					host.launchGame(g[0]);
				}
			});
			return line;
		}

		/** Starts one of your favourite games, other than the one you played last. */
		private void quickPlay(Properties st) {
			final List<String[]> games = new ArrayList<>(host.games());
			if (games.isEmpty()) {
				host.toast("No games yet");
				return;
			}
			String last = null;
			long lt = 0;
			for (String[] g : games) {
				long t = sp.getLong("lp_" + g[0], 0);
				if (t > lt) {
					lt = t;
					last = g[0];
				}
			}
			final String lastKey = last;
			List<String[]> pool = new ArrayList<>(games);
			Collections.sort(pool, (a, b) -> Long.compare(GameStats.time(st, b[0]), GameStats.time(st, a[0])));
			pool = new ArrayList<>(pool.subList(0, Math.min(5, pool.size())));
			if (pool.size() > 1 && lastKey != null) {
				List<String[]> other = new ArrayList<>();
				for (String[] g : pool) if (!g[0].equals(lastKey)) other.add(g);
				if (!other.isEmpty()) pool = other;
			}
			String[] pick = pool.get(new java.util.Random().nextInt(pool.size()));
			host.toast("Quick play: " + pick[1]);
			host.launchGame(pick[0]);
		}

		/** Makes a picture of this week and opens the share sheet. */
		private void shareRecap(Properties st) {
			try {
				int w = 1080, h = 1350;
				Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
				android.graphics.Canvas cv = new android.graphics.Canvas(bm);
				android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
				pt.setShader(new android.graphics.LinearGradient(0, 0, w, h, 0xFF1B2A41, 0xFF3A6073,
						android.graphics.Shader.TileMode.CLAMP));
				cv.drawRect(0, 0, w, h, pt);
				pt.setShader(null);
				long total = GameStats.weekTotal(st);
				int daysOpened = 0;
				java.util.Map<String, Long> per = new java.util.HashMap<>();
				java.util.HashSet<String> opened = new java.util.HashSet<>();
				java.util.Calendar cal = java.util.Calendar.getInstance();
				for (int d = 0; d < 7; d++) {
					String dk = GameStats.dayKey(cal.getTimeInMillis());
					if (GameStats.played(st, null, dk)) daysOpened++;
					for (String[] g : host.games()) {
						if (GameStats.played(st, g[0], dk)) opened.add(g[0]);
						Long o = per.get(g[0]);
						per.put(g[0], (o == null ? 0 : o) + GameStats.gameDay(st, g[0], dk));
					}
					cal.add(java.util.Calendar.DAY_OF_YEAR, -1);
				}
				String top = null;
				long tt = -1;
				for (java.util.Map.Entry<String, Long> e : per.entrySet()) {
					if (e.getValue() > tt) {
						tt = e.getValue();
						top = e.getKey();
					}
				}
				pt.setColor(0xFFFFFFFF);
				pt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
				pt.setTextSize(72);
				cv.drawText("My week on ArigatoMe", 70, 150, pt);
				pt.setTextSize(150);
				cv.drawText(GameStats.format(total), 70, 400, pt);
				pt.setTypeface(android.graphics.Typeface.DEFAULT);
				pt.setColor(0xFFB8D4E8);
				pt.setTextSize(48);
				cv.drawText("of play this week", 70, 470, pt);
				pt.setColor(0xFFFFFFFF);
				pt.setTextSize(56);
				cv.drawText("\uD83D\uDD25 " + GameStats.streak(st, null) + " day streak", 70, 640, pt);
				cv.drawText(daysOpened + " of 7 days opened", 70, 740, pt);
				cv.drawText(opened.size() + (opened.size() == 1 ? " game played" : " games played"), 70, 840, pt);
				if (top != null && tt > 0) {
					pt.setColor(0xFFB8D4E8);
					pt.setTextSize(44);
					cv.drawText("Game of the week", 70, 990, pt);
					pt.setColor(0xFFFFFFFF);
					pt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
					pt.setTextSize(60);
					String t = titleOf(sp, top);
					while (pt.measureText(t) > w - 140 && t.length() > 4) t = t.substring(0, t.length() - 2);
					cv.drawText(t, 70, 1070, pt);
				}
				File out = new File(ru.playsoftware.j2meloader.util.PhoneStore.dir(
						ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED), "arigatome-weekly.png");
				try (java.io.FileOutputStream f = new java.io.FileOutputStream(out)) {
					bm.compress(Bitmap.CompressFormat.PNG, 100, f);
				}
				Context c = getContext();
				android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(c, c.getPackageName() + ".provider", out);
				android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
						.putExtra(android.content.Intent.EXTRA_STREAM, u)
						.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
				c.startActivity(android.content.Intent.createChooser(it, "Share your week"));
			} catch (Throwable e) {
				host.toast("Could not make the recap");
			}
		}

		private void shareCard(Properties st) {
			try {
				int w = 1080, h = 720;
				Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
				android.graphics.Canvas cv = new android.graphics.Canvas(bm);
				android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
				pt.setShader(new android.graphics.LinearGradient(0, 0, w, h, 0xFF1B2A41, 0xFF324A5F,
						android.graphics.Shader.TileMode.CLAMP));
				cv.drawRect(0, 0, w, h, pt);
				pt.setShader(null);
				pt.setColor(0xFFFFFFFF);
				pt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
				pt.setTextSize(54);
				cv.drawText("My ArigatoMe stats", 60, 100, pt);
				long total = 0;
				int plays = 0, best = 0;
				List<Map.Entry<String, Long>> top = new ArrayList<>();
				for (String k : st.stringPropertyNames()) {
					if (!k.startsWith("time_")) continue;
					String g = k.substring(5);
					total += GameStats.time(st, g);
					plays += GameStats.plays(st, g);
					best = Math.max(best, GameStats.streak(st, g));
					top.add(new java.util.AbstractMap.SimpleEntry<>(g, GameStats.time(st, g)));
				}
				Collections.sort(top, (a, b) -> Long.compare(b.getValue(), a.getValue()));
				pt.setTextSize(40);
				pt.setTypeface(android.graphics.Typeface.DEFAULT);
				cv.drawText("Total playtime  " + GameStats.format(total), 60, 190, pt);
				cv.drawText(plays + " launches   \uD83D\uDD25 best streak " + best, 60, 250, pt);
				pt.setTextSize(36);
				pt.setColor(0xFFB8D4E8);
				cv.drawText("Most played", 60, 330, pt);
				pt.setColor(0xFFFFFFFF);
				for (int i = 0; i < Math.min(5, top.size()); i++) {
					cv.drawText((i + 1) + ". " + titleOf(sp, top.get(i).getKey()) + "  -  "
							+ GameStats.format(top.get(i).getValue()), 60, 390 + i * 56, pt);
				}
				File out = new File(ru.playsoftware.j2meloader.util.PhoneStore.dir(
						ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED), "arigatome-stats.png");
				try (java.io.FileOutputStream f = new java.io.FileOutputStream(out)) {
					bm.compress(Bitmap.CompressFormat.PNG, 100, f);
				}
				host.toast("Saved to Received/" + out.getName());
			} catch (Throwable e) {
				host.toast("Could not make the card");
			}
		}

		/** One game: playtime, sessions, last 14 days and screenshots. */
		private void buildDetail() {
			final Context c = getContext();
			final String key = detail;
			Properties st = GameStats.snapshot(c);
			col.addView(back(() -> onBack()));
			LinearLayout hd = wrapRow();
			hd.setGravity(Gravity.CENTER_VERTICAL);
			Bitmap ib = iconStreak(c, sp, st, key);
			if (ib != null) {
				ImageView iv = new ImageView(c);
				iv.setImageBitmap(ib);
				LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Fonts.f(44), Fonts.f(44));
				il.rightMargin = Fonts.f(10);
				hd.addView(iv, il);
			}
			hd.addView(tv(titleOf(sp, key), 1.1f, true), new LinearLayout.LayoutParams(0, -2, 1f));
			col.addView(hd, new LinearLayout.LayoutParams(-1, -2));
			long t = GameStats.time(st, key);
			long ses = GameStats.sessions(st, key);
			long last = Math.max(sp.getLong("lp_" + key, 0), sp.getLong("lp_" + titleOf(sp, key).replace(' ', '_'), 0));
			String[] lines = {
					"Playtime: " + GameStats.format(t),
					"Launches: " + GameStats.plays(st, key),
					"Longest session: " + GameStats.format(GameStats.longest(st, key)),
					"Average session: " + (ses > 0 ? GameStats.format(GameStats.sessionTotal(st, key) / ses) : "-"),
					"Streak: " + GameStats.streakInfo(c, st, key)[0] + " days" + (GameStats.streakInfo(c, st, key)[1] == 1 ? "" : " (open it today to keep it)") + " \u00B7 1 free skip day a week",
					"Last played: " + (last == 0 ? "never" : android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", last))};
			for (String l : lines) {
				TextView x = tv(l, 0.85f, false);
				x.setPadding(0, Fonts.f(3), 0, 0);
				col.addView(x);
			}
			col.addView(head("Status"));
			LinearLayout stRow = wrapRow();
			for (final String sName : STATUSES) {
				boolean on = sName.equals(statusOf(key));
				TextView ch = chip(sName, on);
				ch.setOnClickListener(v -> {
					sp.edit().putString("gstatus_" + key, on ? "" : sName).apply();
					build();
				});
				stRow.addView(ch, chipLp());
			}
			android.widget.HorizontalScrollView stHs = new android.widget.HorizontalScrollView(c);
			stHs.setHorizontalScrollBarEnabled(false);
			stHs.addView(stRow);
			col.addView(stHs, new LinearLayout.LayoutParams(-1, -2));
			col.addView(head("Tags"));
			LinearLayout tgRow = wrapRow();
			for (final String tg : tagsOf(key)) {
				TextView ch = chip("#" + tg + "  \u00D7", true);
				ch.setOnClickListener(v -> {
					List<String> tl = tagsOf(key);
					tl.remove(tg);
					setTags(key, tl);
					build();
				});
				tgRow.addView(ch, chipLp());
			}
			TextView addTag = chip("+ Tag", false);
			addTag.setOnClickListener(v -> MiniApps.input(c, "New tag", "", false, txt -> {
				String nt = txt.trim().replaceAll("[,#]", "");
				if (nt.isEmpty()) return;
				List<String> l = tagsOf(key);
				if (!l.contains(nt)) l.add(nt);
				setTags(key, l);
				build();
			}));
			tgRow.addView(addTag, chipLp());
			android.widget.HorizontalScrollView tgHs = new android.widget.HorizontalScrollView(c);
			tgHs.setHorizontalScrollBarEnabled(false);
			tgHs.addView(tgRow);
			col.addView(tgHs, new LinearLayout.LayoutParams(-1, -2));
			org.json.JSONObject meta = GameMeta.get(c, key);
			if (meta == null && !sp.getBoolean("mt_" + key, false)) {
				sp.edit().putBoolean("mt_" + key, true).apply();
				GameMeta.fetch(c, key, titleOf(sp, key), host, () -> build());
			}
			if (meta != null && !meta.optBoolean("none")) {
				col.addView(head("About"));
				LinearLayout mr = wrapRow();
				File cv = GameMeta.cover(c, key);
				if (cv.isFile()) {
					Bitmap cb = BitmapFactory.decodeFile(cv.getAbsolutePath());
					if (cb != null) {
						ImageView civ = new ImageView(c);
						civ.setImageBitmap(cb);
						civ.setAdjustViewBounds(true);
						LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Fonts.f(70), -2);
						cl.rightMargin = Ui.m();
						mr.addView(civ, cl);
					}
				}
				String info = (meta.optString("year").isEmpty() ? "" : meta.optString("year") + "  ")
						+ meta.optString("genres") + "\n" + meta.optString("description");
				mr.addView(tv(info.trim(), 0.75f, false), new LinearLayout.LayoutParams(0, -2, 1f));
				col.addView(mr, new LinearLayout.LayoutParams(-1, -2));
				List<File> shots = GameMeta.shots(c, key);
				if (!shots.isEmpty()) {
					LinearLayout strip = new LinearLayout(c);
					strip.setPadding(0, Ui.m(), 0, 0);
					for (File sf : shots) {
						Bitmap sb = BitmapFactory.decodeFile(sf.getAbsolutePath());
						if (sb == null) continue;
						ImageView siv = new ImageView(c);
						siv.setImageBitmap(sb);
						siv.setAdjustViewBounds(true);
						LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, Fonts.f(110));
						sl.rightMargin = Ui.m();
						strip.addView(siv, sl);
					}
					android.widget.HorizontalScrollView sh = new android.widget.HorizontalScrollView(c);
					sh.setHorizontalScrollBarEnabled(false);
					sh.addView(strip);
					col.addView(sh, new LinearLayout.LayoutParams(-1, -2));
				}
			}
			LinearLayout fetchRow = wrapRow();
			fetchRow.addView(btn(meta == null ? "Get game info" : "Refresh info", () -> GameMeta.fetch(c, key,
					titleOf(sp, key), host, () -> build())), weight(1f));
			col.addView(fetchRow, new LinearLayout.LayoutParams(-1, -2));
			col.addView(head("Last 14 days"));
			long[] days = new long[14];
			String[] dl = new String[14];
			java.util.Calendar cal = java.util.Calendar.getInstance();
			cal.add(java.util.Calendar.DAY_OF_YEAR, -13);
			for (int i = 0; i < 14; i++) {
				days[i] = GameStats.gameDay(st, key, GameStats.dayKey(cal.getTimeInMillis()));
				dl[i] = String.valueOf(cal.get(java.util.Calendar.DAY_OF_MONTH));
				cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
			}
			col.addView(new Week(c, days, dl), new LinearLayout.LayoutParams(-1, Fonts.f(110)));
			col.addView(head("Last 12 weeks"));
			col.addView(new Week(c, weeks(st, key, 12), weekLabels(12)), new LinearLayout.LayoutParams(-1, Fonts.f(110)));
			File dir = new File(shotsDir(c), titleOf(sp, key).replaceAll("[^A-Za-z0-9 ._-]", "_"));
			File[] fs = dir.listFiles();
			if (fs != null && fs.length > 0) {
				col.addView(head("Screenshots"));
				LinearLayout row = wrapRow();
				int n = 0;
				for (File f : fs) {
					if (n++ >= 3) break;
					BitmapFactory.Options o = new BitmapFactory.Options();
					o.inSampleSize = 4;
					Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
					if (b == null) continue;
					ImageView iv = new ImageView(c);
					iv.setImageBitmap(b);
					iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
					LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Fonts.f(80), 1f);
					lp.rightMargin = Fonts.f(4);
					row.addView(iv, lp);
				}
				col.addView(row, new LinearLayout.LayoutParams(-1, -2));
			}
			LinearLayout acts = wrapRow();
			acts.addView(btn("Play", () -> host.launchGame(key)), weight(1f));
			acts.addView(btn("Rename", () -> host.renameGame(key)), weight(1f));
			acts.addView(btn("Delete", () -> {
				host.deleteGame(key);
				detail = null;
				build();
			}), weight(1f));
			LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
			al.topMargin = Fonts.f(12);
			col.addView(acts, al);
		}

		private void buildMain() {
			Context c = getContext();
			Properties st = GameStats.snapshot(c);
			long total = 0;
			int plays = 0;
			List<Map.Entry<String, Long>> sorted = new ArrayList<>();
			for (String k : st.stringPropertyNames()) {
				if (k.startsWith("time_")) {
					String g = k.substring(5);
					long t = GameStats.time(st, g);
					total += t;
					plays += GameStats.plays(st, g);
					if (t > 0) sorted.add(new java.util.AbstractMap.SimpleEntry<>(g, t));
				}
			}
			Collections.sort(sorted, (a, b) -> Long.compare(b.getValue(), a.getValue()));

			TextView back = tv("\u2039 Games", 0.9f, true);
			back.setTextColor(Brand.fg2());
			back.setOnClickListener(v -> host.openApp(MenuGridView.GAMES));
			LinearLayout top = new LinearLayout(c);
			top.addView(back, new LinearLayout.LayoutParams(0, -2, 1f));
			TextView dots = tv("\u25CB \u25CF", 0.9f, false);
			dots.setTextColor(Brand.fg2());
			top.addView(dots);
			col.addView(top, new LinearLayout.LayoutParams(-1, -2));

			LinearLayout hero = new LinearLayout(c);
			hero.setOrientation(LinearLayout.VERTICAL);
			hero.setBackground(card((Brand.fg() & 0xFFFFFF) | 0x26000000));
			int p = Fonts.f(12);
			hero.setPadding(p, p, p, p);
			TextView lab = tv("Total playtime", 0.75f, false);
			lab.setTextColor(Brand.fg2());
			TextView big = tv(GameStats.format(total), 1.5f, true);
			big.setTextColor(Brand.fg());
			TextView sub = tv(plays + " launches \u00B7 " + shotCount(c) + " screenshots", 0.75f, false);
			sub.setTextColor(Brand.fg2());
			hero.addView(lab);
			hero.addView(big);
			hero.addView(sub);
			LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
			hl.topMargin = Fonts.f(6);
			col.addView(hero, hl);

			// daily goal and streak
			final int goalMin = sp.getInt("assist_goal", 0);
			final long goalMs = goalMin * 60000L;
			long today = GameStats.day(st, GameStats.dayKey(System.currentTimeMillis()));
			int streak = 0;
			java.util.Calendar sc = java.util.Calendar.getInstance();
			for (int d = 0; d < 400; d++) {
				long dv = GameStats.day(st, GameStats.dayKey(sc.getTimeInMillis()));
				if (dv >= Math.max(1, goalMs)) streak++;
				else if (d > 0) break;
				sc.add(java.util.Calendar.DAY_OF_YEAR, -1);
			}
			TextView goal = tv("Today " + GameStats.format(today) + (goalMin > 0 ? " / " + goalMin + " min goal" : " \u00B7 set a daily goal")
					+ (streak > 0 ? "   \uD83D\uDD25 " + streak + (streak == 1 ? " day" : " days") : ""), 0.8f, false);
			goal.setTextColor(Brand.fg2());
			goal.setPadding(0, Fonts.f(8), 0, 0);
			goal.setOnClickListener(v -> host.pick("Daily goal", new String[]{"Off", "30 min", "1 hour", "2 hours"}, i -> {
				sp.edit().putInt("assist_goal", new int[]{0, 30, 60, 120}[i]).apply();
				build();
			}));
			col.addView(goal);

			// weekly goal
			final int wgoal = parseIntSafe(GameStats.option(c, "wgoal"));
			TextView wg = tv("This week " + GameStats.format(GameStats.weekTotal(st))
					+ (wgoal > 0 ? " / " + wgoal / 60 + " h goal" : " \u00B7 set a weekly goal"), 0.8f, false);
			wg.setTextColor(Brand.fg2());
			wg.setPadding(0, Fonts.f(4), 0, 0);
			wg.setOnClickListener(v -> host.pick("Weekly goal", new String[]{"Off", "3 hours", "5 hours", "10 hours", "20 hours"}, i -> {
				GameStats.setOption(c, "wgoal", String.valueOf(new int[]{0, 180, 300, 600, 1200}[i]));
				GameStats.setOption(c, "wgoal_done", "");
				build();
			}));
			col.addView(wg);

			col.addView(StreakModule.build(c, sp, st, host, this::build), mlp());

			// level and daily challenge
			for (String m : Progress.update(c)) host.toast(m);
			long lvXp = Progress.xp(c);
			TextView lvl = tv("\u2665 Level " + Progress.level(lvXp) + " \u00B7 " + lvXp + " XP   "
					+ (Progress.challengeDone(c) ? "\u2713 " : "\u2605 ") + Progress.challengeText(c), 0.8f, false);
			lvl.setTextColor(Brand.fg2());
			lvl.setPadding(0, Fonts.f(6), 0, 0);
			lvl.setOnClickListener(v -> host.openApp(MenuGridView.ARCADE));
			col.addView(lvl);

			// collection book, quick play and the weekly recap
			LinearLayout fun = wrapRow();
			TextView bk = chip("\uD83D\uDCD6 Collection book", false);
			bk.setOnClickListener(v -> {
				listMode = "book";
				build();
			});
			fun.addView(bk, chipLp());
			TextView qp = chip("\u26A1 Quick play", false);
			qp.setOnClickListener(v -> quickPlay(st));
			fun.addView(qp, chipLp());
			TextView storeChip = chip("\u2B07 Download games", false);
			storeChip.setOnClickListener(v -> host.openApp(MenuGridView.DLSTORE));
			fun.addView(storeChip, chipLp());
			TextView arcadeChip = chip("\uD83C\uDFAE Arcade", false);
			arcadeChip.setOnClickListener(v -> host.openApp(MenuGridView.ARCADE));
			fun.addView(arcadeChip, chipLp());
			TextView rc = chip("\uD83D\uDCE4 Weekly recap", false);
			rc.setOnClickListener(v -> shareRecap(st));
			fun.addView(rc, chipLp());
			android.widget.HorizontalScrollView funHs = new android.widget.HorizontalScrollView(c);
			funHs.setHorizontalScrollBarEnabled(false);
			funHs.addView(fun);
			col.addView(funHs, new LinearLayout.LayoutParams(-1, -2));

			// search, status and tags
			LinearLayout srRow = wrapRow();
			TextView srch = chip("\uD83D\uDD0D Search", false);
			srch.setOnClickListener(v -> MiniApps.input(c, "Search games, tags, status", "", false, txt -> {
				if (txt.trim().isEmpty()) return;
				listMode = "q:" + txt.trim();
				build();
			}));
			srRow.addView(srch, chipLp());
			for (final String sName : STATUSES) {
				int cnt = 0;
				for (String[] g : host.games()) if (statusOf(g[0]).equals(sName)) cnt++;
				if (cnt == 0) continue;
				TextView ch = chip(sName + " " + cnt, false);
				ch.setOnClickListener(v -> {
					listMode = "status:" + sName;
					build();
				});
				srRow.addView(ch, chipLp());
			}
			java.util.TreeSet<String> allTags = new java.util.TreeSet<>();
			for (String[] g : host.games()) allTags.addAll(tagsOf(g[0]));
			for (final String tg : allTags) {
				TextView ch = chip("#" + tg, false);
				ch.setOnClickListener(v -> {
					listMode = "tag:" + tg;
					build();
				});
				srRow.addView(ch, chipLp());
			}
			android.widget.HorizontalScrollView srHs = new android.widget.HorizontalScrollView(c);
			srHs.setHorizontalScrollBarEnabled(false);
			srHs.addView(srRow);
			col.addView(srHs, new LinearLayout.LayoutParams(-1, -2));

			// per-game streaks (days in a row); the same game on several phones counts once, highest wins
			final List<String[]> streaks = new ArrayList<>();
			int streakTotal = 0;
			java.util.HashSet<String> seenTitles = new java.util.HashSet<>();
			for (String k : st.stringPropertyNames()) {
				if (!k.startsWith("time_")) continue;
				String g = k.substring(5);
				if (!seenTitles.add(titleOf(sp, g).toLowerCase())) continue;
				int[] sk = GameStats.streakInfo(c, st, g);
				if (sk[0] >= 1) {
					streaks.add(new String[]{g, String.valueOf(sk[0]), String.valueOf(sk[1])});
					streakTotal += sk[0];
				}
			}
			Collections.sort(streaks, (a, b) -> Integer.parseInt(b[1]) - Integer.parseInt(a[1]));
			if (!streaks.isEmpty()) {
				col.addView(head("\uD83D\uDD25 Streaks  +" + streakTotal));
				for (int i = 0; i < Math.min(8, streaks.size()); i++) {
					final String[] sg = streaks.get(i);
					LinearLayout line = wrapRow();
					line.setGravity(Gravity.CENTER_VERTICAL);
					Bitmap sib = iconStreak(c, sp, st, sg[0]);
					if (sib != null) {
						ImageView siv = new ImageView(c);
						siv.setImageBitmap(sib);
						LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Fonts.f(30), Fonts.f(30));
						sl.rightMargin = Fonts.f(8);
						line.addView(siv, sl);
					}
					TextView x = tv(sg[1] + " days  " + titleOf(sp, sg[0]) + ("1".equals(sg[2]) ? "" : "  \u00B7 open a game today to keep it"),
							0.85f, false);
					if (!"1".equals(sg[2])) x.setTextColor(Brand.fg2());
					line.addView(x);
					line.setPadding(0, Fonts.f(2), 0, Fonts.f(2));
					line.setOnClickListener(v -> {
						detail = sg[0];
						build();
					});
					col.addView(line);
				}
			}

			// recently played, one tap to start
			final List<String[]> recent = new ArrayList<>();
			for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
				if (e.getKey().startsWith("gtitle_") && e.getValue() instanceof String) {
					String k = e.getKey().substring(7);
					long lp = Math.max(sp.getLong("lp_" + k, 0), sp.getLong("lp_" + e.getValue().toString().replace(' ', '_'), 0));
					if (lp > 0) recent.add(new String[]{k, String.valueOf(lp)});
				}
			}
			Collections.sort(recent, (a, b) -> Long.compare(Long.parseLong(b[1]), Long.parseLong(a[1])));
			if (!recent.isEmpty()) {
				col.addView(head("Recently played"));
				LinearLayout rr = wrapRow();
				for (int i = 0; i < Math.min(6, recent.size()); i++) {
					final String k = recent.get(i)[0];
					LinearLayout cell = new LinearLayout(c);
					cell.setOrientation(LinearLayout.VERTICAL);
					cell.setGravity(Gravity.CENTER_HORIZONTAL);
					ImageView iv = new ImageView(c);
					Bitmap ib = iconStreak(c, sp, st, k);
					if (ib != null) iv.setImageBitmap(ib);
					cell.addView(iv, new LinearLayout.LayoutParams(Fonts.f(34), Fonts.f(34)));
					TextView nm = tv(titleOf(sp, k), 0.6f, false);
					nm.setSingleLine(true);
					nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
					nm.setGravity(Gravity.CENTER);
					cell.addView(nm, new LinearLayout.LayoutParams(Fonts.f(48), -2));
					cell.setOnClickListener(v -> host.launchGame(k));
					rr.addView(cell, new LinearLayout.LayoutParams(Fonts.f(52), -2));
				}
				android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
				hs.setHorizontalScrollBarEnabled(false);
				hs.addView(rr);
				col.addView(hs, new LinearLayout.LayoutParams(-1, -2));
			}

			String favKey = sorted.isEmpty() ? null : sorted.get(0).getKey();
			if (favKey == null) {
				for (String path : sp.getStringSet("pref_favorites", new java.util.HashSet<>())) {
					favKey = new File(path).getName();
					break;
				}
			}
			TextView fl = tv("Favorite game", 0.75f, false);
			fl.setTextColor(Brand.fg2());
			fl.setPadding(0, Fonts.f(10), 0, Fonts.f(2));
			col.addView(fl);
			LinearLayout favRow = new LinearLayout(c);
			favRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
			if (favKey != null) {
				Bitmap ib = iconStreak(c, sp, st, favKey);
				if (ib != null) {
					ImageView iv = new ImageView(c);
					iv.setImageBitmap(ib);
					LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Fonts.f(28), Fonts.f(28));
					il.rightMargin = Fonts.f(8);
					favRow.addView(iv, il);
				}
			}
			favRow.addView(tv(favKey == null ? "Play something first" : titleOf(sp, favKey), 1f, true));
			col.addView(favRow);

			TextView ch = tv("Playtime by game", 0.9f, true);
			ch.setPadding(0, Fonts.f(14), 0, Fonts.f(4));
			col.addView(ch);
			if (sorted.isEmpty()) {
				col.addView(tv("Your chart appears once you have played a game.", 0.85f, false));
			} else {
				final List<Map.Entry<String, Long>> top8 = new ArrayList<>(sorted.subList(0, Math.min(8, sorted.size())));
				Chart chart = new Chart(c, top8);
				chart.setOnClickListener(v -> {
					int i = (int) ((chart.lastY - Fonts.f(4)) / Fonts.f(34));
					if (i >= 0 && i < top8.size()) {
						detail = top8.get(i).getKey();
						build();
					}
				});
				col.addView(chart, new LinearLayout.LayoutParams(-1, Fonts.f(34) * top8.size() + Fonts.f(8)));
				TextView tapHint = tv("Tap a game for its page", 0.65f, false);
				tapHint.setTextColor(Brand.fg2());
				col.addView(tapHint);
			}

			final int range = sp.getInt("assist_range", 7);
			LinearLayout wkRow = wrapRow();
			wkRow.setGravity(Gravity.CENTER_VERTICAL);
			TextView wk = tv("Last " + range + " days", 0.9f, true);
			wk.setPadding(0, Fonts.f(14), 0, Fonts.f(4));
			wkRow.addView(wk, new LinearLayout.LayoutParams(0, -2, 1f));
			TextView rg = chip(range == 7 ? "Show 30 days" : "Show 7 days", false);
			rg.setOnClickListener(v -> {
				sp.edit().putInt("assist_range", range == 7 ? 30 : 7).apply();
				build();
			});
			wkRow.addView(rg);
			col.addView(wkRow, new LinearLayout.LayoutParams(-1, -2));
			long[] days = new long[range];
			String[] dl = new String[range];
			java.util.Calendar cal = java.util.Calendar.getInstance();
			cal.add(java.util.Calendar.DAY_OF_YEAR, -(range - 1));
			for (int i = 0; i < range; i++) {
				days[i] = GameStats.day(st, GameStats.dayKey(cal.getTimeInMillis()));
				dl[i] = range == 7 ? new java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(cal.getTime())
						: String.valueOf(cal.get(java.util.Calendar.DAY_OF_MONTH));
				cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
			}
			col.addView(new Week(c, days, dl), new LinearLayout.LayoutParams(-1, Fonts.f(120)));

			col.addView(head("Last 12 weeks"));
			col.addView(new Week(c, weeks(st, null, 12), weekLabels(12)), new LinearLayout.LayoutParams(-1, Fonts.f(110)));

			// sessions
			long sesN = 0, sesT = 0, sesMax = 0;
			for (String k : st.stringPropertyNames()) {
				if (k.startsWith("ses_")) sesN += GameStats.sessions(st, k.substring(4));
				if (k.startsWith("sest_")) sesT += GameStats.sessionTotal(st, k.substring(5));
				if (k.startsWith("max_")) sesMax = Math.max(sesMax, GameStats.longest(st, k.substring(4)));
			}
			if (sesN > 0) {
				col.addView(head("Sessions"));
				col.addView(tv("Longest " + GameStats.format(sesMax) + "  \u00B7  Average " + GameStats.format(sesT / sesN)
						+ "  \u00B7  " + sesN + " total", 0.8f, false));
			}

			// achievements
			final int gamesPlayed = sorted.size();
			final int shots = shotCount(c);
			final long fTotal = total;
			final int fPlays = plays;
			final int fStreak = streak;
			String[] an = {"First game", "10 hours", "100 launches", "7-day streak", "5 games played", "10 screenshots"};
			boolean[] ad = {fPlays >= 1, fTotal >= 10 * 3600000L, fPlays >= 100, fStreak >= 7, gamesPlayed >= 5, shots >= 10};
			col.addView(head("Achievements"));
			LinearLayout ar = wrapRow();
			android.widget.LinearLayout line = ar;
			int onCount = 0;
			for (int i = 0; i < an.length; i++) {
				if (ad[i]) onCount++;
				if (i == 3) {
					col.addView(line);
					line = wrapRow();
				}
				line.addView(chip((ad[i] ? "\u2605 " : "\u25CB ") + an[i], ad[i]), chipLp());
			}
			col.addView(line);

			// games never played
			List<String[]> all = host.games();
			List<String[]> unplayed = new ArrayList<>();
			for (String[] g : all) {
				if (GameStats.plays(st, g[0]) == 0) unplayed.add(g);
			}
			if (!unplayed.isEmpty()) {
				col.addView(head("Not played yet (" + unplayed.size() + ")"));
				for (int i = 0; i < Math.min(5, unplayed.size()); i++) {
					final String[] g = unplayed.get(i);
					TextView x = tv("\u25B7 " + g[1], 0.85f, false);
					x.setPadding(0, Fonts.f(3), 0, Fonts.f(3));
					x.setOnClickListener(v -> host.launchGame(g[0]));
					col.addView(x);
				}
			}

			LinearLayout acts = new LinearLayout(c);
			acts.addView(btn("Continue playing", () -> host.continueLastGame()), weight(1f));
			LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
			al.topMargin = Fonts.f(12);
			col.addView(acts, al);
			LinearLayout acts2 = new LinearLayout(c);
			acts2.addView(btn("Sort games", () -> host.pick("Sort games",
					new String[]{"Recently played", "Most played", "A-Z"}, i -> {
						sp.edit().putString("pref_list_order", new String[]{"recent", "most", "name"}[i]).commit();
						ru.playsoftware.j2meloader.applist.AppsListFragment.refreshHook();
						host.toast("Games sorted");
					})), weight(1f));
			acts2.addView(btn("Filter", () -> host.pick("Show games",
					new String[]{"All games", "Favorites", "Not played yet", "Working (\u2714)"}, i -> {
						sp.edit().putString("games_filter", new String[]{"all", "fav", "unplayed", "working"}[i]).commit();
						ru.playsoftware.j2meloader.applist.AppsListFragment.refreshHook();
						host.toast("Filter set");
					})), weight(1f));
			col.addView(acts2, new LinearLayout.LayoutParams(-1, -2));
			LinearLayout acts3 = new LinearLayout(c);
			acts3.addView(btn("Export stats", () -> exportStats(st)), weight(1f));
			acts3.addView(btn("Share card", () -> shareCard(st)), weight(1f));
			acts3.addView(btn("Get all game info", () -> GameMeta.fetchAll(c, host.games(), host)), weight(1f));
			col.addView(acts3, new LinearLayout.LayoutParams(-1, -2));
		}

		private int parseIntSafe(String v) {
			try {
				return Integer.parseInt(v);
			} catch (Exception e) {
				return 0;
			}
		}

		private void exportStats(Properties st) {
			try {
				StringBuilder sb = new StringBuilder("ArigatoMe game stats\n\n");
				List<String[]> rows = new ArrayList<>();
				for (String k : st.stringPropertyNames()) {
					if (!k.startsWith("time_")) continue;
					String g = k.substring(5);
					rows.add(new String[]{g, String.valueOf(GameStats.time(st, g))});
				}
				Collections.sort(rows, (a, b) -> Long.compare(Long.parseLong(b[1]), Long.parseLong(a[1])));
				for (String[] r : rows) {
					String g = r[0];
					sb.append(titleOf(sp, g)).append(": ").append(GameStats.format(Long.parseLong(r[1])))
							.append(", ").append(GameStats.plays(st, g)).append(" launches, longest session ")
							.append(GameStats.format(GameStats.longest(st, g))).append('\n');
				}
				File out = new File(ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED),
						"arigatome-stats.txt");
				try (java.io.FileOutputStream f = new java.io.FileOutputStream(out)) {
					f.write(sb.toString().getBytes("UTF-8"));
				}
				host.toast("Saved to Received/" + out.getName());
			} catch (Exception e) {
				host.toast("Export failed");
			}
		}

		/** Seven columns: playtime per day. */
		private final class Week extends View {
			private final long[] v;
			private final String[] lab;
			private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

			Week(Context c, long[] values, String[] labels) {
				super(c);
				v = values;
				lab = labels;
			}

			@Override
			protected void onDraw(android.graphics.Canvas cv) {
				float w = getWidth(), h = getHeight();
				long max = 1;
				for (long x : v) max = Math.max(max, x);
				final int n = v.length;
				float colW = w / n, base = h - Fonts.f(16);
				pt.setTextSize(Fonts.f(10));
				pt.setTextAlign(android.graphics.Paint.Align.CENTER);
				for (int i = 0; i < n; i++) {
					float bh = Math.max(v[i] > 0 ? Fonts.f(4) : 0, (base - Fonts.f(14)) * v[i] / max);
					pt.setColor((Brand.fg() & 0xFFFFFF) | 0x22000000);
					cv.drawRoundRect(i * colW + colW * 0.2f, Fonts.f(14), i * colW + colW * 0.8f, base, Fonts.f(5), Fonts.f(5), pt);
					pt.setColor((Brand.fg() & 0xFFFFFF) | 0xAA000000);
					cv.drawRoundRect(i * colW + colW * 0.2f, base - bh, i * colW + colW * 0.8f, base, Fonts.f(5), Fonts.f(5), pt);
					pt.setColor(Brand.fg2());
					if (n <= 14 || i % 5 == 0) cv.drawText(lab[i], i * colW + colW / 2f, h - Fonts.f(3), pt);
					if (v[i] > 0 && n <= 7) cv.drawText(GameStats.format(v[i]), i * colW + colW / 2f, Fonts.f(11), pt);
				}
			}
		}

		/** Horizontal bar chart of playtime per game. */
		private final class Chart extends View {
			private final List<Map.Entry<String, Long>> data;
			private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

			float lastY;

			Chart(Context c, List<Map.Entry<String, Long>> d) {
				super(c);
				data = new ArrayList<>(d);
			}

			@Override
			public boolean onTouchEvent(android.view.MotionEvent e) {
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) lastY = e.getY();
				return super.onTouchEvent(e);
			}

			@Override
			protected void onDraw(android.graphics.Canvas cv) {
				float w = getWidth();
				float rowH = Fonts.f(34);
				long max = Math.max(1, data.get(0).getValue());
				float labW = w * 0.38f, valW = w * 0.20f;
				float barX = labW + Fonts.f(4), barW = w - labW - valW - Fonts.f(8);
				pt.setTextSize(Fonts.f(10));
				float isz = Fonts.f(22);
				for (int i = 0; i < data.size(); i++) {
					float y = i * rowH + Fonts.f(4);
					Map.Entry<String, Long> e = data.get(i);
					pt.setColor(Brand.fg());
					pt.setTextAlign(android.graphics.Paint.Align.LEFT);
					String t = titleOf(sp, e.getKey());
					Bitmap ib = iconOf(sp, e.getKey());
					float tx = 0;
					if (ib != null) {
						cv.drawBitmap(ib, null, new android.graphics.RectF(0, y + (rowH - isz) / 2 - Fonts.f(2), isz, y + (rowH + isz) / 2 - Fonts.f(2)), null);
						tx = isz + Fonts.f(4);
					}
					while (t.length() > 3 && pt.measureText(t) > labW - tx - Fonts.f(4)) t = t.substring(0, t.length() - 2) + "\u2026";
					cv.drawText(t, tx, y + rowH * 0.55f, pt);
					pt.setColor(0x22808080);
					cv.drawRoundRect(barX, y + rowH * 0.18f, barX + barW, y + rowH * 0.72f, Fonts.f(5), Fonts.f(5), pt);
					pt.setColor((Brand.fg() & 0xFFFFFF) | 0xAA000000);
					float bw = Math.max(Fonts.f(6), barW * e.getValue() / max);
					cv.drawRoundRect(barX, y + rowH * 0.18f, barX + bw, y + rowH * 0.72f, Fonts.f(5), Fonts.f(5), pt);
					pt.setColor(Brand.fg2());
					pt.setTextAlign(android.graphics.Paint.Align.RIGHT);
					cv.drawText(GameStats.format(e.getValue()), w, y + rowH * 0.55f, pt);
				}
			}
		}
	}

	static final class Gallery extends MiniApps.App {
		private final ScrollView sv;
		private final LinearLayout col;
		private ImageView full;
		private LinearLayout fullBar;

		private String keyFor(File shot) {
			String folder = shot.getParentFile().getName();
			for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
				if (e.getKey().startsWith("gtitle_") && e.getValue() instanceof String
						&& ((String) e.getValue()).replaceAll("[^A-Za-z0-9 ._-]", "_").equals(folder)) {
					return e.getKey().substring(7);
				}
			}
			return null;
		}

		private void setIcon(File shot) {
			String key = keyFor(shot);
			if (key == null || ru.playsoftware.j2meloader.applist.AppItem.iconDir == null) {
				host.toast("Open the game list once first");
				return;
			}
			try {
				Bitmap b = BitmapFactory.decodeFile(shot.getAbsolutePath());
				int s = Math.min(b.getWidth(), b.getHeight());
				Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
				Bitmap ic = Bitmap.createScaledBitmap(sq, 96, 96, true);
				File d = ru.playsoftware.j2meloader.applist.AppItem.iconDir;
				//noinspection ResultOfMethodCallIgnored
				d.mkdirs();
				try (java.io.FileOutputStream o = new java.io.FileOutputStream(new File(d, key + ".png"))) {
					ic.compress(Bitmap.CompressFormat.PNG, 100, o);
				}
				host.toast("Icon set");
			} catch (Exception e) {
				host.toast("Failed");
			}
		}

		private void clearIcon(File shot) {
			String key = keyFor(shot);
			if (key != null && ru.playsoftware.j2meloader.applist.AppItem.iconDir != null) {
				//noinspection ResultOfMethodCallIgnored
				new File(ru.playsoftware.j2meloader.applist.AppItem.iconDir, key + ".png").delete();
				host.toast("Default icon");
			}
		}

		Gallery(Context c, MiniApps.Host h) {
			super(c, h);
			sv = new ScrollView(c);
			col = new LinearLayout(c);
			col.setOrientation(LinearLayout.VERTICAL);
			int p = Fonts.f(6);
			col.setPadding(p, p, p, p);
			sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
			addView(sv, new FrameLayout.LayoutParams(-1, -1));
			build();
		}

		private void build() {
			Context c = getContext();
			col.removeAllViews();
			File[] games = shotsDir(c).listFiles();
			if (games == null || games.length == 0) {
				TextView t = tv("No screenshots yet.\nTake one inside a game from the game menu.", 0.95f, false);
				t.setGravity(Gravity.CENTER);
				t.setPadding(0, Fonts.f(40), 0, 0);
				col.addView(t);
				return;
			}
			Arrays.sort(games);
			int cols = 3;
			int cell = (getResources().getDisplayMetrics().widthPixels - Fonts.f(24)) / cols;
			for (File g : games) {
				File[] fs = g.listFiles();
				if (fs == null || fs.length == 0) continue;
				Arrays.sort(fs, Collections.reverseOrder());
				TextView head = tv(g.getName() + "  ·  " + fs.length, 1f, true);
				head.setPadding(0, Fonts.f(8), 0, Fonts.f(4));
				col.addView(head);
				GridLayout grid = new GridLayout(c);
				grid.setColumnCount(cols);
				for (File f : fs) {
					ImageView iv = new ImageView(c);
					iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
					iv.setBackground(card(0xFF000000));
					BitmapFactory.Options o = new BitmapFactory.Options();
					o.inSampleSize = 4;
					Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
					if (b != null) iv.setImageBitmap(b);
					GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
					lp.width = cell - Fonts.f(4);
					lp.height = cell - Fonts.f(4);
					lp.setMargins(Fonts.f(2), Fonts.f(2), Fonts.f(2), Fonts.f(2));
					iv.setOnClickListener(v -> show(f));
					iv.setOnLongClickListener(v -> {
						host.confirm("Delete screenshot?", g.getName(), () -> {
							//noinspection ResultOfMethodCallIgnored
							f.delete();
							build();
						});
						return true;
					});
					grid.addView(iv, lp);
				}
				col.addView(grid);
			}
		}

		private void show(File f) {
			Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
			if (b == null) return;
			full = new ImageView(getContext());
			full.setBackgroundColor(0xFF000000);
			full.setScaleType(ImageView.ScaleType.FIT_CENTER);
			full.setImageBitmap(b);
			full.setOnClickListener(v -> onBack());
			addView(full, new FrameLayout.LayoutParams(-1, -1));
			fullBar = new LinearLayout(getContext());
			fullBar.addView(btn("Use as game icon", () -> setIcon(f)), weight(1f));
			fullBar.addView(btn("Default icon", () -> clearIcon(f)), weight(1f));
			addView(fullBar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
		}

		@Override
		public boolean onBack() {
			if (full != null) {
				removeView(full);
				removeView(fullBar);
				full = null;
				return true;
			}
			return false;
		}

		@Override
		public void onMove(int dRow, int dCol) {
			sv.smoothScrollBy(0, dRow * Fonts.f(60));
		}
	}
}
