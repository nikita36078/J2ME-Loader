package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.util.PhoneStore;

/** Game store: a list of free-to-share games kept in the project's GitHub repo, or any direct .jar link. */
final class GameStoreApp extends MoreApps.ListApp {
	private static final String BASE = "https://raw.githubusercontent.com/Kihra09/ArigatoMe/main/store/";
	private final Handler ui = new Handler(Looper.getMainLooper());
	/** file, title, category, author, licence, size in KB */
	private final List<String[]> items = new ArrayList<>();
	private boolean busy;

	GameStoreApp(Context c, MiniApps.Host h) {
		super(c, h);
		setRows(single("Loading the game list..."));
		load();
	}

	private static List<String> single(String s) {
		List<String> l = new ArrayList<>();
		l.add(s);
		return l;
	}

	private void load() {
		new Thread(() -> {
			final List<String[]> got = new ArrayList<>();
			boolean ok = true;
			try {
				String[] lines = new String(fetch(BASE + "index.txt"), "UTF-8").split("\\r?\\n");
				for (String l : lines) {
					if (l.trim().isEmpty() || l.startsWith("#")) continue;
					String[] f = l.split("\\|", -1);
					if (f.length >= 5 && f[0].trim().matches("[A-Za-z0-9_. -]+\\.jar")) got.add(f);
				}
			} catch (Throwable t) {
				ok = false;
			}
			final boolean reached = ok;
			ui.post(() -> {
				items.clear();
				items.addAll(got);
				show(reached);
			});
		}, "StoreList").start();
	}

	private void show(boolean reached) {
		List<String> rows = new ArrayList<>();
		rows.add("Download from a link\nPaste a direct .jar link. Only use games you may share or own.");
		for (String[] g : items) {
			String size = g.length > 5 && !g[5].trim().isEmpty() ? " · " + g[5].trim() + " KB" : "";
			rows.add(g[1].trim() + "\n" + g[2].trim() + " · " + g[3].trim() + " · " + g[4].trim() + size);
		}
		if (!reached) rows.add("Could not reach the game list\nCheck your connection and open the store again.");
		else if (items.isEmpty()) rows.add("No games listed yet\nFree games will appear here once they are added.");
		setRows(rows);
	}

	@Override
	public void onOk() {
		if (busy) {
			host.toast("Please wait, downloading...");
			return;
		}
		if (sel == 0) {
			MiniApps.input(getContext(), "Direct .jar link", "https://", false, url -> {
				String u = url.trim();
				String name = u.substring(u.lastIndexOf('/') + 1).split("[?#]")[0];
				if (!u.startsWith("https://") || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) {
					host.toast("Needs a https link ending in .jar");
					return;
				}
				download(u, name.replaceAll("[^A-Za-z0-9_. -]", "_"));
			});
			return;
		}
		if (sel - 1 >= 0 && sel - 1 < items.size()) {
			final String[] g = items.get(sel - 1);
			host.confirm("Download", "Download " + g[1].trim() + " (" + g[4].trim() + ")?",
					() -> download(BASE + g[0].trim().replace(" ", "%20"), g[0].trim()));
		}
	}

	private void download(final String url, final String file) {
		busy = true;
		host.toast("Downloading " + file + "...");
		new Thread(() -> {
			String err = null;
			try {
				byte[] data = fetch(url);
				if (data.length < 4 || data[0] != 'P' || data[1] != 'K') throw new java.io.IOException("not a jar file");
				File out = new File(PhoneStore.dir(PhoneStore.RECEIVED), file);
				try (FileOutputStream os = new FileOutputStream(out)) {
					os.write(data);
				}
			} catch (Throwable t) {
				err = "Download failed";
			}
			final String e = err;
			ui.post(() -> {
				busy = false;
				if (e != null) {
					host.toast(e);
				} else {
					host.toast(file + " downloaded. Installing...");
					host.importGames();
				}
			});
		}, "StoreDownload").start();
	}

	private static byte[] fetch(String url) throws Exception {
		java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
		h.setConnectTimeout(10000);
		h.setReadTimeout(30000);
		try {
			if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP " + h.getResponseCode());
			try (InputStream in = h.getInputStream()) {
				ByteArrayOutputStream bo = new ByteArrayOutputStream();
				byte[] buf = new byte[8192];
				int n;
				while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
				return bo.toByteArray();
			}
		} finally {
			h.disconnect();
		}
	}

	@Override
	public String optionsLabel() {
		return null;
	}
}
