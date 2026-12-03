package ru.playsoftware.j2meloader.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceDataStore;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.config.Profile;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.VkThemes;

/** Edits the active phone (shared emulator settings) plus a few global keypad options. */
public class PhoneSettingsFragment extends SettingsFragment {
	private androidx.activity.result.ActivityResultLauncher<String> customWp;
	private androidx.activity.result.ActivityResultLauncher<String[]> nthPicker;

	/** Theme list: no theme, the built-in Series 40 themes, imported ones, and "Import". */
	private void showThemeMenu() {
		final android.content.Context ctx = requireContext();
		final java.util.List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.all(ctx);
		String active = ru.playsoftware.j2meloader.util.NthTheme.activeId(ctx);
		final String[] items = new String[ids.size() + 3];
		items[0] = (active == null ? "\u2713 " : "") + "Default (no theme)";
		for (int i = 0; i < ids.size(); i++) {
			items[i + 1] = (ids.get(i).equals(active) ? "\u2713 " : "") + ids.get(i).replace('_', ' ');
		}
		items[items.length - 2] = "Download more themes...";
		items[items.length - 1] = "Import themes (.nth / .zip)...";
		if (!(getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost)) return;
		((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(getString(R.string.phone_nth), items, 0, i -> {
			if (i == items.length - 1) {
				nthPicker.launch(new String[]{"*/*"});
				return;
			}
			if (i == items.length - 2) {
				ru.playsoftware.j2meloader.util.NthTheme.downloadFlow(ctx,
						(ru.playsoftware.j2meloader.home.ScreenHost) getActivity(), this::showThemeMenu);
				return;
			}
			boolean ok = ru.playsoftware.j2meloader.util.NthTheme.select(ctx, i == 0 ? null : ids.get(i - 1));
			if (ok) {
				requireActivity().recreate();
			} else {
				ru.playsoftware.j2meloader.util.ScreenToast.show(ctx, R.string.nth_bad);
			}
		});
		((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenLeftAction("Options", row -> {
			if (row <= 0 || row > ids.size()) {
				showThemeMenu();
				return;
			}
			final String id = ids.get(row - 1);
			final boolean builtin = ru.playsoftware.j2meloader.util.NthTheme.builtIn(ctx).contains(id);
			final String[] opts = {"Apply", "Preview", builtin ? "Delete (built-in, cannot)" : "Delete"};
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(id.replace('_', ' '), opts, 0, o -> {
				if (o == 1) {
					previewTheme(id);
				} else if (o == 0) {
					if (ru.playsoftware.j2meloader.util.NthTheme.select(ctx, id)) requireActivity().recreate();
					else ru.playsoftware.j2meloader.util.ScreenToast.show(ctx, R.string.nth_bad);
				} else if (builtin) {
					showThemeMenu();
				} else {
					((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenConfirm("Delete theme", "Delete " + id.replace('_', ' ') + "?", () -> {
						boolean wasActive = id.equals(ru.playsoftware.j2meloader.util.NthTheme.activeId(ctx));
						ru.playsoftware.j2meloader.util.NthTheme.delete(ctx, id);
						if (wasActive) requireActivity().recreate();
						else showThemeMenu();
					});
				}
			});
		});
	}
	/** Shows the theme's own picture (wallpaper, thumbnail or menu background) before applying it. */
	private void previewTheme(String id) {
		final android.content.Context ctx = requireContext();
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.NthTheme.prepare(ctx, id);
		android.graphics.Bitmap b = null;
		if (t != null) {
			b = t.bmp("large_thumbnail.gif");
			android.graphics.Bitmap w = t.wallpaperBmp();
			if (w != null) b = w;
			if (b == null) b = t.bmp(t.menuBg());
		}
		if (b == null) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(ctx, "No preview in this theme");
			showThemeMenu();
			return;
		}
		android.widget.ImageView iv = new android.widget.ImageView(ctx);
		iv.setImageBitmap(b);
		iv.setAdjustViewBounds(true);
		new androidx.appcompat.app.AlertDialog.Builder(ctx).setTitle(id.replace('_', ' ')).setView(iv)
				.setPositiveButton(android.R.string.ok, null)
				.setOnDismissListener(d -> showThemeMenu()).show();
	}

	private androidx.activity.result.ActivityResultLauncher<String> customSnd;

	private Profile phone;
	private ProfileModel model;
	private final androidx.activity.result.ActivityResultLauncher<String> exportLauncher =
			registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts
					.CreateDocument("application/json"), this::doExport);
	private final androidx.activity.result.ActivityResultLauncher<String[]> importLauncher =
			registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts
					.OpenDocument(), this::doImport);

	private void doExport(android.net.Uri uri) {
		if (uri == null) return;
		try (java.io.OutputStream out = requireContext().getContentResolver().openOutputStream(uri)) {
			out.write(new com.google.gson.GsonBuilder().setPrettyPrinting().create()
					.toJson(model).getBytes("UTF-8"));
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.phone_exported);
		} catch (Exception e) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), String.valueOf(e.getMessage()));
		}
	}

	private void doImport(android.net.Uri uri) {
		if (uri == null) return;
		Context c = requireContext();
		try (java.io.InputStream in = c.getContentResolver().openInputStream(uri)) {
			java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			int n;
			while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
			ProfileModel m = new com.google.gson.Gson().fromJson(bo.toString("UTF-8"), ProfileModel.class);
			if (m == null) throw new IllegalArgumentException();
			String base = "Imported", name = base;
			for (int i = 2; new File(Config.getProfilesDir(), name).exists(); i++) name = base + " " + i;
			Profile p = PhoneProfiles.create(c, name);
			m.dir = p.getDir();
			PhoneProfiles.saveModel(m);
			PhoneProfiles.setActive(c, name);
			ru.playsoftware.j2meloader.util.ScreenToast.show(c, R.string.phone_imported);
			requireActivity().finish();
		} catch (Exception e) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(c, R.string.phone_import_failed);
		}
	}
	private int selPos = -1;

	private androidx.recyclerview.widget.RecyclerView.ViewHolder holderAt(int pos) {
		return getListView().findViewHolderForAdapterPosition(pos);
	}

	/** Nokia look for one preference row: white text on black, blue highlight on the selected row. */
	private void msg(String title, String text) {
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMessage(title, text);
		} else {
			new androidx.appcompat.app.AlertDialog.Builder(requireContext()).setTitle(title).setMessage(text)
					.setPositiveButton(android.R.string.ok, null).show();
		}
	}

	private static long sizeOf(java.io.File f) {
		if (f == null || !f.exists()) return 0;
		if (f.isFile()) return f.length();
		long t = 0;
		java.io.File[] c = f.listFiles();
		if (c != null) for (java.io.File x : c) t += sizeOf(x);
		return t;
	}

	private static String mb(long b) {
		return String.format(java.util.Locale.US, "%.1f MB", b / 1048576d);
	}

	private void filterPrefs(androidx.preference.PreferenceGroup g, String q) {
		for (int i = 0; i < g.getPreferenceCount(); i++) {
			Preference p = g.getPreference(i);
			if (p instanceof androidx.preference.PreferenceGroup) {
				filterPrefs((androidx.preference.PreferenceGroup) p, q);
				boolean any = false;
				androidx.preference.PreferenceGroup pg = (androidx.preference.PreferenceGroup) p;
				for (int k = 0; k < pg.getPreferenceCount(); k++) any |= pg.getPreference(k).isVisible();
				p.setVisible(q.isEmpty() || any);
			} else {
				String t = (String.valueOf(p.getTitle()) + " " + p.getSummary()).toLowerCase(java.util.Locale.ROOT);
				p.setVisible(q.isEmpty() || t.contains(q) || "tool_search".equals(p.getKey()));
			}
		}
	}

	private void setupGfxExtras() {
		final android.content.SharedPreferences pp = ru.playsoftware.j2meloader.home.PadPrefs.get(requireContext());
		final String[] hdN = {"Off", "2x", "3x"};
		final String[] upN = {"Pixel-art (Scale2x/3x)", "Smooth", "Off"};
		final Preference hd = findPreference("phone_hd_default");
		if (hd != null) {
			hd.setSummary(hdN[Math.max(1, Math.min(3, pp.getInt("hd_default", 1))) - 1]);
			hd.setOnPreferenceClickListener(p -> {
				if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
					((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(getString(R.string.hd_default), hdN,
							Math.max(1, Math.min(3, pp.getInt("hd_default", 1))) - 1, i -> {
								pp.edit().putInt("hd_default", i + 1).apply();
								hd.setSummary(hdN[i]);
								msg(getString(R.string.hd_default), "Applies next time a game starts. Games using 3D (M3G/Nokia/OpenGL) or direct bitmap access stay Off.");
							});
				}
				return true;
			});
		}
		final Preference up = findPreference("phone_upscale_mode");
		if (up != null) {
			up.setSummary(upN[Math.max(0, Math.min(2, pp.getInt("upscale_mode", 0)))]);
			up.setOnPreferenceClickListener(p -> {
				if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
					((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(getString(R.string.upscale_mode), upN,
							Math.max(0, Math.min(2, pp.getInt("upscale_mode", 0))), i -> {
								pp.edit().putInt("upscale_mode", i).apply();
								up.setSummary(upN[i]);
							});
				}
				return true;
			});
		}
	}

	private void setupTools() {
		setupGfxExtras();
		Preference sp = findPreference("tool_search");
		if (sp != null) sp.setOnPreferenceClickListener(p -> {
			ru.playsoftware.j2meloader.home.MiniApps.input(requireContext(), getString(R.string.tool_search), "", false,
					q -> filterPrefs(getPreferenceScreen(), q.toLowerCase(java.util.Locale.ROOT)));
			return true;
		});
		Preference st = findPreference("tool_storage");
		if (st != null) st.setOnPreferenceClickListener(p -> {
			final android.content.Context c = requireContext().getApplicationContext();
			new Thread(() -> {
				java.io.File root = new java.io.File(ru.playsoftware.j2meloader.config.Config.getEmulatorDir());
				StringBuilder sb = new StringBuilder();
				long total = 0;
				java.io.File[] kids = root.listFiles();
				if (kids != null) for (java.io.File k : kids) {
					long n = sizeOf(k);
					total += n;
					sb.append(k.getName()).append(": ").append(mb(n)).append('\n');
				}
				long pics = sizeOf(new java.io.File(ru.playsoftware.j2meloader.config.Config.SCREENSHOTS_DIR));
				sb.append("Photos & screenshots: ").append(mb(pics)).append("\nTotal: ").append(mb(total + pics));
				final String out = sb.toString();
				if (getActivity() != null) getActivity().runOnUiThread(() -> msg(getString(R.string.tool_storage), out));
			}).start();
			return true;
		});
		Preference lg = findPreference("tool_log");
		if (lg != null) lg.setOnPreferenceClickListener(p -> {
			new Thread(() -> {
				try {
					Process pr = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-t", "400", "*:W"});
					java.io.File f = new java.io.File(ru.playsoftware.j2meloader.config.Config.getEmulatorDir(), "log.txt");
					try (java.io.InputStream in = pr.getInputStream(); java.io.FileOutputStream os = new java.io.FileOutputStream(f)) {
						byte[] buf = new byte[8192];
						int n;
						while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
					}
					if (getActivity() == null) return;
					getActivity().runOnUiThread(() -> {
						try {
							android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(requireContext(),
									requireContext().getPackageName() + ".provider", f);
							android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_SEND)
									.setType("text/plain").putExtra(android.content.Intent.EXTRA_STREAM, u)
									.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
							startActivity(android.content.Intent.createChooser(it, getString(R.string.tool_log)));
						} catch (Exception e) {
							msg(getString(R.string.tool_log), "Saved to " + f.getAbsolutePath());
						}
					});
				} catch (Exception e) {
					if (getActivity() != null) getActivity().runOnUiThread(() -> msg(getString(R.string.tool_log), "Could not read the log"));
				}
			}).start();
			return true;
		});
		Preference up = findPreference("tool_update");
		if (up != null) up.setOnPreferenceClickListener(p -> {
			final String cur;
			String v = "?";
			try {
				v = requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), 0).versionName;
			} catch (Exception ignored) {
			}
			cur = v;
			new Thread(() -> {
				String out;
				try {
					java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
							"https://api.github.com/repos/Kihra09/ArigatoMe/releases/latest").openConnection();
					c.setConnectTimeout(8000);
					c.setReadTimeout(8000);
					if (c.getResponseCode() == 404) {
						out = "No release published yet.\nInstalled: " + cur;
					} else {
						StringBuilder sb = new StringBuilder();
						try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))) {
							String line;
							while ((line = r.readLine()) != null) sb.append(line);
						}
						org.json.JSONObject j = new org.json.JSONObject(sb.toString());
						String tag = j.optString("tag_name");
						out = tag.replace("v", "").equals(cur) ? "You are up to date (" + cur + ")."
								: "Latest: " + tag + "\nInstalled: " + cur + "\n" + j.optString("html_url");
					}
				} catch (Exception e) {
					out = "Could not check for updates.";
				}
				final String fo = out;
				if (getActivity() != null) getActivity().runOnUiThread(() -> msg(getString(R.string.tool_update), fo));
			}).start();
			return true;
		});
	}

	private void style(android.view.View v) {
		android.widget.TextView t = v.findViewById(android.R.id.title);
		android.widget.TextView sm = v.findViewById(android.R.id.summary);
		android.widget.ImageView ic = v.findViewById(android.R.id.icon);
		boolean header = !v.isClickable();
		boolean g = grid() && !header;
		if (v instanceof android.widget.LinearLayout) {
			android.widget.LinearLayout ll = (android.widget.LinearLayout) v;
			ll.setOrientation(g ? android.widget.LinearLayout.VERTICAL : android.widget.LinearLayout.HORIZONTAL);
			ll.setGravity(g ? android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.CENTER_VERTICAL);
			for (int i = 0; i < ll.getChildCount(); i++) {
				android.view.View ch = ll.getChildAt(i);
				android.view.ViewGroup.LayoutParams lp = ch.getLayoutParams();
				if (lp instanceof android.widget.LinearLayout.LayoutParams) {
					android.widget.LinearLayout.LayoutParams ml = (android.widget.LinearLayout.LayoutParams) lp;
					if (ch.getId() == android.R.id.widget_frame || ch.getId() == androidx.preference.R.id.icon_frame) continue;
					ml.width = g ? android.view.ViewGroup.LayoutParams.MATCH_PARENT : 0;
					ml.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
					ml.weight = g ? 0 : 1;
					ch.setLayoutParams(ml);
				}
			}
		}
		if (t != null && g) {
			t.setSingleLine(true);
			t.setHorizontallyScrolling(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
			t.setMarqueeRepeatLimit(-1);
			t.setSelected(true);
		}
		if (t != null) t.setGravity(g ? android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.START);
		if (sm != null) sm.setVisibility(g ? android.view.View.GONE : (sm.getText().length() > 0
				? android.view.View.VISIBLE : android.view.View.GONE));
		ru.playsoftware.j2meloader.home.Brand.setCurrent(model.phoneBrand, "light".equals(model.uiTheme));
		int pos = getListView().getChildAdapterPosition(v);
		SettingsStyler.rowLook(v, header, pos == selPos, g ? 0.85f : 1f);
		if (sm != null && (g || header)) sm.setVisibility(android.view.View.GONE);
	}

	private void restyleAll() {
		androidx.recyclerview.widget.RecyclerView rv = getListView();
		for (int i = 0; i < rv.getChildCount(); i++) style(rv.getChildAt(i));
	}

	@Override
	public void onViewCreated(@androidx.annotation.NonNull android.view.View view, @androidx.annotation.Nullable Bundle b) {
		super.onViewCreated(view, b);
		final androidx.recyclerview.widget.RecyclerView rv = getListView();
		rv.setBackground(SettingsStyler.bg());
		applyMode();
		rv.addOnChildAttachStateChangeListener(new androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener() {
			@Override
			public void onChildViewAttachedToWindow(@androidx.annotation.NonNull android.view.View v) {
				style(v);
			}

			@Override
			public void onChildViewDetachedFromWindow(@androidx.annotation.NonNull android.view.View v) {
			}
		});
		rv.post(() -> {
			if (rv.getAdapter() != null) {
				rv.getAdapter().registerAdapterDataObserver(new androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
					@Override
					public void onChanged() {
						rv.post(PhoneSettingsFragment.this::restyleAll);
					}

					@Override
					public void onItemRangeChanged(int s, int c) {
						rv.post(PhoneSettingsFragment.this::restyleAll);
					}

					@Override
					public void onItemRangeChanged(int s, int c, @androidx.annotation.Nullable Object p) {
						rv.post(PhoneSettingsFragment.this::restyleAll);
					}
				});
			}
			move(1);
		});
	}

	/** Keypad up/down: move the highlight to the next selectable row. */
	public void move(int d) {
		step(selPos, d * (grid() ? SPAN : 1), 0);
	}

	/** Keypad left/right: only meaningful in grid mode. */
	public void moveSide(int d) {
		if (grid()) step(selPos, d, 0);
	}

	private static final int SPAN = 4;

	private boolean grid() {
		return false; // settings are always a plain list
	}

	/** Which adapter positions are category headers (they span the whole grid row). */
	private java.util.List<Boolean> headerFlags() {
		java.util.List<Boolean> out = new ArrayList<>();
		collect(getPreferenceScreen(), out);
		return out;
	}

	private void collect(androidx.preference.PreferenceGroup g, java.util.List<Boolean> out) {
		for (int i = 0; i < g.getPreferenceCount(); i++) {
			Preference p = g.getPreference(i);
			if (!p.isVisible()) continue;
			if (p instanceof androidx.preference.PreferenceGroup) {
				out.add(Boolean.TRUE);
				collect((androidx.preference.PreferenceGroup) p, out);
			} else {
				out.add(Boolean.FALSE);
			}
		}
	}

	/** Grid or list layout of the settings, from the global Icon view mode. */
	private void applyMode() {
		final androidx.recyclerview.widget.RecyclerView rv = getListView();
		if (grid()) {
			androidx.recyclerview.widget.GridLayoutManager gm =
					new androidx.recyclerview.widget.GridLayoutManager(requireContext(), SPAN);
			gm.setSpanSizeLookup(new androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup() {
				@Override
				public int getSpanSize(int position) {
					java.util.List<Boolean> flags = headerFlags();
					return position < flags.size() && flags.get(position) ? SPAN : 1;
				}
			});
			rv.setLayoutManager(gm);
		} else {
			rv.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(requireContext()));
		}
		if (rv.getAdapter() != null) rv.getAdapter().notifyDataSetChanged();
		rv.post(this::restyleAll);
	}

	private void step(int from, int d, int tries) {
		final androidx.recyclerview.widget.RecyclerView rv = getListView();
		if (rv.getAdapter() == null) return;
		final int i = from + d;
		if (i < 0 || i >= rv.getAdapter().getItemCount()) return;
		rv.scrollToPosition(i);
		rv.post(() -> {
			androidx.recyclerview.widget.RecyclerView.ViewHolder vh = holderAt(i);
			if (vh == null && tries < 3) {
				step(from, d, tries + 1);
				return;
			}
			if (vh != null && !vh.itemView.isClickable()) {
				step(i, d > 0 ? 1 : -1, 0);
				return;
			}
			selPos = i;
			restyleAll();
		});
	}

	/** Keypad OK: click the highlighted row. */
	public void activate() {
		if (selPos < 0) return;
		androidx.recyclerview.widget.RecyclerView.ViewHolder vh = holderAt(selPos);
		if (vh != null) vh.itemView.performClick();
		getListView().postDelayed(this::restyleAll, 150);
	}

	@Override
	public void onDisplayPreferenceDialog(@androidx.annotation.NonNull Preference p) {
		if (p instanceof ListPreference && getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			final ListPreference lp = (ListPreference) p;
			CharSequence[] e = lp.getEntries();
			final CharSequence[] v = lp.getEntryValues();
			if (e != null && v != null) {
				String[] items = new String[e.length];
				for (int i = 0; i < e.length; i++) items[i] = String.valueOf(e[i]);
				((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(
						String.valueOf(lp.getTitle()), items, lp.findIndexOfValue(lp.getValue()), i -> {
							String val = v[i].toString();
							if (lp.callChangeListener(val)) lp.setValue(val);
						});
				return;
			}
		}
		super.onDisplayPreferenceDialog(p);
	}

	@Override
	public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
		customWp = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
			if (uri == null) return;
			boolean ok = ru.playsoftware.j2meloader.util.Wallpaper.save(requireContext(), uri);
			if (ok) {
				model.wallpaper = "custom";
				PhoneProfiles.saveModel(model);
				requireActivity().recreate();
			}
		});
		customSnd = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
			if (uri == null) return;
			try (java.io.InputStream in = requireContext().getContentResolver().openInputStream(uri);
				 java.io.FileOutputStream out = new java.io.FileOutputStream(
						 new java.io.File(requireContext().getFilesDir(), "key_custom.snd"))) {
				byte[] buf = new byte[8192];
				int n;
				while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
				model.keySound = "custom";
				PhoneProfiles.saveModel(model);
				ru.playsoftware.j2meloader.home.PhoneKeypadView.reloadCustomSound();
				requireActivity().recreate();
			} catch (Exception e) {
				ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.error);
			}
		});
		phone = PhoneProfiles.active(requireContext());
		model = PhoneProfiles.loadModel(phone);
		ru.playsoftware.j2meloader.home.Brand.setCurrent(model.phoneBrand, "light".equals(model.uiTheme));
		getPreferenceManager().setPreferenceDataStore(new Store());
		setPreferencesFromResource(R.xml.phone_preferences, rootKey);
		String mode = requireActivity().getIntent().getStringExtra("mode");
		boolean appMode = "app".equals(mode);
		// phone = the phone itself (name, bezel, theme, resolution); emulator = games (speed, graphics, sound, keys)
		String[] drop;
		if (appMode) {
			drop = new String[]{"cat_phone", "cat_perf", "cat_gfx", "cat_sound", "cat_keypad", "cat_custom", "cat_playing", "cat_extras"};
		} else if ("emulator".equals(mode)) {
			// the one game option left of "While playing": vibration, next to FPS
			Preference vib = findPreference("pref_vibration_switch");
			androidx.preference.PreferenceGroup playing = (androidx.preference.PreferenceGroup) findPreference("cat_playing");
			androidx.preference.PreferenceGroup perf = (androidx.preference.PreferenceGroup) findPreference("cat_perf");
			if (vib != null && playing != null && perf != null) {
				playing.removePreference(vib);
				vib.setOrder(Integer.MAX_VALUE);
				perf.addPreference(vib);
			}
			drop = new String[]{"cat_phone", "cat_keypad", "cat_playing"};
		} else {
			drop = new String[]{"cat_perf", "cat_gfx", "cat_sound", "cat_keypad", "cat_custom", "cat_playing", "cat_extras",
					"cat_home", "cat_appearance", "cat_storage", "cat_tools", "cat_app"};
		}
		for (String k : drop) {
			Preference c = findPreference(k);
			if (c != null) getPreferenceScreen().removePreference(c);
		}
		for (String k : new String[]{"phone_icon", "phone_brand", "phone_nth", "phone_scale", "cat_home", "pref_pause_screen",
				"pref_weather_loc", "pref_boot_anim", "tool_search", "tool_update", "tool_storage", "pref_add_cutout_area",
				"pref_theme", "phone_skin", "phone_type", "pref_key_anim", "pref_key_repeat", "pref_keypad_alpha",
				"pref_key_vibration_ms", "phone_sharp_text", "pref_screenshot_switch", "pref_list_order",
				"pref_wakelock_switch"}) {
			Preference hp = findPreference(k);
			if (hp != null) hp.setVisible(false);
		}
		setupCommon();
		Preference iv = findPreference("pref_icon_view");
		if (iv == null) iv = findPreference("pref_icon_view_b");
		Preference fs = findPreference("pref_font_size");
		if (fs != null) {
			fs.setOnPreferenceChangeListener((p, nv) -> {
				prefs().edit().putString("pref_font_size", String.valueOf(nv)).apply();
				ru.playsoftware.j2meloader.util.Fonts.reload(requireContext());
				requireView().postDelayed(() -> requireActivity().recreate(), 250);
				return true;
			});
		}
		Preference fo = findPreference("pref_font_outline");
		if (fo != null) {
			fo.setOnPreferenceChangeListener((p, nv) -> {
				prefs().edit().putBoolean("pref_font_outline", Boolean.TRUE.equals(nv)).apply();
				ru.playsoftware.j2meloader.util.Fonts.reload(requireContext());
				requireView().postDelayed(() -> requireActivity().recreate(), 250);
				return true;
			});
		}
		setupTools();
		Preference mg = findPreference("pref_manage_apps");
		if (mg != null) {
			mg.setOnPreferenceClickListener(p -> {
				android.content.Intent it = new android.content.Intent(requireContext(), ru.playsoftware.j2meloader.MainActivity.class);
				it.putExtra("manage_apps", true);
				it.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
				startActivity(it);
				requireActivity().finish();
				return true;
			});
		}
		if (iv != null) {
			iv.setOnPreferenceChangeListener((p, nv) -> {
				requireView().postDelayed(this::applyMode, 200);
				return true;
			});
		}
		if (appMode) {
			return;
		}

		for (String k : new String[]{"phone_ui_theme", "phone_brand", "phone_wallpaper"}) {
			Preference tp = findPreference(k);
			if (tp == null) continue;
			tp.setOnPreferenceChangeListener((p, nv) -> {
				if ("phone_wallpaper".equals(p.getKey()) && "custom".equals(String.valueOf(nv))) {
					customWp.launch("image/*");
					return false;
				}
				requireView().postDelayed(() -> requireActivity().recreate(), 250);
				return true;
			});
		}
		Preference ks = findPreference("phone_key_sound");
		if (ks != null) {
			ks.setOnPreferenceChangeListener((p, nv) -> {
				if ("custom".equals(String.valueOf(nv))) {
					customSnd.launch("audio/*");
					return false;
				}
				return true;
			});
		}
		Preference name = findPreference("phone_name");
		if (name != null) {
			name.setSummary(phone.getName());
			name.setOnPreferenceClickListener(p -> {
				showRename(name);
				return true;
			});

		}
		ListPreference typePref = findPreference("phone_type");
		if (typePref != null) {
			typePref.setOnPreferenceChangeListener((p, v) -> {
				requireView().post(() -> {
					ListPreference size = findPreference("phone_screen_size");
					if (size != null) size.setValue(model.screenWidth + "x" + model.screenHeight);
				});
				return true;
			});

		}
		Preference keymap = findPreference("phone_keymap");
		if (keymap != null) {
			keymap.setOnPreferenceClickListener(p -> {
				showKeyMapDialog();
				return true;
			});

		}
		nthPicker = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(), uris -> {
			if (uris == null || uris.isEmpty()) return;
			java.util.List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.importUris(requireContext(), uris);
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(),
					ids.isEmpty() ? getString(R.string.nth_bad) : ids.size() + " theme(s) added");
			if (!ids.isEmpty()) showThemeMenu();
		});
		Preference nth = findPreference("phone_nth");
		if (nth != null) {
			String cur = ru.playsoftware.j2meloader.util.NthTheme.activeId(requireContext());
			nth.setSummary(cur == null ? "Default" : cur);
			nth.setOnPreferenceClickListener(p -> {
				showThemeMenu();
				return true;
			});
		}
		Preference rs = findPreference("phone_reset");
		if (rs != null) {
			rs.setOnPreferenceClickListener(p -> {
				Runnable doReset = () -> {
					PhoneProfiles.saveModel(new ru.playsoftware.j2meloader.config.ProfileModel(phone.getDir()));
					requireActivity().recreate();
				};
				if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
					((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenConfirm(
							getString(R.string.phone_reset), getString(R.string.phone_reset_confirm), doReset);
				} else {
					doReset.run();
				}
				return true;
			});
		}
		Preference ex = findPreference("phone_export");
		if (ex != null) {
			ex.setOnPreferenceClickListener(p -> {
				exportLauncher.launch(phone.getName() + ".phone.json");
				return true;
			});
		}
		Preference im = findPreference("phone_import");
		if (im != null) {
			im.setOnPreferenceClickListener(p -> {
				importLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
				return true;
			});

		}
		Preference del = findPreference("phone_delete");
		if (del != null) {
			del.setOnPreferenceClickListener(p -> {
				showDelete();
				return true;
			});

		}
		ListPreference bank = findPreference("phone_sound_bank");
		if (bank != null) {
			List<String> names = new ArrayList<>();
			List<String> values = new ArrayList<>();
			names.add(getString(R.string.phone_sound_default));
			values.add("");
			File[] files = new File(Config.getSoundbanksDir()).listFiles();
			if (files != null) {
				for (File f : files) {
					if (f.isFile()) {
						names.add(f.getName());
						values.add(f.getName());
					}
				}
			}
			bank.setEntries(names.toArray(new String[0]));
			bank.setEntryValues(values.toArray(new String[0]));
		}
	}

	private java.util.Map<Integer, Integer> readKeyMap() {
		java.util.Map<Integer, Integer> map = new java.util.LinkedHashMap<>();
		if (model.keyMap != null && !model.keyMap.isEmpty()) {
			for (String pair : model.keyMap.split(";")) {
				String[] kv = pair.split("=");
				if (kv.length == 2) {
					try {
						map.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1]));
					} catch (NumberFormatException ignored) {
					}
				}
			}
		}
		return map;
	}

	private void writeKeyMap(java.util.Map<Integer, Integer> map) {
		StringBuilder sb = new StringBuilder();
		for (java.util.Map.Entry<Integer, Integer> e : map.entrySet()) {
			if (sb.length() > 0) sb.append(';');
			sb.append(e.getKey()).append('=').append(e.getValue());
		}
		model.keyMap = sb.toString();
		PhoneProfiles.saveModel(model);
	}

	/** Remap a keypad key: first pick the key, then what it should do. */
	private void showKeyMapDialog() {
		Context context = requireContext();
		String[] names = getResources().getStringArray(R.array.phone_keys_entries);
		String[] ids = getResources().getStringArray(R.array.phone_keys_values);
		java.util.Map<Integer, Integer> map = readKeyMap();
		String[] labels = new String[names.length];
		for (int i = 0; i < names.length; i++) {
			Integer to = map.get(Integer.parseInt(ids[i]));
			String target = "";
			if (to != null) {
				for (int j = 0; j < ids.length; j++) {
					if (Integer.parseInt(ids[j]) == to) target = " \u2192 " + names[j];
				}
			}
			labels[i] = names[i] + target;
		}
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(context)
				.setTitle(R.string.phone_keymap_pick)
				.setItems(labels, (d, which) -> {
					int from = Integer.parseInt(ids[which]);
					String[] targets = new String[names.length + 1];
					targets[0] = getString(R.string.phone_keymap_default);
					System.arraycopy(names, 0, targets, 1, names.length);
					new AlertDialog.Builder(context)
							.setTitle(getString(R.string.phone_keymap_to))
							.setItems(targets, (d2, w2) -> {
								java.util.Map<Integer, Integer> m = readKeyMap();
								if (w2 == 0) {
									m.remove(from);
								} else {
									m.put(from, Integer.parseInt(ids[w2 - 1]));
								}
								writeKeyMap(m);
							}).show();
				})
				.setNeutralButton(R.string.phone_keymap_reset_all, (d, w) -> writeKeyMap(new java.util.LinkedHashMap<>()))
				.setPositiveButton(android.R.string.ok, null)
				.create());
	}

	private void showDelete() {
		Context context = requireContext();
		if (PhoneProfiles.list().size() <= 1) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(context, R.string.phone_delete_last);
			return;
		}
		Runnable yes = () -> {
			phone.delete();
			PhoneProfiles.setActive(context, "");
			PhoneProfiles.active(context);
			requireActivity().finish();
		};
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenConfirm(
					getString(R.string.phone_delete), getString(R.string.phone_delete_confirm), yes);
		}
	}

	private void showRename(Preference pref) {
		Context context = requireContext();
		EditText edit = new EditText(context);
		edit.setText(phone.getName());
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(context)
				.setTitle(R.string.phone_name)
				.setView(edit)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					String n = edit.getText().toString().trim();
					if (n.isEmpty() || n.contains("/") || new File(Config.getProfilesDir(), n).exists()) {
						ru.playsoftware.j2meloader.util.ScreenToast.show(context, R.string.phone_name_invalid);
						return;
					}
					String oldName = phone.getName();
					if (phone.renameTo(n)) {
						PhoneProfiles.renameOwner(context, oldName, n);
						PhoneProfiles.setActive(context, n);
						model.dir = phone.getDir();
						pref.setSummary(n);
					}
				}).create());
	}

	private SharedPreferences prefs() {
		return PreferenceManager.getDefaultSharedPreferences(requireContext());
	}

	private class Store extends PreferenceDataStore {
		@Override
		public String getString(String key, String def) {
			switch (key) {
				case "phone_perf":
					return model.fpsLimit == 0 ? "fast" : (model.fpsLimit <= 20 ? "saver" : "normal");
				case "phone_scale":
					return String.valueOf(model.screenScaleType);
				case "phone_screen_size":
					return model.screenWidth + "x" + model.screenHeight;
				case "phone_sound_bank":
					return model.soundBank == null ? "" : model.soundBank;
				case "phone_skin":
					return model.phoneSkin == null ? "candy" : model.phoneSkin;
				case "phone_filter":
					return model.filterMode == null ? "off" : model.filterMode;
				case "phone_icon":
					return model.phoneIcon == null ? "" : model.phoneIcon;
				case "pref_icon_view_b":
					return prefs().getString("pref_icon_view", "grid");
				case "phone_brand":
					return model.phoneBrand == null ? "nokia" : model.phoneBrand;
				case "phone_ui_theme":
					return model.uiTheme == null ? "dark" : model.uiTheme;
				case "phone_wallpaper":
					return model.wallpaper == null ? "" : model.wallpaper;
				case "phone_key_sound":
					return model.keySound == null || model.keySound.isEmpty()
							? prefs().getString("pref_key_sound", "off") : model.keySound;
				case "phone_type":
					return !model.phoneTouch ? "keypad" : (model.phoneLandscape ? "touch_landscape" : "touch");
				default:
					return prefs().getString(key, def);
			}
		}

		@Override
		public void putString(String key, String value) {
			switch (key) {
				case "phone_perf":
					model.fpsLimit = "fast".equals(value) ? 0 : ("saver".equals(value) ? 20 : 30);
					break;
				case "phone_scale":
					model.screenScaleType = Integer.parseInt(value);
					break;
				case "phone_screen_size": {
					String[] wh = value.split("x");
					model.screenWidth = Integer.parseInt(wh[0]);
					model.screenHeight = Integer.parseInt(wh[1]);
					break;
				}
				case "phone_sound_bank":
					model.soundBank = value.isEmpty() ? null : value;
					break;
				case "phone_skin":
					model.phoneSkin = value;
					break;
				case "phone_filter":
					model.filterMode = value;
					break;
				case "phone_icon":
					model.phoneIcon = value;
					break;
				case "pref_icon_view_b":
					prefs().edit().putString("pref_icon_view", value).apply();
					return;
				case "phone_brand":
					model.phoneBrand = value;
					break;
				case "phone_ui_theme":
					model.uiTheme = value;
					break;
				case "phone_wallpaper":
					model.wallpaper = value;
					break;
				case "phone_key_sound":
					model.keySound = value;
					break;
				case "phone_type": {
					model.phoneTouch = !"keypad".equals(value);
					model.phoneLandscape = "touch_landscape".equals(value);
					boolean wide = model.screenWidth > model.screenHeight;
					if (wide != model.phoneLandscape) {
						int t = model.screenWidth;
						model.screenWidth = model.screenHeight;
						model.screenHeight = t;
					}
					break;
				}
				case VkThemes.PREF:
					prefs().edit().putString(key, value).apply();
					VkThemes.apply(Integer.parseInt(value), model);
					break;
				default:
					prefs().edit().putString(key, value).apply();
					return;
			}
			PhoneProfiles.saveModel(model);
		}

		@Override
		public boolean getBoolean(String key, boolean def) {
			switch (key) {
				case "phone_sharp_text":
					return !model.fontAA;
				case "phone_smooth":
					return model.screenFilter;
				case "phone_show_fps":
					return model.showFps;
				case "phone_vk_feedback":
					return model.vkFeedback;
				default:
					return prefs().getBoolean(key, def);
			}
		}

		@Override
		public void putBoolean(String key, boolean value) {
			switch (key) {
				case "phone_sharp_text":
					model.fontAA = !value;
					break;
				case "phone_smooth":
					model.screenFilter = value;
					break;
				case "phone_show_fps":
					model.showFps = value;
					break;
				case "phone_vk_feedback":
					model.vkFeedback = value;
					break;
				default:
					prefs().edit().putBoolean(key, value).apply();
					return;
			}
			PhoneProfiles.saveModel(model);
		}
	}
}
