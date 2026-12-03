package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.Intent;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.SystemClock;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small leaf apps of the Series 40 folders. */
final class NewApps {
	private NewApps() {
	}

	private static final long STARTED = SystemClock.elapsedRealtime();

	static MiniApps.App create(int id, Context c, MiniApps.Host h) {
		switch (id) {
			case MenuGridView.MMS:
				return new Links(c, h, new String[]{"New multimedia message", "Open messaging app"}, new Runnable[]{
						() -> start(c, h, new Intent(Intent.ACTION_SENDTO, Uri.parse("mms:"))),
						() -> start(c, h, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))});
			case MenuGridView.CHAT:
				return new Links(c, h, new String[]{"Open chat"}, new Runnable[]{
						() -> web(h, "https://m.facebook.com/messages")});
			case MenuGridView.CALLS:
				return new Links(c, h, new String[]{"Dialled calls", "Received calls", "Missed calls"}, new Runnable[]{
						() -> callLog(c, h), () -> callLog(c, h), () -> callLog(c, h)});
			case MenuGridView.DURATION:
				return new Durations(c, h);
			case MenuGridView.DATA:
				return new DataCounter(c, h);
			case MenuGridView.GROUPS:
				return new Groups(c, h);
			case MenuGridView.SPEED:
				return new Speed(c, h);
			case MenuGridView.BOOKMARKS:
				return new Bookmarks(c, h);
			case MenuGridView.GAMEASSIST:
				return new GameApps.Assistant(c, h);
			case MenuGridView.GAMEGALLERY:
				return new GameApps.Gallery(c, h);
			case MenuGridView.PHONES:
				return new PhonesApp(c, h);
			case MenuGridView.STORE:
				return new Store(c, h);
			default:
				return new Store(c, h);
		}
	}

	static void start(Context c, MiniApps.Host h, Intent i) {
		try {
			c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
		} catch (Exception e) {
			h.toast("Not available");
		}
	}

	static void web(MiniApps.Host h, String url) {
		MiniApps.pendingUrl = url;
		h.openApp(MenuGridView.INTERNET);
	}

	static void callLog(Context c, MiniApps.Host h) {
		start(c, h, new Intent(Intent.ACTION_VIEW).setType("vnd.android.cursor.dir/calls"));
	}

	private static String hms(long ms) {
		long s = ms / 1000;
		return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
	}

	private static String size(long b) {
		if (b < 1024) return b + " B";
		if (b < 1048576) return (b / 1024) + " kB";
		return String.format(Locale.US, "%.1f MB", b / 1048576f);
	}

	static class Links extends MoreApps.ListApp {
		private final Runnable[] acts;

		Links(Context c, MiniApps.Host h, String[] labels, Runnable[] acts) {
			super(c, h);
			this.acts = acts;
			List<String> l = new ArrayList<>();
			for (String s : labels) l.add(s);
			setRows(l);
		}

		@Override
		public void onOk() {
			if (sel >= 0 && sel < acts.length) acts[sel].run();
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}

	static final class Durations extends MoreApps.ListApp {
		Durations(Context c, MiniApps.Host h) {
			super(c, h);
			List<String> l = new ArrayList<>();
			l.add("Phone on time\n" + hms(SystemClock.elapsedRealtime()));
			l.add("This session\n" + hms(SystemClock.elapsedRealtime() - STARTED));
			l.add("Open call log");
			setRows(l);
		}

		@Override
		public void onOk() {
			if (sel == 2) callLog(getContext(), host);
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}

	static final class DataCounter extends MoreApps.ListApp {
		DataCounter(Context c, MiniApps.Host h) {
			super(c, h);
			draw();
		}

		private void draw() {
			long rx = Math.max(0, TrafficStats.getTotalRxBytes() - sp.getLong("data_rx0", 0));
			long tx = Math.max(0, TrafficStats.getTotalTxBytes() - sp.getLong("data_tx0", 0));
			long mrx = Math.max(0, TrafficStats.getMobileRxBytes() - sp.getLong("data_mrx0", 0));
			long mtx = Math.max(0, TrafficStats.getMobileTxBytes() - sp.getLong("data_mtx0", 0));
			List<String> l = new ArrayList<>();
			l.add("Sent (all)\n" + size(tx));
			l.add("Received (all)\n" + size(rx));
			l.add("Sent (mobile)\n" + size(mtx));
			l.add("Received (mobile)\n" + size(mrx));
			setRows(l);
		}

		@Override
		public void onOk() {
		}

		@Override
		public String optionsLabel() {
			return "Clear";
		}

		@Override
		public void onOptions() {
			host.confirm("Clear counters?", "Reset all data counters", () -> {
				sp.edit().putLong("data_rx0", TrafficStats.getTotalRxBytes()).putLong("data_tx0", TrafficStats.getTotalTxBytes())
						.putLong("data_mrx0", TrafficStats.getMobileRxBytes()).putLong("data_mtx0", TrafficStats.getMobileTxBytes()).apply();
				draw();
			});
		}
	}

	static final class Groups extends MoreApps.ListApp {
		private JSONArray g;

		Groups(Context c, MiniApps.Host h) {
			super(c, h);
			try {
				g = new JSONArray(sp.getString("groups_json", "[\"Family\",\"Friends\",\"VIP\",\"Other\"]"));
			} catch (Exception e) {
				g = new JSONArray();
			}
			draw();
		}

		private void save() {
			sp.edit().putString("groups_json", g.toString()).apply();
		}

		private void draw() {
			List<String> l = new ArrayList<>();
			for (int i = 0; i < g.length(); i++) l.add(g.optString(i));
			if (l.isEmpty()) l.add("No groups. Options > Add");
			setRows(l);
		}

		@Override
		public void onOk() {
			onOptions();
		}

		@Override
		public void onOptions() {
			host.pick("Groups", new String[]{"Add group", "Rename", "Delete"}, w -> {
				if (w == 0) {
					MiniApps.input(getContext(), "Group name", "", false, s -> {
						if (s.isEmpty()) return;
						g.put(s);
						save();
						draw();
					});
				} else if (sel < g.length()) {
					if (w == 1) {
						MiniApps.input(getContext(), "Rename", g.optString(sel), false, s -> {
							try {
								g.put(sel, s);
							} catch (Exception ignored) {
							}
							save();
							draw();
						});
					} else {
						JSONArray n = new JSONArray();
						for (int i = 0; i < g.length(); i++) if (i != sel) n.put(g.opt(i));
						g = n;
						save();
						draw();
					}
				}
			});
		}
	}

	static final class Speed extends MoreApps.ListApp {
		Speed(Context c, MiniApps.Host h) {
			super(c, h);
			draw();
		}

		private void draw() {
			List<String> l = new ArrayList<>();
			l.add("1  Voice mailbox");
			for (int i = 2; i <= 9; i++) {
				String n = sp.getString("speed_" + i, "");
				l.add(i + "  " + (n.isEmpty() ? "(not assigned)" : n));
			}
			setRows(l);
		}

		@Override
		public void onOk() {
			int k = sel + 1;
			if (k < 2) return;
			String n = sp.getString("speed_" + k, "");
			if (n.isEmpty()) onOptions();
			else start(getContext(), host, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))));
		}

		@Override
		public void onOptions() {
			final int k = sel + 1;
			if (k < 2) return;
			MiniApps.input(getContext(), "Number for key " + k, sp.getString("speed_" + k, ""), false, s -> {
				sp.edit().putString("speed_" + k, s).apply();
				draw();
			});
		}

		@Override
		public String optionsLabel() {
			return "Assign";
		}
	}

	static final class Bookmarks extends MoreApps.ListApp {
		private JSONArray marks;

		Bookmarks(Context c, MiniApps.Host h) {
			super(c, h);
			try {
				marks = new JSONArray(sp.getString("web_marks", "[]"));
			} catch (Exception e) {
				marks = new JSONArray();
			}
			List<String> l = new ArrayList<>();
			for (int i = 0; i < marks.length(); i++) l.add(marks.optJSONObject(i).optString("t"));
			if (l.isEmpty()) l.add("No bookmarks. Open the browser first.");
			setRows(l);
		}

		@Override
		public void onOk() {
			if (sel < marks.length()) web(host, marks.optJSONObject(sel).optString("u"));
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}

	static final class Store extends MoreApps.ListApp {
		Store(Context c, MiniApps.Host h) {
			super(c, h);
			List<String> l = new ArrayList<>();
			l.add("Store\nThis service has been discontinued and is no longer available.");
			l.add("Get games\nSave .jar or .jad files to the Games folder to install them.");
			setRows(l);
		}

		@Override
		public void onOk() {
			if (sel == 1) host.openApp(MenuGridView.GAMES);
		}

		@Override
		public String optionsLabel() {
			return null;
		}
	}
}
