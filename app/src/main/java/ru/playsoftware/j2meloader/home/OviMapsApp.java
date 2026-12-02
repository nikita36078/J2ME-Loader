package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import org.json.JSONArray;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.Fonts;

/**
 * Slippy-map viewer in the style of a classic phone Maps app. Tiles are 256 px PNGs in {emulator folder}/maps/{z}/{x}/{y}.png.
 * Everything scales with the virtual screen, so it works at 240x320, 320x240, 360x640, 480x800 and more.
 */
public final class OviMapsApp extends MiniApps.App {
	private static final int TILE = 256, MIN_Z = 3, MAX_Z = 18;
	private static final double HOME_LAT = 14.5600, HOME_LON = 121.1375;
	private static final int LAND = 0xFFF4F3EC, NAVY = 0xFF0B2545, GRID = 0xFFE2E0D5, BLUE = 0xFF0284C7;

	private final File root = new File(Config.getEmulatorDir(), "maps");
	private final LruCache<String, Bitmap> cache = new LruCache<>(64);
	private final Set<String> pending = new HashSet<>();
	private final Set<String> missing = java.util.Collections.synchronizedSet(new HashSet<>());
	private final ExecutorService loader = Executors.newFixedThreadPool(3);
	private final MapView map;
	private int z = 14;
	private double cx, cy; // centre in world pixels at zoom z (256 px tiles)
	private final JSONArray pins = new JSONArray();
	private boolean anyTile;
	private volatile String lastErr = "";
	private volatile int fails;
	private android.webkit.WebView web;
	private android.widget.LinearLayout webBox;
	private float scaleAcc = 1f;

	OviMapsApp(Context c, MiniApps.Host h) {
		super(c, h);
		z = sp.getInt("ovi_z", 14);
		setCenter(Double.longBitsToDouble(sp.getLong("ovi_lat", Double.doubleToLongBits(HOME_LAT))),
				Double.longBitsToDouble(sp.getLong("ovi_lon", Double.doubleToLongBits(HOME_LON))));
		try {
			JSONArray a = new JSONArray(sp.getString("ovi_pins", "[]"));
			for (int i = 0; i < a.length(); i++) pins.put(a.get(i));
		} catch (Exception ignored) {
		}
		map = new MapView(c);
		addView(map, new LayoutParams(-1, -1));
	}

	// ------------------------------------------------------------ math
	private static double lonToX(double lon, int zoom) {
		return (lon + 180.0) / 360.0 * (1L << zoom) * TILE;
	}

	private static double latToY(double lat, int zoom) {
		double r = Math.toRadians(lat);
		double v = Math.log(Math.tan(r) + 1.0 / Math.cos(r));
		return (1.0 - v / Math.PI) / 2.0 * (1L << zoom) * TILE;
	}

	private double lat() {
		double n = Math.PI - 2.0 * Math.PI * cy / ((1L << z) * (double) TILE);
		return Math.toDegrees(Math.atan(Math.sinh(n)));
	}

	private double lon() {
		return cx / ((1L << z) * (double) TILE) * 360.0 - 180.0;
	}

	private void setCenter(double lat, double lon) {
		cx = lonToX(lon, z);
		cy = latToY(lat, z);
	}

	private void zoomBy(int d) {
		int nz = Math.max(MIN_Z, Math.min(MAX_Z, z + d));
		if (nz == z) return;
		double la = lat(), lo = lon();
		z = nz;
		setCenter(la, lo);
		map.invalidate();
	}

	private void pan(float dx, float dy) {
		cx += dx;
		cy += dy;
		double max = (1L << z) * (double) TILE;
		cy = Math.max(0, Math.min(max, cy));
		map.invalidate();
	}

	private void markHere() {
		try {
			pins.put(new JSONArray().put(lat()).put(lon()));
			sp.edit().putString("ovi_pins", pins.toString()).apply();
		} catch (Exception ignored) {
		}
		host.toast(String.format(Locale.US, "Pinned %.4f, %.4f", lat(), lon()));
		map.invalidate();
	}

