package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.ScreenBounds;

/** Small built-in phone apps that live inside the virtual screen: calculator, alarm, stopwatch, recorder,
 * contacts + messages, memo and calendar. */
public final class MiniApps {
	private MiniApps() {
	}

	/** URL the browser opens when it starts (set by Bookmarks, Chat, Facebook). */
	public static String pendingUrl;
	/** Settings sub-page to open straight away. */
	public static String pendingPage;
	/** Set before the screen restarts so the same Settings page comes back afterwards. */
	public static String reopenPage;

	public interface Host {
		void pick(String title, String[] items, IntConsumer cb);

		void confirm(String title, String message, Runnable yes);

		void toast(String text);

		void withAudioPermission(Runnable granted);

		void withLocationPermission(Runnable granted);

		/** Opens another built-in app by menu id. */
		default void openApp(int id) {
		}

		/** Starts the game that was played last. */
		default void continueLastGame() {
		}

		/** Starts one game by its folder name. */
		default void launchGame(String key) {
		}

		/** Installs every game found in the Received files folder. */
		default void importGames() {
		}

		default void renameGame(String key) {
		}

		default void deleteGame(String key) {
		}

		/** Lets the player pick a picture or GIF; the callback gets its Uri. */
		default void pickImage(java.util.function.Consumer<android.net.Uri> cb) {
		}

		/** Redraws wallpaper, menu and home screen after the look changed. */
		default void applyLook() {
		}

		/** Every installed game as {folder name, title}. */
		default java.util.List<String[]> games() {
			return new java.util.ArrayList<>();
		}
	}

	public static abstract class App extends FrameLayout {
		protected final Host host;
		protected final SharedPreferences sp;

		App(Context c, Host h) {
			super(c);
			host = h;
			sp = PreferenceManager.getDefaultSharedPreferences(c);
			setBackgroundColor(Brand.panel());
		}

		/** Label for the left soft key, or null for none. */
		public String optionsLabel() {
			return null;
		}

		public void onOptions() {
		}

		public void onNumber(int n) {
		}

		public void onOk() {
		}

		public void onMove(int dRow, int dCol) {
		}

		/** * (dir -1) and # (dir 1). */
		public void onTab(int dir) {
		}

		public void onClose() {
		}

		/** Back key: return true when handled inside the app (otherwise the app closes). */
		public boolean onBack() {
			return false;
		}

		protected TextView tv(String text, float factor, boolean bold) {
			TextView t = new TextView(getContext());
			t.setText(text);
			t.setTextColor(Brand.fg());
			t.setTypeface(bold ? Fonts.bold(getContext()) : Fonts.regular(getContext()));
			Fonts.apply(t, factor);
			return t;
		}

		protected TextView btn(String text, Runnable r) {
			TextView t = tv(text, 1f, true);
			t.setGravity(Gravity.CENTER);
			t.setTextColor(0xFFFFFFFF);
			GradientDrawable g = new GradientDrawable();
			g.setColor(Brand.cur().title);
			g.setCornerRadius(Ui.radius());
			t.setBackground(g);
			t.setMinHeight(Ui.touch());
			t.setPadding(Ui.m(), Ui.l(), Ui.m(), Ui.l());
			t.setOnClickListener(v -> r.run());
			return t;
		}

		protected LinearLayout.LayoutParams weight(float w) {
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, w);
			lp.setMargins(Ui.s(), Ui.s(), Ui.s(), Ui.s());
			return lp;
		}

		protected LinearLayout column() {
			LinearLayout l = new LinearLayout(getContext());
			l.setOrientation(LinearLayout.VERTICAL);
			l.setPadding(Ui.l(), Ui.l(), Ui.l(), Ui.l());
			return l;
		}

