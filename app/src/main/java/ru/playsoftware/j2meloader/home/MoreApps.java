package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** To-do list, timer, converter, world clock, log, equalizer and the internet browser. */
public final class MoreApps {
	private MoreApps() {
	}

	public static MiniApps.App create(int id, Context c, MiniApps.Host h) {
		switch (id) {
			case MenuGridView.TODO: return new Todo(c, h);
			case MenuGridView.TIMER: return new Timer(c, h);
			case MenuGridView.CONVERT: return new Converter(c, h);
			case MenuGridView.WORLD: return new WorldClock(c, h);
			case MenuGridView.LOG: return new LogApp(c, h);
			case MenuGridView.EQ: return new EqApp(c, h);
			case MenuGridView.INTERNET: return new BrowserApp(c, h);
			case MenuGridView.EMAIL: return new Email(c, h);
			case MenuGridView.RADIO: return new RadioApp(c, h);
			default: return NewApps.create(id, c, h);
		}
	}

	// ---------------------------------------------------------------- list base
	abstract static class ListApp extends MiniApps.App {
		protected final LinearLayout box;
		private final ScrollView sv;
		protected int sel;
		protected final List<TextView> rows = new ArrayList<>();

		ListApp(Context c, MiniApps.Host h) {
			super(c, h);
			sv = new ScrollView(c);
			box = column();
			sv.addView(box, new LayoutParams(-1, -2));
			addView(sv, new LayoutParams(-1, -1));
		}

		protected void setRows(List<String> lines) {
			box.removeAllViews();
			rows.clear();
			for (int i = 0; i < lines.size(); i++) {
				final int idx = i;
				TextView t = tv(lines.get(i), 1f, false);
				t.setMinHeight(Ui.touch());
				t.setGravity(android.view.Gravity.CENTER_VERTICAL);
				t.setPadding(Ui.l(), Ui.m(), Ui.l(), Ui.m());
				t.setOnClickListener(v -> {
					sel = idx;
					highlight();
					onOk();
				});
				rows.add(t);
				box.addView(t, new LinearLayout.LayoutParams(-1, -2));
			}
			if (sel >= rows.size()) sel = Math.max(0, rows.size() - 1);
			highlight();
		}

		protected void highlight() {
			for (int i = 0; i < rows.size(); i++) {
				TextView t = rows.get(i);
				boolean on = i == sel;
				t.setBackgroundColor(on ? Brand.cur().title : 0);
				t.setTextColor(on ? 0xFFFFFFFF : Brand.fg());
			}
			if (sel >= 0 && sel < rows.size()) {
				final TextView t = rows.get(sel);
				sv.post(() -> sv.smoothScrollTo(0, Math.max(0, t.getTop() - sv.getHeight() / 3)));
			}
		}

		@Override
		public void onMove(int dRow, int dCol) {
			int d = dRow != 0 ? dRow : dCol;
			if (rows.isEmpty() || d == 0) return;
			sel = Math.max(0, Math.min(rows.size() - 1, sel + d));
			highlight();
		}

		@Override
		public String optionsLabel() {
			return "Options";
		}
	}

	// ---------------------------------------------------------------- To-do
	static final class Todo extends ListApp {
		private JSONArray tasks;

		Todo(Context c, MiniApps.Host h) {
			super(c, h);
			try {
				tasks = new JSONArray(sp.getString("todo", "[]"));
			} catch (Exception e) {
				tasks = new JSONArray();
			}
			refresh();
		}

		private void save() {
			sp.edit().putString("todo", tasks.toString()).apply();
		}

		private void refresh() {
			List<String> l = new ArrayList<>();
			for (int i = 0; i < tasks.length(); i++) {
				JSONObject o = tasks.optJSONObject(i);
				String pr = o.optInt("p", 1) == 2 ? "!! " : o.optInt("p", 1) == 0 ? "↓ " : "";
				l.add((o.optBoolean("d") ? "☑ " : "☐ ") + pr + o.optString("t"));
			}
			if (l.isEmpty()) l.add("No tasks. Options > Add");
			setRows(l);
		}

