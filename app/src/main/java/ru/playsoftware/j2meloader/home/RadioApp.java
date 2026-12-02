package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.config.Config;

/** FM Radio: finds stations near the phone's location and plays them. */
public class RadioApp extends MiniApps.App {
	private static final String API = "https://radio.garden/api/ara/content/";
	private static final String UA = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

	private static final class Station {
		String id, name, place;
	}

	private static final Handler ui = new Handler(Looper.getMainLooper());
	private static final List<Station> list = new ArrayList<>();
	private static Runnable listener;

	public static void setListener(Runnable r) {
		listener = r;
	}

	/** Name of the station that is playing in the background, or null. */
	public static String nowPlaying() {
		return mp != null && playing >= 0 && playing < list.size() ? list.get(playing).name : null;
	}

	public static void stopAll() {
		stopPlayer();
	}

	private static void changed() {
		if (listener != null) listener.run();
	}
	private final List<TextView> rows = new ArrayList<>();
	private final TextView title, info;
	private final LinearLayout box;
	private final ScrollView sv;
	private static MediaPlayer mp;
	private static int sel = -1, playing = -1;
	private volatile boolean closed;
	private static int token;
	private final Runnable autoPlay = () -> play(sel);

	public RadioApp(Context c, MiniApps.Host h) {
		super(c, h);
		LinearLayout col = column();
		title = tv("FM Radio", 1.6f, true);
		title.setGravity(Gravity.CENTER);
		info = tv("Searching for stations…", 0.9f, false);
		info.setGravity(Gravity.CENTER);
		col.addView(title, new LinearLayout.LayoutParams(-1, -2));
		col.addView(info, new LinearLayout.LayoutParams(-1, -2));
		sv = new ScrollView(c);
		box = new LinearLayout(c);
		box.setOrientation(LinearLayout.VERTICAL);
		sv.addView(box, new LayoutParams(-1, -2));
		col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
		addView(col, new LayoutParams(-1, -1));
		if (!list.isEmpty()) {
			fill(new ArrayList<>(list));
			return;
		}
		h.withLocationPermission(this::kick);
		ui.postDelayed(this::kick, 8000);
	}

	private final java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();

	private void kick() {
		if (started.compareAndSet(false, true) && !closed) new Thread(this::load, "radio-load").start();
	}

	// ------------------------------------------------------------ network
	private static String get(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		c.setConnectTimeout(10000);
		c.setReadTimeout(15000);
		c.setRequestProperty("User-Agent", UA);
		c.setRequestProperty("Referer", "https://radio.garden/");
		c.setRequestProperty("Accept", "application/json");
		try (InputStream in = c.getInputStream()) {
			ByteArrayOutputStream o = new ByteArrayOutputStream();
			byte[] b = new byte[8192];
			int n;
			while ((n = in.read(b)) > 0) o.write(b, 0, n);
			return o.toString("UTF-8");
		} finally {
			c.disconnect();
		}
	}

	private String cached(String name, String url, long maxAge) throws Exception {
		File f = new File(getContext().getCacheDir(), name);
		if (f.exists() && System.currentTimeMillis() - f.lastModified() < maxAge) {
			try (FileInputStream in = new FileInputStream(f)) {
				ByteArrayOutputStream o = new ByteArrayOutputStream();
				byte[] b = new byte[8192];
				int n;
				while ((n = in.read(b)) > 0) o.write(b, 0, n);
				return o.toString("UTF-8");
			}
		}
		String s = get(url);
		try (FileOutputStream out = new FileOutputStream(f)) {
			out.write(s.getBytes("UTF-8"));
		} catch (Exception ignored) {
		}
		return s;
	}

	private double[] where() {
		double lat = Double.NaN, lon = 0;
		try {
			LocationManager lm = (LocationManager) getContext().getSystemService(Context.LOCATION_SERVICE);
			Location best = null;
			for (String p : lm.getProviders(true)) {
				Location l = lm.getLastKnownLocation(p);
				if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
			}
			if (best != null) {
				lat = best.getLatitude();
				lon = best.getLongitude();
				sp.edit().putFloat("radio_lat", (float) lat).putFloat("radio_lon", (float) lon).apply();
			}
		} catch (Throwable ignored) {
		}
		if (Double.isNaN(lat)) {
			lat = sp.getFloat("radio_lat", 14.56f);
			lon = sp.getFloat("radio_lon", 121.1375f);
		}
		return new double[]{lat, lon};
	}

