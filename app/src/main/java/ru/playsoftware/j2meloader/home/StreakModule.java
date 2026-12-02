package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Properties;

import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.GameStats;

/** The "Gaming streaks" card of the Game assistant: 7-day tracker, status, profile pills. */
final class StreakModule {
	private static final int[] MILESTONES = {7, 10, 30, 50, 100, 365};
	private static final long CLAIM_MS = 72L * 3600000L;
	private static int weekOffset;

	private StreakModule() {
	}

	private static boolean dark() {
		return (Brand.fg() & 0xFF) > 0x80;
	}

	private static GradientDrawable box(int color, float radius) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(radius);
		return g;
	}

	private static TextView tv(Context c, String t, float size, boolean bold, int color) {
		TextView v = new TextView(c);
		v.setText(t);
		v.setTextColor(color);
		v.setTypeface(bold ? Fonts.bold(c) : Fonts.regular(c));
		Fonts.applyFixed(v, size);
		return v;
	}

	private static int restores(Context c) {
		String v = GameStats.option(c, "restores");
		if (v.isEmpty()) return 1;
		try {
			return Integer.parseInt(v);
		} catch (Exception e) {
			return 0;
		}
	}

	private static String ymd(Calendar cal) {
		return GameStats.dayKey(cal.getTimeInMillis());
	}

	/** Longest run of played days in the whole history (and at least the current streak). */
	private static int longest(Properties p, int now) {
		java.util.TreeSet<String> days = new java.util.TreeSet<>();
		for (String k : p.stringPropertyNames()) {
			if (k.startsWith("day_") && GameStats.played(p, null, k.substring(4))) days.add(k.substring(4));
			else if (k.startsWith("open_")) days.add(k.substring(5));
			else if (k.startsWith("opt_rest_")) days.add(k.substring(9));
		}
		int best = now, run = 0;
		String prev = null;
		for (String d : days) {
			if (prev != null && nextDay(prev).equals(d)) run++;
			else run = 1;
			best = Math.max(best, run);
			prev = d;
		}
		return best;
	}

	private static String nextDay(String d) {
		try {
			Calendar cal = Calendar.getInstance();
			cal.setTime(new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).parse(d));
			cal.add(Calendar.DAY_OF_YEAR, 1);
			return ymd(cal);
		} catch (Exception e) {
			return "";
		}
	}

	/** Icon of the game played longest on that day (null when unknown). */
	private static Bitmap dayIcon(SharedPreferences sp, Properties p, String dk) {
		String best = null;
		long bm = 0;
		for (String k : p.stringPropertyNames()) {
			if (!k.startsWith("gday_") || !k.endsWith("_" + dk)) continue;
			long v;
			try {
				v = Long.parseLong(p.getProperty(k));
			} catch (Exception e) {
				continue;
			}
			if (v > bm) {
				bm = v;
				best = k.substring(5, k.length() - dk.length() - 1);
			}
		}
		return best == null ? null : GameApps.iconOf(sp, best);
	}

	private static String dayGames(SharedPreferences sp, Properties p, String dk) {
		StringBuilder sb = new StringBuilder();
		for (String k : p.stringPropertyNames()) {
			if (!k.startsWith("gday_") || !k.endsWith("_" + dk)) continue;
			String g = k.substring(5, k.length() - dk.length() - 1);
			long v;
			try {
				v = Long.parseLong(p.getProperty(k));
			} catch (Exception e) {
				continue;
			}
			if (v < 60000) continue;
			if (sb.length() > 0) sb.append(", ");
			sb.append(GameApps.titleOf(sp, g)).append(' ').append(GameStats.format(v));
		}
		return sb.length() == 0 ? "No games" : sb.toString();
	}

	static View build(final Context c, final SharedPreferences sp, final Properties st,
					  final MiniApps.Host host, final Runnable rebuild) {
		final boolean dk = dark();
		final int surface = dk ? 0xFF1E1F20 : 0xFFF3F4F6;
		final int head = dk ? 0xFFE3E3E3 : 0xFF1F1F1F;
		final int sub = dk ? 0xFFC4C7C5 : 0xFF444746;
		final int brand = Brand.cur().hi;
		final int errFg = dk ? 0xFFF28B82 : 0xFFB3261E, errBg = dk ? 0xFF3C1E1E : 0xFFF9DEDC;
		final int goldFg = dk ? 0xFFFCD34D : 0xFF92400E, goldBg = dk ? 0xFF3B2E08 : 0xFFFEF3C7;
		final int empty = dk ? 0xFF2D2E30 : 0xFFE3E5E8;

		final int days = GameStats.streak(st, null);
		final boolean today = GameStats.activeToday(st, null);
		final long todayMs = GameStats.day(st, GameStats.dayKey(System.currentTimeMillis()));
		final int lng = longest(st, days);

		// broken state: nothing yesterday or today, but a run ended within the last 7 days
		int lostRun = 0, missDays = 0;
		final List<String> missed = new ArrayList<>();
		if (days == 0) {
			Calendar cal = Calendar.getInstance();
			int gap = 0;
			List<String> gapDays = new ArrayList<>();
			for (int i = 0; i < 9; i++) {
				if (GameStats.played(st, null, ymd(cal))) {
					break;
				}
				if (i > 0) gapDays.add(ymd(cal));
				gap++;
				cal.add(Calendar.DAY_OF_YEAR, -1);
			}
			if (gap < 9 && !gapDays.isEmpty() && gapDays.size() <= 7) {
				int run = 0;
				for (int i = 0; i < 400; i++) {
					if (GameStats.played(st, null, ymd(cal))) run++;
					else break;
					cal.add(Calendar.DAY_OF_YEAR, -1);
				}
				if (run >= 2) {
					lostRun = run;
					missDays = gapDays.size();
					missed.addAll(gapDays);
				}
			}
		}
		final boolean broken = lostRun > 0;
		final int lostFinal = lostRun;

		// milestone: highest reached one still unclaimed and inside its 72 hour window
		int ms = 0;
		String claimed = "," + GameStats.option(c, "claimed") + ",";
		long now = System.currentTimeMillis();
		for (int m : MILESTONES) {
			if (days < m || claimed.contains("," + m + ",")) continue;
			String first = GameStats.option(c, "ms_" + m);
			long t0 = 0;
			try {
				t0 = first.isEmpty() ? 0 : Long.parseLong(first);
			} catch (Exception ignored) {
			}
			if (t0 == 0) {
				GameStats.setOption(c, "ms_" + m, String.valueOf(now));
				t0 = now;
			}
			if (now - t0 <= CLAIM_MS) ms = m;
			else GameStats.setOption(c, "claimed", GameStats.option(c, "claimed") + "," + m);
		}
		final int milestone = ms;
		int nx = 0;
		for (int m : MILESTONES) if (m > days) {
			nx = m;
			break;
		}
		final int next = nx;

		LinearLayout card = new LinearLayout(c);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(box(surface, Fonts.f(18)));
		int pd = Fonts.f(14);
		card.setPadding(pd, pd, pd, pd);

		// zone A: title and week switcher
		LinearLayout top = new LinearLayout(c);
		top.setGravity(Gravity.CENTER_VERTICAL);
		top.addView(tv(c, days > 0 || broken ? "Gaming streaks" : "Build your streak", 0.85f, true, head),
				new LinearLayout.LayoutParams(0, -2, 1f));
		Calendar ws = Calendar.getInstance();
		ws.add(Calendar.DAY_OF_YEAR, -(ws.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY) + weekOffset * 7);
		Calendar we = (Calendar) ws.clone();
		we.add(Calendar.DAY_OF_YEAR, 6);
		java.text.SimpleDateFormat fm = new java.text.SimpleDateFormat("MMM d", java.util.Locale.US);
		TextView prev = tv(c, "‹ ", 1.1f, true, sub);
		prev.setOnClickListener(v -> {
			weekOffset--;
			rebuild.run();
		});
		TextView nextW = tv(c, " ›", 1.1f, true, weekOffset < 0 ? sub : empty);
		nextW.setOnClickListener(v -> {
			if (weekOffset < 0) {
				weekOffset++;
				rebuild.run();
			}
		});
		top.addView(prev);
		top.addView(tv(c, fm.format(ws.getTime()) + " – " + fm.format(we.getTime()), 0.75f, false, sub));
		top.addView(nextW);
		card.addView(top);

		// zone B: 7 day slots
		LinearLayout row = new LinearLayout(c);
		LinearLayout lab = new LinearLayout(c);
		String[] dn = {"S", "M", "T", "W", "T", "F", "S"};
		String todayKey = GameStats.dayKey(now);
		boolean starPlaced = false;
		Calendar d = (Calendar) ws.clone();
		// the slot that gets the milestone star: latest played day of the week
		String starKey = null;
		if (milestone > 0) {
			Calendar q = (Calendar) ws.clone();
			for (int i = 0; i < 7; i++) {
				String k = ymd(q);
				if (GameStats.played(st, null, k) && k.compareTo(todayKey) <= 0) starKey = k;
				q.add(Calendar.DAY_OF_YEAR, 1);
			}
		}
		for (int i = 0; i < 7; i++) {
			final String k = ymd(d);
			boolean isToday = k.equals(todayKey);
			boolean future = k.compareTo(todayKey) > 0;
			boolean played = GameStats.played(st, null, k);
			boolean miss = missed.contains(k);
			FrameSlot slot = new FrameSlot(c);
			int sz = Fonts.f(38);
			int fg = 0xFFFFFFFF;
			int bgc = empty;
			String txt = "—";
			int tcol = sub;
			Bitmap ic = null;
			int stroke = 0;
			if (k.equals(starKey)) {
				bgc = goldBg;
				txt = "★";
				tcol = goldFg;
				stroke = goldFg;
			} else if (played) {
				bgc = brand;
				txt = "GAME";
				tcol = fg;
				ic = dayIcon(sp, st, k);
			} else if (isToday) {
				bgc = empty;
				txt = todayMs >= 60000 ? (todayMs / 60000) + "m" : "+";
				tcol = brand;
				stroke = brand;
			} else if (miss) {
				bgc = errBg;
				txt = "✕";
				tcol = errFg;
			} else if (future) {
				txt = "—";
			}
			slot.setBackground(box(bgc, Fonts.f(10)));
			if (stroke != 0) {
				GradientDrawable g = box(bgc, Fonts.f(10));
				g.setStroke(Math.max(2, Fonts.f(2)), stroke);
				slot.setBackground(g);
			}
			if (ic != null && !k.equals(starKey)) {
				ImageView iv = new ImageView(c);
				iv.setImageBitmap(ic);
				iv.setPadding(Fonts.f(4), Fonts.f(4), Fonts.f(4), Fonts.f(4));
				slot.addView(iv, new android.widget.FrameLayout.LayoutParams(-1, -1));
			} else {
				TextView t = tv(c, played && ic == null && !k.equals(starKey) ? "✓" : txt, 0.7f, true, tcol);
				t.setGravity(Gravity.CENTER);
				slot.addView(t, new android.widget.FrameLayout.LayoutParams(-1, -1));
			}
			slot.setOnClickListener(v -> host.toast(dayGames(sp, st, k)));
			LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, sz, 1f);
			sl.setMargins(Fonts.f(2), 0, Fonts.f(2), 0);
			row.addView(slot, sl);
			TextView dl = tv(c, dn[i], 0.7f, isToday || miss, miss ? errFg : isToday ? brand : sub);
			dl.setGravity(Gravity.CENTER);
			lab.addView(dl, new LinearLayout.LayoutParams(0, -2, 1f));
			d.add(Calendar.DAY_OF_YEAR, 1);
		}
		LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
		rl.topMargin = Fonts.f(10);
		card.addView(row, rl);
		LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
		ll.topMargin = Fonts.f(4);
		card.addView(lab, ll);

		// zone C: status and action
		LinearLayout foot = new LinearLayout(c);
		foot.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout txs = new LinearLayout(c);
		txs.setOrientation(LinearLayout.VERTICAL);
		String headline, help, btn;
		int hc = head, btnBg, btnFg;
		int rs = restores(c);
		Runnable act;
		if (milestone > 0) {
			headline = milestone + "-day milestone reached!";
			help = "Claim your reward within 72 hours: +1 Streak Restore.";
			hc = goldFg;
			btn = "Claim reward";
			btnBg = goldFg;
			btnFg = goldBg;
			act = () -> {
				GameStats.setOption(c, "claimed", GameStats.option(c, "claimed") + "," + milestone);
				GameStats.setOption(c, "restores", String.valueOf(restores(c) + 1));
				host.toast("+1 Streak Restore");
				rebuild.run();
			};
		} else if (broken) {
			if (rs > 0) {
				headline = "Streak broken";
				help = "Use a Streak Restore within 7 days to save your " + lostRun + "-day streak.";
				btn = "Restore streak";
				btnBg = brand;
				btnFg = 0xFFFFFFFF;
				act = () -> host.confirm("Restore streak", "Use 1 of " + rs + " restores to save your " + lostFinal + "-day streak?", () -> {
					for (String k : missed) GameStats.setOption(c, "rest_" + k, "1");
					GameStats.setOption(c, "restores", String.valueOf(rs - 1));
					rebuild.run();
				});
			} else {
				headline = "0-day streak";
				help = "No restores left. Open any game today to start a new streak.";
				btn = "See more";
				btnBg = 0;
				btnFg = head;
				act = null;
			}
			hc = rs > 0 ? errFg : head;
		} else if (days > 0) {
			headline = days + "-day streak";
			help = today ? "You opened a game today. Come back tomorrow to reach " + (days + 1) + " days."
					: "Open any game today to reach " + (days + 1) + " days.";
			btn = "See more";
			btnBg = 0;
			btnFg = head;
			act = null;
		} else {
			headline = "No streak yet";
			help = "Open any game today to start one.";
			btn = "See more";
			btnBg = 0;
			btnFg = head;
			act = null;
		}
		final Runnable fAct = act;
		final Runnable go;
		if (btnBg == 0 || act == null) {
			final String more = "Current streak: " + days + " days\nLongest streak: " + lng + " days\n"
					+ "Streak Restores: " + rs + "\nNext reward: " + (next > 0 ? next + "-day milestone" : "all reached")
					+ "\nA day counts as soon as you open a game. One missed day a week is forgiven.";
			go = () -> host.confirm("Streaks", more, () -> {
			});
		} else {
			go = fAct;
		}
		TextView h = tv(c, headline, 1.1f, true, hc);
		TextView hp = tv(c, help, 0.7f, false, sub);
		txs.addView(h);
		txs.addView(hp);
		foot.addView(txs, new LinearLayout.LayoutParams(0, -2, 1f));
		TextView b = tv(c, btn, 0.8f, true, btnFg);
		b.setGravity(Gravity.CENTER);
		b.setPadding(Fonts.f(14), Fonts.f(7), Fonts.f(14), Fonts.f(7));
		if (btnBg != 0) {
			b.setBackground(box(btnBg, Fonts.f(40)));
		} else {
			GradientDrawable g = box(0, Fonts.f(40));
			g.setStroke(Math.max(1, Fonts.f(1)), sub);
			b.setBackground(g);
		}
		b.setOnClickListener(v -> go.run());
		foot.addView(b);
		LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
		fl.topMargin = Fonts.f(10);
		card.addView(foot, fl);

		// zone D: profile pills
		LinearLayout out = new LinearLayout(c);
		out.setOrientation(LinearLayout.VERTICAL);
		out.addView(card, new LinearLayout.LayoutParams(-1, -2));
		LinearLayout pills = new LinearLayout(c);
		pills.addView(pill(c, "Longest streak", lng + (lng == 1 ? " day" : " days"), surface, head, sub),
				pillLp(true));
		pills.addView(pill(c, "Next reward", next > 0 ? (next - days) + " days to " + next : "All reached", surface, goldFg, sub),
				pillLp(false));
		LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
		pl.topMargin = Fonts.f(6);
		out.addView(pills, pl);
		return out;
	}

	private static LinearLayout.LayoutParams pillLp(boolean first) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
		if (first) l.rightMargin = Fonts.f(3);
		else l.leftMargin = Fonts.f(3);
		return l;
	}

	private static View pill(Context c, String label, String value, int bg, int vc, int lc) {
		LinearLayout p = new LinearLayout(c);
		p.setOrientation(LinearLayout.VERTICAL);
		p.setBackground(box(bg, Fonts.f(14)));
		int pd = Fonts.f(10);
		p.setPadding(pd, pd, pd, pd);
		p.addView(tv(c, label, 0.7f, false, lc));
		p.addView(tv(c, value, 0.95f, true, vc));
		return p;
	}

	/** Frame that reports clicks. */
	private static final class FrameSlot extends android.widget.FrameLayout {
		FrameSlot(Context c) {
			super(c);
		}
	}
}