		@Override
		public void onOk() {
			JSONObject o = tasks.optJSONObject(sel);
			if (o == null) return;
			try {
				o.put("d", !o.optBoolean("d"));
			} catch (Exception ignored) {
			}
			save();
			refresh();
		}

		@Override
		public void onOptions() {
			host.pick("To-do", new String[]{"Add task", "Edit", "Priority", "Delete", "Clear done"}, w -> {
				JSONObject o = tasks.optJSONObject(sel);
				if (w == 0) {
					MiniApps.input(getContext(), "New task", "", false, s -> {
						if (s.isEmpty()) return;
						try {
							tasks.put(new JSONObject().put("t", s).put("d", false).put("p", 1));
						} catch (Exception ignored) {
						}
						save();
						refresh();
					});
				} else if (w == 4) {
					JSONArray n = new JSONArray();
					for (int i = 0; i < tasks.length(); i++) if (!tasks.optJSONObject(i).optBoolean("d")) n.put(tasks.opt(i));
					tasks = n;
					save();
					refresh();
				} else if (o != null) {
					if (w == 1) {
						MiniApps.input(getContext(), "Edit task", o.optString("t"), false, s -> {
							try {
								o.put("t", s);
							} catch (Exception ignored) {
							}
							save();
							refresh();
						});
					} else if (w == 2) {
						try {
							o.put("p", (o.optInt("p", 1) + 1) % 3);
						} catch (Exception ignored) {
						}
						save();
						refresh();
					} else if (w == 3) {
						tasks.remove(sel);
						save();
						refresh();
					}
				}
			});
		}
	}

	// ---------------------------------------------------------------- Timer
	static final class Timer extends MiniApps.App {
		private final TextView big, state;
		private final Handler h = new Handler(Looper.getMainLooper());
		private long total, endAt, left;
		private boolean running, interval;

		private final Runnable tick = new Runnable() {
			@Override
			public void run() {
				if (running) {
					left = Math.max(0, endAt - System.currentTimeMillis());
					if (left == 0) {
						finished();
					}
				}
				show();
				h.postDelayed(this, 200);
			}
		};

		Timer(Context c, MiniApps.Host host) {
			super(c, host);
			total = sp.getLong("timer_total", 5 * 60000L);
			left = total;
			interval = sp.getBoolean("timer_interval", false);
			LinearLayout col = column();
			col.setGravity(android.view.Gravity.CENTER);
			big = tv("", 3.2f, true);
			big.setGravity(android.view.Gravity.CENTER);
			state = tv("", 1f, false);
			state.setGravity(android.view.Gravity.CENTER);
			col.addView(big, new LinearLayout.LayoutParams(-1, -2));
			col.addView(state, new LinearLayout.LayoutParams(-1, -2));
			LinearLayout row = row();
			row.addView(btn("Start / Pause", this::onOk), weight(1));
			row.addView(btn("Reset", this::reset), weight(1));
			col.addView(row, new LinearLayout.LayoutParams(-1, -2));
			addView(col, new LayoutParams(-1, -1));
			h.post(tick);
		}

		private void show() {
			long s = (left + 999) / 1000;
			big.setText(String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60));
			state.setText((running ? "Running" : "Stopped") + (interval ? " • interval" : ""));
		}

		private void reset() {
			running = false;
			left = total;
			show();
		}

		private void finished() {
			running = false;
			host.toast("Time is up!");
			try {
				android.os.Vibrator v = (android.os.Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
				if (v != null) v.vibrate(600);
				android.media.Ringtone r = android.media.RingtoneManager.getRingtone(getContext(),
						android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM));
				if (r != null) {
					r.play();
					h.postDelayed(r::stop, 4000);
				}
			} catch (Exception ignored) {
			}
			if (interval) {
				left = total;
				endAt = System.currentTimeMillis() + total;
				running = true;
			}
		}

		@Override
		public void onOk() {
			if (running) {
				running = false;
			} else {
				if (left <= 0) left = total;
				endAt = System.currentTimeMillis() + left;
				running = true;
			}
			show();
		}