	private static double dist(double la1, double lo1, double la2, double lo2) {
		double dx = Math.toRadians(lo2 - lo1) * Math.cos(Math.toRadians((la1 + la2) / 2));
		double dy = Math.toRadians(la2 - la1);
		return Math.sqrt(dx * dx + dy * dy) * 6371;
	}

	private void load() {
		try {
			double[] me = where();
			JSONArray places = new JSONObject(cached("fm_places.json", API + "places", 7L * 86400000)).getJSONObject("data").getJSONArray("list");
			final int n = places.length();
			Integer[] idx = new Integer[n];
			final double[] d = new double[n];
			for (int i = 0; i < n; i++) {
				idx[i] = i;
				JSONArray g = places.getJSONObject(i).optJSONArray("geo");
				d[i] = g == null ? 1e9 : dist(me[0], me[1], g.getDouble(1), g.getDouble(0));
			}
			java.util.Arrays.sort(idx, (a, b) -> Double.compare(d[a], d[b]));
			List<Station> out = new ArrayList<>();
			for (int k = 0; k < Math.min(8, n) && out.size() < 60 && !closed; k++) {
				JSONObject p = places.getJSONObject(idx[k]);
				try {
					JSONArray cont = new JSONObject(cached("fm_" + p.getString("id") + ".json",
							API + "page/" + p.getString("id") + "/channels", 3L * 86400000)).getJSONObject("data").getJSONArray("content");
					for (int a = 0; a < cont.length(); a++) {
						JSONArray items = cont.getJSONObject(a).optJSONArray("items");
						if (items == null) continue;
						for (int b = 0; b < items.length(); b++) {
							JSONObject pg = items.getJSONObject(b).optJSONObject("page");
							if (pg == null) continue;
							String url = pg.optString("url");
							Station s = new Station();
							s.id = url.substring(url.lastIndexOf('/') + 1);
							s.name = pg.optString("title");
							s.place = p.optString("title");
							if (!s.id.isEmpty()) out.add(s);
						}
					}
				} catch (Exception ignored) {
				}
			}
			ui.post(() -> fill(out));
		} catch (Exception e) {
			for (File f : getContext().getCacheDir().listFiles()) if (f.getName().startsWith("fm_")) f.delete();
			final String m = (e instanceof java.io.IOException ? "Offline: " : "Error: ") + e;
			ui.post(() -> info.setText(m));
		}
	}