	// ------------------------------------------------------------ keys
	@Override
	public String optionsLabel() {
		return "Options";
	}

	@Override
	public void onOptions() {
		final String[] items = {"Mark here", "Zoom in", "Zoom out", "My pins (" + pins.length() + ")",
				"Clear pins", "Go to home area", web == null || webBox.getVisibility() != VISIBLE ? "Web map mode" : "Tile map mode"};
		host.pick("Maps", items, which -> {
			switch (which) {
				case 0: markHere(); break;
				case 1: zoomBy(1); break;
				case 2: zoomBy(-1); break;
				case 3: showPins(); break;
				case 4:
					while (pins.length() > 0) pins.remove(0);
					sp.edit().putString("ovi_pins", "[]").apply();
					map.invalidate();
					break;
				case 5:
					z = 14;
					setCenter(HOME_LAT, HOME_LON);
					map.invalidate();
					break;
				default:
					if (webBox != null && webBox.getVisibility() == VISIBLE) hideWeb();
					else showWeb();
					break;
			}
		});
	}

	private void hideWeb() {
		webBox.setVisibility(GONE);
		map.setVisibility(VISIBLE);
		fails = 0;
		map.invalidate();
	}

	/** Fallback: the system web view fetches the map itself, inside the same Nokia-style frame. */
	@android.annotation.SuppressLint("SetJavaScriptEnabled")
	private void showWeb() {
		final Context c = getContext();
		if (web == null) {
			webBox = new android.widget.LinearLayout(c);
			webBox.setOrientation(android.widget.LinearLayout.VERTICAL);
			webBox.setBackgroundColor(NAVY);
			android.widget.TextView top = new android.widget.TextView(c);
			top.setText("Maps");
			top.setTextColor(0xFFFFFFFF);
			top.setPadding(14, 8, 14, 8);
			webBox.addView(top, new android.widget.LinearLayout.LayoutParams(-1, -2));
			web = new android.webkit.WebView(c);
			web.getSettings().setJavaScriptEnabled(true);
			web.getSettings().setDomStorageEnabled(true);
			web.setWebViewClient(new android.webkit.WebViewClient());
			webBox.addView(web, new android.widget.LinearLayout.LayoutParams(-1, 0, 1f));
			addView(webBox, new LayoutParams(-1, -1));
		}
		double d = 360.0 / Math.pow(2, z);
		double la = lat(), lo = lon();
		web.loadUrl(String.format(Locale.US,
				"https://www.openstreetmap.org/export/embed.html?bbox=%.5f,%.5f,%.5f,%.5f&layer=mapnik&marker=%.5f,%.5f",
				lo - d, la - d * 0.6, lo + d, la + d * 0.6, la, lo));
		webBox.setVisibility(VISIBLE);
		map.setVisibility(GONE);
		web.requestFocus();
	}

	@Override
	public boolean onBack() {
		if (webBox != null && webBox.getVisibility() == VISIBLE) {
			hideWeb();
			return true;
		}
		return false;
	}

	private void showPins() {
		if (pins.length() == 0) {
			host.toast("No pins yet");
			return;
		}
		String[] names = new String[pins.length()];
		for (int i = 0; i < names.length; i++) {
			JSONArray p = pins.optJSONArray(i);
			names[i] = String.format(Locale.US, "Pin %d: %.4f, %.4f", i + 1, p.optDouble(0), p.optDouble(1));
		}
		host.pick("My pins", names, which -> {
			JSONArray p = pins.optJSONArray(which);
			if (p != null) {
				setCenter(p.optDouble(0), p.optDouble(1));
				map.invalidate();
			}
		});
	}

