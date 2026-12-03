package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.List;

/**
 * Game info (year, genre, description, cover) from the official MobyGames API, using the user's own API key.
 * Stored once per game under files/game_meta and shown on the Game tools game page.
 */
public final class GameMeta {
	private static volatile boolean running;
	private static final Handler UI = new Handler(Looper.getMainLooper());

	private GameMeta() {
	}

	public static String key(Context c) {
		return PreferenceManager.getDefaultSharedPreferences(c).getString("moby_key", "").trim();
	}

	private static File dir(Context c) {
		File d = new File(c.getApplicationContext().getFilesDir(), "game_meta");
		//noinspection ResultOfMethodCallIgnored
		d.mkdirs();
		return d;
	}

	public static File cover(Context c, String game) {
		return new File(dir(c), game + ".jpg");
	}

	public static JSONObject get(Context c, String game) {
		File f = new File(dir(c), game + ".json");
		if (!f.isFile()) return null;
		try (InputStream in = new java.io.FileInputStream(f)) {
			byte[] b = new byte[(int) f.length()];
			int n = in.read(b);
			return new JSONObject(new String(b, 0, Math.max(0, n), "UTF-8"));
		} catch (Exception e) {
			return null;
		}
	}


	// ---- offline database (assets/metadata.json.gz, keyed by first 16 hex of the jar SHA-1) ----
	private static java.lang.ref.WeakReference<JSONObject> dbRef;

	public static String sha16(File f) {
		try (InputStream in = new java.io.FileInputStream(f)) {
			java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
			byte[] b = new byte[8192];
			int n;
			while ((n = in.read(b)) > 0) md.update(b, 0, n);
			StringBuilder sb = new StringBuilder();
			for (byte x : md.digest()) sb.append(String.format("%02x", x));
			return sb.substring(0, 16);
		} catch (Exception e) {
			return null;
		}
	}