	private void fill(List<Station> out) {
		if (closed) return;
		list.clear();
		list.addAll(out);
		box.removeAllViews();
		rows.clear();
		if (list.isEmpty()) {
			info.setText("No stations found.");
			return;
		}
		for (int i = 0; i < list.size(); i++) {
			final int idx = i;
			Station s = list.get(i);
			TextView t = tv((i + 1) + ". " + s.name + "\n    " + s.place, 0.95f, false);
			t.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(10));
			t.setOnClickListener(v -> {
				select(idx);
				play(idx);
			});
			rows.add(t);
			box.addView(t, new LinearLayout.LayoutParams(-1, -2));
		}
		info.setText(list.size() + " stations nearby");
		select(playing >= 0 ? playing : Math.max(0, sel));
		if (nowPlaying() != null) {
			title.setText(list.get(playing).name);
			info.setText(list.get(playing).place + " • playing");
		}
	}

	// ------------------------------------------------------------ playback
	private void select(int i) {
		if (list.isEmpty()) return;
		sel = (i + list.size()) % list.size();
		for (int k = 0; k < rows.size(); k++) {
			boolean on = k == sel;
			rows.get(k).setBackgroundColor(on ? Brand.cur().hi : 0);
			rows.get(k).setTextColor(on ? Brand.selFg() : Brand.fg());
		}
		final TextView t = rows.get(sel);
		sv.post(() -> sv.smoothScrollTo(0, Math.max(0, t.getTop() - sv.getHeight() / 3)));
	}

	private void play(int i) {
		if (i < 0 || i >= list.size()) return;
		stop();
		playing = i;
		final int my = ++token;
		final Station s = list.get(i);
		title.setText(s.name);
		info.setText(s.place + " • connecting…");
		new Thread(() -> {
			try {
				String u = API + "listen/" + s.id + "/channel.mp3";
				for (int hop = 0; hop < 6; hop++) {
					HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
					c.setInstanceFollowRedirects(false);
					c.setConnectTimeout(10000);
					c.setReadTimeout(10000);
					c.setRequestProperty("User-Agent", UA);
					int code = c.getResponseCode();
					String loc = c.getHeaderField("Location");
					c.disconnect();
					if (code >= 300 && code < 400 && loc != null) {
						u = new URL(new URL(u), loc).toString();
					} else {
						break;
					}
				}
				final String url = u.replaceFirst("^https?://([^/]*)", "$0");
				ui.post(() -> start(my, s, url));
			} catch (Exception e) {
				ui.post(() -> {
					if (my == token) info.setText("Can't tune this station");
				});
			}
		}, "radio-tune").start();
	}

	private void start(int my, Station s, String url) {
		if (closed || my != token) return;
		try {
			mp = new MediaPlayer();
			mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
			try {
				mp.setWakeMode(getContext().getApplicationContext(), android.os.PowerManager.PARTIAL_WAKE_LOCK);
			} catch (Throwable ignored) {
			}
			mp.setDataSource(url);
			mp.setOnPreparedListener(m -> {
				if (my != token) return;
				m.start();
				info.setText(s.place + " • playing");
				changed();
			});
			mp.setOnErrorListener((m, w, e) -> {
				if (my == token) info.setText("Signal lost (" + w + "/" + e + ")");
				return true;
			});
			mp.prepareAsync();
			ui.postDelayed(() -> {
				if (my == token && playing >= 0 && info.getText().toString().endsWith("connecting\u2026")) {
					info.setText("No signal \u2022 " + android.net.Uri.parse(url).getHost());
				}
			}, 15000);
		} catch (Exception e) {
			info.setText("Can't tune this station");
		}
	}

	private void stop() {
		ui.removeCallbacks(autoPlay);
		stopPlayer();
	}

	private static void stopPlayer() {
		token++;
		if (mp != null) {
			try {
				mp.release();
			} catch (Exception ignored) {
			}
			mp = null;
		}
		playing = -1;
		changed();
	}

	private void step(int d) {
		if (list.isEmpty()) return;
		select(sel + d);
		play(sel);
	}

	// ------------------------------------------------------------ keys
	@Override
	public String optionsLabel() {
		return "Options";
	}

	@Override
	public void onOptions() {
		host.pick("FM Radio", new String[]{"Play / stop", "Next station", "Previous station", "Refresh"}, w -> {
			if (w == 0) onOk();
			else if (w == 1) step(1);
			else if (w == 2) step(-1);
			else {
				stop();
				info.setText("Searching for stations…");
				new Thread(() -> {
					for (File f : getContext().getCacheDir().listFiles()) if (f.getName().startsWith("fm_")) f.delete();
					load();
				}).start();
			}
		});
	}

	@Override
	public void onOk() {
		if (playing >= 0) {
			stop();
			info.setText("Stopped");
		} else {
			play(sel);
		}
	}

	@Override
	public void onMove(int dRow, int dCol) {
		if (dCol != 0) {
			step(dCol);
		} else if (dRow != 0) {
			select(sel + dRow);
			ui.removeCallbacks(autoPlay);
			ui.postDelayed(autoPlay, 900);
		}
	}

	@Override
	public void onNumber(int n) {
		if (n >= 1 && n <= list.size()) {
			select(n - 1);
			play(sel);
		}
	}

	@Override
	public void onTab(int dir) {
		step(dir);
	}

	@Override
	public void onClose() {
		closed = true;
		ui.removeCallbacks(autoPlay);
	}
}