		protected LinearLayout row() {
			LinearLayout l = new LinearLayout(getContext());
			l.setOrientation(LinearLayout.HORIZONTAL);
			return l;
		}
	}

	public static void input(Context c, String title, String init, boolean multiline, Consumer<String> ok) {
		final EditText e = new EditText(c);
		e.setText(init);
		if (multiline) {
			e.setMinLines(4);
			e.setGravity(Gravity.TOP);
		} else {
			e.setSingleLine(true);
		}
		AlertDialog d = new AlertDialog.Builder(c).setTitle(title).setView(e)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok, (dd, w) -> ok.accept(e.getText().toString().trim()))
				.create();
		ScreenBounds.showContained(d);
	}

	public static App create(int id, Context c, Host h) {
		switch (id) {
			case MenuGridView.CALC: return new Calculator(c, h);
			case MenuGridView.ALARM: return new AlarmApp(c, h);
			case MenuGridView.STOPWATCH: return new Stopwatch(c, h);
			case MenuGridView.RECORDER: return new Recorder(c, h);
			case MenuGridView.CONTACTS: return new Contacts(c, h, false);
			case MenuGridView.SMS: return new Contacts(c, h, true);
			case MenuGridView.MEMO: return new Memo(c, h);
			case MenuGridView.MAPS: return new OviMapsApp(c, h);
			case MenuGridView.SETTINGS: return new SettingsApp(c, h);
			case MenuGridView.CALENDAR: return new CalendarApp(c, h);
			case MenuGridView.ARCADE: return new ArcadeApp(c, h);
			case MenuGridView.DLSTORE: return new GameStoreApp(c, h);
			default: return MoreApps.create(id, c, h);
		}
	}

	// ---------------------------------------------------------------- Calculator
	static final class Calculator extends App {
		private final TextView display;
		private String cur = "0";
		private double acc;
		private char op;
		private boolean fresh = true;

		Calculator(Context c, Host h) {
			super(c, h);
			LinearLayout col = column();
			display = tv("0", 2.2f, true);
			display.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
			display.setSingleLine(true);
			col.addView(display, new LinearLayout.LayoutParams(-1, 0, 1.3f));
			String[][] rows = {{"C", "±", "%", "÷"}, {"7", "8", "9", "×"}, {"4", "5", "6", "−"},
					{"1", "2", "3", "+"}, {"0", ".", "⌫", "="}};
			for (String[] r : rows) {
				LinearLayout lr = row();
				for (String k : r) lr.addView(btn(k, () -> press(k)), weight(1));
				col.addView(lr, new LinearLayout.LayoutParams(-1, 0, 1f));
			}
			addView(col, new FrameLayout.LayoutParams(-1, -1));
		}

		private void show() {
			display.setText(cur);
		}

		private double val() {
			try {
				return Double.parseDouble(cur);
			} catch (Exception e) {
				return 0;
			}
		}

		private static String fmt(double d) {
			if (Double.isNaN(d) || Double.isInfinite(d)) return "Error";
			if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
			String s = String.valueOf(d);
			return s.length() > 14 ? String.format(Locale.US, "%.8g", d) : s;
		}

		private void apply() {
			double b = val();
			switch (op) {
				case '+': acc += b; break;
				case '-': acc -= b; break;
				case '*': acc *= b; break;
				case '/': acc = b == 0 ? Double.NaN : acc / b; break;
				default: acc = b;
			}
			cur = fmt(acc);
		}

		void press(String k) {
			if (k.length() == 1 && Character.isDigit(k.charAt(0))) {
				if (fresh || cur.equals("0") || cur.equals("Error")) cur = k;
				else if (cur.length() < 14) cur += k;
				fresh = false;
			} else if (k.equals(".")) {
				if (fresh) {
					cur = "0.";
					fresh = false;
				} else if (!cur.contains(".")) cur += ".";
			} else if (k.equals("C")) {
				cur = "0";
				acc = 0;
				op = 0;
				fresh = true;
			} else if (k.equals("⌫")) {
				cur = cur.length() > 1 && !fresh ? cur.substring(0, cur.length() - 1) : "0";
			} else if (k.equals("±")) {
				if (!cur.equals("0")) cur = cur.startsWith("-") ? cur.substring(1) : "-" + cur;
			} else if (k.equals("%")) {
				cur = fmt(val() / 100d);
			} else if (k.equals("=")) {
				if (op != 0) apply();
				op = 0;
				fresh = true;
			} else {
				if (op != 0 && !fresh) apply();
				else acc = val();
				op = k.equals("÷") ? '/' : k.equals("×") ? '*' : k.equals("−") ? '-' : '+';
				fresh = true;
			}
			show();
		}

		@Override
		public void onNumber(int n) {
			press(String.valueOf(n));
		}

		@Override
		public void onOk() {
			press("=");
		}
	}

	// ---------------------------------------------------------------- Alarm clock
	static final class AlarmApp extends App {
		private final TextView time;
		private final TextView state;
		private int hour, min;
		private boolean on;

		AlarmApp(Context c, Host h) {
			super(c, h);
			hour = sp.getInt("alarm_h", 7);
			min = sp.getInt("alarm_m", 0);
			on = sp.getBoolean("alarm_on", false);
			LinearLayout col = column();
			col.setGravity(Gravity.CENTER_HORIZONTAL);
			time = tv("", 3.2f, true);
			time.setGravity(Gravity.CENTER);
			col.addView(time, new LinearLayout.LayoutParams(-1, 0, 1.4f));
			state = tv("", 1f, false);
			state.setGravity(Gravity.CENTER);
			col.addView(state, new LinearLayout.LayoutParams(-1, -2));
			LinearLayout r1 = row();
			r1.addView(btn("Hour +", () -> change(1, 0)), weight(1));
			r1.addView(btn("Hour −", () -> change(-1, 0)), weight(1));
			col.addView(r1, new LinearLayout.LayoutParams(-1, 0, 1f));
			LinearLayout r2 = row();
			r2.addView(btn("Min +", () -> change(0, 5)), weight(1));
			r2.addView(btn("Min −", () -> change(0, -5)), weight(1));
			col.addView(r2, new LinearLayout.LayoutParams(-1, 0, 1f));
			LinearLayout r3 = row();
			r3.addView(btn("On / Off", this::toggle), weight(1));
			col.addView(r3, new LinearLayout.LayoutParams(-1, 0, 1f));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
			refresh();
		}

		private void refresh() {
			time.setText(String.format(Locale.US, "%02d:%02d", hour, min));
			state.setText(on ? "Alarm is ON" : "Alarm is OFF");
		}

		private void change(int dh, int dm) {
			hour = (hour + dh + 24) % 24;
			min = (min + dm + 60) % 60;
			save();
		}

		private void toggle() {
			on = !on;
			save();
		}

		private void save() {
			sp.edit().putInt("alarm_h", hour).putInt("alarm_m", min).putBoolean("alarm_on", on).apply();
			schedule(getContext(), hour, min, on);
			refresh();
		}

		@Override
		public void onOk() {
			toggle();
		}

		@Override
		public void onMove(int dRow, int dCol) {
			if (dRow != 0) change(-dRow, 0);
			if (dCol != 0) change(0, dCol * 5);
		}

		static void schedule(Context c, int h, int m, boolean enable) {
			android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
			android.content.Intent it = new android.content.Intent(c, ru.playsoftware.j2meloader.MainActivity.class)
					.putExtra("alarm_ring", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
							| android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
							| android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
			android.app.PendingIntent pi = android.app.PendingIntent.getActivity(c, 4711, it,
					android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
			if (am == null) return;
			if (!enable) {
				am.cancel(pi);
				return;
			}
			Calendar t = Calendar.getInstance();
			t.set(Calendar.HOUR_OF_DAY, h);
			t.set(Calendar.MINUTE, m);
			t.set(Calendar.SECOND, 0);
			t.set(Calendar.MILLISECOND, 0);
			if (t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_MONTH, 1);
			am.setAlarmClock(new android.app.AlarmManager.AlarmClockInfo(t.getTimeInMillis(), pi), pi);
		}
	}

	// ---------------------------------------------------------------- Stopwatch / timer
	static final class Stopwatch extends App {
		private final TextView big;
		private final TextView laps;
		private final Handler handler = new Handler(Looper.getMainLooper());
		private boolean timerMode, running;
		private long start, elapsed, timerTotal = 60_000;
		private final List<String> lapList = new ArrayList<>();
		private final Runnable tick = new Runnable() {
			@Override
			public void run() {
				update();
				if (running) handler.postDelayed(this, 50);
			}
		};

		Stopwatch(Context c, Host h) {
			super(c, h);
			LinearLayout col = column();
			big = tv("", 2.6f, true);
			big.setGravity(Gravity.CENTER);
			col.addView(big, new LinearLayout.LayoutParams(-1, 0, 1.2f));
			ScrollView sv = new ScrollView(c);
			laps = tv("", 0.9f, false);
			sv.addView(laps);
			col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1.2f));
			LinearLayout r1 = row();
			r1.addView(btn("Start / Stop", this::toggle), weight(1.4f));
			r1.addView(btn("Lap", this::lap), weight(1));
			r1.addView(btn("Reset", this::reset), weight(1));
			col.addView(r1, new LinearLayout.LayoutParams(-1, 0, 0.9f));
			LinearLayout r2 = row();
			r2.addView(btn("Mode: Stopwatch", () -> {
				timerMode = !timerMode;
				reset();
				((TextView) r2.getChildAt(0)).setText(timerMode ? "Mode: Timer" : "Mode: Stopwatch");
			}), weight(1.4f));
			r2.addView(btn("+1 min", () -> adjust(60_000)), weight(1));
			r2.addView(btn("−1 min", () -> adjust(-60_000)), weight(1));
			col.addView(r2, new LinearLayout.LayoutParams(-1, 0, 0.9f));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
			update();
		}

		private long now() {
			return running ? elapsed + System.currentTimeMillis() - start : elapsed;
		}

		private static String fmt(long ms) {
			long cs = (ms / 10) % 100, s = (ms / 1000) % 60, m = (ms / 60000);
			return String.format(Locale.US, "%02d:%02d.%02d", m, s, cs);
		}

		private void update() {
			if (timerMode) {
				long left = Math.max(0, timerTotal - now());
				big.setText(fmt(left));
				if (running && left == 0) {
					running = false;
					elapsed = 0;
					try {
						new android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 90)
								.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500);
					} catch (RuntimeException ignored) {
					}
					host.toast("Time is up");
				}
			} else {
				big.setText(fmt(now()));
			}
		}

		private void toggle() {
			if (running) {
				elapsed = now();
				running = false;
			} else {
				start = System.currentTimeMillis();
				running = true;
				handler.post(tick);
			}
			update();
		}

		private void lap() {
			if (running && !timerMode) {
				lapList.add(0, (lapList.size() + 1) + ".  " + fmt(now()));
				laps.setText(android.text.TextUtils.join("\n", lapList));
			}
		}

		private void reset() {
			running = false;
			elapsed = 0;
			lapList.clear();
			laps.setText("");
			update();
		}

		private void adjust(long d) {
			if (timerMode && !running) {
				timerTotal = Math.max(60_000, timerTotal + d);
				update();
			}
		}

		@Override
		public void onOk() {
			toggle();
		}

		@Override
		public void onClose() {
			running = false;
			handler.removeCallbacksAndMessages(null);
		}
	}

	// ---------------------------------------------------------------- Voice recorder
	static final class Recorder extends App {
		private final TextView status;
		private final TextView clock;
		private android.media.MediaRecorder rec;
		private long started;
		private File outFile;
		private final Handler handler = new Handler(Looper.getMainLooper());
		private final Runnable tick = new Runnable() {
			@Override
			public void run() {
				if (rec != null) {
					long s = (System.currentTimeMillis() - started) / 1000;
					clock.setText(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
					handler.postDelayed(this, 500);
				}
			}
		};

		Recorder(Context c, Host h) {
			super(c, h);
			LinearLayout col = column();
			col.setGravity(Gravity.CENTER_HORIZONTAL);
			clock = tv("00:00", 3f, true);
			clock.setGravity(Gravity.CENTER);
			col.addView(clock, new LinearLayout.LayoutParams(-1, 0, 1.5f));
			status = tv("Ready. Recordings are saved to Music Player.", 0.9f, false);
			status.setGravity(Gravity.CENTER);
			col.addView(status, new LinearLayout.LayoutParams(-1, 0, 1f));
			LinearLayout r = row();
			r.addView(btn("Record / Stop", this::toggle), weight(1));
			col.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
		}

		private void toggle() {
			if (rec != null) {
				stop();
			} else {
				host.withAudioPermission(this::begin);
			}
		}

		private void begin() {
			try {
				File dir = ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.RECORDINGS);
				outFile = new File(dir, "REC_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".m4a");
				rec = new android.media.MediaRecorder();
				rec.setAudioSource(android.media.MediaRecorder.AudioSource.MIC);
				rec.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4);
				rec.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC);
				rec.setAudioSamplingRate(22050);
				rec.setOutputFile(outFile.getAbsolutePath());
				rec.prepare();
				rec.start();
				started = System.currentTimeMillis();
				status.setText("Recording…");
				handler.post(tick);
			} catch (Exception e) {
				rec = null;
				status.setText("Could not start recording");
			}
		}

		private void stop() {
			try {
				rec.stop();
			} catch (Exception ignored) {
			}
			rec.release();
			rec = null;
			status.setText("Saved " + (outFile == null ? "" : outFile.getName()));
		}

		@Override
		public void onOk() {
			toggle();
		}

		@Override
		public void onClose() {
			if (rec != null) stop();
			handler.removeCallbacksAndMessages(null);
		}
	}

	// ---------------------------------------------------------------- Contacts + messages
	static final class Contacts extends App {
		private final LinearLayout list;
		private boolean messages;
		private final TextView tab;

		Contacts(Context c, Host h, boolean msgs) {
			super(c, h);
			messages = msgs;
			LinearLayout col = column();
			tab = tv("", 1.1f, true);
			col.addView(tab);
			ScrollView sv = new ScrollView(c);
			list = new LinearLayout(c);
			list.setOrientation(LinearLayout.VERTICAL);
			sv.addView(list);
			col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
			LinearLayout r = row();
			r.addView(btn("Contacts / Messages", () -> {
				messages = !messages;
				refresh();
			}), weight(1.6f));
			r.addView(btn("New", this::add), weight(1));
			col.addView(r, new LinearLayout.LayoutParams(-1, -2));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
			refresh();
		}

		private JSONArray load(String key) {
			try {
				return new JSONArray(sp.getString(key, "[]"));
			} catch (Exception e) {
				return new JSONArray();
			}
		}

		private void refresh() {
			tab.setText(messages ? "Messages" : "Contacts");
			list.removeAllViews();
			final String key = messages ? "sms_json" : "contacts_json";
			final JSONArray a = load(key);
			if (messages && a.length() == 0) {
				try {
					a.put(new JSONObject().put("who", "ArigatoMe").put("text", "Welcome to your phone!").put("out", false)
							.put("t", System.currentTimeMillis()));
					sp.edit().putString(key, a.toString()).apply();
				} catch (Exception ignored) {
				}
			}
			for (int i = a.length() - 1; i >= 0; i--) {
				final int idx = i;
				JSONObject o = a.optJSONObject(i);
				if (o == null) continue;
				String line = messages
						? (o.optBoolean("out") ? "To " : "From ") + o.optString("who") + ": " + o.optString("text")
						: o.optString("n") + "   " + o.optString("p");
				TextView t = tv(line, 1f, false);
				t.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(8), ru.playsoftware.j2meloader.util.Fonts.u(14), ru.playsoftware.j2meloader.util.Fonts.u(8), ru.playsoftware.j2meloader.util.Fonts.u(14));
				t.setOnClickListener(v -> host.pick(messages ? "Message" : "Contact", new String[]{"Delete"}, w -> {
					JSONArray b = new JSONArray();
					for (int k = 0; k < a.length(); k++) if (k != idx) b.put(a.opt(k));
					sp.edit().putString(key, b.toString()).apply();
					refresh();
				}));
				list.addView(t);
			}
			if (list.getChildCount() == 0) list.addView(tv("(empty)", 1f, false));
		}

		private void add() {
			final Context c = getContext();
			if (!messages) {
				input(c, "Name", "", false, name -> input(c, "Phone number", "", false, num -> {
					if (name.isEmpty()) return;
					try {
						JSONArray a = load("contacts_json");
						a.put(new JSONObject().put("n", name).put("p", num));
						sp.edit().putString("contacts_json", a.toString()).apply();
					} catch (Exception ignored) {
					}
					refresh();
				}));
			} else {
				input(c, "To", "", false, to -> input(c, "Message", "", true, text -> {
					if (text.isEmpty()) return;
					try {
						JSONArray a = load("sms_json");
						a.put(new JSONObject().put("who", to).put("text", text).put("out", true)
								.put("t", System.currentTimeMillis()));
						sp.edit().putString("sms_json", a.toString()).apply();
					} catch (Exception ignored) {
					}
					refresh();
				}));
			}
		}

		@Override
		public void onOk() {
			add();
		}
	}

	// ---------------------------------------------------------------- Memo
	static final class Memo extends App {
		private final LinearLayout list;

		Memo(Context c, Host h) {
			super(c, h);
			LinearLayout col = column();
			ScrollView sv = new ScrollView(c);
			list = new LinearLayout(c);
			list.setOrientation(LinearLayout.VERTICAL);
			sv.addView(list);
			col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
			LinearLayout r = row();
			r.addView(btn("New memo", () -> edit(-1)), weight(1));
			col.addView(r, new LinearLayout.LayoutParams(-1, -2));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
			refresh();
		}

		private JSONArray load() {
			try {
				return new JSONArray(sp.getString("memos_json", "[]"));
			} catch (Exception e) {
				return new JSONArray();
			}
		}

		private void save(JSONArray a) {
			sp.edit().putString("memos_json", a.toString()).apply();
		}

		private void refresh() {
			list.removeAllViews();
			final JSONArray a = load();
			for (int i = a.length() - 1; i >= 0; i--) {
				final int idx = i;
				String t = a.optString(i);
				TextView v = tv(t.length() > 60 ? t.substring(0, 60) + "…" : t, 1f, false);
				v.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(8), ru.playsoftware.j2meloader.util.Fonts.u(16), ru.playsoftware.j2meloader.util.Fonts.u(8), ru.playsoftware.j2meloader.util.Fonts.u(16));
				v.setOnClickListener(x -> host.pick("Memo", new String[]{"Edit", "Delete"}, w -> {
					if (w == 0) edit(idx);
					else {
						JSONArray b = new JSONArray();
						for (int k = 0; k < a.length(); k++) if (k != idx) b.put(a.opt(k));
						save(b);
						refresh();
					}
				}));
				list.addView(v);
			}
			if (list.getChildCount() == 0) list.addView(tv("(no memos)", 1f, false));
		}

		private void edit(int idx) {
			JSONArray a = load();
			input(getContext(), "Memo", idx >= 0 ? a.optString(idx) : "", true, text -> {
				if (text.isEmpty()) return;
				try {
					if (idx >= 0) a.put(idx, text);
					else a.put(text);
				} catch (Exception ignored) {
				}
				save(a);
				refresh();
			});
		}

		@Override
		public void onOk() {
			edit(-1);
		}
	}

	// ---------------------------------------------------------------- Calendar
	static final class CalendarApp extends App {
		private final Calendar shown = Calendar.getInstance();
		private final TextView title;
		private final android.widget.GridLayout grid;

		CalendarApp(Context c, Host h) {
			super(c, h);
			LinearLayout col = column();
			LinearLayout head = row();
			head.addView(btn("◀", () -> month(-1)), weight(1));
			title = tv("", 1.2f, true);
			title.setGravity(Gravity.CENTER);
			head.addView(title, weight(3));
			head.addView(btn("▶", () -> month(1)), weight(1));
			col.addView(head, new LinearLayout.LayoutParams(-1, -2));
			grid = new android.widget.GridLayout(c);
			grid.setColumnCount(7);
			col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
			addView(col, new FrameLayout.LayoutParams(-1, -1));
			shown.set(Calendar.DAY_OF_MONTH, 1);
			refresh();
		}

		private void month(int d) {
			shown.add(Calendar.MONTH, d);
			refresh();
		}

		private String key(int y, int m, int d) {
			return String.format(Locale.US, "cal_%04d%02d%02d", y, m + 1, d);
		}

		private void refresh() {
			title.setText(new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(shown.getTime()));
			grid.removeAllViews();
			String[] names = {"S", "M", "T", "W", "T", "F", "S"};
			for (String n : names) grid.addView(cell(n, false, false, null));
			int first = shown.get(Calendar.DAY_OF_WEEK) - 1;
			for (int i = 0; i < first; i++) grid.addView(cell("", false, false, null));
			int days = shown.getActualMaximum(Calendar.DAY_OF_MONTH);
			Calendar today = Calendar.getInstance();
			final int y = shown.get(Calendar.YEAR), m = shown.get(Calendar.MONTH);
			for (int d = 1; d <= days; d++) {
				final int day = d;
				boolean isToday = today.get(Calendar.YEAR) == y && today.get(Calendar.MONTH) == m
						&& today.get(Calendar.DAY_OF_MONTH) == d;
				boolean note = !sp.getString(key(y, m, d), "").isEmpty();
				grid.addView(cell(String.valueOf(d) + (note ? "•" : ""), isToday, true, () -> {
					input(getContext(), y + "-" + (m + 1) + "-" + day, sp.getString(key(y, m, day), ""), true, text -> {
						sp.edit().putString(key(y, m, day), text).apply();
						refresh();
					});
				}));
			}
		}

		private TextView cell(String text, boolean highlight, boolean day, Runnable click) {
			TextView t = tv(text, 0.95f, highlight || !day);
			t.setGravity(Gravity.CENTER);
			t.setPadding(0, ru.playsoftware.j2meloader.util.Fonts.u(12), 0, ru.playsoftware.j2meloader.util.Fonts.u(12));
			if (highlight) {
				GradientDrawable g = new GradientDrawable();
				g.setColor(Brand.cur().title);
				g.setCornerRadius(12f);
				t.setBackground(g);
				t.setTextColor(Color.WHITE);
			}
			android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams(
					android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f),
					android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
			lp.width = 0;
			t.setLayoutParams(lp);
			if (click != null) t.setOnClickListener(v -> click.run());
			return t;
		}

		@Override
		public void onMove(int dRow, int dCol) {
			if (dCol != 0) month(dCol);
			else if (dRow != 0) month(dRow);
		}
	}
}