	private static synchronized JSONObject loadDb(Context c) {
		JSONObject cached = dbRef == null ? null : dbRef.get();
		if (cached != null) return cached;
		File f = new File(c.getApplicationContext().getFilesDir(), "metadata.json.gz");
		try {
			long upd = 0;
			try {
				upd = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
			} catch (Exception ignored) {
			}
			if (!f.isFile() || f.lastModified() < upd) {
				File part = new File(f.getPath() + ".part");
				try (InputStream in = c.getApplicationContext().getAssets().open("metadata.json.gz");
					 FileOutputStream out = new FileOutputStream(part)) {
					byte[] b = new byte[16384];
					int n;
					while ((n = in.read(b)) > 0) out.write(b, 0, n);
				}
				if (!part.renameTo(f)) throw new java.io.IOException("rename");
				PreferenceManager.getDefaultSharedPreferences(c).edit().remove("meta_db_ver").apply();
			}
			try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
					new java.util.zip.GZIPInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f))), "UTF-8"))) {
				StringBuilder sb = new StringBuilder();
				char[] b = new char[16384];
				int n;
				while ((n = r.read(b)) > 0) sb.append(b, 0, n);
				JSONObject h = new JSONObject(sb.toString()).optJSONObject("h");
				if (h != null) dbRef = new java.lang.ref.WeakReference<>(h);
				return h;
			}
		} catch (Throwable e) {
			return null;
		}
	}

	/** Remembers the jar hash next to the installed game so it can be looked up later. */
	public static void saveHash(File appDir, String hash) {
		if (hash == null) return;
		try (FileOutputStream o = new FileOutputStream(new File(appDir, "sha1.txt"))) {
			o.write(hash.getBytes("UTF-8"));
		} catch (Exception ignored) {
		}
	}

	private static String readHash(String game) {
		try {
			File f = new File(ru.playsoftware.j2meloader.config.Config.getAppDir(), game + "/sha1.txt");
			if (!f.isFile()) return null;
			try (InputStream in = new java.io.FileInputStream(f)) {
				byte[] b = new byte[64];
				int n = in.read(b);
				return n > 0 ? new String(b, 0, n, "UTF-8").trim() : null;
			}
		} catch (Throwable e) {
			return null;
		}
	}

	/** Offline lookup by jar hash, then by exact title. Returns true when something was stored. */
	public static boolean applyLocal(Context ctx, String game, String title) {
		Context c = ctx.getApplicationContext();
		JSONObject h = loadDb(c);
		if (h == null) return false;
		JSONObject e = null;
		String hash = readHash(game);
		if (hash != null) e = h.optJSONObject(hash);
		if (e == null && title != null && !title.isEmpty()) {
			java.util.Iterator<String> it = h.keys();
			while (it.hasNext()) {
				JSONObject x = h.optJSONObject(it.next());
				if (x != null && title.equalsIgnoreCase(x.optString("t"))) {
					e = x;
					break;
				}
			}
		}
		if (e == null || e.optString("t").isEmpty()) return false;
		try {
			JSONObject out = new JSONObject();
			out.put("title", e.optString("t"));
			out.put("year", e.optString("y"));
			out.put("genres", e.optString("p"));
			String r = e.optString("r");
			out.put("description", r.isEmpty() ? "" : "Screen " + r);
			out.put("local", true);
			out.put("res", r);
			out.put("cp", e.optString("c"));
			out.put("sp", e.optString("s"));
			write(c, game, out);
			return true;
		} catch (Exception ex) {
			return false;
		}
	}


	private static String base(Context c) {
		String b = PreferenceManager.getDefaultSharedPreferences(c).getString("meta_base",
				"https://kihra09.github.io/j2me-metadata-db");
		return b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
	}

	private static boolean synced;

	/** Once per run: pulls a newer metadata.json.gz from the GitHub Pages repo when version.json changed. */
	private static synchronized void syncRemote(Context c) {
		if (synced) return;
		synced = true;
		try {
			java.net.HttpURLConnection h = (java.net.HttpURLConnection) new URL(base(c) + "/version.json").openConnection();
			h.setConnectTimeout(8000);
			h.setReadTimeout(8000);
			if (h.getResponseCode() != 200) return;
			StringBuilder sb = new StringBuilder();
			try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(h.getInputStream(), "UTF-8"))) {
				String ln;
				while ((ln = r.readLine()) != null) sb.append(ln);
			}
			String v = new JSONObject(sb.toString()).optString("version", "");
			android.content.SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(c);
			if (v.isEmpty() || v.equals(sp.getString("meta_db_ver", ""))) return;
			File tmp = new File(c.getFilesDir(), "metadata.tmp");
			saveImage(base(c) + "/metadata.json.gz", tmp);
			boolean valid = false;
			if (tmp.length() > 100000) {
				try (java.util.zip.GZIPInputStream gz = new java.util.zip.GZIPInputStream(new java.io.FileInputStream(tmp))) {
					byte[] head = new byte[8];
					valid = gz.read(head) == 8 && head[0] == '{';
				} catch (Exception ignored) {
				}
			}
			if (valid && tmp.renameTo(new File(c.getFilesDir(), "metadata.json.gz"))) {
				sp.edit().putString("meta_db_ver", v).apply();
				dbRef = null;
			} else {
				//noinspection ResultOfMethodCallIgnored
				tmp.delete();
			}
		} catch (Throwable ignored) {
		}
	}

	/** Downloads the cover and screenshot named in the offline entry from the GitHub Pages repo. */
	private static boolean fetchLocalImages(Context c, String game) {
		JSONObject m = get(c, game);
		if (m == null || !m.optBoolean("local")) return false;
		boolean any = false;
		String cp = m.optString("cp"), sp = m.optString("sp");
		if (!cp.isEmpty()) {
			File f = cover(c, game);
			if (!f.isFile()) saveImage(base(c) + "/covers/" + cp, f);
			any |= f.isFile();
		}
		if (!sp.isEmpty()) {
			File f = new File(dir(c), game + "_s1.jpg");
			if (!f.isFile()) saveImage(base(c) + "/screenshots/" + sp, f);
			any |= f.isFile();
		}
		return any;
	}

	private static long lastCall;

	/** MobyGames' free key allows one request every ten seconds: wait here so every caller stays inside the limit. */
	private static synchronized void throttle() throws InterruptedException {
		long wait = lastCall + 10500 - System.currentTimeMillis();
		if (wait > 0) Thread.sleep(wait);
		lastCall = System.currentTimeMillis();
	}

	private static String http(String u) throws Exception {
		throttle();
		HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
		c.setConnectTimeout(10000);
		c.setReadTimeout(15000);
		c.setRequestProperty("User-Agent", "ArigatoMe");
		if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
		StringBuilder sb = new StringBuilder();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
			String line;
			while ((line = r.readLine()) != null) sb.append(line).append('\n');
		}
		return sb.toString();
	}

	/** The MobyGames id of the J2ME platform, looked up once and remembered. */
	private static int j2mePlatform(Context c, String key) {
		SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(c);
		int id = p.getInt("moby_j2me", 0);
		if (id > 0) return id;
		try {
			JSONArray ps = new JSONObject(http("https://api.mobygames.com/v1/platforms?api_key="
					+ URLEncoder.encode(key, "UTF-8"))).optJSONArray("platforms");
			if (ps != null) for (int i = 0; i < ps.length(); i++) {
				String n = ps.getJSONObject(i).optString("platform_name");
				if (n.equalsIgnoreCase("J2ME") || n.toLowerCase(java.util.Locale.ROOT).startsWith("j2me")) {
					id = ps.getJSONObject(i).optInt("platform_id", 0);
					break;
				}
			}
		} catch (Exception ignored) {
		}
		if (id > 0) p.edit().putInt("moby_j2me", id).apply();
		return id;
	}

	/** Up to three screenshots of a game, saved next to its info. */
	public static List<File> shots(Context c, String game) {
		List<File> l = new java.util.ArrayList<>();
		for (int i = 1; i <= 3; i++) {
			File f = new File(dir(c), game + "_s" + i + ".jpg");
			if (f.isFile()) l.add(f);
		}
		return l;
	}

	private static void saveImage(String url, File to) {
		File part = new File(to.getPath() + ".part");
		try {
			java.net.HttpURLConnection h = (java.net.HttpURLConnection) new URL(url).openConnection();
			h.setConnectTimeout(10000);
			h.setReadTimeout(15000);
			if (h.getResponseCode() != 200) throw new java.io.IOException("http " + h.getResponseCode());
			long want = h.getContentLengthLong();
			long got = 0;
			try (InputStream in = h.getInputStream(); FileOutputStream f = new FileOutputStream(part)) {
				byte[] b = new byte[8192];
				int n;
				while ((n = in.read(b)) > 0) {
					f.write(b, 0, n);
					got += n;
				}
			}
			if (want > 0 && got != want) throw new java.io.IOException("short read");
			if (!part.renameTo(to)) throw new java.io.IOException("rename");
		} catch (Exception e) {
			//noinspection ResultOfMethodCallIgnored
			part.delete();
		}
	}

	/** Looks one game up and stores the result. Blocking: call from a thread. Returns true when something was saved. */
	public static boolean fetchNow(Context ctx, String game, String title) {
		Context c = ctx.getApplicationContext();
		String key = key(c);
		syncRemote(c);
		boolean local = applyLocal(c, game, title);
		if (local) {
			fetchLocalImages(c, game);
			return true;
		}
		if (key.isEmpty()) return false;
		try {
			int plat = j2mePlatform(c, key);
			String base = "https://api.mobygames.com/v1/games?title=" + URLEncoder.encode(title, "UTF-8")
					+ "&limit=5&format=normal&api_key=" + URLEncoder.encode(key, "UTF-8");
			JSONArray gs = new JSONObject(http(plat > 0 ? base + "&platform=" + plat : base)).optJSONArray("games");
			if ((gs == null || gs.length() == 0) && plat > 0) gs = new JSONObject(http(base)).optJSONArray("games");
			if (gs == null || gs.length() == 0) {
				if (!local) write(c, game, new JSONObject().put("none", true));
				return local;
			}
			JSONObject g = gs.getJSONObject(0);
			for (int i = 0; i < gs.length(); i++) {
				if (title.equalsIgnoreCase(gs.getJSONObject(i).optString("title"))) {
					g = gs.getJSONObject(i);
					break;
				}
			}
			JSONObject out = new JSONObject();
			out.put("title", g.optString("title"));
			out.put("url", g.optString("moby_url"));
			String desc = g.optString("description", "").replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
			out.put("description", desc.length() > 700 ? desc.substring(0, 700) + "…" : desc);
			StringBuilder genres = new StringBuilder();
			JSONArray ga = g.optJSONArray("genres");
			if (ga != null) for (int i = 0; i < ga.length(); i++) {
				if (i > 0) genres.append(", ");
				genres.append(ga.getJSONObject(i).optString("genre_name"));
			}
			out.put("genres", genres.toString());
			String year = "";
			JSONArray pa = g.optJSONArray("platforms");
			if (pa != null) for (int i = 0; i < pa.length(); i++) {
				String d = pa.getJSONObject(i).optString("first_release_date", "");
				if (d.length() >= 4 && (year.isEmpty() || d.substring(0, 4).compareTo(year) < 0)) year = d.substring(0, 4);
			}
			out.put("year", year);
			out.put("id", g.optInt("game_id", 0));
			write(c, game, out);
			JSONObject sc = g.optJSONObject("sample_cover");
			String img = sc == null ? "" : sc.optString("thumbnail_image", sc.optString("image", ""));
			if (!img.isEmpty()) {
				saveImage(img, cover(c, game));
			}
			// screenshots on the J2ME page of this game
			int gid = g.optInt("game_id", 0);
			if (gid > 0 && plat > 0) {
				try {
					JSONArray sh = new JSONObject(http("https://api.mobygames.com/v1/games/" + gid + "/platforms/" + plat
							+ "/screenshots?api_key=" + URLEncoder.encode(key, "UTF-8"))).optJSONArray("screenshots");
					for (int i = 0; sh != null && i < Math.min(3, sh.length()); i++) {
						String u = sh.getJSONObject(i).optString("thumbnail_image", sh.getJSONObject(i).optString("image", ""));
						if (!u.isEmpty()) saveImage(u, new File(dir(c), game + "_s" + (i + 1) + ".jpg"));
					}
				} catch (Exception ignored) {
				}
			}
			return true;
		} catch (Exception e) {
			return local;
		}
	}

	private static void write(Context c, String game, JSONObject o) throws Exception {
		try (FileOutputStream f = new FileOutputStream(new File(dir(c), game + ".json"))) {
			f.write(o.toString().getBytes("UTF-8"));
		}
	}

	public static void fetch(final Context ctx, final String game, final String title, final MiniApps.Host host, final Runnable done) {
		host.toast("Looking up…");
		new Thread(() -> {
			final boolean ok = fetchNow(ctx, game, title);
			UI.post(() -> {
				host.toast(ok ? "Info saved" : "Not found");
				if (done != null) done.run();
			});
		}, "meta-one").start();
	}

	/** Every game that has no info yet, paced to the MobyGames rate limit. */
	public static void fetchAll(final Context ctx, final List<String[]> games, final MiniApps.Host host) {
		if (running) {
			host.toast("Already running");
			return;
		}
		running = true;
		host.toast("Fetching info in the background…");
		new Thread(() -> {
			int ok = 0, total = 0;
			JSONObject keepDb = loadDb(ctx.getApplicationContext());
			try {
				for (String[] g : games) {
					JSONObject have = get(ctx, g[0]);
					boolean needImg = have != null && have.optBoolean("local") && !have.optString("cp").isEmpty()
							&& !cover(ctx.getApplicationContext(), g[0]).isFile();
					if (have != null && !needImg) continue;
					total++;
					if (fetchNow(ctx, g[0], g[1])) ok++;
				}
				if (keepDb == null) ok += 0;
			} finally {
				running = false;
			}
			final String msg = "Game info: " + ok + " of " + total + " found";
			UI.post(() -> host.toast(msg));
		}, "meta-all").start();
	}
}