		@Override
		public String optionsLabel() {
			return "Options";
		}

		@Override
		public void onOptions() {
			host.pick("Timer", new String[]{"Set time", interval ? "Interval: on" : "Interval: off", "Reset"}, w -> {
				if (w == 0) {
					MiniApps.input(getContext(), "Minutes (mm or mm:ss)", String.valueOf(total / 60000), false, s -> {
						try {
							String[] p = s.split(":");
							long ms = Long.parseLong(p[0].trim()) * 60000L + (p.length > 1 ? Long.parseLong(p[1].trim()) * 1000L : 0);
							if (ms > 0) {
								total = ms;
								sp.edit().putLong("timer_total", total).apply();
								reset();
							}
						} catch (Exception e) {
							host.toast("Bad time");
						}
					});
				} else if (w == 1) {
					interval = !interval;
					sp.edit().putBoolean("timer_interval", interval).apply();
					show();
				} else {
					reset();
				}
			});
		}

		@Override
		public void onNumber(int n) {
			if (!running) {
				total = n * 60000L;
				sp.edit().putLong("timer_total", total).apply();
				reset();
			}
		}

		@Override
		public void onClose() {
			h.removeCallbacks(tick);
		}
	}

	// ---------------------------------------------------------------- Converter
	static final class Converter extends MiniApps.App {
		private static final String[] CATS = {"Length", "Weight", "Temperature", "Area", "Volume", "Currency (approx.)"};
		private static final String[][] UNITS = {
				{"mm", "cm", "m", "km", "in", "ft", "yd", "mi"},
				{"g", "kg", "lb", "oz"},
				{"°C", "°F", "K"},
				{"m²", "ha", "km²", "ft²", "acre"},
				{"mL", "L", "gal", "fl oz", "cup"},
				{"USD", "EUR", "GBP", "PHP", "JPY", "INR", "CNY", "KRW", "AUD", "CAD"}};
		private static final double[][] F = {
				{0.001, 0.01, 1, 1000, 0.0254, 0.3048, 0.9144, 1609.344},
				{0.001, 1, 0.45359237, 0.028349523},
				{1, 1, 1},
				{1, 10000, 1e6, 0.09290304, 4046.8564},
				{0.001, 1, 3.785411784, 0.0295735, 0.2365882},
				{1, 1.087, 1.27, 0.0172, 0.0067, 0.012, 0.139, 0.00075, 0.66, 0.735}};
		private final TextView out;
		private int cat, from, to;
		private String value = "1";

		Converter(Context c, MiniApps.Host h) {
			super(c, h);
			LinearLayout col = column();
			out = tv("", 1.6f, true);
			col.addView(out);
			col.addView(tv("Type digits • * = decimal point • # = delete", 0.8f, false));
			addView(col, new LayoutParams(-1, -1));
			show();
		}

		private double toBase(double v) {
			if (cat == 2) return from == 0 ? v : from == 1 ? (v - 32) / 1.8 : v - 273.15;
			return v * F[cat][from];
		}

		private double fromBase(double v) {
			if (cat == 2) return to == 0 ? v : to == 1 ? v * 1.8 + 32 : v + 273.15;
			return v / F[cat][to];
		}

		private void show() {
			double v = 0;
			try {
				v = Double.parseDouble(value);
			} catch (Exception ignored) {
			}
			double r = fromBase(toBase(v));
			String[] u = UNITS[cat];
			out.setText(CATS[cat] + "\n" + value + " " + u[from] + "\n= " + trim(r) + " " + u[to]);
		}

		private static String trim(double d) {
			String s = String.format(Locale.US, "%.6f", d);
			if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
			return s;
		}

		@Override
		public void onNumber(int n) {
			value = value.equals("0") ? String.valueOf(n) : value + n;
			show();
		}

		@Override
		public void onTab(int dir) {
			if (dir < 0) {
				if (!value.contains(".")) value += value.isEmpty() ? "0." : ".";
			} else {
				value = value.length() > 1 ? value.substring(0, value.length() - 1) : "0";
			}
			show();
		}

		@Override
		public void onMove(int dRow, int dCol) {
			if (dCol != 0) {
				to = (to + dCol + UNITS[cat].length) % UNITS[cat].length;
			} else if (dRow != 0) {
				from = (from + dRow + UNITS[cat].length) % UNITS[cat].length;
			}
			show();
		}

		@Override
		public String optionsLabel() {
			return "Options";
		}

		@Override
		public void onOptions() {
			host.pick("Converter", new String[]{"Category", "From unit", "To unit", "Swap", "Clear"}, w -> {
				if (w == 0) {
					host.pick("Category", CATS, i -> {
						cat = i;
						from = 0;
						to = Math.min(1, UNITS[cat].length - 1);
						show();
					});
				} else if (w == 1) {
					host.pick("From", UNITS[cat], i -> {
						from = i;
						show();
					});
				} else if (w == 2) {
					host.pick("To", UNITS[cat], i -> {
						to = i;
						show();
					});
				} else if (w == 3) {
					int t = from;
					from = to;
					to = t;
					show();
				} else {
					value = "0";
					show();
				}
			});
		}
	}

	// ---------------------------------------------------------------- World clock
	static final class WorldClock extends ListApp {
		private static final String[] ZONES = {"Asia/Manila", "Asia/Tokyo", "Asia/Seoul", "Asia/Shanghai",
				"Asia/Singapore", "Asia/Bangkok", "Asia/Kolkata", "Asia/Dubai", "Europe/Moscow", "Europe/Istanbul",
				"Europe/London", "Europe/Paris", "Europe/Berlin", "Africa/Cairo", "Africa/Lagos", "Africa/Johannesburg",
				"America/New_York", "America/Chicago", "America/Denver", "America/Los_Angeles", "America/Mexico_City",
				"America/Sao_Paulo", "America/Argentina/Buenos_Aires", "Australia/Sydney", "Pacific/Auckland",
				"Pacific/Honolulu", "UTC"};
		private final List<String> mine = new ArrayList<>();
		private final Handler h = new Handler(Looper.getMainLooper());
		private final Runnable tick = new Runnable() {
			@Override
			public void run() {
				update();
				h.postDelayed(this, 1000);
			}
		};

		WorldClock(Context c, MiniApps.Host host) {
			super(c, host);
			String s = sp.getString("world_zones", "Asia/Manila,Europe/London,America/New_York,Asia/Tokyo");
			for (String z : s.split(",")) if (!z.isEmpty()) mine.add(z);
			update();
			h.postDelayed(tick, 1000);
		}

		private static String city(String id) {
			return id.substring(id.lastIndexOf('/') + 1).replace('_', ' ');
		}

		private void update() {
			List<String> l = new ArrayList<>();
			Date now = new Date();
			for (String z : mine) {
				SimpleDateFormat f = new SimpleDateFormat("HH:mm  EEE d MMM", Locale.getDefault());
				f.setTimeZone(TimeZone.getTimeZone(z));
				l.add(city(z) + "   " + f.format(now));
			}
			if (l.isEmpty()) l.add("Options > Add city");
			if (rows.size() == l.size()) {
				for (int i = 0; i < l.size(); i++) rows.get(i).setText(l.get(i));
			} else {
				setRows(l);
			}
		}

		private void save() {
			sp.edit().putString("world_zones", android.text.TextUtils.join(",", mine)).apply();
			rows.clear();
			update();
		}

		@Override
		public void onOptions() {
			host.pick("World clock", new String[]{"Add city", "Remove selected"}, w -> {
				if (w == 0) {
					String[] names = new String[ZONES.length];
					for (int i = 0; i < names.length; i++) names[i] = city(ZONES[i]);
					host.pick("Add city", names, i -> {
						if (!mine.contains(ZONES[i])) mine.add(ZONES[i]);
						save();
					});
				} else if (sel < mine.size()) {
					mine.remove(sel);
					save();
				}
			});
		}

		@Override
		public void onClose() {
			h.removeCallbacks(tick);
		}
	}

	// ---------------------------------------------------------------- Log
	static final class LogApp extends ListApp {
		LogApp(Context c, MiniApps.Host h) {
			super(c, h);
			List<long[]> idx = new ArrayList<>();
			List<String> names = new ArrayList<>();
			for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
				if (e.getKey().startsWith("lp_") && e.getValue() instanceof Long) {
					names.add(e.getKey().substring(3).replace('_', ' '));
					idx.add(new long[]{(Long) e.getValue(), names.size() - 1});
				}
			}
			idx.sort((a, b) -> Long.compare(b[0], a[0]));
			List<String> l = new ArrayList<>();
			long now = System.currentTimeMillis();
			for (long[] x : idx) {
				long min = Math.max(0, (now - x[0]) / 60000);
				String ago = min < 60 ? min + " min ago" : min < 1440 ? (min / 60) + " h ago" : (min / 1440) + " d ago";
				l.add(names.get((int) x[1]) + "\n" + ago);
				if (l.size() >= 40) break;
			}
			if (l.isEmpty()) l.add("Nothing played yet");
			setRows(l);
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}

	// ---------------------------------------------------------------- Equalizer
	public static final class EqApp extends ListApp {
		static final String[] NAMES = {"Normal", "Bass boost", "Rock", "Pop", "Jazz", "Classical", "Treble boost", "Vocal"};
		private static final float[][] CURVE = {
				{0, 0, 0, 0, 0}, {1, .6f, 0, 0, 0}, {.7f, .3f, -.2f, .4f, .7f}, {-.2f, .3f, .6f, .3f, -.2f},
				{.5f, .2f, -.3f, .2f, .5f}, {.5f, .3f, -.2f, .3f, .6f}, {0, 0, 0, .6f, 1}, {-.3f, 0, .7f, .5f, -.1f}};
		private static android.media.audiofx.Equalizer eq;

		EqApp(Context c, MiniApps.Host h) {
			super(c, h);
			sel = sp.getInt("eq_preset", 0);
			build();
		}

		private void build() {
			int cur = sp.getInt("eq_preset", 0);
			List<String> l = new ArrayList<>();
			for (int i = 0; i < NAMES.length; i++) l.add((i == cur ? "✓ " : "   ") + NAMES[i]);
			setRows(l);
		}

		@Override
		public void onOk() {
			sp.edit().putInt("eq_preset", sel).apply();
			build();
			host.toast(NAMES[sel] + " (applies to the music player)");
		}

		@Override
		public String optionsLabel() {
			return null;
		}

		/** Called by the music player when playback starts. */
		public static synchronized void attach(Context c, int session) {
			release();
			try {
				eq = new android.media.audiofx.Equalizer(0, session);
				int preset = androidx.preference.PreferenceManager.getDefaultSharedPreferences(c).getInt("eq_preset", 0);
				short bands = eq.getNumberOfBands();
				short[] r = eq.getBandLevelRange();
				float[] cv = CURVE[Math.max(0, Math.min(CURVE.length - 1, preset))];
				for (short b = 0; b < bands; b++) {
					float rel = cv[Math.min(4, b * 5 / Math.max(1, bands))];
					int lvl = (int) (r[0] + (rel + 1f) / 2f * (r[1] - r[0]));
					eq.setBandLevel(b, (short) Math.max(r[0], Math.min(r[1], lvl)));
				}
				eq.setEnabled(true);
			} catch (Throwable t) {
				eq = null;
			}
		}

		public static synchronized void release() {
			try {
				if (eq != null) eq.release();
			} catch (Throwable ignored) {
			}
			eq = null;
		}
	}

	// ---------------------------------------------------------------- E-mail
	static final class Email extends ListApp {
		Email(Context c, MiniApps.Host h) {
			super(c, h);
			List<String> l = new ArrayList<>();
			l.add("Write new message");
			l.add("Open mailbox");
			setRows(l);
		}

		@Override
		public void onOk() {
			try {
				Intent i = sel == 0 ? new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
						: android.content.pm.PackageManager.class != null ? Intent.makeMainSelectorActivity(
						Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL) : null;
				getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Exception e) {
				host.toast("No e-mail app");
			}
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}
}
