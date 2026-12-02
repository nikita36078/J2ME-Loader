/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2020 Nikita Shakarun
 * Copyright 2018-2022 Yury Kharchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.applist;

import static ru.playsoftware.j2meloader.util.Constants.KEY_APP_URI;
import static ru.playsoftware.j2meloader.util.Constants.KEY_MIDLET_NAME;
import static ru.playsoftware.j2meloader.util.Constants.PREF_APPS_VIEW;
import static ru.playsoftware.j2meloader.util.Constants.PREF_APP_SORT;
import static ru.playsoftware.j2meloader.util.Constants.PREF_LAST_PATH;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDiskIOException;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.view.ContextMenu;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ConfigActivity;
import ru.playsoftware.j2meloader.config.ProfilesActivity;
import ru.playsoftware.j2meloader.databinding.FragmentAppsListBinding;
import ru.playsoftware.j2meloader.info.HelpDialogFragment;
import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.util.AppUtils;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.LogUtils;
import ru.woesss.j2me.installer.BatchInstallerDialog;
import ru.woesss.j2me.installer.InstallerDialog;

public class AppsListFragment extends Fragment implements MenuProvider {
	private static final String TAG = AppsListFragment.class.getSimpleName();

	private final ActivityResultLauncher<String> openFileLauncher = registerForActivityResult(
			FileUtils.getFilePicker(),
			this::onPickFileResult);
	private final AppsListAdapter adapter = new AppsListAdapter(this);
	private Uri appUri;
	private SharedPreferences preferences;
	private AppRepository appRepository;
	private Disposable searchViewDisposable;
	private static Runnable refresher;

	/** Re-sorts / re-filters the game list after the Game tools page changed the order or filter. */
	public static void refreshHook() {
		if (refresher != null) refresher.run();
	}

	private GridLayoutManager layoutManager;
	private androidx.recyclerview.widget.LinearSnapHelper cardSnap;
	private FragmentAppsListBinding binding;
	private DividerItemDecoration itemDecoration;