	@Override
	public void onMove(int dRow, int dCol) {
		if (webBox != null && webBox.getVisibility() == VISIBLE) {
			int k = dRow < 0 ? android.view.KeyEvent.KEYCODE_DPAD_UP : dRow > 0 ? android.view.KeyEvent.KEYCODE_DPAD_DOWN
					: dCol < 0 ? android.view.KeyEvent.KEYCODE_DPAD_LEFT : android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
			web.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k));
			web.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k));
			return;
		}
		float step = Math.min(getWidth(), getHeight()) * 0.2f / map.sc();
		pan(dCol * step, dRow * step);
	}

	@Override
	public void onNumber(int n) {
		switch (n) {
			case 2: onMove(-1, 0); break;
			case 8: onMove(1, 0); break;
			case 4: onMove(0, -1); break;
			case 6: onMove(0, 1); break;
			case 5: markHere(); break;
			case 1: zoomBy(-1); break;
			case 3: zoomBy(1); break;
			default: break;
		}
	}

	@Override
	public void onTab(int dir) {
		if (webBox != null && webBox.getVisibility() == VISIBLE) {
			if (dir > 0) web.zoomIn();
			else web.zoomOut();
			return;
		}
		zoomBy(dir > 0 ? 1 : -1); // # zooms in, * zooms out
	}

	@Override
	public void onOk() {
		markHere();
	}

	@Override
	public void onClose() {
		sp.edit().putInt("ovi_z", z)
				.putLong("ovi_lat", Double.doubleToLongBits(lat()))
				.putLong("ovi_lon", Double.doubleToLongBits(lon())).apply();
		loader.shutdownNow();
		cache.evictAll();
		if (web != null) web.destroy();
	}

	// ------------------------------------------------------------ tiles
	private Bitmap tile(final int zz, final int x, final int y) {
		final String key = zz + "/" + x + "/" + y;
		Bitmap b = cache.get(key);
		if (b != null || missing.contains(key)) return b;
		synchronized (pending) {
			if (pending.contains(key)) return null;
			pending.add(key);
		}
		try {
			loader.execute(() -> {
				Bitmap r = readCached(key);
				if (r == null) r = fetch(key);
				if (r != null) {
					cache.put(key, r);
				} else {
					missing.add(key);
					map.postDelayed(() -> {
						missing.remove(key);
						map.invalidate();
					}, 20000);
				}
				synchronized (pending) {
					pending.remove(key);
				}
				map.postInvalidate();
			});
		} catch (Exception e) {
			synchronized (pending) {
				pending.remove(key);
			}
		}
		return null;
	}

	// Several map servers: if one blocks the app, the next one is tried and remembered.
	private static final String[] IDS = {"g", "t", "e", "k"};
	private static final String[] URLS = {
			"https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}",
			"https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
			"https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}",
			"https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"};
	private static final String[] ATTR = {"\u00A9 Google", "\u00A9 OSM, SRTM", "\u00A9 Esri", "\u00A9 Esri"};
	private static final String UA = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
	private volatile int src = -1;

	private int src() {
		if (src < 0) src = Math.max(0, Math.min(IDS.length - 1, sp.getInt("map_src2", 0)));
		return src;
	}

	private Bitmap decodeFile(File f) {
		if (!f.isFile()) return null;
		BitmapFactory.Options o = new BitmapFactory.Options();
		o.inPreferredConfig = Bitmap.Config.RGB_565;
		return BitmapFactory.decodeFile(f.getPath(), o);
	}

	private Bitmap readCached(String key) {
		int first = src();
		for (int i = 0; i < IDS.length; i++) {
			Bitmap b = decodeFile(new File(root, IDS[(first + i) % IDS.length] + "/" + key + ".png"));
			if (b != null) return b;
		}
		return decodeFile(new File(root, key + ".png"));
	}

	private Bitmap fetch(String key) {
		int first = src();
		for (int i = 0; i < IDS.length; i++) {
			int idx = (first + i) % IDS.length;
			Bitmap b = tryServer(idx, key);
			if (b != null) {
				fails = 0;
				if (idx != first) {
					src = idx;
					sp.edit().putInt("map_src2", idx).apply();
				}
				return b;
			}
		}
		if (++fails >= 8 && !anyTile) map.post(() -> {
			if (!anyTile && (webBox == null || webBox.getVisibility() != VISIBLE)) {
				host.toast("Tiles blocked, using web map");
				showWeb();
			}
		});
		return null;
	}

	/** Fetches one tile from one server and keeps it in the maps folder, so it works offline afterwards. */
	private Bitmap tryServer(int idx, String key) {
		java.net.HttpURLConnection c = null;
		try {
			String[] p = key.split("/");
			String url = URLS[idx].replace("{z}", p[0]).replace("{x}", p[1]).replace("{y}", p[2]);
			c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
			c.setConnectTimeout(8000);
			c.setReadTimeout(10000);
			c.setRequestProperty("User-Agent", UA);
			c.setRequestProperty("Accept", "image/png,image/*;q=0.8");
			int code = c.getResponseCode();
			if (code != 200) {
				lastErr = "HTTP " + code + " (" + IDS[idx] + ")";
				return null;
			}
			java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
			try (java.io.InputStream in = c.getInputStream()) {
				byte[] b = new byte[8192];
				int n;
				while ((n = in.read(b)) > 0) o.write(b, 0, n);
			}
			byte[] data = o.toByteArray();
			BitmapFactory.Options op = new BitmapFactory.Options();
			op.inPreferredConfig = Bitmap.Config.RGB_565;
			Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, op);
			if (bmp == null) {
				lastErr = "Bad image (" + IDS[idx] + ")";
				return null;
			}
			try {
				File f = new File(root, IDS[idx] + "/" + key + ".png");
				//noinspection ResultOfMethodCallIgnored
				f.getParentFile().mkdirs();
				try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
					out.write(data);
				}
			} catch (Exception ignored) {
			}
			return bmp;
		} catch (Exception e) {
			String m = e.getMessage();
			lastErr = e.getClass().getSimpleName() + (m == null ? "" : ": " + (m.length() > 40 ? m.substring(0, 40) : m));
			return null;
		} finally {
			if (c != null) c.disconnect();
		}
	}

	// ------------------------------------------------------------ view
	private final class MapView extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
		private final RectF r = new RectF();
		private final Path path = new Path();
		private final GestureDetector gd;
		private final ScaleGestureDetector sd;

		MapView(Context c) {
			super(c);
			gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
				@Override
				public boolean onDown(MotionEvent e) {
					return true;
				}

				@Override
				public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
					pan(dx / sc(), dy / sc());
					return true;
				}

				@Override
				public boolean onDoubleTap(MotionEvent e) {
					zoomBy(1);
					return true;
				}

				@Override
				public void onLongPress(MotionEvent e) {
					markHere();
				}
			});
			sd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
				@Override
				public boolean onScale(ScaleGestureDetector d) {
					scaleAcc *= d.getScaleFactor();
					if (scaleAcc > 1.5f) {
						zoomBy(1);
						scaleAcc = 1f;
					} else if (scaleAcc < 0.66f) {
						zoomBy(-1);
						scaleAcc = 1f;
					}
					return true;
				}
			});
		}

		/** Screen pixels per map pixel: keeps tiles a comfortable size on any virtual screen. */
		float sc() {
			return Math.max(0.75f, Math.min(3f, Math.min(getWidth(), getHeight()) / 300f));
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			sd.onTouchEvent(e);
			if (!sd.isInProgress()) gd.onTouchEvent(e);
			return true;
		}

		@Override
		protected void onDraw(Canvas c) {
			final int w = getWidth(), h = getHeight();
			final float s = sc();
			final float ts = TILE * s;
			final float text = Math.max(11f, Math.min(h, w) * 0.045f);
			p.setStyle(Paint.Style.FILL);
			p.setColor(LAND);
			c.drawRect(0, 0, w, h, p);
			double left = cx - w / 2.0 / s, top = cy - h / 2.0 / s;
			int tx0 = (int) Math.floor(left / TILE), tx1 = (int) Math.floor((left + w / s) / TILE);
			int ty0 = (int) Math.floor(top / TILE), ty1 = (int) Math.floor((top + h / s) / TILE);
			int n = 1 << z;
			boolean drew = false;
			p.setTextSize(text * 0.7f);
			p.setTextAlign(Paint.Align.CENTER);
			for (int tx = tx0; tx <= tx1; tx++) {
				for (int ty = ty0; ty <= ty1; ty++) {
					float dx = (float) ((tx * (double) TILE - left) * s), dy = (float) ((ty * (double) TILE - top) * s);
					Bitmap b = ty < 0 || ty >= n ? null : tile(z, ((tx % n) + n) % n, ty);
					if (b != null) {
						r.set(dx, dy, dx + ts + 1, dy + ts + 1);
						c.drawBitmap(b, null, r, bp);
						drew = true;
					} else {
						p.setStyle(Paint.Style.STROKE);
						p.setColor(GRID);
						p.setStrokeWidth(1f);
						c.drawRect(dx, dy, dx + ts, dy + ts, p);
						p.setStyle(Paint.Style.FILL);
						c.drawText(z + "/" + tx + "/" + ty, dx + ts / 2, dy + ts / 2, p);
					}
				}
			}
			anyTile |= drew;
			// pins
			for (int i = 0; i < pins.length(); i++) {
				JSONArray a = pins.optJSONArray(i);
				if (a == null) continue;
				float px = (float) ((lonToX(a.optDouble(1), z) - left) * s);
				float py = (float) ((latToY(a.optDouble(0), z) - top) * s);
				if (px < -20 || py < -20 || px > w + 20 || py > h + 20) continue;
				float pr = text * 0.6f;
				p.setColor(0xFFD32F2F);
				c.drawCircle(px, py - pr * 1.6f, pr, p);
				path.reset();
				path.moveTo(px, py);
				path.lineTo(px - pr * 0.8f, py - pr * 1.2f);
				path.lineTo(px + pr * 0.8f, py - pr * 1.2f);
				path.close();
				c.drawPath(path, p);
				p.setColor(0xFFFFFFFF);
				c.drawCircle(px, py - pr * 1.6f, pr * 0.4f, p);
			}
			// centre cursor
			float mx = w / 2f, my = h / 2f, cr = text * 0.75f;
			p.setColor(0xFFFFFFFF);
			c.drawCircle(mx, my, cr, p);
			p.setColor(BLUE);
			path.reset();
			path.moveTo(mx, my - cr * 0.75f);
			path.lineTo(mx - cr * 0.6f, my + cr * 0.65f);
			path.lineTo(mx + cr * 0.6f, my + cr * 0.65f);
			path.close();
			c.drawPath(path, p);
			// HUD
			float bar = text * 1.9f;
			p.setColor(NAVY);
			c.drawRect(0, 0, w, bar, p);
			c.drawRect(0, h - bar, w, h, p);
			p.setColor(0xFFFFFFFF);
			p.setTextSize(text);
			p.setTextAlign(Paint.Align.LEFT);
			Fonts.text(c, "Maps", text * 0.5f, bar * 0.68f, p);
			p.setTextAlign(Paint.Align.RIGHT);
			Fonts.text(c, "Zoom: " + z, w - text * 0.5f, bar * 0.68f, p);
			p.setTextAlign(Paint.Align.CENTER);
			p.setTextSize(text * 0.85f);
			Fonts.text(c, String.format(Locale.US, "%.4f, %.4f", lat(), lon()) + "  " + ATTR[src()], w / 2f, h - bar * 0.32f, p);
			if (!anyTile && !drew) {
				p.setColor(0xFF0B2545);
				p.setTextSize(text * 0.9f);
				Fonts.text(c, "Loading map\u2026", w / 2f, h * 0.30f, p);
				p.setTextSize(text * 0.7f);
				Fonts.text(c, "Needs internet the first time", w / 2f, h * 0.30f + text * 1.3f, p);
				if (!lastErr.isEmpty()) Fonts.text(c, lastErr, w / 2f, h * 0.30f + text * 2.5f, p);
			}
		}
	}
}
