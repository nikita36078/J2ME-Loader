package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.PhoneStore;

/** The phone's Settings: the same thirteen entries as the real phone, with sub-lists. */
final class SettingsApp extends MiniApps.App {
	private static final class Row {
		final String label;
		final Supplier<String> value;
		final Runnable act;

		Row(String l, Supplier<String> v, Runnable a) {
			label = l;
			value = v;
			act = a;
		}
	}

	private static final class Page {
		final String title;
		final Supplier<List<Row>> rows;
		int sel, top;

		Page(String t, Supplier<List<Row>> r) {
			title = t;
			rows = r;
		}
	}

	private final List<Page> stack = new ArrayList<>();
	private final TextView head;
	private final LinearLayout box;
	private final ScrollView sv;
	private List<Row> cur = new ArrayList<>();
	private final List<TextView> views = new ArrayList<>();
	private final MainActivity act;

	SettingsApp(Context c, MiniApps.Host h) {
		super(c, h);
		act = (MainActivity) c;
		LinearLayout col = new LinearLayout(c);
		col.setOrientation(LinearLayout.VERTICAL);
		head = tv("Settings", 1.1f, true);
		head.setTextColor(Brand.titleFg());
		head.setBackgroundColor(Brand.cur().title);
		head.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(16), ru.playsoftware.j2meloader.util.Fonts.u(12), ru.playsoftware.j2meloader.util.Fonts.u(16), ru.playsoftware.j2meloader.util.Fonts.u(12));
		col.addView(head, new LinearLayout.LayoutParams(-1, -2));
		sv = new ScrollView(c);
		box = new LinearLayout(c);
		box.setOrientation(LinearLayout.VERTICAL);
		sv.addView(box, new LayoutParams(-1, -2));
		col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
		addView(col, new LayoutParams(-1, -1));
		String pend = MiniApps.pendingPage;
		MiniApps.pendingPage = null;
		Page first = null;
		if (pend != null) {
			switch (pend) {
				case "Phone settings": first = phonePage(); break;
				case "Sync and backup": first = backup(); break;
				case "Date and time": first = dateTime(); break;
				case "Display": first = display(); break;
				case "Emulator settings": first = emulatorPage(); break;
				default: break;
			}
		}
		push(first != null ? first : root());
	}

	// ------------------------------------------------------------ plumbing
	private void push(Page p) {
		stack.add(p);
		show();
	}

	private void show() {
		Page p = stack.get(stack.size() - 1);
		head.setText(p.title);
		cur = p.rows.get();
		box.removeAllViews();
		views.clear();
		for (int i = 0; i < cur.size(); i++) {
			final int idx = i;
			Row r = cur.get(i);
			LinearLayout line = new LinearLayout(getContext());
			line.setOrientation(LinearLayout.HORIZONTAL);
			line.setGravity(Gravity.CENTER_VERTICAL);
			line.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(12), ru.playsoftware.j2meloader.util.Fonts.u(10), ru.playsoftware.j2meloader.util.Fonts.u(12), ru.playsoftware.j2meloader.util.Fonts.u(10));
			android.widget.ImageView iv = new android.widget.ImageView(getContext());
			iv.setImageResource(iconFor(r.label));
			int isz = (int) (ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 2.1f);
			line.addView(iv, new LinearLayout.LayoutParams(isz, isz));
			LinearLayout tb = new LinearLayout(getContext());
			tb.setOrientation(LinearLayout.VERTICAL);
			tb.setPadding(ru.playsoftware.j2meloader.util.Fonts.u(14), 0, 0, 0);
			line.addView(tb, new LinearLayout.LayoutParams(0, -2, 1f));
			TextView t = tv(r.label, 1f, false);
			tb.addView(t);
			String v = r.value == null ? null : r.value.get();
			if (v != null && !v.isEmpty()) {
				TextView s = tv(v, 0.8f, false);
				s.setAlpha(0.7f);
				tb.addView(s);
			}
			line.setOnClickListener(x -> {
				p.sel = idx;
				paint();
				run(r);
			});
			views.add(t);
			box.addView(line, new LinearLayout.LayoutParams(-1, -2));
		}
		p.sel = Math.max(0, Math.min(cur.size() - 1, p.sel));
		paint();
	}

	private void run(Row r) {
		if (r.act != null) r.act.run();
	}

	private void refresh() {
		show();
	}

	private void paint() {
		Page p = stack.get(stack.size() - 1);
		for (int i = 0; i < box.getChildCount(); i++) {
			boolean on = i == p.sel;
			LinearLayout l = (LinearLayout) box.getChildAt(i);
			l.setBackgroundColor(on ? Brand.cur().hi : 0);
			LinearLayout tb = (LinearLayout) l.getChildAt(1);
			for (int k = 0; k < tb.getChildCount(); k++) {
				((TextView) tb.getChildAt(k)).setTextColor(on ? Brand.selFg() : Brand.fg());
			}
		}
		final android.view.View v = box.getChildAt(p.sel);
		if (v != null) sv.post(() -> sv.smoothScrollTo(0, Math.max(0, v.getTop() - sv.getHeight() / 3)));
	}

	@Override
	public void onMove(int dRow, int dCol) {
		int d = dRow != 0 ? dRow : dCol;
		Page p = stack.get(stack.size() - 1);
		if (cur.isEmpty() || d == 0) return;
		p.sel = Math.max(0, Math.min(cur.size() - 1, p.sel + d));
		paint();
	}

	@Override
	public void onOk() {
		Page p = stack.get(stack.size() - 1);
		if (p.sel >= 0 && p.sel < cur.size()) run(cur.get(p.sel));
	}

	@Override
	public void onNumber(int n) {
		if (n >= 1 && n <= cur.size()) {
			stack.get(stack.size() - 1).sel = n - 1;
			paint();
			run(cur.get(n - 1));
		}
	}

	@Override
	public String optionsLabel() {
		return "Select";
	}

	@Override
	public void onOptions() {
		onOk();
	}

	@Override
	public boolean onBack() {
		if (stack.size() > 1) {
			stack.remove(stack.size() - 1);
			show();
			return true;
		}
		return false;
	}

	// ------------------------------------------------------------ helpers
	private static int iconFor(String label) {
		String l = label.toLowerCase(Locale.ROOT);
		if (l.contains("profile")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_profiles;
		if (l.contains("tone")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_tones;
		if (l.contains("ring")) return ru.playsoftware.j2meloader.R.drawable.ic_set_sound;
		if (l.contains("sound")) return ru.playsoftware.j2meloader.R.drawable.ic_set_sound;
		if (l.contains("vibrat")) return ru.playsoftware.j2meloader.R.drawable.ic_set_vibrate;
		if (l.contains("wallpaper")) return ru.playsoftware.j2meloader.R.drawable.ic_set_wallpaper;
		if (l.contains("theme")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_theme;
		if (l.contains("font")) return ru.playsoftware.j2meloader.R.drawable.ic_set_text;
		if (l.contains("home screen")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_homescreen;
		if (l.contains("main menu")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_folder_apps;
		if (l.contains("display")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_display;
		if (l.contains("date")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_time;
		if (l.contains("time")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_time;
		if (l.contains("clock")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_time;
		if (l.contains("shortcut")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_shortcuts;
		if (l.contains("backup")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_sync;
		if (l.contains("sync")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_sync;
		if (l.contains("connect")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_connect;
		if (l.contains("bluetooth")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_connect;
		if (l.contains("call")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_calls;
		if (l.contains("phone")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_phone;
		if (l.contains("enhance")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_enhance;
		if (l.contains("config")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_config;
		if (l.contains("security")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_security;
		if (l.contains("lock")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_security;
		if (l.contains("code")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_security;
		if (l.contains("restore")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_restore;
		if (l.contains("reset")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_restore;
		if (l.contains("factory")) return ru.playsoftware.j2meloader.R.drawable.ic_menu_restore;
		if (l.contains("screen")) return ru.playsoftware.j2meloader.R.drawable.ic_set_screen;
		if (l.contains("language")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_translate;
		if (l.contains("storage")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_folder;
		if (l.contains("folder")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_folder;
		if (l.contains("key")) return ru.playsoftware.j2meloader.R.drawable.ic_set_keypad;
		if (l.contains("navigation")) return ru.playsoftware.j2meloader.R.drawable.ic_set_keypad;
		if (l.contains("light")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_keep_screen_on;
		if (l.contains("import")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_backup;
		if (l.contains("export")) return ru.playsoftware.j2meloader.R.drawable.ic_setting_backup;
		return ru.playsoftware.j2meloader.R.drawable.ic_set_icon;
	}

	private Row row(String l, Supplier<String> v, Runnable a) {
		return new Row(l, v, a);
	}

	private Row sub(String l, Supplier<Page> p) {
		return new Row(l, null, () -> push(p.get()));
	}

	private Row toggle(String l, String key, boolean def) {
		return new Row(l, () -> sp.getBoolean(key, def) ? "On" : "Off", () -> {
			sp.edit().putBoolean(key, !sp.getBoolean(key, def)).apply();
			refresh();
		});
	}

	private Row choice(String l, String key, String[] names, String[] vals, String def) {
		return new Row(l, () -> {
			String cur = sp.getString(key, def);
			for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) return names[i];
			return cur;
		}, () -> host.pick(l, names, i -> {
			sp.edit().putString(key, vals[i]).apply();
			refresh();
		}));
	}

	private Row number(String l, String key, String[] names, int[] vals, int def, Runnable after) {
		return new Row(l, () -> {
			int cur = sp.getInt(key, def);
			for (int i = 0; i < vals.length; i++) if (vals[i] == cur) return names[i];
			return String.valueOf(cur);
		}, () -> host.pick(l, names, i -> {
			sp.edit().putInt(key, vals[i]).apply();
			if (after != null) after.run();
			refresh();
		}));
	}

	private Row text(String l, String key, String def) {
		return new Row(l, () -> sp.getString(key, def), () ->
				MiniApps.input(getContext(), l, sp.getString(key, def), false, s -> {
					sp.edit().putString(key, s).apply();
					refresh();
				}));
	}

	private Row intent(String l, String action) {
		return new Row(l, null, () -> {
			try {
				getContext().startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Exception e) {
				host.toast("Not available");
			}
		});
	}

	private static String[] appNames(Context c, boolean none) {
		int n = MenuGridView.N;
		String[] a = new String[n + (none ? 1 : 0)];
		if (none) a[0] = "Default";
		for (int i = 0; i < n; i++) a[i + (none ? 1 : 0)] = MenuGridView.labelOf(c, i);
		return a;
	}

	private Row appPick(String l, String key) {
		return new Row(l, () -> {
			int id = sp.getInt(key, -1);
			return id < 0 ? "Default" : MenuGridView.labelOf(getContext(), id);
		}, () -> host.pick(l, appNames(getContext(), true), i -> {
			sp.edit().putInt(key, i - 1).apply();
			refresh();
		}));
	}

	private String toneName(String key) {
		String p = sp.getString(key, null);
		return p == null || !new File(p).isFile() ? "Default" : new File(p).getName();
	}

	private Row tonePick(String l, String key) {
		return new Row(l, () -> toneName(key), () -> {
			final List<File> files = new ArrayList<>();
			for (File f : PhoneStore.list(PhoneStore.dir(PhoneStore.TONES))) if (f.isFile()) files.add(f);
			for (File f : PhoneStore.list(PhoneStore.dir(PhoneStore.MUSIC))) if (f.isFile() && PhoneStore.isAudio(f.getName())) files.add(f);
			String[] names = new String[files.size() + 1];
			names[0] = "Default";
			for (int i = 0; i < files.size(); i++) names[i + 1] = files.get(i).getName();
			host.pick(l, names, i -> {
				if (i == 0) sp.edit().remove(key).apply();
				else sp.edit().putString(key, files.get(i - 1).getPath()).apply();
				refresh();
			});
		});
	}

	// ------------------------------------------------------------ root
	private Page root() {
		return new Page("Settings", () -> {
			List<Row> l = new ArrayList<>();
			l.add(sub("Phone settings", this::phonePage));
			l.add(sub("Date and time", this::dateTime));
			l.add(sub("My theme", this::myTheme));
			l.add(sub("Sync and backup", this::backup));
			l.add(row("Send crash log", () -> "Share the last crash", () -> {
				try {
					java.io.File f = new java.io.File(getContext().getFilesDir(), "crash.log");
					if (!f.exists() || f.length() == 0) {
						android.widget.Toast.makeText(getContext(), "No crash recorded", android.widget.Toast.LENGTH_SHORT).show();
						return;
					}
					byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
					String t = new String(b, 0, b.length, "UTF-8");
					if (t.length() > 20000) t = t.substring(t.length() - 20000);
					android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND)
							.setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, t);
					getContext().startActivity(android.content.Intent.createChooser(i, "Send crash log")
							.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Throwable e) {
					android.widget.Toast.makeText(getContext(), "Could not read log", android.widget.Toast.LENGTH_SHORT).show();
				}
			}));
			l.add(row("Quick tour", () -> "4 short tips", act::showTour));
			l.add(row("Game info key", () -> GameMeta.key(getContext()).isEmpty() ? "Optional (offline database in use)" : "Set",
					() -> MiniApps.input(getContext(), "MobyGames API key", GameMeta.key(getContext()), false, k -> {
						sp.edit().putString("moby_key", k.trim()).apply();
						refresh();
					})));
			return l;
		});
	}

	// ------------------------------------------------------------ 1 Profiles
	private Page profiles() {
		return new Page("Profiles", () -> {
			List<Row> l = new ArrayList<>();
			for (int i = 0; i < PhoneState.PROFILES.length; i++) {
				final int pi = i;
				l.add(row((PhoneState.profile(getContext()) == i ? "✓ " : "   ") + PhoneState.PROFILES[i], null, () -> {
					PhoneState.setProfile(getContext(), pi);
					act.settingsRestyle();
					refresh();
					host.toast(PhoneState.PROFILES[pi] + " activated");
				}));
			}
			return l;
		});
	}

	// ------------------------------------------------------------ 2 Tones
	private Page tones() {
		return new Page("Tones", () -> {
			List<Row> l = new ArrayList<>();
			l.add(tonePick("Ringing tone", "tone_ring"));
			l.add(tonePick("Message alert tone", "tone_msg"));
			l.add(choice("Keypad tones", "pref_key_sound", new String[]{"Off", "Tap", "Beep", "Pip", "Soft click", "Mechanical", "Bubble", "Wood", "Custom"},
					new String[]{"off", "tap", "beep", "pip", "soft", "mech", "bubble", "wood", "custom"}, "off"));
			l.add(number("Ringing volume", "ring_vol", new String[]{"1", "2", "3", "4", "5", "6", "7"},
					new int[]{1, 2, 3, 4, 5, 6, 7}, 5, null));
			l.add(toggle("Vibrating alert", "pref_key_vibrate", true));
			l.add(row("Play ringing tone", null, () -> {
				String p = sp.getString("tone_ring", null);
				if (p == null || !new File(p).isFile()) {
					host.toast("Default tone");
					return;
				}
				try {
					final android.media.MediaPlayer mp = new android.media.MediaPlayer();
					mp.setDataSource(p);
					mp.prepare();
					float v = sp.getInt("ring_vol", 5) / 7f;
					mp.setVolume(v, v);
					mp.start();
					postDelayed(mp::release, 4000);
				} catch (Exception e) {
					host.toast("Can't play");
				}
			}));
			return l;
		});
	}

	// ------------------------------------------------------------ 3 Display
	private Page display() {
		return new Page("Display", this::displayRows);
	}

	/** Phone settings page: the phone itself, everything under Display, and the factory reset. */
	private Page phonePage() {
		return new Page("Phone settings", () -> {
			List<Row> l = new ArrayList<>();
			l.add(sub("Phone", this::phoneDetails));
			l.add(sub("Look and feel", () -> new Page("Look and feel", () -> only("Fullscreen", "Theme", "Accent colour",
					"AMOLED black", "High contrast", "Font size", "Font outline", "Menu icons"))));
			l.add(sub("Home and menu", () -> new Page("Home and menu", () -> only("Wallpaper", "Weather", "Main menu view",
					"Recent games on home screen", "Games bar on home screen"))));
			l.add(sub("Controls", this::controlFeel));
			l.add(sub("Restore factory settings", this::factory));
			return l;
		});
	}

	private Row padRow(final String title, final String key, final String[] names, final int[] vals, final int def) {
		return row(title, () -> {
			int cur = PadPrefs.get(getContext()).getInt(key, def);
			for (int i = 0; i < vals.length; i++) if (vals[i] == cur) return names[i];
			return names[0];
		}, () -> host.pick(title, names, i -> {
			PadPrefs.get(getContext()).edit().putInt(key, vals[i]).apply();
			host.applyLook();
			refresh();
		}));
	}

	private Page controlFeel() {
		return new Page("Controls", () -> {
			List<Row> l = new ArrayList<>();
			l.add(padRow("Touch area", "pad_touch", new String[]{"Normal", "Large", "Huge"}, new int[]{0, 1, 2}, 0));
			l.add(padRow("D-pad centre (fire) zone", "pad_dead", new String[]{"Small", "Normal", "Large", "Off"},
					new int[]{20, 32, 42, 0}, 32));
			l.add(padRow("Hold delay", "pad_hold_ms", new String[]{"Fast (300 ms)", "Normal (450 ms)", "Slow (700 ms)"},
					new int[]{300, 450, 700}, 450));
			l.add(padRow("Key repeat start", "pad_rep_ms", new String[]{"Fast (250 ms)", "Normal (420 ms)", "Slow (650 ms)"},
					new int[]{250, 420, 650}, 420));
			l.add(padRow("Vibration", "pad_haptic", new String[]{"Per key (default)", "Off", "Light", "Medium", "Strong"},
					new int[]{-1, 0, 1, 2, 3}, -1));
			l.add(padRow("Idle fade of keypad", "pad_fade", new String[]{"Off", "After 3 seconds", "After 6 seconds", "After 10 seconds"},
					new int[]{0, 3, 6, 10}, 0));
			l.add(padRow("Thumb-follow D-pad", "pad_follow", new String[]{"Off", "On"}, new int[]{0, 1}, 0));
			l.add(padRow("Edge swipe switches layout", "pad_edge", new String[]{"Off", "On"}, new int[]{0, 1}, 1));
			l.add(padRow("Lock layout editing", "pad_locked", new String[]{"Unlocked", "Locked"}, new int[]{0, 1}, 0));
			l.add(row("Landscape controls", () -> PadPrefs.get(getContext()).getBoolean("land_classic", true) ? "Classic" : "Phone skin", () -> {
				android.content.SharedPreferences pp = PadPrefs.get(getContext());
				pp.edit().putBoolean("land_classic", !pp.getBoolean("land_classic", true)).apply();
				host.applyLook();
				refresh();
			}));
			return l;
		});
	}

	/** The Display rows with these labels, in this order. */
	private List<Row> only(String... labels) {
		List<Row> all = displayRows();
		List<Row> out = new ArrayList<>();
		for (String want : labels) for (Row r : all) if (r.label.equals(want)) out.add(r);
		return out;
	}

	private List<Row> displayRows() {

			List<Row> l = new ArrayList<>();
			final String[] smNames = {"Normal", "Hide top bar", "Hide status bar", "Fullscreen (both)"};
			final String[] smVals = {"normal", "notop", "nostatus", "full"};
			l.add(row("Fullscreen", () -> {
				String cur = sp.getString("screen_mode", "normal");
				for (int i = 0; i < smVals.length; i++) if (smVals[i].equals(cur)) return smNames[i];
				return smNames[0];
			}, () -> host.pick("Fullscreen", smNames, i -> {
				sp.edit().putString("screen_mode", smVals[i]).apply();
				host.applyLook();
				refresh();
			})));
			l.add(toggle("Screen transitions", "phone_slide", true));
			l.add(toggle("Animated wallpaper", "home_anim", false));
			l.add(toggle("Big clock backdrop", "home_bigclock", false));
			l.add(row("AMOLED black", () -> sp.getBoolean("amoled", false) ? "On" : "Off", () -> {
				sp.edit().putBoolean("amoled", !sp.getBoolean("amoled", false)).apply();
				host.applyLook();
				refresh();
			}));
			final String[] acNames = {"Phone's own", "Red", "Orange", "Green", "Teal", "Blue", "Purple", "Pink"};
			final int[] acVals = {0, 0xFFE53935, 0xFFFB8C00, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A};
			l.add(row("Accent colour", () -> {
				int cur = 0;
				try {
					cur = Integer.parseInt(sp.getString("accent_color", "0"));
				} catch (Exception ignored) {
				}
				for (int i = 0; i < acVals.length; i++) if (acVals[i] == cur) return acNames[i];
				return acNames[0];
			}, () -> host.pick("Accent colour", acNames, i -> {
				sp.edit().putString("accent_color", String.valueOf(acVals[i])).apply();
				host.applyLook();
				refresh();
			})));
			l.add(row("Wallpaper", () -> "From Images folder", () -> {
				final List<File> imgs = new ArrayList<>();
				for (File f : PhoneStore.list(PhoneStore.dir(PhoneStore.IMAGES))) if (f.isFile()) imgs.add(f);
				String[] names = new String[imgs.size() + 1];
				names[0] = "None";
				for (int i = 0; i < imgs.size(); i++) names[i + 1] = imgs.get(i).getName();
				host.pick("Wallpaper", names, i -> {
					ru.playsoftware.j2meloader.config.ProfileModel pm = ru.playsoftware.j2meloader.config.PhoneProfiles
							.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()));
					if (i == 0) {
						ru.playsoftware.j2meloader.util.Wallpaper.clear(getContext());
						pm.wallpaper = "";
					} else {
						if (!ru.playsoftware.j2meloader.util.Wallpaper.save(getContext(), Uri.fromFile(imgs.get(i - 1)))) {
							host.toast("Failed");
							return;
						}
						pm.wallpaper = "custom";
					}
					ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(pm);
					act.settingsRestyle();
				});
			}));
			l.add(row("Weather", () -> Weather.text(getContext()).isEmpty()
					? (sp.getString("pref_weather_loc", "").isEmpty() ? "Off" : "On") : "On \u2022 " + Weather.text(getContext()),
					() -> host.pick("Weather", new String[]{"Off", "On (uses my location)"}, i -> {
						if (i == 0) {
							Weather.off(getContext());
							refresh();
						} else {
							host.withLocationPermission(() -> {
								if (Weather.locate(getContext(), SettingsApp.this::refresh)) {
									host.toast("Weather on");
								} else {
									host.toast("Turn on location and try again");
								}
								refresh();
							});
						}
					})));
			l.add(choice("Menu icons", "icon_style", new String[]{"On a theme tile", "Original colours"},
					new String[]{"tile", "plain"}, "tile"));
			l.add(row("Theme", () -> {
				String id = ru.playsoftware.j2meloader.util.NthTheme.activeId(getContext());
				return id == null ? "Default" : id;
			}, () -> {
				final List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.all(getContext());
				String[] names = new String[ids.size() + 2];
				names[0] = "Default";
				for (int i = 0; i < ids.size(); i++) names[i + 1] = ids.get(i);
				names[names.length - 1] = "Download more themes...";
				host.pick("Theme", names, i -> {
					if (i == names.length - 1) {
						ru.playsoftware.j2meloader.util.NthTheme.downloadFlow(getContext(), act, this::refresh);
						return;
					}
					ru.playsoftware.j2meloader.util.NthTheme.select(getContext(), i == 0 ? null : ids.get(i - 1));
					act.settingsRestyle();
					refresh();
				});
			}));
			final String[] fnames = {"Very small", "Small", "Medium", "Large", "Very large"};
			final String[] fvals = {"very_small", "small", "medium", "large", "very_large"};
			l.add(row("Font size", () -> {
				String cur = sp.getString("pref_font_size", "medium");
				for (int i = 0; i < fvals.length; i++) if (fvals[i].equals(cur)) return fnames[i];
				return "Medium";
			}, () -> host.pick("Font size", fnames, i -> {
				sp.edit().putString("pref_font_size", fvals[i]).commit();
				ru.playsoftware.j2meloader.util.Fonts.reload(getContext());
				if (getContext() instanceof android.app.Activity) {
					final android.app.Activity a = (android.app.Activity) getContext();
					postDelayed(a::recreate, 150);
				}
			})));
			l.add(row("High contrast", () -> sp.getBoolean("high_contrast", false) ? "On" : "Off", () -> {
				sp.edit().putBoolean("high_contrast", !sp.getBoolean("high_contrast", false)).commit();
				ru.playsoftware.j2meloader.util.Fonts.reload(getContext());
				if (getContext() instanceof android.app.Activity) {
					final android.app.Activity a = (android.app.Activity) getContext();
					postDelayed(a::recreate, 150);
				}
			}));
			l.add(row("Font outline", () -> sp.getBoolean("pref_font_outline", true) ? "On" : "Off", () -> {
				sp.edit().putBoolean("pref_font_outline", !sp.getBoolean("pref_font_outline", true)).commit();
				ru.playsoftware.j2meloader.util.Fonts.reload(getContext());
				refresh();
				act.settingsRestyle();
			}));
			l.add(row("Main menu view", () -> new String[]{"Grid", "Grid with labels", "List", "Tabbed"}[Math.max(0, Math.min(3, sp.getInt("menu_view", 1)))],
					() -> host.pick("Main menu view", new String[]{"Grid", "Grid with labels", "List", "Tabbed"}, i -> {
						act.setMenuView(i);
						refresh();
					})));
			l.add(toggle("Recent games on home screen", "home_recent", true));
			l.add(new Row("Games bar on home screen", () -> sp.getBoolean("home_gamebar", true) ? "On" : "Off", () -> {
				sp.edit().putBoolean("home_gamebar", !sp.getBoolean("home_gamebar", true)).apply();
				act.settingsRestyle();
				refresh();
			}));
			return l;
	}

	private Page homeScreenPage() {
		return new Page("Home screen", () -> {
			List<Row> l = new ArrayList<>();
			l.add(new Row("Shortcut bar", () -> sp.getBoolean("sc_on", true) ? "On" : "Off", () -> {
				sp.edit().putBoolean("sc_on", !sp.getBoolean("sc_on", true)).apply();
				act.settingsRestyle();
				refresh();
			}));
			final int[] def = {MenuGridView.FACEBOOK, MenuGridView.CAMERA, MenuGridView.SMS, MenuGridView.STORE};
			for (int k = 0; k < 4; k++) {
				final int slot = k;
				l.add(new Row("Shortcut " + (k + 1), () -> {
					int id = sp.getInt("sc_" + slot, def[slot]);
					MenuModel.Item it = MenuModel.item(id);
					return it == null ? "Empty" : it.label;
				}, () -> {
					String[] names = new String[MenuGridView.N + 1];
					names[0] = "Empty";
					for (int i = 0; i < MenuGridView.N; i++) names[i + 1] = MenuGridView.labelOf(getContext(), i);
					host.pick("Shortcut " + (slot + 1), names, i -> {
						sp.edit().putInt("sc_" + slot, i - 1).apply();
						act.settingsRestyle();
						refresh();
					});
				}));
			}
			return l;
		});
	}

	// ------------------------------------------------------------ 4 Date and time
	private Page dateTime() {
		return new Page("Date and time", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Time", () -> PhoneClock.time(getContext(), PhoneClock.now(getContext())), () -> {
				if (sp.getBoolean("clock_auto", true)) {
					host.toast("Turn off auto-update first");
					return;
				}
				MiniApps.input(getContext(), "Time (hh:mm)", PhoneClock.pattern(getContext(), "HH:mm", PhoneClock.now(getContext())), false, s -> {
					try {
						SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
						f.setTimeZone(PhoneClock.zone(getContext()));
						Date t = f.parse(s.trim());
						SimpleDateFormat g = new SimpleDateFormat("HH:mm", Locale.US);
						g.setTimeZone(PhoneClock.zone(getContext()));
						Date real = new Date();
						long realMin = parseMin(g.format(real));
						long want = parseMin(f.format(t));
						sp.edit().putLong("clock_offset", (want - realMin) * 60000L).apply();
						refresh();
					} catch (Exception e) {
						host.toast("Bad time");
					}
				});
			}));
			l.add(toggle("24-hour clock", "clock_24h", true));
			l.add(choice("Date format", "clock_datefmt", new String[]{"dd-mm", "mm-dd", "dd/mm", "mm/dd"},
					new String[]{"dd-MM", "MM-dd", "dd/MM", "MM/dd"}, "dd-MM"));
			l.add(row("Time zone", () -> {
				String z = sp.getString("clock_tz", "");
				return z.isEmpty() ? "Automatic (" + TimeZone.getDefault().getID() + ")" : z;
			}, () -> {
				final String[] zones = {"", "Asia/Manila", "Asia/Tokyo", "Asia/Seoul", "Asia/Shanghai", "Asia/Singapore",
						"Asia/Kolkata", "Asia/Dubai", "Europe/London", "Europe/Paris", "Europe/Moscow", "Africa/Cairo",
						"America/New_York", "America/Chicago", "America/Los_Angeles", "America/Sao_Paulo", "Australia/Sydney",
						"Pacific/Auckland", "UTC"};
				String[] names = zones.clone();
				names[0] = "Automatic";
				host.pick("Time zone", names, i -> {
					sp.edit().putString("clock_tz", zones[i]).apply();
					refresh();
				});
			}));
			l.add(toggle("Auto-update of time", "clock_auto", true));
			return l;
		});
	}

	private static long parseMin(String hhmm) {
		String[] p = hhmm.split(":");
		return Long.parseLong(p[0]) * 60 + Long.parseLong(p[1]);
	}

	// ------------------------------------------------------------ 5 My shortcuts
	private Page shortcuts() {
		return new Page("My shortcuts", () -> {
			List<Row> l = new ArrayList<>();
			l.add(appPick("Left selection key", "sk_left"));
			l.add(appPick("Right selection key", "sk_right"));
			l.add(sub("Navigation key", () -> new Page("Navigation key", () -> {
				List<Row> n = new ArrayList<>();
				n.add(appPick("Scroll up", "nav_up"));
				n.add(appPick("Scroll down", "nav_down"));
				n.add(appPick("Scroll left", "nav_left"));
				n.add(appPick("Scroll right", "nav_right"));
				return n;
			})));
			l.add(row("Go to menu", () -> {
				int n = 0;
				for (String s : sp.getString("goto_ids", "").split(",")) if (!s.trim().isEmpty()) n++;
				return n + " shortcut(s)";
			}, () -> host.pick("Go to menu", new String[]{"Add shortcut", "Remove last", "Clear"}, w -> {
				String csv = sp.getString("goto_ids", "");
				if (w == 0) {
					host.pick("Add shortcut", appNames(getContext(), false), i -> {
						sp.edit().putString("goto_ids", csv.isEmpty() ? String.valueOf(i) : csv + "," + i).apply();
						refresh();
					});
				} else if (w == 1) {
					int k = csv.lastIndexOf(',');
					sp.edit().putString("goto_ids", k < 0 ? "" : csv.substring(0, k)).apply();
					refresh();
				} else {
					sp.edit().remove("goto_ids").apply();
					refresh();
				}
			})));
			return l;
		});
	}

	// ------------------------------------------------------------ 6 Sync and backup
	private Page myTheme() {
		return new Page("My theme", () -> {
			List<Row> l = new ArrayList<>();
			final Context c = getContext();
			ru.playsoftware.j2meloader.util.MyTheme.ensure(c);
			String[] names = {"Wallpaper", "Start screen", "Main menu", "Home screen"};
			String[] hints = {"Behind the phone and every app", "Shown while the phone starts", "Menu and app backgrounds",
					"Behind the clock and widgets"};
			for (int i = 0; i < names.length; i++) {
				final String slot = ru.playsoftware.j2meloader.util.MyTheme.SLOTS[i];
				final String nm = names[i];
				l.add(row(nm, () -> ru.playsoftware.j2meloader.util.MyTheme.has(c, slot) ? "Set" : hints[java.util.Arrays.asList(
						ru.playsoftware.j2meloader.util.MyTheme.SLOTS).indexOf(slot)], () -> host.pick(nm,
						new String[]{"Choose picture or GIF", "Remove"}, k -> {
							if (k == 0) {
								host.pickImage(uri -> {
									boolean ok = ru.playsoftware.j2meloader.util.MyTheme.save(c, slot, uri);
									host.toast(ok ? nm + " set" : "Could not use that file");
									host.applyLook();
									refresh();
								});
							} else {
								ru.playsoftware.j2meloader.util.MyTheme.clear(c, slot);
								host.applyLook();
								refresh();
							}
						})));
			}
			l.add(row("Picture dimming", () -> new String[]{"None", "Light", "Medium", "Strong"}[
					ru.playsoftware.j2meloader.util.MyTheme.dim()], () -> host.pick("Dimming",
					new String[]{"None", "Light", "Medium", "Strong"}, k -> {
						ru.playsoftware.j2meloader.util.MyTheme.setDim(c, k);
						host.applyLook();
						refresh();
					})));
			l.add(row("Export theme", () -> "Save as a zip in Received files", () -> {
				try {
					File out = new File(PhoneStore.dir(PhoneStore.RECEIVED), "Theme_"
							+ new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".zip");
					int n = ru.playsoftware.j2meloader.util.MyTheme.exportZip(c, out);
					if (n == 0) {
						//noinspection ResultOfMethodCallIgnored
						out.delete();
						host.toast("Nothing to export yet");
					} else {
						host.toast("Saved " + out.getName());
					}
				} catch (Exception e) {
					host.toast("Export failed");
				}
			}));
			l.add(row("Import theme", () -> "Theme_*.zip from Received files", () -> {
				final List<File> zips = new ArrayList<>();
				for (File f : PhoneStore.list(PhoneStore.dir(PhoneStore.RECEIVED))) {
					if (f.isFile() && f.getName().startsWith("Theme_") && f.getName().endsWith(".zip")) zips.add(f);
				}
				if (zips.isEmpty()) {
					host.toast("No Theme_*.zip in Received files");
					return;
				}
				String[] zn = new String[zips.size()];
				for (int i = 0; i < zn.length; i++) zn[i] = zips.get(i).getName();
				host.pick("Import theme", zn, i -> {
					try {
						int n = ru.playsoftware.j2meloader.util.MyTheme.importZip(c, zips.get(i));
						host.toast(n > 0 ? "Theme imported" : "Not a theme zip");
					} catch (Exception e) {
						host.toast("Import failed");
					}
					host.applyLook();
					refresh();
				});
			}));
			l.add(row("Reset my theme", null, () -> host.confirm("Reset", "Remove all your theme pictures?", () -> {
				for (String s : ru.playsoftware.j2meloader.util.MyTheme.SLOTS) ru.playsoftware.j2meloader.util.MyTheme.clear(c, s);
				host.applyLook();
				refresh();
			})));
			return l;
		});
	}

	private Page backup() {
		return new Page("Sync and backup", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Back up phone data", () -> "To Received files", this::doBackup));
			l.add(row("Restore from backup", null, this::doRestore));
			l.add(row("Back up games", () -> "All games to one zip", this::doBackupGames));
			l.add(row("Import games from folder", () -> "Every .jar/.jad in Received files", () -> host.importGames()));
			return l;
		});
	}

	private File[] backupSources() {
		File data = getContext().getApplicationInfo().dataDir == null ? null : new File(getContext().getApplicationInfo().dataDir, "shared_prefs");
		return new File[]{new File(Config.getProfilesDir()), new File(Config.getConfigsDir()), data};
	}

	private static final String[] BK_NAMES = {"profiles", "configs", "prefs"};

	private void doBackup() {
		host.toast("Backing up...");
		new Thread(() -> {
			String res;
			try {
				String name = "Backup_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".zip";
				File out = new File(PhoneStore.dir(PhoneStore.RECEIVED), name);
				int n = 0;
				File[] src = backupSources();
				try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out))) {
					for (int i = 0; i < src.length; i++) if (src[i] != null) n += addDir(z, src[i], BK_NAMES[i]);
				}
				res = "Backup successful\n" + name + "\n" + n + " files, " + (out.length() / 1024) + " kB";
			} catch (Exception e) {
				res = "Backup failed\n" + e.getMessage();
			}
			final String m = res;
			post(() -> act.screenMessage("Sync and backup", m));
		}, "Backup").start();
	}

	private void doBackupGames() {
		host.toast("Backing up games...");
		new Thread(() -> {
			String res;
			try {
				String name = "Games_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".zip";
				File out = new File(PhoneStore.dir(PhoneStore.RECEIVED), name);
				int n = 0;
				try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out))) {
					n += addDir(z, new File(Config.getAppDir()), "games");
					File fd = getContext().getFilesDir();
					n += addDir(z, new File(fd, "my_theme"), "my_theme");
					n += addDir(z, new File(fd, "pad_styles"), "pad_styles");
				}
				res = "Games backed up\n" + name + "\n" + n + " files, " + (out.length() / 1024) + " kB";
			} catch (Exception e) {
				res = "Backup failed\n" + e.getMessage();
			}
			final String m = res;
			post(() -> act.screenMessage("Sync and backup", m));
		}, "BackupGames").start();
	}

	private static int addDir(ZipOutputStream z, File dir, String prefix) throws java.io.IOException {
		File[] l = dir.listFiles();
		int n = 0;
		if (l == null) return 0;
		for (File f : l) {
			if (f.isDirectory()) {
				n += addDir(z, f, prefix + "/" + f.getName());
			} else {
				z.putNextEntry(new ZipEntry(prefix + "/" + f.getName()));
				try (InputStream in = new FileInputStream(f)) {
					PhoneStore.copy(in, z);
				}
				z.closeEntry();
				n++;
			}
		}
		return n;
	}

	private void doRestore() {
		final List<File> zips = new ArrayList<>();
		for (File f : PhoneStore.list(PhoneStore.dir(PhoneStore.RECEIVED))) {
			if (f.isFile() && f.getName().startsWith("Backup_") && f.getName().endsWith(".zip")) zips.add(f);
		}
		if (zips.isEmpty()) {
			host.toast("No backups in Received files");
			return;
		}
		String[] names = new String[zips.size()];
		for (int i = 0; i < names.length; i++) names[i] = zips.get(i).getName();
		host.pick("Restore from backup", names, i -> host.confirm("Restore", "Replace settings with " + names[i] + "? The phone restarts.", () -> {
			try {
				File[] dst = backupSources();
				int n = 0;
				try (ZipInputStream z = new ZipInputStream(new FileInputStream(zips.get(i)))) {
					ZipEntry e;
					while ((e = z.getNextEntry()) != null) {
						if (e.isDirectory()) continue;
						String nm = e.getName();
						int s = nm.indexOf('/');
						if (s < 0) continue;
						String top = nm.substring(0, s), rest = nm.substring(s + 1);
						int k = -1;
						for (int j = 0; j < BK_NAMES.length; j++) if (BK_NAMES[j].equals(top)) k = j;
						if (k < 0 || dst[k] == null || rest.contains("..")) continue;
						File o = new File(dst[k], rest);
						//noinspection ResultOfMethodCallIgnored
						o.getParentFile().mkdirs();
						try (FileOutputStream os = new FileOutputStream(o)) {
							PhoneStore.copy(z, os);
						}
						n++;
					}
				}
				act.screenMessage("Sync and backup", "Restored " + n + " files.\nRestarting...");
				postDelayed(act::restartApp, 1200);
			} catch (Exception e) {
				host.toast("Restore failed");
			}
		}));
	}

	// ------------------------------------------------------------ 7 Connectivity
	private Page connectivity() {
		return new Page("Connectivity", () -> {
			List<Row> l = new ArrayList<>();
			l.add(intent("WLAN", Settings.ACTION_WIFI_SETTINGS));
			l.add(intent("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS));
			l.add(choice("Packet data", "conn_packet", new String[]{"When needed", "When available"},
					new String[]{"need", "avail"}, "need"));
			l.add(intent("Network", Settings.ACTION_WIRELESS_SETTINGS));
			l.add(intent("Mobile data", Settings.ACTION_DATA_ROAMING_SETTINGS));
			return l;
		});
	}

	// ------------------------------------------------------------ 8 Call
	private Page call() {
		return new Page("Call", () -> {
			List<Row> l = new ArrayList<>();
			l.add(choice("Call divert", "call_divert", new String[]{"Off", "All voice calls", "If busy", "If not answered"},
					new String[]{"off", "all", "busy", "noans"}, "off"));
			l.add(text("Divert to number", "call_divert_num", ""));
			l.add(toggle("Call waiting", "call_waiting", true));
			l.add(toggle("Automatic redial", "call_redial", false));
			l.add(choice("Send my caller ID", "call_callerid", new String[]{"Yes", "No", "Set by network"},
					new String[]{"yes", "no", "net"}, "net"));
			return l;
		});
	}

	// ------------------------------------------------------------ 9 Phone
	private Page phone() {
		return new Page("Phone", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Display language", () -> {
				String t = sp.getString("pref_language", "");
				return t.isEmpty() ? "System default" : t;
			}, () -> {
				final String[] tags = {"", "en", "tl", "es", "fr", "de", "ja", "ru", "pt", "id", "it"};
				final String[] names = {"System default", "English", "Filipino", "Español", "Français", "Deutsch",
						"日本語", "Русский", "Português", "Indonesia", "Italiano"};
				host.pick("Display language", names, i -> {
					sp.edit().putString("pref_language", tags[i]).apply();
					androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
							androidx.core.os.LocaleListCompat.forLanguageTags(tags[i]));
				});
			}));
			l.add(number("Automatic keyguard", "auto_lock", new String[]{"Off", "15 seconds", "30 seconds", "1 minute", "5 minutes"},
					new int[]{0, 15, 30, 60, 300}, 0, null));
			l.add(row("Memory status", null, this::memory));
			l.add(sub("Phone settings", this::phonePage));
			l.add(sub("Emulator settings", this::emulatorPage));
			l.add(sub("Application settings", this::appSettings));
			return l;
		});
	}

	// ------------------------------------------------------------ emulator (same look as the other pages)
	private Row modelChoice(String l, String[] names, String[] vals, java.util.function.Function<ru.playsoftware.j2meloader.config.ProfileModel, String> get,
							java.util.function.BiConsumer<ru.playsoftware.j2meloader.config.ProfileModel, String> set) {
		return new Row(l, () -> {
			String cur = get.apply(ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext())));
			for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) return names[i];
			return cur;
		}, () -> host.pick(l, names, i -> {
			ru.playsoftware.j2meloader.config.ProfileModel m = ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()));
			set.accept(m, vals[i]);
			ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(m);
			refresh();
		}));
	}

	private Row modelToggle(String l, java.util.function.Predicate<ru.playsoftware.j2meloader.config.ProfileModel> get,
							java.util.function.BiConsumer<ru.playsoftware.j2meloader.config.ProfileModel, Boolean> set) {
		return new Row(l, () -> get.test(ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
				ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()))) ? "On" : "Off", () -> {
			ru.playsoftware.j2meloader.config.ProfileModel m = ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()));
			set.accept(m, !get.test(m));
			ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(m);
			refresh();
		});
	}


	// ------------------------------------------------------------ Phone and More options pages
	private ru.playsoftware.j2meloader.config.ProfileModel activeModel() {
		return ru.playsoftware.j2meloader.config.PhoneProfiles.loadModel(
				ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()));
	}

	/** Screen size row: the same sizes the old phone page offered. */
	private Row screenSizeRow(String label) {
		final String[] names = getContext().getResources().getStringArray(ru.playsoftware.j2meloader.R.array.phone_screen_size_entries);
		final String[] vals = getContext().getResources().getStringArray(ru.playsoftware.j2meloader.R.array.phone_screen_size_values);
		return modelChoice(label, names, vals, m -> m.screenWidth + "x" + m.screenHeight, (m, v) -> {
			String[] wh = v.split("x");
			m.screenWidth = Integer.parseInt(wh[0]);
			m.screenHeight = Integer.parseInt(wh[1]);
		});
	}

	/** Same as modelChoice, then restarts the screen so the new look shows at once. */
	private Row lookChoice(String l, String[] names, String[] vals,
						   java.util.function.Function<ru.playsoftware.j2meloader.config.ProfileModel, String> get,
						   java.util.function.BiConsumer<ru.playsoftware.j2meloader.config.ProfileModel, String> set) {
		return new Row(l, () -> {
			String cur = get.apply(activeModel());
			for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) return names[i];
			return cur;
		}, () -> host.pick(l, names, i -> {
			ru.playsoftware.j2meloader.config.ProfileModel m = activeModel();
			set.accept(m, vals[i]);
			ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(m);
			act.settingsRestyle();
			refresh();
			MiniApps.reopenPage = "Phone settings";
			postDelayed(act::recreate, 250);
		}));
	}

	/** Phone settings > Phone: everything about the phone itself, in the same list style as the rest. */
	private Page phoneDetails() {
		return new Page("Phone", () -> {
			final android.content.res.Resources r = getContext().getResources();
			List<Row> l = new ArrayList<>();
			l.add(row("Name", () -> ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()).getName(),
					() -> act.renamePhone(this::refresh)));
			String[] ic = r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_icon_values);
			l.add(modelChoice("Icon", ic, ic, m -> m.phoneIcon == null ? "" : m.phoneIcon, (m, v) -> m.phoneIcon = v));
			l.add(modelChoice("Phone body", r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_skin_entries),
					r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_skin_values),
					m -> m.phoneSkin == null ? "candy" : m.phoneSkin, (m, v) -> m.phoneSkin = v));
			l.add(lookChoice("Brand", r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_brand_entries),
					r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_brand_values),
					m -> m.phoneBrand == null ? "nokia" : m.phoneBrand, (m, v) -> m.phoneBrand = v));
			l.add(lookChoice("Phone look", r.getStringArray(ru.playsoftware.j2meloader.R.array.ui_theme_entries),
					r.getStringArray(ru.playsoftware.j2meloader.R.array.ui_theme_values),
					m -> m.uiTheme == null ? "dark" : m.uiTheme, (m, v) -> m.uiTheme = v));
			l.add(row("Theme", () -> {
				String id = ru.playsoftware.j2meloader.util.NthTheme.activeId(getContext());
				return id == null ? "Default" : id.replace('_', ' ');
			}, () -> {
				final List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.all(getContext());
				String[] names = new String[ids.size() + 3];
				names[0] = "Default";
				for (int i = 0; i < ids.size(); i++) names[i + 1] = ids.get(i).replace('_', ' ');
				names[names.length - 2] = "Download more themes...";
				names[names.length - 1] = "Import themes (.nth / .zip)...";
				host.pick("Theme", names, i -> {
					if (i == names.length - 1) {
						act.importThemes();
						return;
					}
					if (i == names.length - 2) {
						ru.playsoftware.j2meloader.util.NthTheme.downloadFlow(getContext(), act, this::refresh);
						return;
					}
					if (ru.playsoftware.j2meloader.util.NthTheme.select(getContext(), i == 0 ? null : ids.get(i - 1))) {
						act.settingsRestyle();
						refresh();
						MiniApps.reopenPage = "Phone settings";
			postDelayed(act::recreate, 250);
					} else {
						act.screenToast(ru.playsoftware.j2meloader.R.string.nth_bad);
					}
				});
			}));
			final String[] tn = r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_type_entries);
			final String[] tv = r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_type_values);
			l.add(modelChoice("Phone type", tn, tv,
					m -> !m.phoneTouch ? "keypad" : (m.phoneLandscape ? "touch_landscape" : "touch"), (m, v) -> {
						m.phoneTouch = !"keypad".equals(v);
						m.phoneLandscape = "touch_landscape".equals(v);
						if ((m.screenWidth > m.screenHeight) != m.phoneLandscape) {
							int t = m.screenWidth;
							m.screenWidth = m.screenHeight;
							m.screenHeight = t;
						}
					}));
			l.add(screenSizeRow("Screen size"));
			l.add(modelChoice("Screen scaling", r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_scale_entries),
					r.getStringArray(ru.playsoftware.j2meloader.R.array.phone_scale_values),
					m -> String.valueOf(m.screenScaleType), (m, v) -> m.screenScaleType = Integer.parseInt(v)));
			l.add(row("Reset this phone", () -> "Back to its default settings", () -> act.screenConfirm("Reset this phone",
					"Put every setting of this phone back to its default?", () -> {
						ru.playsoftware.j2meloader.config.Profile ph = ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext());
						ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(new ru.playsoftware.j2meloader.config.ProfileModel(ph.getDir()));
						act.settingsRestyle();
						refresh();
						MiniApps.reopenPage = "Phone settings";
			postDelayed(act::recreate, 250);
					})));
			l.add(row("Export phone", () -> "Save its settings to a file", act::exportPhone));
			l.add(row("Import phone", () -> "Add a phone from a file", act::importPhone));
			l.add(row("Delete this phone", () -> "Its games stay in the library", () -> {
				if (ru.playsoftware.j2meloader.config.PhoneProfiles.list().size() <= 1) {
					act.screenToast(ru.playsoftware.j2meloader.R.string.phone_delete_last);
					return;
				}
				act.screenConfirm("Delete this phone", "Delete this phone and its settings?", () -> {
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext()).delete();
					ru.playsoftware.j2meloader.config.PhoneProfiles.setActive(getContext(), "");
					ru.playsoftware.j2meloader.config.PhoneProfiles.active(getContext());
					act.recreate();
				});
			}));
			return l;
		});
	}

	/** Emulator settings > More options: resolution, upscaling and MIDI music. */
	private Page moreOptions() {
		return new Page("More options", () -> {
			List<Row> l = new ArrayList<>();
			l.add(screenSizeRow("Resolution"));
			l.add(padRow("HD by default", "hd_default", new String[]{"Off", "2x", "3x"}, new int[]{1, 2, 3}, 1));
			l.add(padRow("Upscaling", "upscale_mode", new String[]{"Pixel-art (Scale2x/3x)", "Smooth", "Off"},
					new int[]{0, 1, 2}, 0));
			final List<String> banks = new ArrayList<>();
			banks.add("");
			File[] fs = new File(Config.getSoundbanksDir()).listFiles();
			if (fs != null) for (File f : fs) if (f.isFile()) banks.add(f.getName());
			final String[] names = new String[banks.size()];
			for (int i = 0; i < names.length; i++) names[i] = i == 0 ? "Default" : banks.get(i);
			l.add(modelChoice("MIDI music", names, banks.toArray(new String[0]),
					m -> m.soundBank == null ? "" : m.soundBank, (m, v) -> m.soundBank = v.isEmpty() ? null : v));
			return l;
		});
	}


	/** Application settings: games manager, file folder, log and one game option, in the same list style. */
	private Page appSettings() {
		return new Page("Application settings", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Manage apps", () -> "Move or delete games", act::openManageApps));
			l.add(row("Phone files folder", Config::getEmulatorDir, act::pickMemoryFolder));
			l.add(sub("Sync and backup", this::backup));
			l.add(toggle("Show Micro3D message", "micro3d_using_message", false));
			l.add(row("Save log", () -> "Write recent warnings to a file and share it", () -> new Thread(() -> {
				try {
					Process pr = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-t", "400", "*:W"});
					final File f = new File(Config.getEmulatorDir(), "log.txt");
					try (InputStream in = pr.getInputStream(); FileOutputStream os = new FileOutputStream(f)) {
						byte[] buf = new byte[8192];
						int n;
						while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
					}
					post(() -> {
						try {
							Uri u = androidx.core.content.FileProvider.getUriForFile(getContext(),
									getContext().getPackageName() + ".provider", f);
							getContext().startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
									.putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Save log"));
						} catch (Exception e) {
							host.toast("Saved to " + f.getName());
						}
					});
				} catch (Exception e) {
					post(() -> host.toast("Could not read the log"));
				}
			}, "SaveLog").start()));
			return l;
		});
	}

	private Page emulatorPage() {
		return new Page("Emulator settings", () -> {
			List<Row> l = new ArrayList<>();
			l.add(modelChoice("Speed", new String[]{"Fast (no limit)", "Normal (30 FPS)", "Battery saver (20 FPS)"},
					new String[]{"fast", "normal", "saver"},
					m -> m.fpsLimit == 0 ? "fast" : (m.fpsLimit <= 20 ? "saver" : "normal"),
					(m, v) -> m.fpsLimit = "fast".equals(v) ? 0 : ("saver".equals(v) ? 20 : 30)));
			l.add(modelToggle("Show FPS", m -> m.showFps, (m, v) -> m.showFps = v));
			l.add(modelChoice("Screen scaling", new String[]{"Original size", "Fit to window", "Fill window", "Sharp pixels"},
					new String[]{"0", "1", "2", "3"}, m -> String.valueOf(m.screenScaleType),
					(m, v) -> m.screenScaleType = Integer.parseInt(v)));
			l.add(modelChoice("Screen filter", new String[]{"Off", "CRT", "Scanlines", "LCD grid", "Game Boy green", "Sepia", "Dim", "Phone glass"},
					new String[]{"off", "crt", "scan", "lcd", "gb", "sepia", "dim", "glass"},
					m -> m.filterMode == null ? "off" : m.filterMode, (m, v) -> m.filterMode = v));
			l.add(modelToggle("Sharper text", m -> !m.fontAA, (m, v) -> m.fontAA = !v));
			l.add(toggle("Game vibration", "pref_vibration_switch", true));
			l.add(toggle("Game tools", "pref_magic_tool", true));
			l.add(new Row("Streak reminder", () -> ru.playsoftware.j2meloader.util.StreakReminder.enabled(getContext()) ? "On" : "Off", () -> {
				sp.edit().putBoolean(ru.playsoftware.j2meloader.util.StreakReminder.PREF,
						!ru.playsoftware.j2meloader.util.StreakReminder.enabled(getContext())).apply();
				ru.playsoftware.j2meloader.util.StreakReminder.schedule(getContext());
				refresh();
			}));
			l.add(row("Keep phones running", () -> "Allow background play in battery settings", () -> {
				try {
					act.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
				} catch (Exception e) {
					host.toast("Can't open battery settings");
				}
			}));
			l.add(sub("More options", this::moreOptions));
			return l;
		});
	}

	private void memory() {
		new Thread(() -> {
			StringBuilder sb = new StringBuilder();
			long total = 0;
			for (String f : PhoneStore.FOLDERS) {
				long n = size(PhoneStore.dir(f));
				total += n;
				sb.append(f).append(": ").append(mb(n)).append('\n');
			}
			File r = PhoneStore.root();
			sb.append("Used: ").append(mb(total)).append("\nFree: ").append(mb(r.getUsableSpace()));
			final String m = sb.toString();
			post(() -> act.screenMessage("Memory status", m));
		}, "Memory").start();
	}

	private static long size(File f) {
		if (f.isFile()) return f.length();
		long n = 0;
		File[] l = f.listFiles();
		if (l != null) for (File c : l) n += size(c);
		return n;
	}

	private static String mb(long b) {
		return b < 1024 * 1024 ? (b / 1024) + " kB" : String.format(Locale.US, "%.1f MB", b / 1048576f);
	}

	// ------------------------------------------------------------ 10 Enhancements
	private Page enhancements() {
		return new Page("Enhancements", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Headset", () -> headset() ? "Connected" : "Not connected", null));
			l.add(row("Charger", () -> charging() ? "Connected" : "Not connected", null));
			l.add(choice("Headset profile", "enh_headset_profile", new String[]{"None", "General", "Outdoor", "My style"},
					new String[]{"none", "0", "3", "4"}, "none"));
			l.add(toggle("Automatic answer", "enh_autoanswer", false));
			l.add(toggle("Charger: keep screen on", "enh_charger_awake", false));
			return l;
		});
	}

	private boolean headset() {
		try {
			android.media.AudioManager am = (android.media.AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
			for (android.media.AudioDeviceInfo d : am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)) {
				int t = d.getType();
				if (t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
						|| t == android.media.AudioDeviceInfo.TYPE_USB_HEADSET) return true;
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	private boolean charging() {
		try {
			Intent i = getContext().registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
			return i != null && i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0;
		} catch (Throwable t) {
			return false;
		}
	}

	// ------------------------------------------------------------ 11 Configuration
	private Page configuration() {
		return new Page("Configuration", () -> {
			List<Row> l = new ArrayList<>();
			l.add(text("Default internet access point", "cfg_internet_ap", "internet"));
			l.add(text("MMS access point", "cfg_mms_ap", "mms"));
			l.add(text("Browser home page", "web_home", "https://duckduckgo.com/lite/"));
			l.add(choice("Access point type", "cfg_ap_type", new String[]{"Automatic", "Wi-Fi first", "Mobile data only"},
					new String[]{"auto", "wifi", "data"}, "auto"));
			l.add(intent("Carrier settings", Settings.ACTION_APN_SETTINGS));
			return l;
		});
	}

	// ------------------------------------------------------------ 12 Security
	private Page security() {
		return new Page("Security", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Phone lock", () -> PhoneState.codeLockOn(getContext()) ? "On (code needed)" : "Off", () ->
					askCode("Lock code (default 12345)", () -> {
						PhoneState.setCodeLock(getContext(), !PhoneState.codeLockOn(getContext()));
						refresh();
					})));
			l.add(row("Change lock code", null, () -> askCode("Current lock code (default 12345)", () ->
					MiniApps.input(getContext(), "New lock code (4-8 digits)", "", false, s -> {
						if (!s.matches("\\d{4,8}")) {
							host.toast("4-8 digits");
							return;
						}
						PhoneState.setCode(getContext(), s);
						host.toast("Code changed");
					}))));
			l.add(row("Lock keypad now", null, act::lockKeypad));
			l.add(toggle("Lock at start-up", "lock_on_start", false));
			l.add(toggle("PIN code request", "sec_pin", false));
			l.add(toggle("Fixed dialling", "sec_fixed", false));
			l.add(choice("Call restrictions", "sec_callbar", new String[]{"None", "Outgoing calls", "International calls"},
					new String[]{"none", "out", "intl"}, "none"));
			return l;
		});
	}

	private void askCode(String title, Runnable ok) {
		MiniApps.input(getContext(), title, "", false, s -> {
			if (PhoneState.checkCode(getContext(), s)) ok.run();
			else host.toast("Code wrong");
		});
	}

	// ------------------------------------------------------------ 13 Restore factory settings
	private Page factory() {
		return new Page("Restore factory settings", () -> {
			List<Row> l = new ArrayList<>();
			l.add(row("Settings only", () -> "Keeps games, music, pictures", () -> reset(false)));
			l.add(row("Settings and data", () -> "Wipes everything, incl. games", () -> reset(true)));
			return l;
		});
	}

	private void reset(final boolean all) {
		askCode("Lock code (default 12345)", () -> host.confirm("Restore",
				all ? "Delete ALL data: games, files, themes and settings? This cannot be undone."
						: "Reset every setting to factory defaults?", () -> {
					host.toast("Restoring...");
					new Thread(() -> {
						try {
							SharedPreferences.Editor ed = sp.edit();
							ed.clear().commit();
							wipe(new File(Config.getProfilesDir()));
							wipe(new File(Config.getConfigsDir()));
							if (all) {
								for (String f : PhoneStore.FOLDERS) wipe(PhoneStore.dir(f));
								wipe(new File(Config.getEmulatorDir()));
								wipe(getContext().getCacheDir());
							}
						} catch (Exception ignored) {
						}
						post(act::restartApp);
					}, "Factory").start();
				}));
	}

	private static void wipe(File f) {
		File[] k = f.listFiles();
		if (k != null) for (File c : k) {
			wipe(c);
			//noinspection ResultOfMethodCallIgnored
			c.delete();
		}
	}
}
