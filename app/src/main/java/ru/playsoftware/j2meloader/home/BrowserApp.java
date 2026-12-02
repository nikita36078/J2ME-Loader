package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Mini-style browser: red title bar, speed dial, reflowed pages, number-key shortcuts. */
final class BrowserApp extends MiniApps.App {
	private static final int RED = 0xFFCC1020;
	private static final String[][] DEFAULTS = {
			{"Search", "https://duckduckgo.com/lite/"}, {"Wikipedia", "https://en.m.wikipedia.org/"},
			{"News", "https://lite.cnn.com/"}, {"Weather", "https://wttr.in/?0"},
			{"Maps", "https://m.openstreetmap.org/"}, {"Video", "https://m.youtube.com/"},
			{"Mail", "https://mail.google.com/mail/mu/"}, {"Social", "https://mbasic.facebook.com/"},
			{"Games", "https://www.crazygames.com/"}};

	private final TextView bar, foot;
	private final View progress;
	private final FrameLayout body;
	private final WebView web;
	private final ScrollView dialScroll;
	private final LinearLayout dial;
	private final List<TextView> tiles = new ArrayList<>();
	private JSONArray marks;
	private int sel;
	private boolean home = true, mini, images;
	private int loadPct;

	@android.annotation.SuppressLint("SetJavaScriptEnabled")
	BrowserApp(Context c, MiniApps.Host h) {
		super(c, h);
		post(() -> {
			if (MiniApps.pendingUrl != null) {
				String u = MiniApps.pendingUrl;
				MiniApps.pendingUrl = null;
				load(u);
			}
		});
		mini = sp.getBoolean("web_mini", true);
		images = sp.getBoolean("web_images", true);
		try {
			marks = new JSONArray(sp.getString("web_marks", ""));
		} catch (Exception e) {
			marks = new JSONArray();
		}
		if (marks.length() == 0) {
			for (String[] d : DEFAULTS) {
				try {
					marks.put(new JSONObject().put("t", d[0]).put("u", d[1]));
				} catch (Exception ignored) {
				}
			}
			saveMarks();
		}
		LinearLayout col = new LinearLayout(c);
		col.setOrientation(LinearLayout.VERTICAL);
		bar = tv("", 1f, true);
		bar.setTextColor(0xFFFFFFFF);
		bar.setBackgroundColor(RED);
		bar.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(14), ru.playsoftware.j2meloader.util.Fonts.u(8), ru.playsoftware.j2meloader.util.Fonts.u(14), ru.playsoftware.j2meloader.util.Fonts.u(8));
		bar.setSingleLine(true);
		bar.setEllipsize(android.text.TextUtils.TruncateAt.END);
		bar.setOnClickListener(v -> goTo());
		col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
		progress = new View(c);
		progress.setBackgroundColor(0xFFFFFFFF);
		LinearLayout pw = new LinearLayout(c);
		pw.setBackgroundColor(0xFF7A0912);
		pw.addView(progress, new LinearLayout.LayoutParams(0, 4));
		col.addView(pw, new LinearLayout.LayoutParams(-1, 4));
		body = new FrameLayout(c);
		col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
		foot = tv("", 0.75f, false);
		foot.setSingleLine(true);
		foot.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
		foot.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(14), ru.playsoftware.j2meloader.util.Fonts.u(4), ru.playsoftware.j2meloader.util.Fonts.u(14), ru.playsoftware.j2meloader.util.Fonts.u(4));
		foot.setBackgroundColor(0xFFE8E8E8);
		foot.setTextColor(0xFF333333);
		col.addView(foot, new LinearLayout.LayoutParams(-1, -2));
		addView(col, new LayoutParams(-1, -1));

		web = new WebView(c);
		web.setFocusable(true);
		web.setFocusableInTouchMode(true);
		web.setWebViewClient(new WebViewClient() {
			@Override
			public void onPageStarted(WebView v, String url, Bitmap icon) {
				foot.setText(url);
				loadPct = 5;
				setProgress();
			}

			@Override
			public void onPageFinished(WebView v, String url) {
				loadPct = 100;
				setProgress();
				foot.setText(url);
			}
		});
		web.setWebChromeClient(new WebChromeClient() {
			@Override
			public void onProgressChanged(WebView v, int p) {
				loadPct = p;
				setProgress();
			}

			@Override
			public void onReceivedTitle(WebView v, String t) {
				if (!home) bar.setText(t);
			}
		});
		applySettings();

		dialScroll = new ScrollView(c);
		dial = new LinearLayout(c);
		dial.setOrientation(LinearLayout.VERTICAL);
		dial.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(12), ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(12));
		dialScroll.addView(dial, new LayoutParams(-1, -2));
		showDial();
	}

	@android.annotation.SuppressLint("SetJavaScriptEnabled")
	private void applySettings() {
		WebSettings s = web.getSettings();
		s.setJavaScriptEnabled(!mini);
		s.setDomStorageEnabled(!mini);
		s.setLoadsImagesAutomatically(images);
		s.setBlockNetworkImage(!images);
		s.setBuiltInZoomControls(!mini);
		s.setDisplayZoomControls(false);
		s.setUseWideViewPort(!mini);
		s.setLoadWithOverviewMode(!mini);
		s.setLayoutAlgorithm(mini ? WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING : WebSettings.LayoutAlgorithm.NORMAL);
		s.setUserAgentString(mini
				? "Mozilla/5.0 (Linux; U; Android 4.0; en-us) AppleWebKit/534.30 (KHTML, like Gecko) Version/4.0 Mobile Safari/534.30"
				: null);
	}

	private void setProgress() {
		int w = getWidth() * Math.max(0, Math.min(100, loadPct)) / 100;
		LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) progress.getLayoutParams();
		lp.width = loadPct >= 100 ? 0 : w;
		progress.setLayoutParams(lp);
	}

	private void saveMarks() {
		sp.edit().putString("web_marks", marks.toString()).apply();
	}

	// ------------------------------------------------------------ speed dial
	private void showDial() {
		home = true;
		body.removeAllViews();
		body.addView(dialScroll, new FrameLayout.LayoutParams(-1, -1));
		bar.setText("Mini Browser");
		foot.setText("1-9 open • 0 address");
		dial.removeAllViews();
		tiles.clear();
		int n = Math.min(marks.length(), 12);
		LinearLayout row = null;
		for (int i = 0; i < n; i++) {
			if (i % 3 == 0) {
				row = new LinearLayout(getContext());
				dial.addView(row, new LinearLayout.LayoutParams(-1, -2));
			}
			final int idx = i;
			JSONObject o = marks.optJSONObject(i);
			String t = o.optString("t");
			TextView tile = tv((i + 1) + "\n" + (t.isEmpty() ? o.optString("u") : t), 0.85f, true);
			tile.setGravity(Gravity.CENTER);
			tile.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(4), ru.playsoftware.j2meloader.util.Fonts.u(22), ru.playsoftware.j2meloader.util.Fonts.u(4), ru.playsoftware.j2meloader.util.Fonts.u(22));
			tile.setSingleLine(false);
			tile.setMaxLines(3);
			tile.setOnClickListener(v -> {
				sel = idx;
				open(idx);
			});
			tiles.add(tile);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
			lp.setMargins(ru.playsoftware.j2meloader.util.Fonts.u(5), ru.playsoftware.j2meloader.util.Fonts.u(5), ru.playsoftware.j2meloader.util.Fonts.u(5), ru.playsoftware.j2meloader.util.Fonts.u(5));
			row.addView(tile, lp);
		}
		if (sel >= tiles.size()) sel = 0;
		paint();
		web.stopLoading();
	}

	private void paint() {
		for (int i = 0; i < tiles.size(); i++) {
			TextView t = tiles.get(i);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(8f);
			g.setColor(i == sel ? RED : 0xFF3A3A3A);
			g.setStroke(2, i == sel ? 0xFFFFFFFF : 0xFF666666);
			t.setBackground(g);
			t.setTextColor(0xFFFFFFFF);
		}
	}

	private void open(int i) {
		JSONObject o = marks.optJSONObject(i);
		if (o != null) load(o.optString("u"));
	}

	private void load(String url) {
		if (home) {
			home = false;
			body.removeAllViews();
			body.addView(web, new FrameLayout.LayoutParams(-1, -1));
		}
		bar.setText("Loading…");
		web.loadUrl(url);
		web.requestFocus();
	}

	private void goTo() {
		MiniApps.input(getContext(), "Go to", home ? "" : String.valueOf(web.getUrl()), false, s -> {
			if (s.isEmpty()) return;
			boolean url = (s.contains(".") || s.startsWith("http")) && !s.contains(" ");
			load(url ? (s.startsWith("http") ? s : "http://" + s)
					: "https://duckduckgo.com/lite/?q=" + Uri.encode(s));
		});
	}

	// ------------------------------------------------------------ keys
	@Override
	public String optionsLabel() {
		return "Options";
	}

	@Override
	public void onOptions() {
		String[] items = {"Go to", "Speed dial", "Back", "Forward", "Reload", "Save as speed dial",
				"Remove speed dial", mini ? "Mode: Mini (fast)" : "Mode: Full (scripts)",
				images ? "Images: on" : "Images: off", "Text size", "Compose e-mail"};
		host.pick("Browser", items, w -> {
			switch (w) {
				case 0: goTo(); break;
				case 1: showDial(); break;
				case 2: back(); break;
				case 3: if (!home && web.canGoForward()) web.goForward(); break;
				case 4: if (!home) web.reload(); break;
				case 5:
					if (!home && web.getUrl() != null) {
						try {
							marks.put(new JSONObject().put("t", String.valueOf(web.getTitle())).put("u", web.getUrl()));
						} catch (Exception ignored) {
						}
						saveMarks();
						host.toast("Saved");
					}
					break;
				case 6:
					if (home && sel < marks.length()) {
						marks.remove(sel);
						saveMarks();
						showDial();
					}
					break;
				case 7:
					mini = !mini;
					sp.edit().putBoolean("web_mini", mini).apply();
					applySettings();
					if (!home) web.reload();
					host.toast(mini ? "Mini mode" : "Full mode");
					break;
				case 8:
					images = !images;
					sp.edit().putBoolean("web_images", images).apply();
					applySettings();
					if (!home) web.reload();
					break;
				case 9:
					host.pick("Text size", new String[]{"Small", "Normal", "Large", "Huge"}, i -> {
						web.getSettings().setTextZoom(new int[]{80, 100, 130, 170}[i]);
					});
					break;
				default:
					try {
						getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_SENDTO,
								Uri.parse("mailto:")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
					} catch (Exception e) {
						host.toast("No e-mail app");
					}
			}
		});
	}

	@Override
	public boolean onBack() {
		if (home) return false;
		back();
		return true;
	}

	private void back() {
		if (!home && web.canGoBack()) web.goBack();
		else if (!home) showDial();
	}

	private void key(int code) {
		web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
		web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
	}

	@Override
	public void onMove(int dRow, int dCol) {
		if (home) {
			if (tiles.isEmpty()) return;
			sel = Math.max(0, Math.min(tiles.size() - 1, sel + dCol + dRow * 3));
			paint();
		} else {
			if (dRow < 0) key(KeyEvent.KEYCODE_DPAD_UP);
			else if (dRow > 0) key(KeyEvent.KEYCODE_DPAD_DOWN);
			else if (dCol < 0) key(KeyEvent.KEYCODE_DPAD_LEFT);
			else if (dCol > 0) key(KeyEvent.KEYCODE_DPAD_RIGHT);
		}
	}

	@Override
	public void onOk() {
		if (home) open(sel);
		else key(KeyEvent.KEYCODE_DPAD_CENTER);
	}

	@Override
	public void onNumber(int n) {
		if (home) {
			if (n >= 1 && n <= tiles.size()) {
				sel = n - 1;
				paint();
				open(sel);
			} else if (n == 0) {
				goTo();
			}
			return;
		}
		switch (n) {
			case 0: goTo(); break;
			case 1: showDial(); break;
			case 2: web.pageUp(false); break;
			case 8: web.pageDown(false); break;
			case 4: web.scrollBy(-web.getWidth() / 2, 0); break;
			case 6: web.scrollBy(web.getWidth() / 2, 0); break;
			case 5: key(KeyEvent.KEYCODE_DPAD_CENTER); break;
			case 3: if (web.canGoForward()) web.goForward(); break;
			case 7: back(); break;
			case 9: web.reload(); break;
			default: break;
		}
	}

	@Override
	public void onTab(int dir) {
		if (!home) {
			if (dir < 0) web.pageUp(true);
			else web.pageDown(true);
		}
	}

	@Override
	public void onClose() {
		web.stopLoading();
		web.destroy();
	}
}