	public static AppsListFragment newInstance(Uri data) {
		AppsListFragment fragment = new AppsListFragment();
		Bundle args = new Bundle();
		args.putParcelable(KEY_APP_URI, data);
		fragment.setArguments(args);
		return fragment;
	}

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		Bundle args = requireArguments();
		appUri = args.getParcelable(KEY_APP_URI);
		args.remove(KEY_APP_URI);
		FragmentActivity activity = requireActivity();
		preferences = PreferenceManager.getDefaultSharedPreferences(activity);
		AppListModel appListModel = new ViewModelProvider(activity).get(AppListModel.class);
		appRepository = appListModel.getAppRepository();
		appRepository.observeErrors(this, this::alertDbError);
		appRepository.observeApps(this, this::onDbUpdated);
	}

	@Override
	public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
		binding = FragmentAppsListBinding.inflate(inflater, container, false);
		return binding.getRoot();
	}

	/** The global Grid / List choice from Phone Settings. */
	private int savedViewType() {
		String v = preferences.getString("games_view", "grid");
		return "list".equals(v) ? AppsListAdapter.LAYOUT_TYPE_LIST
				: "card".equals(v) ? AppsListAdapter.LAYOUT_TYPE_CARD : AppsListAdapter.LAYOUT_TYPE_GRID;
	}

	@SuppressLint("NotifyDataSetChanged")
	private GamePageView page;

	/** Card mode shows the fullscreen game page instead of the list. */
	private void syncPage() {
		if (binding == null || adapter == null) return;
		boolean card = savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD;
		if (card && page == null) {
			page = new GamePageView(requireContext());
			page.setPlay(this::launch);
			page.setActions(new GamePageView.Actions() {
				@Override
				public boolean isFavorite(AppItem item) {
					return preferences.getStringSet("pref_favorites", new java.util.HashSet<>()).contains(item.getPathExt());
				}

				@Override
				public void toggleFavorite(AppItem item) {
					AppsListFragment.this.toggleFavorite(item);
				}

				@Override
				public void rename(AppItem item) {
					renameItem(item);
				}

				@Override
				public void delete(AppItem item) {
					deleteItem(item);
				}
			});
			android.view.ViewGroup par = (android.view.ViewGroup) binding.list.getParent();
			par.addView(page, 1, new android.widget.FrameLayout.LayoutParams(-1, -1));
		}
		if (page != null) {
			page.setVisibility(card ? View.VISIBLE : View.GONE);
			if (card) page.setItems(adapter.getCurrentList());
		}
		binding.list.setVisibility(card ? View.GONE : View.VISIBLE);
	}

	private void setViewType(int viewType) {
		int spanCount;
		boolean card = viewType == AppsListAdapter.LAYOUT_TYPE_CARD;
		layoutManager.setOrientation(card ? RecyclerView.HORIZONTAL : RecyclerView.VERTICAL);
		if (card) {
			if (cardSnap == null) cardSnap = new androidx.recyclerview.widget.LinearSnapHelper();
			cardSnap.attachToRecyclerView(binding.list);
		} else if (cardSnap != null) {
			cardSnap.attachToRecyclerView(null);
		}
		if (card) {
			spanCount = 1;
			if (itemDecoration != null) {
				binding.list.removeItemDecoration(itemDecoration);
			}
		} else if (viewType == AppsListAdapter.LAYOUT_TYPE_GRID) {
			spanCount = gridSpan();
			if (itemDecoration != null) {
				binding.list.removeItemDecoration(itemDecoration);
			}
		} else {
			spanCount = 1;
			if (itemDecoration == null) {
				itemDecoration = new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL);
			}
			binding.list.removeItemDecoration(itemDecoration);
			binding.list.addItemDecoration(itemDecoration);
		}
		layoutManager.setSpanCount(spanCount);
		adapter.setLayout(viewType);
		adapter.notifyDataSetChanged();
		syncPage();
	}

	/** Called when the launcher comes back from settings. */
	/** True when the Applications/Games screen is in List mode. */
	public boolean isListMode() {
		return savedViewType() == AppsListAdapter.LAYOUT_TYPE_LIST;
	}

	public void applyViewMode() {
		if (binding == null || layoutManager == null) return;
		int t = savedViewType();
		if (adapter.getItemViewType(0) != t) setViewType(t);
	}

	private int gridSpan() {
		if (preferences.getBoolean("pref_home_keypad", true)) {
			return 4;
		}
		return Math.max(2, getResources().getConfiguration().screenWidthDp / 90);
	}

	/** Moves the highlighted game by rows/columns (used by the on-screen keypad). */
	public void moveSelection(int dRow, int dCol) {
		if (savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD && page != null && page.getVisibility() == View.VISIBLE) {
			if (dCol != 0) page.step(dCol);
			else if (dRow != 0) page.scrollStep(dRow);
			return;
		}
		int count = adapter.getItemCount();
		if (count == 0 || binding == null) {
			return;
		}
		int cur = adapter.getSelected();
		int next;
		if (cur < 0) {
			next = 0;
		} else {
			next = cur + dRow * layoutManager.getSpanCount() + dCol;
		}
		next = Math.max(0, Math.min(count - 1, next));
		adapter.setSelected(next);
		if (savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD) binding.list.smoothScrollToPosition(next);
		else binding.list.scrollToPosition(next);
	}

	public int selectedIndex() {
		return adapter == null ? -1 : adapter.getSelected();
	}

	public void setKind(int kind) {
		if (adapter != null) {
			adapter.setSelected(-1);
			adapter.setKind(kind);
		}
	}

	public java.util.List<AppItem> favorites() {
		return adapter == null ? new java.util.ArrayList<>() : adapter.favorites();
	}

	public java.util.List<AppItem> allItems() {
		return adapter == null ? new java.util.ArrayList<>() : adapter.allOwned();
	}

	public void launch(AppItem item) {
		Config.startApp(requireContext(), item.getTitle(), item.getPathExt(), false);
	}

	/** Opens the highlighted game. */
	public void launchSelected() {
		if (savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD && page != null && page.getVisibility() == View.VISIBLE) {
			page.playCurrent();
			return;
		}
		int pos = adapter.getSelected();
		if (pos < 0 || pos >= adapter.getItemCount()) {
			return;
		}
		AppItem item = adapter.itemAt(pos);
		Config.startApp(requireContext(), item.getTitle(), item.getPathExt(), false);
	}

	/** Opens the n-th game (1-9), like picking a numbered menu entry on a phone. */
	public void launchByNumber(int number) {
		int pos = number - 1;
		if (pos < 0 || pos >= adapter.getItemCount()) {
			return;
		}
		adapter.setSelected(pos);
		launchSelected();
	}

	/** Category tabs above the games ("All" plus every category in use). */
	private void rebuildTabs() {
		if (binding == null || adapter == null) {
			return;
		}
		if (getActivity() instanceof ru.playsoftware.j2meloader.MainActivity) {
			((ru.playsoftware.j2meloader.MainActivity) getActivity()).onGamesChanged(adapter.ownedCount());
		}
		java.util.List<String> cats = adapter.categories();
		if (!adapter.getCategory().isEmpty() && !cats.contains(adapter.getCategory())) {
			adapter.setCategory("");
		}
		android.widget.LinearLayout tabs = binding.categoryTabs;
		tabs.removeAllViews();
		binding.categoryScroll.setVisibility(cats.isEmpty() ? View.GONE : View.VISIBLE);
		if (cats.isEmpty()) {
			return;
		}
		java.util.List<String> all = new java.util.ArrayList<>();
		all.add("");
		all.addAll(cats);
		float d = getResources().getDisplayMetrics().density;
		for (String c : all) {
			android.widget.TextView t = new android.widget.TextView(requireContext());
			t.setText(c.isEmpty() ? getString(R.string.category_all) : c);
			boolean sel = c.equals(adapter.getCategory());
			t.setTextColor(sel ? ru.playsoftware.j2meloader.home.Brand.selFg() : ru.playsoftware.j2meloader.home.Brand.fg());
			t.setPadding((int) (14 * d), (int) (6 * d), (int) (14 * d), (int) (6 * d));
			android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
			bg.setCornerRadius(20 * d);
			bg.setColor(sel ? ru.playsoftware.j2meloader.home.Brand.cur().hi
					: (ru.playsoftware.j2meloader.home.Brand.fg() & 0x00FFFFFF) | 0x22000000);
			t.setBackground(bg);
			android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
					android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
					android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.setMargins((int) (4 * d), 0, (int) (4 * d), 0);
			t.setOnClickListener(v -> {
				adapter.setCategory(c);
				adapter.setSelected(-1);
				rebuildTabs();
			});
			tabs.addView(t, lp);
		}
	}

	/** Star and pound keys: previous / next category. */
	public void cycleCategory(int dir) {
		if (adapter == null) {
			return;
		}
		java.util.List<String> all = new java.util.ArrayList<>();
		all.add("");
		all.addAll(adapter.categories());
		int i = all.indexOf(adapter.getCategory());
		if (i < 0) i = 0;
		i = (i + dir + all.size()) % all.size();
		adapter.setCategory(all.get(i));
		adapter.setSelected(-1);
		rebuildTabs();
	}

	/** Called when the active phone changes: show that phone's games. */
	public void onPhoneChanged() {
		if (adapter != null) {
			adapter.setSelected(-1);
			adapter.refreshOwner();
		}
	}

	/** Left soft key: options of the highlighted game (screen resolution is the only setting). */
	public void showGameOptions() {
		if (adapter == null || adapter.getItemCount() == 0) {
			return;
		}
		if (adapter.getSelected() < 0) {
			adapter.setSelected(0);
		}
		showOptionsFor(adapter.itemAt(adapter.getSelected()));
	}

	/** Options of one game or application (also used for home screen favorites). */
	public void showOptionsFor(AppItem item) {
		if (item.isBuiltin()) {
			return;
		}
		if (item == null) {
			return;
		}
		String key = new java.io.File(item.getPathExt()).getName();
		boolean fav = preferences.getBoolean("fav_" + item.getPathExt(), false);
		boolean isApp = preferences.getBoolean("isapp_" + item.getPathExt(), false);
		final java.util.List<String> names = new java.util.ArrayList<>();
		final java.util.List<Runnable> acts = new java.util.ArrayList<>();
		names.add(getString(R.string.phone_resolution_title));
		acts.add(() -> PhoneProfiles.showResolutionDialog(requireActivity(), key));
		names.add(getString(fav ? R.string.opt_favorite_remove : R.string.opt_favorite_add));
		acts.add(() -> {
			preferences.edit().putBoolean("fav_" + item.getPathExt(), !fav).apply();
			adapter.refreshOwner();
		});
		if (fav) {
			names.add(getString(R.string.opt_move_earlier));
			acts.add(() -> {
				adapter.moveFavorite(item, -1);
				adapter.refreshOwner();
			});
			names.add(getString(R.string.opt_move_later));
			acts.add(() -> {
				adapter.moveFavorite(item, 1);
				adapter.refreshOwner();
			});
		}
		names.add(getString(isApp ? R.string.opt_mark_game : R.string.opt_mark_app));
		acts.add(() -> {
			preferences.edit().putBoolean("isapp_" + item.getPathExt(), !isApp).apply();
			adapter.setSelected(-1);
			adapter.refreshOwner();
		});
		names.add(getString(R.string.game_info));
		acts.add(() -> showInfo(item));
		names.add("Rate compatibility");
		acts.add(() -> {
			if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
				((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu("Does it work?",
						new String[]{"Works well", "Has glitches", "Broken", "Clear rating"}, 0, w -> {
							android.content.SharedPreferences.Editor e = preferences.edit();
							if (w == 3) e.remove("compat_" + key); else e.putInt("compat_" + key, w + 1);
							e.apply();
							adapter.refreshOwner();
						});
			}
		});
		names.add("Report broken game");
		acts.add(() -> {
			String body = "Game: " + item.getTitle() + "\nPhone: " + android.os.Build.MANUFACTURER + " "
					+ android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE
					+ "\nWhat went wrong:\n";
			Intent it = new Intent(Intent.ACTION_SEND).setType("text/plain")
					.putExtra(Intent.EXTRA_SUBJECT, "Broken game: " + item.getTitle())
					.putExtra(Intent.EXTRA_TEXT, body);
			startActivity(Intent.createChooser(it, "Report broken game"));
		});
		names.add(getString(R.string.game_backup_saves));
		acts.add(() -> backupSaves(item));
		names.add(getString(R.string.game_restore_saves));
		acts.add(() -> restoreSaves(item));
		names.add(getString(R.string.save_share));
		acts.add(() -> shareSaves(item));
		names.add(getString(R.string.save_restore_file));
		acts.add(() -> {
			restoreTarget = item;
			restoreLauncher.launch(new String[]{"*/*"});
		});
		names.add(getString(R.string.manage_move));
		acts.add(() -> chooseOtherPhone(new AppItem[]{item}));
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(item.getTitle(),
					names.toArray(new String[0]), 0, which -> acts.get(which).run());
		}
	}

	/** Filters the list by name (empty = show all). */
	public void search(String q) {
		if (adapter != null) adapter.getFilter().filter(q == null ? "" : q.toLowerCase());
	}

	public void reorderFavorite(int from, int to) {
		if (adapter != null) {
			adapter.reorderFavorite(from, to);
			adapter.refreshOwner();
		}
	}

	/** Asks for another phone and moves the given games to it. */
	private void chooseOtherPhone(AppItem[] games) {
		String active = PhoneProfiles.active(requireContext()).getName();
		java.util.List<String> names = new java.util.ArrayList<>();
		for (ru.playsoftware.j2meloader.config.Profile ph : PhoneProfiles.list()) {
			if (!ph.getName().equals(active)) {
				names.add(ph.getName());
			}
		}
		if (names.isEmpty()) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.manage_no_other_phone);
			return;
		}
		java.util.function.IntConsumer pick = which -> {
			android.content.SharedPreferences.Editor ed = preferences.edit();
			for (AppItem g : games) {
				ed.putString("own_" + g.getPathExt(), names.get(which));
			}
			ed.apply();
			adapter.refreshOwner();
		};
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(
					getString(R.string.manage_move), names.toArray(new String[0]), 0, pick);
		}
	}

	/** Pick several games of this phone, then delete or move them. */
	public void showManageApps() {
		final int n = adapter == null ? 0 : adapter.getItemCount();
		if (n == 0) {
			return;
		}
		final AppItem[] items = new AppItem[n];
		final String[] names = new String[n];
		final boolean[] checked = new boolean[n];
		for (int i = 0; i < n; i++) {
			items[i] = adapter.itemAt(i);
			names[i] = items[i].getTitle();
		}
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new androidx.appcompat.app.AlertDialog.Builder(requireContext())
				.setTitle(R.string.manage_apps)
				.setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
				.setNegativeButton(android.R.string.cancel, null)
				.setNeutralButton(R.string.manage_move, (d, w) -> {
					java.util.List<AppItem> sel = new java.util.ArrayList<>();
					for (int i = 0; i < n; i++) if (checked[i]) sel.add(items[i]);
					if (!sel.isEmpty()) chooseOtherPhone(sel.toArray(new AppItem[0]));
				})
				.setPositiveButton(R.string.manage_delete, (d, w) -> {
					java.util.List<AppItem> sel = new java.util.ArrayList<>();
					for (int i = 0; i < n; i++) if (checked[i]) sel.add(items[i]);
					if (sel.isEmpty()) return;
					new androidx.appcompat.app.AlertDialog.Builder(requireContext())
							.setMessage(R.string.message_delete)
							.setNegativeButton(android.R.string.cancel, null)
							.setPositiveButton(android.R.string.ok, (d2, w2) -> {
								for (AppItem g : sel) {
									AppUtils.deleteApp(g);
									appRepository.delete(g);
								}
							}).show();
				})
				.create());
	}

	private android.animation.ObjectAnimator chevAnim;

	private void setupGamesHeader() {
		int fg = ru.playsoftware.j2meloader.home.Brand.fg();
		ru.playsoftware.j2meloader.util.Fonts.applyFixed(binding.gamesTitle, 1.15f);
		binding.gamesTitle.setTextColor(fg);
		binding.gamesDots.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
		binding.gamesToggle.setTextColor(fg);
		binding.gamesInstall.setTextColor(fg);
		binding.gamesInstall.setOnClickListener(v -> installGame());
		binding.gamesGallery.setColorFilter(fg);
		binding.gamesAssist.setColorFilter(fg);
		binding.gamesAssist.setOnClickListener(v -> openAssistant());
		final Runnable glyph = () -> binding.gamesToggle.setText(isListMode() ? "\u25A6"
				: savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD ? "\u2630" : "\u25AD");
		glyph.run();
		binding.gamesToggle.setOnClickListener(v -> {
			int cur = savedViewType();
			preferences.edit().putString("games_view", cur == AppsListAdapter.LAYOUT_TYPE_LIST ? "grid"
					: cur == AppsListAdapter.LAYOUT_TYPE_GRID ? "card" : "list").apply();
			applyViewMode();
			glyph.run();
		});
		binding.gamesGallery.setOnClickListener(v -> {
			if (getActivity() instanceof ru.playsoftware.j2meloader.MainActivity) {
				((ru.playsoftware.j2meloader.MainActivity) getActivity()).openGameGallery();
			}
		});
		binding.gamesChev.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
		chevAnim = android.animation.ObjectAnimator.ofFloat(binding.gamesChev, "alpha", 0.15f, 0.9f);
		chevAnim.setDuration(900);
		chevAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
		chevAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
		chevAnim.start();
		binding.gamesChev.setOnClickListener(v -> openAssistant());
		final android.view.GestureDetector gd = new android.view.GestureDetector(requireContext(),
				new android.view.GestureDetector.SimpleOnGestureListener() {
					@Override
					public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
						if (vx < -700 && Math.abs(vx) > Math.abs(vy) * 1.4f) {
							openAssistant();
							return true;
						}
						return false;
					}
				});
		final float[] down = new float[2];
		final float minDx = 70 * getResources().getDisplayMetrics().density;
		binding.list.addOnItemTouchListener(new androidx.recyclerview.widget.RecyclerView.SimpleOnItemTouchListener() {
			@Override
			public boolean onInterceptTouchEvent(@NonNull androidx.recyclerview.widget.RecyclerView rv, @NonNull android.view.MotionEvent e) {
				if (savedViewType() == AppsListAdapter.LAYOUT_TYPE_CARD) return false;
				gd.onTouchEvent(e);
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
					down[0] = e.getX();
					down[1] = e.getY();
				} else if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
					float dx = e.getX() - down[0], dy = e.getY() - down[1];
					if (dx < -minDx && Math.abs(dx) > Math.abs(dy) * 1.6f) openAssistant();
				}
				return false;
			}
		});
		binding.gamesHeader.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
	}

	/** Page to the right of the game list: the Game assistant. */
	public void openAssistant() {
		if (getActivity() instanceof ru.playsoftware.j2meloader.MainActivity) {
			((ru.playsoftware.j2meloader.MainActivity) getActivity()).openGameAssistant();
		}
	}

	@Override
	public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
		view.setBackground(new ru.playsoftware.j2meloader.home.ThemeBg());
		try {
			java.io.File tr = new java.io.File(Config.getEmulatorDir(), ".trash");
			java.io.File[] old = tr.listFiles();
			if (old != null) for (java.io.File o : old) {
				if (System.currentTimeMillis() - o.lastModified() > 30L * 24 * 3600 * 1000) ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(o);
			}
		} catch (Throwable ignored) {
		}
		refresher = () -> {
			if (binding != null) adapter.refreshOrder();
		};
		setupGamesHeader();
		MenuHost menuHost = requireActivity();
		menuHost.addMenuProvider(this, getViewLifecycleOwner());

		adapter.setEmptyView(binding.empty);
		adapter.setPreferences(preferences);
		adapter.setOnListChanged(() -> {
			rebuildTabs();
			syncPage();
		});
		int viewType = savedViewType();
		int spanCount;
		if (viewType == AppsListAdapter.LAYOUT_TYPE_GRID) {
			spanCount = gridSpan();
		} else if (viewType == AppsListAdapter.LAYOUT_TYPE_CARD) {
			spanCount = 1;
		} else {
			spanCount = 1;
			itemDecoration = new DividerItemDecoration(view.getContext(), DividerItemDecoration.VERTICAL);
			binding.list.addItemDecoration(itemDecoration);
		}
		adapter.setLayout(viewType);
		layoutManager = new GridLayoutManager(requireContext(), spanCount);
		requireActivity().addOnConfigurationChangedListener(configuration -> {
			if (adapter.getItemViewType(0) == AppsListAdapter.LAYOUT_TYPE_GRID) {
				layoutManager.setSpanCount(gridSpan());
			}
		});
		binding.list.setLayoutManager(layoutManager);
		binding.list.setAdapter(adapter);
		page = null;
		adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
			private final Runnable r = () -> syncPage();

			private void kick() {
				if (binding != null) binding.list.removeCallbacks(r);
				if (binding != null) binding.list.post(r);
			}

			@Override public void onChanged() { kick(); }
			@Override public void onItemRangeInserted(int a, int b) { kick(); }
			@Override public void onItemRangeRemoved(int a, int b) { kick(); }
			@Override public void onItemRangeMoved(int a, int b, int c) { kick(); }
			@Override public void onItemRangeChanged(int a, int b) { kick(); }
		});
		if (viewType == AppsListAdapter.LAYOUT_TYPE_CARD) {
			layoutManager.setOrientation(RecyclerView.HORIZONTAL);
			cardSnap = new androidx.recyclerview.widget.LinearSnapHelper();
			cardSnap.attachToRecyclerView(binding.list);
		}
		syncPage();
	}

	private void alertDbError(Throwable throwable) {
		Activity activity = getActivity();
		if (activity == null) {
			Log.e(TAG, "Db error detected", throwable);
			return;
		}
		if (throwable instanceof SQLiteDiskIOException) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(activity, R.string.error_disk_io);
		} else {
			String msg = activity.getString(R.string.error) + ": " + throwable.getMessage();
			ru.playsoftware.j2meloader.util.ScreenToast.show(activity, msg);
		}
	}

	/** Picks .jar / .jad files and installs them. */
	public void installGame() {
		String start = preferences.getString(PREF_LAST_PATH, null);
		if (start == null || start.isEmpty()) {
			start = android.os.Environment.getExternalStorageDirectory().getPath();
		}
		openFileLauncher.launch(start);
	}

	private void onPickFileResult(List<Uri> uris) {
		if (uris == null || uris.isEmpty()) {
			return;
		}
		preferences.edit()
				.putString(PREF_LAST_PATH, uris.get(0).getPath())
				.apply();
		if (uris.size() == 1) {
			InstallerDialog.newInstance(uris.get(0)).show(getParentFragmentManager(), "installer");
		} else {
			BatchInstallerDialog.newInstance(uris).show(getParentFragmentManager(), "installer");
		}
	}

	/** Offers to install every .jar / .jad found under a folder. */
	public void importFolder(java.io.File dir) {
		final List<Uri> uris = new java.util.ArrayList<>();
		java.util.ArrayDeque<java.io.File> todo = new java.util.ArrayDeque<>();
		todo.add(dir);
		while (!todo.isEmpty() && uris.size() < 500) {
			java.io.File[] fs = todo.poll().listFiles();
			if (fs == null) continue;
			for (java.io.File f : fs) {
				String n = f.getName().toLowerCase(java.util.Locale.ROOT);
				if (f.isDirectory()) todo.add(f);
				else if (n.endsWith(".jar") || n.endsWith(".jad")) uris.add(Uri.fromFile(f));
			}
		}
		if (uris.isEmpty()) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(getActivity(), "No games found in " + dir.getName());
			return;
		}
		onPickFileResult(uris);
	}

	public void renameItem(AppItem item) {
		alertRename(item);
	}

	public void deleteItem(AppItem item) {
		alertDelete(item);
	}

	private void alertRename(AppItem item) {
		FragmentActivity activity = requireActivity();
		EditText editText = new EditText(activity);
		editText.setText(item.getTitle());
		float density = getResources().getDisplayMetrics().density;
		LinearLayout linearLayout = new LinearLayout(activity);
		LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT);
		int margin = (int) (density * 20);
		params.setMargins(margin, 0, margin, 0);
		linearLayout.addView(editText, params);
		int paddingVertical = (int) (density * 16);
		int paddingHorizontal = (int) (density * 8);
		editText.setPadding(paddingHorizontal, paddingVertical, paddingHorizontal, paddingVertical);
		AlertDialog.Builder builder = new AlertDialog.Builder(activity)
				.setTitle(R.string.action_context_rename)
				.setView(linearLayout)
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> {
					String title = editText.getText().toString().trim();
					if (title.equals("")) {
						ru.playsoftware.j2meloader.util.ScreenToast.show(getActivity(), R.string.error);
					} else {
						item.setTitle(title);
						appRepository.update(item);
					}
				})
				.setNegativeButton(android.R.string.cancel, null);
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(builder.create());
	}

	private void alertDelete(AppItem item) {
		AlertDialog.Builder builder = new AlertDialog.Builder(requireActivity())
				.setTitle(android.R.string.dialog_alert_title)
				.setMessage(R.string.message_delete)
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> softDelete(item))
				.setNegativeButton(android.R.string.cancel, null);
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(builder.create());
	}

	/** Moves the game aside for 5 seconds so Undo can bring it back; then it is deleted for good. */
	private void softDelete(final AppItem item) {
		final java.io.File trash = new java.io.File(Config.getEmulatorDir(), ".trash/" + System.currentTimeMillis());
		final java.io.File[] from = {new java.io.File(item.getPathExt()),
				new java.io.File(Config.getDataDir(), item.getPath()),
				new java.io.File(Config.getConfigsDir(), item.getPath())};
		boolean ok = trash.mkdirs();
		for (int k = 0; ok && k < from.length; k++) {
			if (from[k].exists()) ok = from[k].renameTo(new java.io.File(trash, String.valueOf(k)));
		}
		if (!ok || !(getActivity() instanceof ru.playsoftware.j2meloader.MainActivity)) {
			// could not move it aside: delete the old way
			for (int k = 0; k < from.length; k++) {
				java.io.File back = new java.io.File(trash, String.valueOf(k));
				if (back.exists() && !from[k].exists()) back.renameTo(from[k]);
			}
			AppUtils.deleteApp(item);
			appRepository.delete(item);
			return;
		}
		appRepository.delete(item);
		((ru.playsoftware.j2meloader.MainActivity) getActivity()).showUndo(item.getTitle() + " deleted \u2013 tap to undo", () -> {
			for (int k = 0; k < from.length; k++) {
				java.io.File t = new java.io.File(trash, String.valueOf(k));
				if (t.exists()) t.renameTo(from[k]);
			}
			appRepository.insert(item);
		}, () -> ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(trash));
	}

	@Override
	public void onCreateContextMenu(@NonNull ContextMenu menu, @NonNull View v,
									ContextMenu.ContextMenuInfo menuInfo) {
		MenuInflater inflater = requireActivity().getMenuInflater();
		inflater.inflate(R.menu.context_main, menu);
		if (!ShortcutManagerCompat.isRequestPinShortcutSupported(requireContext())) {
			menu.findItem(R.id.action_context_shortcut).setVisible(false);
		}

		AppItem appItem = ((AppItemLayout.AppItemMenuInfo) menuInfo).appItem;
		if (appItem.isBuiltin()) {
			menu.clear();
			return;
		}
		if (!new File(appItem.getPathExt() + Config.MIDLET_RES_FILE).exists()) {
			menu.findItem(R.id.action_context_reinstall).setVisible(false);
		}
	}

	@Override
	public boolean onContextItemSelected(MenuItem item) {
		AppItem appItem = ((AppItemLayout.AppItemMenuInfo) item.getMenuInfo()).appItem;
		int itemId = item.getItemId();
		if (itemId == R.id.action_context_shortcut) {
			requestAddShortcut(appItem);
		} else if (itemId == R.id.action_context_rename) {
			alertRename(appItem);
		} else if (itemId == R.id.action_context_settings) {
			startActivity(new Intent(requireActivity(), ru.playsoftware.j2meloader.settings.PhoneSettingsActivity.class));
		} else if (itemId == R.id.action_context_info) {
			showInfo(appItem);
		} else if (itemId == R.id.action_context_favorite) {
			toggleFavorite(appItem);
		} else if (itemId == R.id.action_context_category) {
			alertCategory(appItem);
		} else if (itemId == R.id.action_context_backup) {
			backupSaves(appItem);
		} else if (itemId == R.id.action_context_restore) {
			restoreSaves(appItem);
		} else if (itemId == R.id.action_context_reinstall) {
			InstallerDialog.newInstance(appItem.getId()).show(getParentFragmentManager(), "installer");
		} else if (itemId == R.id.action_context_delete) {
			alertDelete(appItem);
		} else {
			return super.onContextItemSelected(item);
		}
		return true;
	}

	private long dirSize(java.io.File f) {
		if (f.isFile()) {
			return f.length();
		}
		long total = 0;
		java.io.File[] kids = f.listFiles();
		if (kids != null) {
			for (java.io.File k : kids) {
				total += dirSize(k);
			}
		}
		return total;
	}

	private String hdLabel(String key) {
		android.content.SharedPreferences pp = ru.playsoftware.j2meloader.home.PadPrefs.get(requireContext());
		int v = pp.getInt("hd_" + key, pp.getInt("hd_default", 1));
		return v <= 1 ? "off" : v + "x";
	}

	private void showInfo(AppItem a) {
		String key = new java.io.File(a.getPathExt()).getName();
		long last = preferences.getLong("lp_" + key, 0);
		String category = preferences.getString("cat_" + a.getPathExt(), "-");
		String msg = a.getTitle() + "\n\n"
				+ "Vendor: " + a.getAuthor() + "\n"
				+ "Version: " + a.getVersion() + "\n"
				+ "Category: " + category + "\n"
				+ "Size: " + (dirSize(new java.io.File(a.getPathExt())) / 1024) + " KB\n"
				+ "Last played: " + (last == 0 ? "never"
				: android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", last)) + "\n"
				+ "Play time: " + ru.playsoftware.j2meloader.util.GameStats.format(
						ru.playsoftware.j2meloader.util.GameStats.time(requireContext(), key)) + "\n"
				+ "Launched: " + ru.playsoftware.j2meloader.util.GameStats.plays(requireContext(), key) + " times\n"
				+ "Saves: " + (dirSize(saveDir(a)) / 1024) + " KB\n"
				+ "HD: " + (hdLabel(key)) + "\n"
				+ "Location: " + a.getPathExt();
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMessage(getString(R.string.game_info), msg);
		}
	}

	/** Takes the item off the home screen (no-op if it is not a favorite). */
	public void removeFavorite(AppItem a) {
		if (a == null || adapter == null) return;
		java.util.Set<String> cur = new java.util.HashSet<>(preferences.getStringSet("pref_favorites", new java.util.HashSet<>()));
		if (cur.remove(a.getPathExt())) {
			preferences.edit().putStringSet("pref_favorites", cur).apply();
			adapter.refreshOrder();
		}
	}

	private void toggleFavorite(AppItem a) {
		java.util.Set<String> f = new java.util.HashSet<>(
				preferences.getStringSet("pref_favorites", new java.util.HashSet<>()));
		if (!f.remove(a.getPathExt())) {
			f.add(a.getPathExt());
		}
		preferences.edit().putStringSet("pref_favorites", f).apply();
		adapter.refreshOrder();
	}

	private void alertCategory(AppItem a) {
		final android.widget.EditText edit = new android.widget.EditText(requireContext());
		edit.setText(preferences.getString("cat_" + a.getPathExt(), ""));
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new androidx.appcompat.app.AlertDialog.Builder(requireContext())
				.setTitle(R.string.game_category)
				.setView(edit)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					preferences.edit().putString("cat_" + a.getPathExt(),
							edit.getText().toString().trim()).apply();
					adapter.refreshOrder();
				}).create());
	}

	private java.io.File saveDir(AppItem a) {
		return new java.io.File(Config.getDataDir() + new java.io.File(a.getPathExt()).getName());
	}

	private java.io.File backupFile(AppItem a) {
		return new java.io.File(Config.getEmulatorDir() + "/backups/"
				+ new java.io.File(a.getPathExt()).getName() + ".zip");
	}

	private void backupSaves(AppItem a) {
		java.io.File src = saveDir(a);
		java.io.File dst = backupFile(a);
		try {
			if (!src.isDirectory()) {
				throw new java.io.IOException("no saves");
			}
			//noinspection ResultOfMethodCallIgnored
			dst.getParentFile().mkdirs();
			//noinspection ResultOfMethodCallIgnored
			dst.delete();
			new net.lingala.zip4j.ZipFile(dst).addFolder(src);
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), getString(R.string.game_backup_done, dst.getPath()));
		} catch (Exception e) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_backup_failed);
		}
	}

	private AppItem restoreTarget;
	private final androidx.activity.result.ActivityResultLauncher<String[]> restoreLauncher =
			registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(), uri -> {
				AppItem a = restoreTarget;
				restoreTarget = null;
				if (uri == null || a == null) return;
				try {
					java.io.File tmp = new java.io.File(requireContext().getCacheDir(), "restore.zip");
					try (java.io.InputStream in = requireContext().getContentResolver().openInputStream(uri);
						 java.io.FileOutputStream os = new java.io.FileOutputStream(tmp)) {
						byte[] buf = new byte[8192];
						int n;
						while (in != null && (n = in.read(buf)) > 0) os.write(buf, 0, n);
					}
					new net.lingala.zip4j.ZipFile(tmp).extractAll(saveDir(a).getParent());
					//noinspection ResultOfMethodCallIgnored
					tmp.delete();
					ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_restore_done);
				} catch (Exception e) {
					ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_backup_failed);
				}
			});

	/** Backs the saves up and opens the share sheet, where Google Drive (or any app) can store the file. */
	private void shareSaves(AppItem a) {
		backupSaves(a);
		java.io.File f = backupFile(a);
		if (!f.isFile()) return;
		try {
			android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(requireContext(),
					requireContext().getPackageName() + ".provider", f);
			Intent it = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u)
					.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(Intent.createChooser(it, getString(R.string.save_share)));
		} catch (Exception e) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_backup_failed);
		}
	}

	private void restoreSaves(AppItem a) {
		java.io.File zip = backupFile(a);
		try {
			if (!zip.isFile()) {
				throw new java.io.IOException("no backup");
			}
			new net.lingala.zip4j.ZipFile(zip).extractAll(saveDir(a).getParent());
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_restore_done);
		} catch (Exception e) {
			ru.playsoftware.j2meloader.util.ScreenToast.show(requireContext(), R.string.game_backup_failed);
		}
	}

	private void requestAddShortcut(AppItem appItem) {
		FragmentActivity activity = requireActivity();
		Bitmap bitmap = AppUtils.getIconBitmap(appItem);
		IconCompat icon;
		if (bitmap == null) {
			icon = IconCompat.createWithResource(activity, R.mipmap.ic_launcher);
		} else {
			int width = bitmap.getWidth();
			int height = bitmap.getHeight();
			ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
			int iconSize = am.getLauncherLargeIconSize();
			Rect src;
			if (width > height) {
				int left = (width - height) / 2;
				src = new Rect(left, 0, left + height, height);
			} else if (width < height) {
				int top = (height - width) / 2;
				src = new Rect(0, top, width, top + width);
			} else {
				src = null;
			}
			Bitmap scaled = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888);
			Canvas canvas = new Canvas(scaled);
			canvas.drawBitmap(bitmap, src, new RectF(0, 0, iconSize, iconSize), null);
			icon = IconCompat.createWithBitmap(scaled);
		}
		String title = appItem.getTitle();
		Intent launchIntent = new Intent(Intent.ACTION_DEFAULT, Uri.parse(appItem.getPathExt()),
				activity, ConfigActivity.class);
		launchIntent.putExtra(KEY_MIDLET_NAME, title);
		ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(activity, title)
				.setIntent(launchIntent)
				.setShortLabel(title)
				.setIcon(icon)
				.build();
		ShortcutManagerCompat.requestPinShortcut(activity, shortcut, null);
	}

	@Override
	public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
		menuInflater.inflate(R.menu.main, menu);
		final MenuItem searchItem = menu.findItem(R.id.action_search);
		SearchView searchView = (SearchView) searchItem.getActionView();
		searchViewDisposable = Observable.create((ObservableOnSubscribe<String>) emitter ->
						searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
							@Override
							public boolean onQueryTextSubmit(String query) {
								emitter.onNext(query);
								return true;
							}

							@Override
							public boolean onQueryTextChange(String newText) {
								emitter.onNext(newText);
								return true;
							}
						})).debounce(300, TimeUnit.MILLISECONDS)
				.map(String::toLowerCase)
				.distinctUntilChanged()
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(charSequence -> adapter.getFilter().filter(charSequence));
		int type = savedViewType();
		if (type == AppsListAdapter.LAYOUT_TYPE_LIST) {
			menu.findItem(R.id.action_view).setIcon(R.drawable.ic_action_apps_view_grid);
		}
	}

	@SuppressLint("NotifyDataSetChanged")
	@Override
	public boolean onMenuItemSelected(MenuItem item) {
		FragmentActivity activity = requireActivity();
		int itemId = item.getItemId();
		if (itemId == R.id.action_manage_apps) {
			showManageApps();
		} else if (item.getItemId() == R.id.action_settings) {
			startActivity(new Intent(activity, ru.playsoftware.j2meloader.settings.PhoneSettingsActivity.class)
					.putExtra("mode", "app"));
		} else if (itemId == R.id.action_help) {
			HelpDialogFragment helpDialogFragment = new HelpDialogFragment();
			helpDialogFragment.show(getChildFragmentManager(), "help");
		} else if (itemId == R.id.action_save_log) {
			try {
				LogUtils.writeLog();
				ru.playsoftware.j2meloader.util.ScreenToast.show(activity, R.string.log_saved);
			} catch (IOException e) {
				e.printStackTrace();
				ru.playsoftware.j2meloader.util.ScreenToast.show(activity, R.string.error);
			}
		} else if (itemId == R.id.action_exit_app) {
			activity.finish();
		} else if (itemId == R.id.action_sort) {
			showSortDialog();
		} else if (itemId == R.id.action_view) {
			int viewType = (adapter.getItemViewType(0) + 1) % 2;
			if (viewType < 0) viewType = 0;
			item.setIcon(viewType == AppsListAdapter.LAYOUT_TYPE_LIST
					? R.drawable.ic_action_apps_view_grid : R.drawable.ic_action_apps_view_list);
			preferences.edit().putString("pref_icon_view",
					viewType == AppsListAdapter.LAYOUT_TYPE_LIST ? "list" : "grid").apply();
			setViewType(viewType);
		} else {
			return false;
		}
		return true;
	}

	private void showSortDialog() {
		String[] n = {getString(R.string.order_recent), getString(R.string.order_most), getString(R.string.order_name)};
		final String[] v = {"recent", "most", "name"};
		if (getActivity() instanceof ru.playsoftware.j2meloader.home.ScreenHost) {
			((ru.playsoftware.j2meloader.home.ScreenHost) getActivity()).screenMenu(
					getString(R.string.pref_app_sort_title), n, 0, i -> {
						preferences.edit().putString("pref_list_order", v[i]).apply();
						adapter.refreshOrder();
					});
		}
	}

	private void setSort(int sortVariant) {
		if (preferences.getInt(PREF_APP_SORT, 0) == sortVariant) {
			sortVariant |= 0x80000000;
		}
		preferences.edit().putInt(PREF_APP_SORT, sortVariant).apply();
	}

	private void onDbUpdated(List<AppItem> items) {
		adapter.setItems(items);
		if (appUri != null) {
			InstallerDialog.newCompact(appUri).show(getParentFragmentManager(), "installer");
			appUri = null;
		}
	}

	private static class SortAdapter extends ArrayAdapter<String> {
		private final int variant;
		private final Drawable drawableArrowDown;
		private final Drawable drawableArrowUp;

		public SortAdapter(Context context, int variant) {
			super(context,
					android.R.layout.simple_list_item_1,
					context.getResources().getStringArray(R.array.pref_app_sort_entries));
			this.variant = variant;
			drawableArrowDown = AppCompatResources.getDrawable(context, R.drawable.ic_arrow_down);
			drawableArrowUp = AppCompatResources.getDrawable(context, R.drawable.ic_arrow_up);
		}

		@NonNull
		@Override
		public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
			TextView tv = (TextView) super.getView(position, convertView, parent);
			if ((variant & 0x7FFFFFFF) == position) {
				TextViewCompat.setCompoundDrawablesRelativeWithIntrinsicBounds(tv, null, null,
						variant >= 0 ? drawableArrowDown : drawableArrowUp, null);
			} else {
				tv.setCompoundDrawables(null, null, null, null);
			}
			return tv;
		}
	}

	@Override
	public void onDestroyView() {
		super.onDestroyView();
		if (chevAnim != null) chevAnim.cancel();
		binding = null;
	}

	@Override
	public void onDestroy() {
		if (searchViewDisposable != null) {
			searchViewDisposable.dispose();
		}
		super.onDestroy();
	}
}
