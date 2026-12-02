/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2018 Nikita Shakarun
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

package ru.playsoftware.j2meloader;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.Nullable;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuProvider;
import androidx.core.app.ActivityCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.util.List;
import java.util.Map;

import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.applist.AppsListFragment;
import ru.playsoftware.j2meloader.base.BaseActivity;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.config.Profile;
import ru.playsoftware.j2meloader.settings.PhoneSettingsActivity;
import ru.playsoftware.j2meloader.home.PhoneState;
import ru.playsoftware.j2meloader.home.LockView;
import ru.playsoftware.j2meloader.home.HomeKeypadView;
import ru.playsoftware.j2meloader.home.HomeScreenView;
import ru.playsoftware.j2meloader.home.PhoneLayout;
import ru.playsoftware.j2meloader.home.MenuGridView;
import ru.playsoftware.j2meloader.home.MusicPlayerView;
import ru.playsoftware.j2meloader.home.GalleryView;
import ru.playsoftware.j2meloader.home.BootView;
import ru.playsoftware.j2meloader.home.Brand;
import ru.playsoftware.j2meloader.home.ScreenHost;
import ru.playsoftware.j2meloader.home.ScreenMenuView;
import ru.playsoftware.j2meloader.home.PhoneKeypadView;
import ru.playsoftware.j2meloader.home.SkinFrame;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.util.Wallpaper;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.PickDirResultContract;
import ru.woesss.j2me.installer.InstallerDialog;

import static ru.playsoftware.j2meloader.util.Constants.PREF_EMULATOR_DIR;
import static ru.playsoftware.j2meloader.util.Constants.PREF_STORAGE_WARNING_SHOWN;
import static ru.playsoftware.j2meloader.util.Constants.PREF_TOOLBAR;

public class MainActivity extends BaseActivity implements ScreenHost {
	private static final String[] STORAGE_PERMISSIONS = {Manifest.permission.WRITE_EXTERNAL_STORAGE};

	private final ActivityResultLauncher<String[]> permissionsLauncher = registerForActivityResult(
			new ActivityResultContracts.RequestMultiplePermissions(),
			this::onPermissionResult);
	private final ActivityResultLauncher<String> openDirLauncher = registerForActivityResult(
			new PickDirResultContract(),
			this::onPickDirResult);

	private SharedPreferences preferences;
	private AppListModel appListModel;
	private PhoneLayout phoneLayout;
	private HomeScreenView homeScreen;
	private SkinFrame homeSkin;
	private MenuGridView menuGrid;
	private final PhoneKeypadView.KeyListener keys = HomeKeypadView.wrap(new HomeKeypadView.Listener() {
		@Override
		public void onMove(int dRow, int dCol) {
			AppsListFragment f = list();
			if (state == LIST) {
				if (f != null && dCol > 0 && f.isListMode()) f.openAssistant();
				else if (f != null) f.moveSelection(dRow, dCol);
			} else if (state == MENU) {
				menuGrid.moveFocus(dRow, dCol);
			} else if (state == APP && currentApp != null) {
				currentApp.onMove(dRow, dCol);
			} else if (state == CAMERA) {
				cameraView.onMove(dRow, dCol);
			} else if (state == MUSIC) {
				musicView.move(dRow);
				if (dCol < 0) musicView.prev();
				if (dCol > 0) musicView.next();
			} else if (state == GALLERY) {
				galleryView.move(dCol != 0 ? dCol : dRow);
			} else if (state == FILES) {
				filesView.move(dRow);
			} else {
				int nav = preferences.getInt(dRow < 0 ? "nav_up" : dRow > 0 ? "nav_down" : dCol < 0 ? "nav_left" : "nav_right", -1);
				if (nav >= 0 && state == HOME && !screenMenu.isShowing()) {
					onMenuItem(nav);
					return;
				}
				homeScreen.moveFocus(dRow, dCol);
				updateSoftLabels();
			}
		}

		@Override
		public void onOk() {
			doOk();
		}

		@Override
		public void onNumber(int number) {
			AppsListFragment f = list();
			if (state == LIST) {
				if (f != null) f.launchByNumber(number);
			} else if (state == MENU) {
				int id = menuGrid.pressNumber(number);
				if (id >= 0) onMenuItem(id);
				updateSoftLabels();
			} else if (state == APP && currentApp != null) {
				currentApp.onNumber(number);
			}
		}

		@Override
		public void onSoftLeft() {
			int sk = preferences.getInt("sk_left", -1);
			if (state == HOME && sk >= 0 && !screenMenu.isShowing()) onMenuItem(sk);
			else doOptions();
		}

		@Override
		public void onSoftRight() {
			int sk = preferences.getInt("sk_right", -1);
			if (state == HOME && sk >= 0 && !screenMenu.isShowing()) onMenuItem(sk);
			else doBack();
		}

		@Override
		public void onTab(int dir) {
			AppsListFragment f = list();
			if (state == APP && currentApp != null) currentApp.onTab(dir);
			else if (state == LIST && f != null) f.cycleCategory(dir);
			else if (state == MUSIC) {
				if (dir < 0) musicPicker.launch("audio/*");
				else musicView.deleteSelected();
			} else if (state == GALLERY && dir > 0) {
				galleryView.deleteCurrent();
			}
		}

		@Override
		public void onEnd() {
			showHome();
		}
	});
	private static final int HOME = 0, MENU = 1, LIST = 2, MUSIC = 3, GALLERY = 4, FILES = 5, APP = 6, CAMERA = 7;
	private FrameLayout appHost;
	private ru.playsoftware.j2meloader.camera.CameraView cameraView;
	private ru.playsoftware.j2meloader.home.MiniApps.App currentApp;
	private Runnable pendingPerm;
	private final ActivityResultLauncher<String> permLauncher = registerForActivityResult(
			new ActivityResultContracts.RequestPermission(), ok -> {
				Runnable r = pendingPerm;
				pendingPerm = null;
				if (ok && r != null) r.run();
				else if (!ok) screenToast("Permission needed");
			});
	private ru.playsoftware.j2meloader.home.FilesView filesView;
	private final androidx.activity.result.ActivityResultLauncher<Uri> treeLauncher =
			registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(), this::onTreePicked);
	private GalleryView galleryView;
	private boolean bootActive;
	private ScreenMenuView screenMenu;
	private MusicPlayerView musicView;
	private int rowIdx = -1;
	private int kind;
	private java.util.function.Consumer<android.net.Uri> imageCb;
	private final ActivityResultLauncher<String> imagePicker = registerForActivityResult(
			new ActivityResultContracts.GetContent(), uri -> {
				java.util.function.Consumer<android.net.Uri> cb = imageCb;
				imageCb = null;
				if (uri != null && cb != null) cb.accept(uri);
			});
	private final ActivityResultLauncher<String> musicPicker = registerForActivityResult(
			new ActivityResultContracts.GetMultipleContents(), uris -> {
				if (musicView != null) musicView.addUris(uris);
			});
	private int state = HOME;
	private java.util.List<ru.playsoftware.j2meloader.applist.AppItem> favs = new java.util.ArrayList<>();
	/** Recently played games shown in the bottom row of the home screen (not favourites). */
	private java.util.List<ru.playsoftware.j2meloader.applist.AppItem> recents = new java.util.ArrayList<>();

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		ru.playsoftware.j2meloader.util.StreakReminder.schedule(this);
		final String reopen = ru.playsoftware.j2meloader.home.MiniApps.reopenPage;
		ru.playsoftware.j2meloader.home.MiniApps.reopenPage = null;
		if (reopen != null) {
			new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = reopen;
				openMini(MenuGridView.SETTINGS);
			});
		}
		ru.playsoftware.j2meloader.util.MyTheme.ensure(this);
		setContentView(R.layout.activity_main);
		ru.playsoftware.j2meloader.util.Immersive.apply(this);
		if (FileUtils.isExternalStorageLegacy()) {
			permissionsLauncher.launch(STORAGE_PERMISSIONS);
		}
		appListModel = new ViewModelProvider(this).get(AppListModel.class);
		if (savedInstanceState == null) {
			Intent intent = getIntent();
			Uri uri = null;
			if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
				uri = intent.getData();
			}
			if (uri != null && ru.playsoftware.j2meloader.util.NthTheme.looksLikeNth(uri)) {
				final Uri nth = uri;
				uri = null;
				getWindow().getDecorView().post(() -> applyNth(nth));
			}
			AppsListFragment fragment = AppsListFragment.newInstance(uri);
			getSupportFragmentManager().beginTransaction()
					.replace(R.id.container, fragment).commit();
		}
		preferences = PreferenceManager.getDefaultSharedPreferences(this);
		ru.woesss.j2me.installer.InstallerDialog.onChange = this::updateSoftLabels;
		getWindow().getDecorView().post(() -> receiveShared(getIntent()));
		preferences.edit().remove("lock_on_start").putBoolean("lock_code_on", false).apply();
		if (!preferences.contains(PREF_TOOLBAR)) {
			boolean enable = !ViewConfiguration.get(this).hasPermanentMenuKey();
			preferences.edit().putBoolean(PREF_TOOLBAR, enable).apply();
		}
		boolean warningShown = preferences.getBoolean(PREF_STORAGE_WARNING_SHOWN, false);
		if (!FileUtils.isExternalStorageLegacy() && !warningShown) {
			showScopedStorageDialog();
			preferences.edit().putBoolean(PREF_STORAGE_WARNING_SHOWN, true).apply();
		}
		setVolumeControlStream(AudioManager.STREAM_MUSIC);
		homeScreen = findViewById(R.id.home_screen);
		menuGrid = findViewById(R.id.menu_grid);
		screenMenu = findViewById(R.id.screen_menu);
		screenMenu.setDrawBar(false);
		screenMenu.setOnHide(this::updateSoftLabels);
		musicView = findViewById(R.id.music_view);
		final Runnable audioState = () -> {
			String np = musicView.nowPlaying();
			if (np == null) np = ru.playsoftware.j2meloader.home.RadioApp.nowPlaying();
			homeScreen.setTicker(np);
			ru.playsoftware.j2meloader.home.StatusBarView sb = (ru.playsoftware.j2meloader.home.StatusBarView) findViewById(R.id.status_bar);
			if (sb != null) sb.setPlaying(np != null);
		};
		musicView.setStateListener(audioState);
		ru.playsoftware.j2meloader.home.RadioApp.setListener(audioState);
		musicView.setHost(new MusicPlayerView.Host() {
			@Override
			public void addSongs() {
				musicPicker.launch("audio/*");
			}

			@Override
			public void confirmDelete(String name, Runnable yes) {
				screenConfirm(getString(R.string.menu_music), name + "?", yes);
			}
		});
		ru.playsoftware.j2meloader.util.ScreenBounds.set(findViewById(R.id.screen_frame));
		filesView = findViewById(R.id.files_view);
		filesView.setListener(new ru.playsoftware.j2meloader.home.FilesView.Listener() {
			@Override
			public void onOpen(java.io.File file, String folder) {
				openPhoneFile(file, folder);
			}

			@Override
			public void onChanged() {
				updateSoftLabels();
			}
		});
		ru.playsoftware.j2meloader.util.PhoneStore.init();
		galleryView = findViewById(R.id.gallery_view);
		galleryView.setHost((name, yes) -> screenConfirm(getString(R.string.menu_gallery), name + "?", yes));
		homeSkin = findViewById(R.id.home_skin);
		homeSkin.setQuickSwitch(() -> quickSwitch(null));
		LinearLayout body = findViewById(R.id.home_body);
		findViewById(R.id.home_phone_chip).setOnClickListener(this::showPhoneMenu);
		findViewById(R.id.home_more_chip).setOnClickListener(this::showMoreMenu);
		phoneLayout = new PhoneLayout(this, body, homeSkin, (key, action) -> {
			if (lockedKey(key, action)) return;
			ru.woesss.j2me.installer.InstallerDialog inst = ru.woesss.j2me.installer.InstallerDialog.active();
			if (inst != null) {
				if (action == PhoneKeypadView.ACTION_DOWN) {
					if (key == PhoneKeypadView.FIRE) {
						inst.pressFocused();
					} else if (key == PhoneKeypadView.UP || key == PhoneKeypadView.DOWN
							|| key == PhoneKeypadView.LEFT || key == PhoneKeypadView.RIGHT) {
						inst.moveFocus(key == PhoneKeypadView.UP ? -1 : key == PhoneKeypadView.DOWN ? 1 : 0,
								key == PhoneKeypadView.LEFT ? -1 : key == PhoneKeypadView.RIGHT ? 1 : 0);
					} else if (key == PhoneKeypadView.SOFT_LEFT || key == PhoneKeypadView.SEND) {
						inst.pressOk();
					} else if (key == PhoneKeypadView.SOFT_RIGHT || key == PhoneKeypadView.END) {
						inst.pressCancel();
					}
				}
				return;
			}
			if (ru.playsoftware.j2meloader.home.QwertyKeys.isChar(key)) {
				ru.playsoftware.j2meloader.home.QwertyKeys.dispatch(this, key, action);
				return;
			}
			ru.playsoftware.j2meloader.home.MultiTap.commitIfIdle();
			if (ru.playsoftware.j2meloader.home.MultiTap.handle(this, key, action)) return;
			if (key == ru.playsoftware.j2meloader.home.QwertyKeys.KEY_CONTACTS
					|| key == ru.playsoftware.j2meloader.home.QwertyKeys.KEY_MESSAGES) {
				if (action == PhoneKeypadView.ACTION_DOWN) {
					onMenuItem(MenuGridView.GAMES);
				}
				return;
			}
			if (screenMenu.handleKey(key, action)) {
				updateSoftLabels();
				return;
			}
			keys.onKey(key, action);
		}, true);
		phoneLayout.apply(getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE);
		homeScreen.setListener(i -> {
			updateSoftLabels();
			if (homeScreen.shortcutAt(i) >= 0) onMenuItem(homeScreen.shortcutAt(i));
			else if (homeScreen.hasIcon(i)) launchFav(homeScreen.indexAt(i));
		});
		menuGrid.setListener(this::onMenuItem);
		applyShortcuts();
		menuGrid.setMode(preferences.getInt("menu_view", MenuGridView.MODE_GRID));
		try {
			String so = preferences.getString("menu_order5", "");
			if (!so.isEmpty()) {
				String[] parts = so.split(",");
				int[] ord = new int[parts.length];
				for (int i = 0; i < parts.length; i++) ord[i] = Integer.parseInt(parts[i].trim());
				menuGrid.setOrder(ord);
			}
		} catch (Exception ignored) {
		}
		menuGrid.setOrderListener(ord -> {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < ord.length; i++) sb.append(i > 0 ? "," : "").append(ord[i]);
			preferences.edit().putString("menu_order5", sb.toString()).apply();
		});
		appHost = findViewById(R.id.app_host);
		final View.OnLayoutChangeListener scaler = (v, l, t, r, b, ol, ot, or, ob) -> updateScale();
		appHost.addOnLayoutChangeListener(scaler);
		menuGrid.addOnLayoutChangeListener(scaler);
		cameraView = findViewById(R.id.camera_view);
		cameraView.setHost(new ru.playsoftware.j2meloader.camera.CameraView.Host() {
			@Override
			public void pick(String title, String[] items, int selected, java.util.function.IntConsumer cb) {
				if (items.length == 9) icons(R.drawable.ic_cam_timer, R.drawable.ic_cam_white_balance,
						R.drawable.ic_cam_effect, R.drawable.ic_cam_quality, R.drawable.ic_cam_burst,
						R.drawable.ic_cam_shutter_sound, R.drawable.ic_cam_flip, R.drawable.ic_cam_record_video,
						R.drawable.ic_cam_gallery);
				screenMenu(title, items, selected, cb);
			}

			@Override
			public void toast(String text) {
				screenToast(text);
			}

			@Override
			public void permission(String perm, Runnable granted) {
				askPermission(perm, granted);
			}

			@Override
			public void openGallery() {
				MainActivity.this.openGallery();
			}
		});
		homeScreen.setReorderListener((from, to) -> moveFav(from, to));
		homeScreen.setWidgetListener(ser -> preferences.edit().putString("home_widgets", ser).apply());
		homeScreen.setWidgets(preferences.getString("home_widgets", "clock:" + preferences.getInt("home_clock", 4) / 4));
		homeScreen.setProfileLabel(PhoneState.profileLabel(this));
		findViewById(R.id.soft_left).setOnClickListener(v -> doOptions());
		findViewById(R.id.soft_right).setOnClickListener(v -> doBack());
		findViewById(R.id.soft_center).setOnClickListener(v -> doCenter());
		getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				if (screenMenu.isShowing()) {
					screenMenu.hide();
				} else if (state != HOME) {
					doBack();
				} else {
					if (bootActive) return;
					if (preferences.getBoolean("pref_boot_anim", true)) {
						playBoot(true, () -> {
							setEnabled(false);
							getOnBackPressedDispatcher().onBackPressed();
						});
					} else {
						setEnabled(false);
						getOnBackPressedDispatcher().onBackPressed();
					}
				}
			}
		});
		showHome();
		if (savedInstanceState == null && preferences.getBoolean("pref_boot_anim", true)) {
			playBoot(false, this::maybeOnboard);
		} else if (savedInstanceState == null) {
			findViewById(R.id.home_root).post(this::maybeOnboard);
		}
	}

	/** The old C2-01 / C3-00 / C7-00 phones are gone: remove them from the phone list. */
	private void seedPhones() {
		try {
			final String[] names = {"C2-01 - 240x320", "C3-00 - 320x240", "C7-00 - 360x640"};
			final String keep = PhoneProfiles.active(this).getName();
			for (String n : names) {
				File f = new File(Config.getProfilesDir(), n);
				if (!f.exists() || n.equals(keep)) continue;
				File[] k = f.isDirectory() ? f.listFiles() : null;
				if (k != null) for (File x : k) x.delete();
				f.delete();
			}
		} catch (Throwable t) {
			android.util.Log.e("MainActivity", "seedPhones", t);
		}
	}

	/** If the last run crashed, say why (and the theme was switched off so the app could open). */
	private void showLastCrash() {
		File f = new File(getFilesDir(), "last_crash.txt");
		if (!f.exists()) return;
		String t;
		try {
			t = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
		} catch (Exception e) {
			t = "";
		}
		f.delete();
		String where = "";
		try {
			File out = new File(Config.getEmulatorDir(), "crash_report.txt");
			java.nio.file.Files.write(out.toPath(), t.getBytes("UTF-8"));
			where = "\nSaved: " + out.getPath();
		} catch (Exception ignored) {
		}
		if (t.length() > 700) t = t.substring(0, 700);
		screenMessage("Crashed last time (theme reset)", t + where);
	}

	/** First run: pick a theme, keypad size and keypad mode in three short steps. */
	private void maybeOnboard() {
		seedPhones();
		showLastCrash();
		if (preferences.getBoolean("onboarded", false)) return;
		preferences.edit().putBoolean("onboarded", true).apply();
		final java.util.List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.all(this);
		final String[] th = new String[ids.size() + 1];
		th[0] = "Default (no theme)";
		for (int i = 0; i < ids.size(); i++) th[i + 1] = ids.get(i).replace('_', ' ');
		screenMenu("Welcome: choose a theme", th, 0, which -> {
			if (which > 0) ru.playsoftware.j2meloader.util.NthTheme.select(this, ids.get(which - 1));
			final String[] sizes = {"Smallest", "Small", "Medium", "Large", "Largest"};
			screenMenu("Keypad size", sizes, 3, sz -> {
				preferences.edit().putString("pref_keypad_size", String.valueOf(sz)).apply();
				screenMenu("Keypad mode", new String[]{"Normal (T9 keypad)", "Fullscreen (keypad hidden)"}, 0, m -> {
					preferences.edit().putString("pref_keypad_mode", m == 1 ? "fullscreen" : "normal").apply();
					recreate();
				});
			});
		});
	}

	private void playBoot(boolean shutdown, Runnable after) {
		bootActive = true;
		android.view.ViewGroup root = findViewById(android.R.id.content);
		final BootView[] holder = new BootView[1];
		holder[0] = new BootView(this, Brand.cur(), shutdown, () -> {
			root.removeView(holder[0]);
			bootActive = false;
			if (after != null) after.run();
			if (!shutdown && !preferences.getBoolean("tour_done", false)) {
				idleHandler.postDelayed(() -> {
					if (state == HOME && !screenMenu.isShowing() && !preferences.getBoolean("tour_done", false)) showTour();
				}, 3000);
			}
		});
		root.addView(holder[0], new android.view.ViewGroup.LayoutParams(-1, -1));
	}

	private AppsListFragment list() {
		return (AppsListFragment) getSupportFragmentManager().findFragmentById(R.id.container);
	}

	private void setScreen(int st) {
		screenMenu.hide();
		if (state == CAMERA && st != CAMERA) cameraView.stop();
		if (state == APP && st != APP) closeApp();
		int prevState = state;
		state = st;
		View wall = findViewById(R.id.home_wallpaper);
		wall.setVisibility(View.VISIBLE);
		homeScreen.setVisibility(st == HOME ? View.VISIBLE : View.GONE);
		menuGrid.setVisibility(st == MENU ? View.VISIBLE : View.GONE);
		findViewById(R.id.list_box).setVisibility(st == LIST ? View.VISIBLE : View.GONE);
		musicView.setVisibility(st == MUSIC ? View.VISIBLE : View.GONE);
		galleryView.setVisibility(st == GALLERY ? View.VISIBLE : View.GONE);
		filesView.setVisibility(st == FILES ? View.VISIBLE : View.GONE);
		appHost.setVisibility(st == APP ? View.VISIBLE : View.GONE);
		cameraView.setVisibility(st == CAMERA ? View.VISIBLE : View.GONE);
		if (st == CAMERA) cameraView.start();
		updateSoftLabels();
		transitionTo(prevState, st);
	}

	/** Quick slide-and-fade for the screen that just appeared, and a soft-key label cross-fade. */
	private void transitionTo(int from, int to) {
		if (from == to) return;
		try {
			if (!preferences.getBoolean("phone_slide", true)) return;
			View v = to == HOME ? homeScreen : to == MENU ? menuGrid : to == LIST ? findViewById(R.id.list_box) : null;
			if (v == null) return;
			float dir = to == HOME ? -1f : 1f;
			v.animate().cancel();
			v.setAlpha(0f);
			v.setTranslationX(dir * Math.max(1, v.getWidth()) * 0.06f);
			v.animate().alpha(1f).translationX(0f).setDuration(170).start();
			int[] ids = {R.id.soft_left, R.id.soft_center, R.id.soft_right};
			for (int id : ids) {
				View sk = findViewById(id);
				sk.animate().cancel();
				sk.setAlpha(0.3f);
				sk.animate().alpha(1f).setDuration(170).start();
			}
		} catch (RuntimeException ignored) {
		}
	}

	private void updateSoftLabels() {
		TextView l = findViewById(R.id.soft_left);
		TextView c = findViewById(R.id.soft_center);
		TextView r = findViewById(R.id.soft_right);
		ru.woesss.j2me.installer.InstallerDialog inst = ru.woesss.j2me.installer.InstallerDialog.active();
		if (inst != null) {
			l.setText(inst.okLabel());
			c.setText("");
			r.setText(inst.cancelLabel());
			return;
		}
		if (screenMenu.isShowing()) {
			l.setText(screenMenu.getLeftLabel());
			c.setText("");
			r.setText(screenMenu.getRightLabel());
			return;
		}
		r.setText(R.string.soft_back);
		if (state == HOME && homeScreen.menuFocused()) {
			c.setBackgroundColor(ru.playsoftware.j2meloader.util.Theme.cur != null
					? ru.playsoftware.j2meloader.util.Theme.cur.hi() : 0xFF3C8DFF);
		} else {
			c.setBackground(centerBg);
		}
		if (state == HOME) {
			l.setText(R.string.home_options);
			c.setText(homeScreen.hasIcon(homeScreen.focused()) || homeScreen.shortcutAt(homeScreen.focused()) >= 0 ? R.string.soft_open : R.string.soft_menu);
		} else if (state == MENU) {
			l.setText(menuGrid.isMoving() ? R.string.soft_open : R.string.home_options);
			c.setText(menuGrid.isMoving() ? "Drop" : getString(R.string.soft_open));
		} else if (state == APP) {
			String ol = currentApp == null ? null : currentApp.optionsLabel();
			l.setText(ol == null ? "" : ol);
			c.setText("");
		} else if (state == CAMERA) {
			l.setText(R.string.home_options);
			c.setText("●");
		} else if (state == MUSIC) {
			l.setText(R.string.home_options);
			c.setText(R.string.music_play);
		} else if (state == GALLERY) {
			l.setText(R.string.home_options);
			c.setText("");
		} else if (state == FILES) {
			l.setText(R.string.home_options);
			c.setText(R.string.soft_open);
		} else {
			l.setText(R.string.home_options);
			c.setText(R.string.soft_open);
		}
	}

	private void shareFile(java.io.File f) {
		try {
			Uri u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", f);
			Intent it = new Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, u)
					.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(Intent.createChooser(it, getString(R.string.opt_share)));
		} catch (Exception e) {
			screenToast(R.string.error);
		}
	}

	public void openBuiltin(boolean music) {
		if (music) openMusic();
		else openGallery();
	}

	/** Music/Gallery rows only in List mode; in Grid mode they are tiles beside Camera. */
	private void updateRows() {
	}

	private void showList(int k) {
		kind = k;
		AppsListFragment f = list();
		if (f != null) f.setKind(k);
		rowIdx = -1;
		updateRows();
		setScreen(LIST);
	}

	private void showMenu() {
		setScreen(MENU);
	}

	private void showHome() {
		setScreen(HOME);
	}

	private java.io.File pendingBase;

	private void onTreePicked(Uri uri) {
		if (uri == null) return;
		java.io.File f = ru.playsoftware.j2meloader.util.PhoneStore.treeToFile(uri);
		if (f == null) {
			screenMessage("Memory", "Pick a normal folder such as Documents. Android's own folders can't be used.");
			return;
		}
		pendingBase = f;
		if (ru.playsoftware.j2meloader.util.PhoneStore.hasAllFiles()) {
			applyBase();
			return;
		}
		screenConfirm("All files access", "Needed to keep your files in " + f.getName() + ". Allow?", () -> {
			if (android.os.Build.VERSION.SDK_INT >= 30) {
				try {
					startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
							Uri.parse("package:" + getPackageName())));
				} catch (Exception e) {
					startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
				}
			} else {
				askPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, this::applyBase);
			}
		});
	}

	private void applyBase() {
		java.io.File b = pendingBase;
		pendingBase = null;
		if (b == null) return;
		ru.playsoftware.j2meloader.util.PhoneStore.setBase(b);
		preferences.edit().putBoolean("phone_setup", true).apply();
		java.io.File r = ru.playsoftware.j2meloader.util.PhoneStore.root();
		if (!r.getPath().startsWith(b.getPath())) {
			screenMessage("Memory", "Could not write there, so the app folder is used instead:\n" + r.getPath());
		} else {
			screenMessage("Memory", "Your files are now in:\n" + r.getPath());
		}
		filesView.showRoot();
	}

	private void storageMenu() {
		screenMenu("Memory", new String[]{"Use app folder", "Choose a folder"}, 0, which -> {
			if (which == 0) {
				ru.playsoftware.j2meloader.util.PhoneStore.useAppFolder();
				preferences.edit().putBoolean("phone_setup", true).apply();
				screenMessage("Memory", "Your files are in:\n" + ru.playsoftware.j2meloader.util.PhoneStore.root().getPath());
				filesView.showRoot();
			} else {
				treeLauncher.launch(null);
			}
		});
	}

	private boolean filesDirect;

	private void openFilesFolder(String name) {
		filesDirect = true;
		ru.playsoftware.j2meloader.util.PhoneStore.init();
		filesView.openFolder(name);
		setScreen(FILES);
	}

	private void openFiles() {
		filesDirect = false;
		ru.playsoftware.j2meloader.util.PhoneStore.init();
		filesView.refresh();
		setScreen(FILES);
		if (!preferences.getBoolean("phone_setup", false)) {
			preferences.edit().putBoolean("phone_setup", true).apply();
			storageMenu();
		}
	}

	private android.media.MediaPlayer previewMp;

	private void preview(java.io.File f) {
		try {
			if (previewMp != null) {
				previewMp.release();
				previewMp = null;
				screenToast("Stopped");
				return;
			}
			previewMp = new android.media.MediaPlayer();
			previewMp.setDataSource(f.getPath());
			previewMp.setOnCompletionListener(m -> {
				m.release();
				previewMp = null;
			});
			previewMp.prepare();
			previewMp.start();
			screenToast("Playing");
		} catch (Exception e) {
			previewMp = null;
			screenToast(R.string.error);
		}
	}

	private void openPhoneFile(java.io.File f, String folder) {
		String n = f.getName().toLowerCase(java.util.Locale.ROOT);
		Uri u = Uri.fromFile(f);
		boolean audio = ru.playsoftware.j2meloader.util.PhoneStore.isAudio(n);
		if (n.endsWith(".nth")) {
			applyNth(u);
		} else if (n.endsWith(".jar") || n.endsWith(".jad")) {
			try {
				// work on a copy so the original in Games is never touched
				java.io.File tmp = new java.io.File(getCacheDir(), "open");
				//noinspection ResultOfMethodCallIgnored
				tmp.mkdirs();
				java.io.File c = new java.io.File(tmp, f.getName());
				try (java.io.InputStream in = new java.io.FileInputStream(f); java.io.OutputStream out = new java.io.FileOutputStream(c)) {
					ru.playsoftware.j2meloader.util.PhoneStore.copy(in, out);
				}
				if (n.endsWith(".jad")) {
					// a .jad needs its .jar next to it
					java.io.File jar = new java.io.File(f.getParentFile(), f.getName().substring(0, f.getName().length() - 4) + ".jar");
					if (jar.isFile()) {
						try (java.io.InputStream in = new java.io.FileInputStream(jar); java.io.OutputStream out = new java.io.FileOutputStream(new java.io.File(tmp, jar.getName()))) {
							ru.playsoftware.j2meloader.util.PhoneStore.copy(in, out);
						}
					}
				}
				getSupportFragmentManager().beginTransaction()
						.add(ru.woesss.j2me.installer.InstallerDialog.newInstance(Uri.fromFile(c)), "installer")
						.commitAllowingStateLoss();
			} catch (Throwable t) {
				screenToast("Can't install: " + t.getMessage());
			}
		} else if (n.endsWith(".zip")) {
			installZip(u);
		} else if (ru.playsoftware.j2meloader.util.PhoneStore.MUSIC.equals(folder) && audio) {
			openMusic();
			musicView.playFile(f);
		} else if (n.matches(".*\\.(jpg|jpeg|png|gif|bmp|webp)") && ru.playsoftware.j2meloader.util.PhoneStore.IMAGES.equals(folder)) {
			openGallery();
			galleryView.select(f);
		} else if (audio && !n.endsWith(".3gp")) {
			preview(f);
		} else {
			try {
				String mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(
						n.substring(n.lastIndexOf('.') + 1));
				startActivity(new Intent(Intent.ACTION_VIEW)
						.setDataAndType(androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", f),
								mime == null ? "*/*" : mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
			} catch (Exception e) {
				screenToast("Can't open this file");
			}
		}
	}

	private String importFolder;
	private final ActivityResultLauncher<String[]> importPicker = registerForActivityResult(
			new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
				if (uris == null || uris.isEmpty()) return;
				final String hint = importFolder;
				screenToast("Importing...");
				new Thread(() -> {
					final int n = ru.playsoftware.j2meloader.util.PhoneStore.importAll(this, uris, hint);
					runOnUiThread(() -> {
						int sk = ru.playsoftware.j2meloader.util.PhoneStore.lastSkipped;
						screenToast(n + " file(s) added" + (sk > 0 ? ", " + sk + " not accepted here" : ""));
						filesView.refresh();
						musicView.reload();
					});
				}, "PhoneImport").start();
			});

	/** Files shared to the app (Bluetooth, messages...) land in Received files. */
	private void receiveShared(Intent it) {
		if (it == null) return;
		String a = it.getAction();
		if (!Intent.ACTION_SEND.equals(a) && !Intent.ACTION_SEND_MULTIPLE.equals(a)) return;
		final java.util.List<Uri> l = new java.util.ArrayList<>();
		if (Intent.ACTION_SEND.equals(a)) {
			Uri u = it.getParcelableExtra(Intent.EXTRA_STREAM);
			if (u != null) l.add(u);
		} else {
			java.util.ArrayList<Uri> m = it.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
			if (m != null) l.addAll(m);
		}
		it.setAction(Intent.ACTION_MAIN);
		if (l.isEmpty()) return;
		new Thread(() -> {
			final int n = ru.playsoftware.j2meloader.util.PhoneStore.importAll(this, l,
					ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED);
			runOnUiThread(() -> screenToast(n + " file(s) in Received files"));
		}, "PhoneReceive").start();
	}

	private void openGallery() {
		galleryView.reload();
		setScreen(GALLERY);
	}

	private void openMusic() {
		musicView.reload();
		setScreen(MUSIC);
	}

	/** Right soft key and the back button: one step back. */
	private void doBack() {
		ru.woesss.j2me.installer.InstallerDialog inst0 = ru.woesss.j2me.installer.InstallerDialog.active();
		if (inst0 != null) {
			inst0.pressCancel();
			return;
		}
		if (screenMenu.isShowing()) {
			screenMenu.hide();
		} else if (state == APP && currentApp != null && currentApp.onBack()) {
			return;
		} else if (state == APP && (miniId == MenuGridView.GAMEASSIST || miniId == MenuGridView.GAMEGALLERY)) {
			showList(0);
			slideIn(findViewById(R.id.container), -1);
		} else if (state == FILES) {
			if (filesDirect && filesView.atFolderRoot()) showMenu();
			else if (!filesView.back()) showMenu();
		} else if (state == MUSIC || state == GALLERY || state == LIST || state == APP || state == CAMERA) {
			showMenu();
		} else if (state == MENU) {
			if (menuGrid.isMoving()) {
				menuGrid.finishMoving();
				updateSoftLabels();
			} else if (menuGrid.back()) {
				updateSoftLabels();
			} else {
				menuGrid.reset();
				showHome();
			}
		}
	}

	void chooseMenuView() {
		final String[] v = {"Grid", "Grid with labels", "List", "Tabbed"};
		screenMenu("Main menu view", v, menuGrid.getMode(), which -> {
			preferences.edit().putInt("menu_view", which).apply();
			menuGrid.setMode(which);
			updateSoftLabels();
		});
	}

	private void onMenuItem(int id) {
		if (menuGrid.isMoving()) {
			menuGrid.finishMoving();
			updateSoftLabels();
			return;
		}
		switch (id) {
			case MenuGridView.RESUME:
				bringGameToFront(PhoneProfiles.active(this).getName());
				break;
			case MenuGridView.GAMES: {
				boolean fromSub = state == APP;
				showList(0);
				if (fromSub) slideIn(findViewById(R.id.container), -1);
				break;
			}
			case MenuGridView.APPS:
				showList(1);
				break;
			case MenuGridView.SETTINGS:
				openMini(id);
				break;
			case MenuGridView.PHONE:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Emulator settings";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.PHONESET:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Phone settings";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.BACKUP:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Sync and backup";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.FILES:
				openFiles();
				break;
			case MenuGridView.MUSIC:
				openMusic();
				break;
			case MenuGridView.GALLERY:
				openGallery();
				break;
			case MenuGridView.CAMERA:
				setScreen(CAMERA);
				break;
			case MenuGridView.VIDEO:
			case MenuGridView.VIDEOCLIPS:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.VIDEOS);
				break;
			case MenuGridView.MUSICFILES:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.MUSIC);
				break;
			case MenuGridView.TONES:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.TONES);
				break;
			case MenuGridView.RECORDINGS:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.RECORDINGS);
				break;
			case MenuGridView.GRAPHICS:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.IMAGES);
				break;
			case MenuGridView.THEMES:
			case MenuGridView.THEMEFILES:
				openFilesFolder(ru.playsoftware.j2meloader.util.PhoneStore.THEMES);
				break;
			case MenuGridView.PROFILES:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Profiles";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.DISPLAY:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Display";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.TIME:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Date and time";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.CONNECT:
				ru.playsoftware.j2meloader.home.MiniApps.pendingPage = "Connectivity";
				openMini(MenuGridView.SETTINGS);
				break;
			case MenuGridView.FACEBOOK:
				ru.playsoftware.j2meloader.home.MiniApps.pendingUrl = "https://m.facebook.com";
				openMini(MenuGridView.INTERNET);
				break;
			default:
				openMini(id);
				break;
		}
	}

	private final Runnable hideToast = () -> {
		View t = findViewById(R.id.screen_toast);
		if (t != null) t.animate().alpha(0f).setDuration(300).withEndAction(() -> t.setVisibility(View.GONE)).start();
	};

	/** Notice drawn inside the virtual screen; fades out after one second. */
	public void screenToast(String text) {
		TextView t = findViewById(R.id.screen_toast);
		if (t == null) return;
		t.animate().cancel();
		t.setText(text);
		t.setAlpha(1f);
		t.setVisibility(View.VISIBLE);
		t.removeCallbacks(hideToast);
		t.postDelayed(hideToast, 1000);
	}

	@Override
	public boolean toast(CharSequence text) {
		screenToast(text.toString());
		return true;
	}

	private static final String[][] TOUR = {
			{"1/4  Add a game", "Open Games, press + and pick a .jar or .jad file. Use the D-pad and OK to install."},
			{"2/4  Play it", "Select the game and press OK. Open the 3-bar button in a game for screenshots, rotate, game tools and phones."},
			{"3/4  Edit layout", "In a game: 3-bar menu > Edit layout. Drag, resize and fade every key; Snap, Mirror and Undo help."},
			{"4/4  Pull-down bar", "Drag down from the top of the game screen for time, battery, weather and music controls."}};

	/** Four short cards, shown once and replayable from Settings. */
	public void showTour() {
		showTourStep(0);
	}

	private void showTourStep(final int i) {
		if (i >= TOUR.length) {
			preferences.edit().putBoolean("tour_done", true).apply();
			return;
		}
		preferences.edit().putBoolean("tour_done", true).apply();
		screenConfirm(TOUR[i][0], TOUR[i][1] + "\n\nOK = next, back = skip", () -> showTourStep(i + 1));
	}

	/** A toast with an Undo: tap it within 5 seconds to take the action back; otherwise expire runs. */
	public void showUndo(String text, final Runnable undo, final Runnable expire) {
		final TextView t = findViewById(R.id.screen_toast);
		if (t == null) {
			expire.run();
			return;
		}
		t.animate().cancel();
		t.setText(text);
		t.setAlpha(1f);
		t.setVisibility(View.VISIBLE);
		t.removeCallbacks(hideToast);
		final Runnable done = new Runnable() {
			@Override
			public void run() {
				t.setOnClickListener(null);
				t.setClickable(false);
				hideToast.run();
				expire.run();
			}
		};
		t.setOnClickListener(v -> {
			t.removeCallbacks(done);
			t.setOnClickListener(null);
			t.setClickable(false);
			t.setVisibility(View.GONE);
			undo.run();
		});
		t.postDelayed(done, 5000);
	}

	public void screenToast(int res) {
		screenToast(getString(res));
	}

	private void icons(int... ids) {
		screenMenu.setIcons(ids);
	}

	private void askPermission(String perm, Runnable granted) {
		if (androidx.core.content.ContextCompat.checkSelfPermission(this, perm)
				== android.content.pm.PackageManager.PERMISSION_GRANTED) {
			granted.run();
		} else {
			pendingPerm = granted;
			permLauncher.launch(perm);
		}
	}

	private int miniId = -1;

	public void openGameAssistant() {
		openMini(MenuGridView.GAMEASSIST);
		slideIn(appHost, 1);
	}

	/** Page-turn feel: the new page slides in from the right (dir 1) or left (dir -1). */
	private void slideIn(android.view.View v, int dir) {
		if (v == null) return;
		v.post(() -> {
			v.setTranslationX(dir * v.getWidth() * 0.6f);
			v.setAlpha(0.4f);
			v.animate().translationX(0).alpha(1f).setDuration(220).start();
		});
	}

	public void openGameGallery() {
		openMini(MenuGridView.GAMEGALLERY);
	}

	private void openMini(int id) {
		closeApp();
		miniId = id;
		currentApp = ru.playsoftware.j2meloader.home.MiniApps.create(id, this,
				new ru.playsoftware.j2meloader.home.MiniApps.Host() {
					@Override
					public void pick(String title, String[] items, java.util.function.IntConsumer cb) {
						screenMenu(title, items, 0, cb);
					}

					@Override
					public void confirm(String title, String message, Runnable yes) {
						screenConfirm(title, message, yes);
					}

					@Override
					public void toast(String text) {
						screenToast(text);
					}

					@Override
					public void openApp(int id) {
						onMenuItem(id);
					}

					private ru.playsoftware.j2meloader.applist.AppItem find(String key) {
						AppsListFragment fl = list();
						if (fl == null) {
							showList(0);
							fl = list();
						}
						if (fl != null) {
							for (ru.playsoftware.j2meloader.applist.AppItem a : fl.allItems()) {
								if (new File(a.getPathExt()).getName().equals(key)) return a;
							}
						}
						return null;
					}

					@Override
					public void importGames() {
						AppsListFragment fl = list();
						if (fl == null) {
							showList(0);
							fl = list();
						}
						if (fl != null) fl.importFolder(ru.playsoftware.j2meloader.util.PhoneStore.dir(
								ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED));
					}

					@Override
					public void renameGame(String key) {
						ru.playsoftware.j2meloader.applist.AppItem a = find(key);
						if (a != null) list().renameItem(a);
					}

					@Override
					public void deleteGame(String key) {
						ru.playsoftware.j2meloader.applist.AppItem a = find(key);
						if (a != null) list().deleteItem(a);
					}

					@Override
					public void pickImage(java.util.function.Consumer<android.net.Uri> cb) {
						imageCb = cb;
						imagePicker.launch("image/*");
					}

					@Override
					public void applyLook() {
						try {
							applyHomeStyle();
							menuGrid.invalidate();
							homeScreen.invalidate();
							if (currentApp != null) currentApp.invalidate();
						} catch (Throwable ignored) {
						}
					}

					@Override
					public void continueLastGame() {
						AppsListFragment fl = list();
						if (fl == null) {
							showList(0);
							fl = list();
						}
						ru.playsoftware.j2meloader.applist.AppItem best = null;
						long bt = 0;
						if (fl != null) {
							for (ru.playsoftware.j2meloader.applist.AppItem a : fl.allItems()) {
								String k1 = new File(a.getPathExt()).getName();
								String k2 = a.getTitle().replace(' ', '_');
								long t = Math.max(preferences.getLong("lp_" + k1, 0), preferences.getLong("lp_" + k2, 0));
								if (t > bt) {
									bt = t;
									best = a;
								}
							}
						}
						if (best != null) {
							// still running on a phone: just bring it back, no restart
							String ph = PhoneProfiles.active(MainActivity.this).getName();
							String run = ru.playsoftware.j2meloader.util.PhoneStates.game(MainActivity.this, ph);
							if (run != null && run.equals(best.getTitle())) bringGameToFront(ph);
							else fl.launch(best);
						} else screenToast("No game played yet");
					}

					@Override
					public void launchGame(String key) {
						AppsListFragment fl = list();
						if (fl == null) {
							showList(0);
							fl = list();
						}
						if (fl == null) return;
						for (ru.playsoftware.j2meloader.applist.AppItem a : fl.allItems()) {
							if (new File(a.getPathExt()).getName().equals(key)) {
								fl.launch(a);
								return;
							}
						}
						screenToast("Game not found");
					}

					@Override
					public java.util.List<String[]> games() {
						java.util.List<String[]> out = new java.util.ArrayList<>();
						AppsListFragment fl = list();
						if (fl != null) {
							for (ru.playsoftware.j2meloader.applist.AppItem a : fl.allItems()) {
								if (a.isBuiltin()) continue;
								out.add(new String[]{new File(a.getPathExt()).getName(), a.getTitle()});
							}
						}
						return out;
					}

					@Override
					public void withAudioPermission(Runnable granted) {
						askPermission(android.Manifest.permission.RECORD_AUDIO, granted);
					}

					@Override
					public void withLocationPermission(Runnable granted) {
						askPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION, granted);
					}
				});
		appHost.addView(currentApp, new FrameLayout.LayoutParams(-1, -1));
		try {
			// short slide-and-fade when an app opens
			currentApp.setAlpha(0f);
			currentApp.setTranslationX(appHost.getWidth() * 0.12f);
			currentApp.animate().alpha(1f).translationX(0f).setDuration(180).start();
		} catch (Throwable ignored) {
		}
		setScreen(APP);
	}

	private void closeApp() {
		if (currentApp != null) {
			currentApp.onClose();
			appHost.removeView(currentApp);
			currentApp = null;
		}
	}

	private void rotateImage(java.io.File f) {
		try {
			android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
			if (b == null) return;
			android.graphics.Matrix m = new android.graphics.Matrix();
			m.postRotate(90);
			android.graphics.Bitmap r = android.graphics.Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
			try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) {
				r.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, os);
			}
			galleryView.reload();
		} catch (Exception | OutOfMemoryError e) {
			screenToast(R.string.error);
		}
	}

	/** Grid slot (row * 4 + col, rows 0-5, cols 0-3) of each favorite; new ones take the first free cell. */
	private int[] assignSlots() {
		int n = favs.size();
		int[] out = new int[n];
		boolean[] used = new boolean[24];
		android.content.SharedPreferences.Editor ed = null;
		for (int i = 0; i < n; i++) {
			int sl = preferences.getInt("home_slot_" + favs.get(i).getPathExt(), -1);
			if (sl >= 0 && sl < 24 && !used[sl]) {
				used[sl] = true;
				out[i] = sl;
			} else {
				out[i] = -1;
			}
		}
		for (int i = 0; i < n; i++) {
			if (out[i] >= 0) continue;
			int pick = -1;
			for (int k = 8; k < 32 && pick < 0; k++) {
				int c = k % 24;
				if (!used[c]) pick = c;
			}
			if (pick < 0) pick = 23;
			used[pick] = true;
			out[i] = pick;
			if (ed == null) ed = preferences.edit();
			ed.putInt("home_slot_" + favs.get(i).getPathExt(), pick);
		}
		if (ed != null) ed.apply();
		return out;
	}

	/** Drops icon `idx` into grid cell `slot`; an icon already there swaps places. */
	private void moveFav(int idx, int slot) {
		if (idx < 0 || idx >= favs.size() || slot < 0 || slot >= 24) return;
		int[] cur = assignSlots();
		int old = cur[idx];
		if (old == slot) return;
		android.content.SharedPreferences.Editor ed = preferences.edit();
		for (int i = 0; i < cur.length; i++) {
			if (i != idx && cur[i] == slot) ed.putInt("home_slot_" + favs.get(i).getPathExt(), old);
		}
		ed.putInt("home_slot_" + favs.get(idx).getPathExt(), slot);
		ed.apply();
		homeScreen.setSlots(assignSlots());
		updateSoftLabels();
	}

	private void launchFav(int i) {
		AppsListFragment f = list();
		if (f == null || i < 0) return;
		if (i < favs.size()) f.launch(favs.get(i));
		else if (i - favs.size() < recents.size()) f.launch(recents.get(i - favs.size()));
	}

	/** Left soft key: options of the highlighted game or favorite (Stop in the music player). */
	private void doOptions() {
		ru.woesss.j2me.installer.InstallerDialog inst0 = ru.woesss.j2me.installer.InstallerDialog.active();
		if (inst0 != null) {
			inst0.pressOk();
			return;
		}
		if (screenMenu.isShowing()) {
			screenMenu.leftSoft();
			return;
		}
		AppsListFragment f = list();
		if (state == MENU) {
			if (menuGrid.isMoving()) {
				menuGrid.finishMoving();
				updateSoftLabels();
				return;
			}
			final String[] oi = {"Main menu view", getString(R.string.menu_sort_az), getString(R.string.menu_arrange),
					getString(R.string.menu_reset_order)};
			icons(R.drawable.ic_menu_display, R.drawable.ic_opt_sort_az, R.drawable.ic_opt_arrange, R.drawable.ic_opt_default_order);
			screenMenu(getString(R.string.home_options), oi, 0, which -> {
				if (which == 0) {
					chooseMenuView();
					return;
				}
				if (which == 1) menuGrid.sortAlphabetically();
				else if (which == 2) menuGrid.setMoving(true);
				else menuGrid.setOrder(MenuGridView.defaultOrder());
				updateSoftLabels();
			});
			return;
		}
		if (state == APP) {
			if (currentApp != null) currentApp.onOptions();
			return;
		}
		if (state == CAMERA) {
			cameraView.showOptions();
			return;
		}
		if (state == MUSIC) {
			final String[] rep = {"Repeat: off", "Repeat: one", "Repeat: all"};
			final String[] mi = {getString(R.string.music_stop),
					getString(musicView.isShuffle() ? R.string.opt_shuffle_off : R.string.opt_shuffle_on),
					rep[musicView.repeatMode()], getString(R.string.opt_delete)};
			icons(R.drawable.ic_music_stop, R.drawable.ic_music_shuffle, R.drawable.ic_music_shuffle, R.drawable.ic_music_delete);
			screenMenu(getString(R.string.home_options), mi, 0, which -> {
				if (which == 0) musicView.stop();
				else if (which == 1) musicView.toggleShuffle();
				else if (which == 2) musicView.cycleRepeat();
				else musicView.deleteSelected();
			});
			return;
		}
		if (state == GALLERY) {
			final java.io.File cur = galleryView.current();
			if (cur == null) return;
			final String[] gi = {getString(R.string.opt_delete), getString(R.string.opt_share),
					getString(R.string.opt_set_wallpaper), "Rotate 90°",
					galleryView.isSlideshow() ? "Stop slideshow" : "Slideshow"};
			icons(R.drawable.ic_gal_delete, R.drawable.ic_gal_share, R.drawable.ic_gal_set_wallpaper, R.drawable.ic_gal_rotate_90,
					R.drawable.ic_music_shuffle);
			screenMenu(getString(R.string.home_options), gi, 0, which -> {
				if (which == 0) galleryView.deleteCurrent();
				else if (which == 1) shareFile(cur);
				else if (which == 3) rotateImage(cur);
				else if (which == 4) galleryView.toggleSlideshow();
				else {
					if (Wallpaper.save(this, Uri.fromFile(cur))) {
						ProfileModel pmw = PhoneProfiles.loadModel(PhoneProfiles.active(this));
						pmw.wallpaper = "custom";
						PhoneProfiles.saveModel(pmw);
						applyHomeStyle();
						screenToast(R.string.pref_wallpaper_saved);
					}
				}
			});
			return;
		}
		if (state == FILES) {
			final String fold = filesView.folder();
			final java.util.List<String> fi = new java.util.ArrayList<>();
			fi.add(fold == null ? "Import files" : "Import here");
			if (fold == null) {
				fi.add("Check Bluetooth files");
			} else {
				fi.add("Rename");
				fi.add("Delete");
				fi.add("Share / Bluetooth");
				if (ru.playsoftware.j2meloader.util.PhoneStore.TONES.equals(fold)) {
					fi.add("Set as ringtone");
					fi.add("Set as message tone");
				}
			}
			fi.add("Memory");
			screenMenu(getString(R.string.home_options), fi.toArray(new String[0]), 0, which -> {
				String it = fi.get(which);
				final java.io.File file = filesView.currentEntry();
				if (it.startsWith("Import")) {
					importFolder = fold;
					importPicker.launch(new String[]{"*/*"});
				} else if (it.equals("Check Bluetooth files")) {
					if (!ru.playsoftware.j2meloader.util.PhoneStore.hasAllFiles()) {
						screenToast("Needs All files access");
						return;
					}
					int n = ru.playsoftware.j2meloader.util.PhoneStore.collectBluetooth();
					screenToast(n + " new file(s)");
					filesView.refresh();
				} else if (it.equals("Memory")) {
					storageMenu();
				} else if (file == null) {
					screenToast("Nothing selected");
				} else if (it.equals("Rename")) {
					ru.playsoftware.j2meloader.home.MiniApps.input(this, "Rename", file.getName(), false, nn -> {
						if (!filesView.renameCurrent(nn)) screenToast(R.string.error);
					});
				} else if (it.equals("Delete")) {
					screenConfirm("Delete", file.getName() + "?", () -> {
						if (!filesView.deleteCurrent()) screenToast(R.string.error);
						else musicView.reload();
					});
				} else if (it.startsWith("Share") && file.isFile()) {
					try {
						startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("*/*")
								.putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(this,
										getPackageName() + ".provider", file))
								.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), file.getName()));
					} catch (Exception e) {
						screenToast(R.string.error);
					}
				} else if (it.startsWith("Set as") && file.isFile()) {
					preferences.edit().putString(it.endsWith("ringtone") ? "tone_ring" : "tone_msg", file.getPath()).apply();
					screenToast("Tone set");
				}
			});
			return;
		}
		if (f == null) return;
		if (state == LIST) {
			final String[] lo = {"Install game (.jar / .jad)", "Search games", getString(R.string.home_game_options)};
			icons(R.drawable.ic_setting_backup, R.drawable.ic_tool_search, R.drawable.ic_home_game_options);
			screenMenu(getString(R.string.home_options), lo, 0, which -> {
				if (which == 0) {
					f.installGame();
				} else if (which == 1) {
					ru.playsoftware.j2meloader.home.MiniApps.input(this, "Search games", "", false, q -> f.search(q));
				} else {
					f.showGameOptions();
				}
			});
		} else if (state == HOME) {
			final int i = homeScreen.indexAt(homeScreen.focused());
			final boolean fav = i >= 0 && i < favs.size();
			final boolean recent = !fav && i >= 0 && i - favs.size() < recents.size() && i >= favs.size();
			final String pn = PhoneProfiles.active(this).getName();
			final String[] common = {getString(R.string.home_change_phones), "Add widgets", "Profiles", "Help",
					"Change keypad"};
			final String[] items = new String[common.length + (fav ? 2 : 0)];
			int o = 0;
			if (fav) {
				items[o++] = getString(R.string.home_game_options);
				items[o++] = getString(R.string.home_remove);
			}
			System.arraycopy(common, 0, items, o, common.length);
			final int base = o;
			if (fav) icons(R.drawable.ic_home_game_options, R.drawable.ic_home_remove,
					R.drawable.ic_home_change_phones, R.drawable.ic_opt_arrange, R.drawable.ic_set_sound,
					R.drawable.ic_set_phone, R.drawable.ic_set_keypad);
			else icons(R.drawable.ic_home_change_phones, R.drawable.ic_opt_arrange, R.drawable.ic_set_sound,
					R.drawable.ic_set_phone, R.drawable.ic_set_keypad);
			screenMenu(getString(R.string.home_options), items, 0, which -> {
				if (fav && which == 0) f.showOptionsFor(favs.get(i));
				else if (fav && which == 1) f.removeFavorite(favs.get(i));
				else {
					int w = which - base;
					if (w == 0) showPhoneMenu(homeSkin);
					else if (w == 1) showWidgetsMenu();
					else if (w == 2) showProfileMenu();
					else if (w == 3) showHelp();
					else showKeypadMenu();
				}
			});
		}
	}

	private final android.os.Handler idleHandler = new android.os.Handler(android.os.Looper.getMainLooper());
	private ImageView saver;
	private final Runnable startSaver = new Runnable() {
		@Override
		public void run() {
			ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
			if (th == null || th.screensaver == null || state != HOME || screenMenu.isShowing() || bootActive) return;
			android.graphics.Movie mv = th.movie(th.screensaver);
			if (mv == null) return;
			android.widget.FrameLayout frame = findViewById(R.id.screen_frame);
			if (saver == null) {
				saver = new ImageView(MainActivity.this);
				saver.setScaleType(ImageView.ScaleType.CENTER_CROP);
				saver.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
				frame.addView(saver, new android.widget.FrameLayout.LayoutParams(-1, -1));
			}
			saver.setImageDrawable(new ru.playsoftware.j2meloader.util.MovieDrawable(mv));
			saver.setVisibility(View.VISIBLE);
		}
	};

	@Override
	public void onUserInteraction() {
		super.onUserInteraction();
		if (saver != null && saver.getVisibility() == View.VISIBLE) saver.setVisibility(View.GONE);
		idleHandler.removeCallbacks(startSaver);
		int saver = preferences.getInt("screen_timeout", 45);
		idleHandler.postDelayed(startSaver, Math.max(10, saver) * 1000L);
		idleHandler.removeCallbacks(autoLock);
		int al = preferences.getInt("auto_lock", 0);
		if (al > 0) idleHandler.postDelayed(autoLock, al * 1000L);
	}

	private void showWidgetsMenu() {
		final String[] names = {"Clock", "Date", "Battery", "Now playing", "Weather", "Last game", "Streaks"};
		final String[] items = new String[names.length];
		for (int k = 0; k < names.length; k++) {
			items[k] = (homeScreen.hasWidget(HomeScreenView.WIDGET_TYPES[k]) ? "\u2713 " : "") + names[k];
		}
		screenMenu("Add widgets", items, 0, which -> {
			if (!homeScreen.toggleWidget(HomeScreenView.WIDGET_TYPES[which])) {
				screenToast("No free row: move icons first");
			}
			showWidgetsMenu();
		});
	}

	private void showProfileMenu() {
		final String[] names = PhoneState.PROFILES;
		final String[] items = new String[names.length];
		int cur = PhoneState.profile(this);
		for (int k = 0; k < names.length; k++) items[k] = (k == cur ? "\u2713 " : "") + names[k];
		screenMenu("Profiles", items, cur, which -> {
			PhoneState.setProfile(this, which);
			homeScreen.setProfileLabel(PhoneState.profileLabel(this));
			((ru.playsoftware.j2meloader.home.StatusBarView) findViewById(R.id.status_bar)).refreshState();
		});
	}

	/** Change Keypad: T9 (default) or QWERTY. The phone bezel and the screen size stay as they are. */
	/** First run: pick the phone size, then the keypad. */
	private void runSetup() {
		final String[] sizes = {"Keypad phone 240 x 320", "Small phone 176 x 220", "Touchscreen 360 x 640"};
		screenMenu("Set up your phone", sizes, 0, which -> {
			PhoneProfiles.applyPreset(PhoneProfiles.active(this), which + 1);
			applyHomeStyle();
			updateScale();
			menuGrid.postDelayed(this::showKeypadMenu, 300);
		});
	}

	private void showKeypadMenu() {
		final Profile active = PhoneProfiles.active(this);
		final ProfileModel pm = PhoneProfiles.loadModel(active);
		final boolean q = "c3-00".equals(pm.chassis);
		final String[] items = {(q ? "" : "\u2713 ") + "T9 (default)", (q ? "\u2713 " : "") + "QWERTY"};
		icons(R.drawable.ic_set_keypad, R.drawable.ic_chassis_c3);
		screenMenu("Change keypad", items, q ? 1 : 0, which -> {
			pm.chassis = which == 1 ? "c3-00" : "";
			PhoneProfiles.saveModel(pm);
			applyHomeStyle();
		});
	}

	// ------------------------------------------------------------ used by the Settings app
	/** Text and icon size follow the phone's screen resolution (240x320 ... 480x800). */
	public void updateScale() {
		int w = menuGrid.getWidth(), h = menuGrid.getHeight();
		if (w <= 0 || h <= 0) return;
		ru.playsoftware.j2meloader.config.ProfileModel pm = ru.playsoftware.j2meloader.config.PhoneProfiles
				.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(this));
		float vmin = Math.max(1, Math.min(pm.screenWidth, pm.screenHeight));
		float k = Math.min(w, h) / vmin;
		if (Math.abs(k - ru.playsoftware.j2meloader.util.Fonts.virtual()) > 0.02f) {
			ru.playsoftware.j2meloader.util.Fonts.setVirtual(k);
			menuGrid.invalidate();
			homeScreen.invalidate();
		}
	}

	public void applyShortcuts() {
		if (!preferences.getBoolean("home_gamebar", true)) {
			homeScreen.setShortcuts(null);
			return;
		}
		boolean running = ru.playsoftware.j2meloader.util.PhoneStates.game(this, PhoneProfiles.active(this).getName()) != null;
		homeScreen.setShortcuts(new int[]{MenuGridView.GAMES, MenuGridView.GAMEASSIST, MenuGridView.GAMEGALLERY,
				running ? MenuGridView.RESUME : -1});
	}

	public void setMenuView(int mode) {
		preferences.edit().putInt("menu_view", mode).apply();
		menuGrid.setMode(mode);
	}

	public void settingsRestyle() {
		menuGrid.post(this::updateScale);
		applyShortcuts();
		applyHomeStyle();
		homeScreen.setProfileLabel(PhoneState.profileLabel(this));
		homeScreen.invalidate();
		menuGrid.invalidate();
	}

	private final ActivityResultLauncher<String> phoneExport = registerForActivityResult(
			new ActivityResultContracts.CreateDocument("application/json"), this::doPhoneExport);
	private final ActivityResultLauncher<String[]> phoneImport = registerForActivityResult(
			new ActivityResultContracts.OpenDocument(), this::doPhoneImport);
	private final ActivityResultLauncher<String[]> themeImport = registerForActivityResult(
			new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
				if (uris == null || uris.isEmpty()) return;
				java.util.List<String> ids = ru.playsoftware.j2meloader.util.NthTheme.importUris(this, uris);
				screenToast(ids.isEmpty() ? getString(R.string.nth_bad) : ids.size() + " theme(s) added");
			});

	/** Lets the player choose where the phone keeps its files. */
	public void pickMemoryFolder() {
		treeLauncher.launch(null);
	}

	/** Opens the app manager (the list of installed games to move or delete). */
	public void openManageApps() {
		startActivity(new Intent(this, MainActivity.class).putExtra("manage_apps", true)
				.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
	}

	public void exportPhone() {
		phoneExport.launch(ru.playsoftware.j2meloader.config.PhoneProfiles.active(this).getName() + ".phone.json");
	}

	public void importPhone() {
		phoneImport.launch(new String[]{"application/json", "text/plain", "*/*"});
	}

	public void importThemes() {
		themeImport.launch(new String[]{"*/*"});
	}

	private void doPhoneExport(Uri uri) {
		if (uri == null) return;
		try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
			ru.playsoftware.j2meloader.config.ProfileModel m = ru.playsoftware.j2meloader.config.PhoneProfiles
					.loadModel(ru.playsoftware.j2meloader.config.PhoneProfiles.active(this));
			out.write(new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(m).getBytes("UTF-8"));
			screenToast(getString(R.string.phone_exported));
		} catch (Exception e) {
			screenToast(String.valueOf(e.getMessage()));
		}
	}

	private void doPhoneImport(Uri uri) {
		if (uri == null) return;
		try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
			java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			int n;
			while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
			ru.playsoftware.j2meloader.config.ProfileModel m = new com.google.gson.Gson()
					.fromJson(bo.toString("UTF-8"), ru.playsoftware.j2meloader.config.ProfileModel.class);
			if (m == null) throw new IllegalArgumentException();
			String base = "Imported", name = base;
			for (int i = 2; new java.io.File(ru.playsoftware.j2meloader.config.Config.getProfilesDir(), name).exists(); i++) {
				name = base + " " + i;
			}
			ru.playsoftware.j2meloader.config.Profile p = ru.playsoftware.j2meloader.config.PhoneProfiles.create(this, name);
			m.dir = p.getDir();
			ru.playsoftware.j2meloader.config.PhoneProfiles.saveModel(m);
			ru.playsoftware.j2meloader.config.PhoneProfiles.setActive(this, name);
			screenToast(getString(R.string.phone_imported));
			recreate();
		} catch (Exception e) {
			screenToast(getString(R.string.phone_import_failed));
		}
	}

	/** Asks for a new name for the active phone inside an Android dialog; done runs after a successful rename. */
	public void renamePhone(Runnable done) {
		final ru.playsoftware.j2meloader.config.Profile phone = ru.playsoftware.j2meloader.config.PhoneProfiles.active(this);
		final android.widget.EditText edit = new android.widget.EditText(this);
		edit.setText(phone.getName());
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new androidx.appcompat.app.AlertDialog.Builder(this)
				.setTitle(R.string.phone_name)
				.setView(edit)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					String n = edit.getText().toString().trim();
					if (n.isEmpty() || n.contains("/") || new java.io.File(
							ru.playsoftware.j2meloader.config.Config.getProfilesDir(), n).exists()) {
						screenToast(getString(R.string.phone_name_invalid));
						return;
					}
					String oldName = phone.getName();
					if (phone.renameTo(n)) {
						ru.playsoftware.j2meloader.config.PhoneProfiles.renameOwner(this, oldName, n);
						ru.playsoftware.j2meloader.config.PhoneProfiles.setActive(this, n);
						if (done != null) done.run();
					}
				}).create());
	}

	public void openLegacy(String mode) {
		startActivity(new Intent(this, PhoneSettingsActivity.class).putExtra("mode", mode));
	}

	public void restartApp() {
		try {
			Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
			if (i != null) {
				i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
				startActivity(i);
			}
		} catch (Exception ignored) {
		}
		new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
			finishAffinity();
			Runtime.getRuntime().exit(0);
		}, 400);
	}

	private void showGoTo() {
		String csv = preferences.getString("goto_ids", "");
		final java.util.List<Integer> ids = new java.util.ArrayList<>();
		for (String p : csv.split(",")) {
			try {
				ids.add(Integer.parseInt(p.trim()));
			} catch (Exception ignored) {
			}
		}
		if (ids.isEmpty()) {
			screenToast("Settings > My shortcuts > Go to");
			return;
		}
		String[] names = new String[ids.size()];
		for (int i = 0; i < names.length; i++) names[i] = MenuGridView.labelOf(this, ids.get(i));
		screenMenu("Go to", names, 0, w -> onMenuItem(ids.get(w)));
	}

	private final Runnable autoLock = () -> {
		int sec = preferences.getInt("auto_lock", 0);
		if (sec > 0 && !PhoneState.locked && state != CAMERA) lockKeypad();
	};

	private LockView lockView;

	/** Locks the phone: a cover over the screen; unlock with Menu then *, plus the lock code when set. */
	public void lockKeypad() {
		PhoneState.locked = true;
		PhoneState.stage = 0;
		PhoneState.codeStage = false;
		PhoneState.entered.setLength(0);
		android.widget.FrameLayout frame = findViewById(R.id.screen_frame);
		if (frame == null) return;
		if (lockView == null) {
			lockView = new LockView(this, new LockView.Keys() {
				@Override
				public void key(int code) {
					lockedKey(code, PhoneKeypadView.ACTION_DOWN);
				}

				@Override
				public void tapped() {
					if (PhoneState.codeStage) askCodeDialog();
				}
			});
		}
		if (lockView.getParent() != null) ((android.view.ViewGroup) lockView.getParent()).removeView(lockView);
		frame.addView(lockView, new android.widget.FrameLayout.LayoutParams(-1, -1));
		lockView.refresh();
	}

	private void unlockKeypad() {
		PhoneState.locked = false;
		PhoneState.stage = 0;
		PhoneState.codeStage = false;
		PhoneState.entered.setLength(0);
		if (lockView != null && lockView.getParent() != null) {
			((android.view.ViewGroup) lockView.getParent()).removeView(lockView);
		}
		screenToast("Unlocked");
	}

	private void askCodeDialog() {
		ru.playsoftware.j2meloader.home.MiniApps.input(this, "Lock code", "", false, code -> {
			if (PhoneState.checkCode(this, code)) unlockKeypad();
			else screenToast("Code wrong");
		});
	}

	private void showHelp() {
		screenMessage("Help", getString(R.string.help_text));
	}

	/** Lock handling: Menu then * (then the lock code, if one is set). Returns true when the key was consumed. */
	private boolean lockedKey(int key, int action) {
		if (!PhoneState.locked) return false;
		if (action != PhoneKeypadView.ACTION_DOWN) return true;
		if (PhoneState.codeStage) {
			int d = key - PhoneKeypadView.NUM0;
			if (d >= 0 && d <= 9) {
				if (PhoneState.entered.length() < 8) PhoneState.entered.append(d);
			} else if (key == PhoneKeypadView.SOFT_RIGHT) {
				int n = PhoneState.entered.length();
				if (n > 0) PhoneState.entered.setLength(n - 1);
			} else if (key == PhoneKeypadView.FIRE || key == PhoneKeypadView.SOFT_LEFT || key == PhoneKeypadView.SEND) {
				if (PhoneState.checkCode(this, PhoneState.entered.toString())) {
					unlockKeypad();
					return true;
				}
				PhoneState.entered.setLength(0);
				screenToast("Code wrong");
			} else if (key == PhoneKeypadView.END) {
				PhoneState.codeStage = false;
				PhoneState.stage = 0;
			}
		} else if (key == PhoneKeypadView.SOFT_LEFT) {
			PhoneState.stage = 1;
			screenToast("Now press *");
		} else if (PhoneState.stage == 1 && key == PhoneKeypadView.STAR) {
			if (PhoneState.codeLockOn(this)) {
				PhoneState.codeStage = true;
				PhoneState.entered.setLength(0);
			} else {
				unlockKeypad();
				return true;
			}
		} else {
			PhoneState.stage = 0;
		}
		if (lockView != null) lockView.refresh();
		return true;
	}

	@Override
	public boolean dispatchTouchEvent(MotionEvent ev) {
		if (PhoneState.locked && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
			View soft = findViewById(R.id.soft_bar);
			if (soft != null) {
				int[] loc = new int[2];
				soft.getLocationOnScreen(loc);
				if (ev.getRawX() >= loc[0] && ev.getRawX() <= loc[0] + soft.getWidth()
						&& ev.getRawY() >= loc[1] && ev.getRawY() <= loc[1] + soft.getHeight()) {
					screenToast("Phone locked");
					return true;
				}
			}
		}
		return super.dispatchTouchEvent(ev);
	}

	/** Centre soft key: Menu on the home screen, Open elsewhere. */
	private void doCenter() {
		ru.woesss.j2me.installer.InstallerDialog inst0 = ru.woesss.j2me.installer.InstallerDialog.active();
		if (inst0 != null) {
			inst0.pressOk();
			return;
		}
		doOk();
	}

	/** Keypad OK: open the focused item. */
	private void doOk() {
		if (state == LIST) {
			AppsListFragment f = list();
			if (f != null) f.launchSelected();
		} else if (state == MENU) {
			int mid = menuGrid.activate();
			if (mid >= 0) onMenuItem(mid);
			updateSoftLabels();
		} else if (state == APP) {
			if (currentApp != null) currentApp.onOk();
		} else if (state == CAMERA) {
			cameraView.onOk();
		} else if (state == MUSIC) {
			musicView.playPause();
		} else if (state == FILES) {
			filesView.activate();
		} else if (state == GALLERY) {
			return;
		} else if (homeScreen.shortcutAt(homeScreen.focused()) >= 0) {
			onMenuItem(homeScreen.shortcutAt(homeScreen.focused()));
		} else if (homeScreen.hasIcon(homeScreen.focused())) {
			launchFav(homeScreen.indexAt(homeScreen.focused()));
		} else {
			showMenu();
		}
	}

	@Override
	public void screenMenu(String title, String[] items, int selected, java.util.function.IntConsumer onPick) {
		screenMenu.showList(title, items, selected, onPick);
		updateSoftLabels();
	}

	@Override
	public void screenLeftAction(String label, java.util.function.IntConsumer act) {
		screenMenu.setLeftAction(label, act);
		updateSoftLabels();
	}

	@Override
	public void screenConfirm(String title, String message, Runnable onYes) {
		screenMenu.showConfirm(title, message, onYes);
		updateSoftLabels();
	}

	@Override
	public void screenMessage(String title, String message) {
		screenMenu.showMessage(title, message);
		updateSoftLabels();
	}

	/** Slots of the recent games: the free cells of the bottom row. */
	private int[] recentSlots(int[] favSlots) {
		boolean[] used = new boolean[24];
		for (int sl : favSlots) if (sl >= 0 && sl < 24) used[sl] = true;
		int[] out = new int[recents.size()];
		int k = 0;
		for (int cell = 20; cell < 24 && k < out.length; cell++) {
			if (!used[cell]) out[k++] = cell;
		}
		for (; k < out.length; k++) out[k] = -1;
		return out;
	}

	private int[] allSlots() {
		int[] fs = assignSlots();
		int[] rs = recentSlots(fs);
		int[] out = new int[fs.length + rs.length];
		System.arraycopy(fs, 0, out, 0, fs.length);
		System.arraycopy(rs, 0, out, fs.length, rs.length);
		return out;
	}

	/** Called by the game list when its contents change. */
	public void onGamesChanged(int count) {
		lastCount = count;
		AppsListFragment f = list();
		if (homeScreen != null && f != null) {
			favs = f.favorites();
			recents = new java.util.ArrayList<>();
			if (preferences.getBoolean("home_recent", true)) {
				java.util.List<ru.playsoftware.j2meloader.applist.AppItem> all = new java.util.ArrayList<>(f.allItems());
				final java.util.Map<String, Long> lp = new java.util.HashMap<>();
				for (ru.playsoftware.j2meloader.applist.AppItem a : all) {
					lp.put(a.getPathExt(), preferences.getLong("lp_" + new File(a.getPathExt()).getName(), 0));
				}
				java.util.Collections.sort(all, (a, b) -> Long.compare(lp.get(b.getPathExt()), lp.get(a.getPathExt())));
				for (ru.playsoftware.j2meloader.applist.AppItem a : all) {
					if (recents.size() >= 4 || lp.get(a.getPathExt()) == 0) break;
					if (!favs.contains(a)) recents.add(a);
				}
			}
			java.util.List<ru.playsoftware.j2meloader.applist.AppItem> shown = new java.util.ArrayList<>(favs);
			shown.addAll(recents);
			java.util.List<android.graphics.Bitmap> bmps = new java.util.ArrayList<>();
			for (ru.playsoftware.j2meloader.applist.AppItem a : shown) {
				android.graphics.Bitmap b = null;
				try {
					b = android.graphics.BitmapFactory.decodeFile(a.getImagePathExt());
				} catch (Exception ignored) {
				}
				if (b == null) {
					b = android.graphics.BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher);
				}
				bmps.add(b);
			}
			java.util.List<String> names = new java.util.ArrayList<>();
			for (ru.playsoftware.j2meloader.applist.AppItem a : shown) names.add(a.getTitle());
			homeScreen.setLabels(names);
			homeScreen.setFavorites(bmps);
			homeScreen.setSlots(allSlots());
			updateSoftLabels();
		}
	}

	@Override
	protected void onResume() {
		super.onResume();
		String quickFrom = ru.playsoftware.j2meloader.util.PhoneStates.takeQuick(this);
		if (quickFrom != null) quickSwitch(quickFrom);
		menuGrid.post(this::updateScale);
		applyShortcuts();
		if (!preferences.getBoolean("setup_done", false)) {
			preferences.edit().putBoolean("setup_done", true).apply();
			menuGrid.postDelayed(this::runSetup, 600);
		}
		if (pendingBase != null && ru.playsoftware.j2meloader.util.PhoneStore.hasAllFiles()) applyBase();
		if (preferences.getBoolean("installed_notice", false)) {
			preferences.edit().putBoolean("installed_notice", false).apply();
			screenToast("Installed");
		}
		applyHomeStyle();
		refreshGames();
		AppsListFragment fl = list();
		if (fl != null) fl.applyViewMode();
		updateRows();
	}


	private void showPhoneMenu(View anchor) {
		try {
			android.widget.FrameLayout frame = findViewById(R.id.screen_frame);
			if (frame != null && frame.getWidth() > 0) {
				android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(frame.getWidth() / 2,
						frame.getHeight() / 2, android.graphics.Bitmap.Config.ARGB_8888);
				android.graphics.Canvas cv = new android.graphics.Canvas(b);
				cv.scale(0.5f, 0.5f);
				frame.draw(cv);
				ru.playsoftware.j2meloader.util.PhoneStates.save(
						ru.playsoftware.j2meloader.util.PhoneStates.homeShot(this, PhoneProfiles.active(this).getName()), b);
			}
		} catch (Throwable ignored) {
		}
		openMini(MenuGridView.PHONES);
	}

	public void newPhone() {
		promptNewPhone();
	}

	public void phoneSettings() {
		startActivity(new Intent(this, PhoneSettingsActivity.class));
	}

	/** Switches to another phone; a phone that is running a game goes straight back to that game. */
	public void switchPhone(String name) {
		android.content.SharedPreferences sp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
		String cur = PhoneProfiles.active(this).getName();
		if (!cur.equals(name)) sp.edit().putString("prev_phone", cur).apply();
		String radio = ru.playsoftware.j2meloader.home.RadioApp.nowPlaying();
		android.content.SharedPreferences.Editor ed = sp.edit();
		if (radio != null) ed.putString("phone_music_" + cur, radio); else ed.remove("phone_music_" + cur);
		ed.apply();
		PhoneProfiles.setActive(this, name);
		closeApp();
		applyHomeStyle();
		refreshGames();
		showHome();
		if (ru.playsoftware.j2meloader.util.PhoneStates.game(this, name) != null) {
			bringGameToFront(name);
		}
	}

	/** Turns one phone off: its game ends and its process restarts fresh; other phones keep running. */
	public void turnOffPhone(String name) {
		ru.playsoftware.j2meloader.util.PhoneStates.turnOff(this, name);
		android.content.SharedPreferences.Editor ed = preferences.edit();
		ed.remove("phone_music_" + name);
		ed.apply();
		if (name.equals(PhoneProfiles.active(this).getName())) {
			ru.playsoftware.j2meloader.home.RadioApp.stopAll();
			closeApp();
			showHome();
		}
		screenToast(name + " turned off");
	}

	private void bringGameToFront(String phone) {
		ru.playsoftware.j2meloader.util.PhoneStates.bringToFront(this, phone);
	}

	/** The swap button: back to the phone used before this one (or the next phone when there is no history). */
	public void quickSwitch(String fromPhone) {
		java.util.List<Profile> all = PhoneProfiles.list();
		if (all.size() < 2) {
			screenToast("Add a second phone in Phones first");
			return;
		}
		String active = PhoneProfiles.active(this).getName();
		String cur = fromPhone != null ? fromPhone : active;
		if (!cur.equals(active)) PhoneProfiles.setActive(this, cur);
		String prev = preferences.getString("prev_phone", null);
		String target = null;
		for (Profile p : all) if (p.getName().equals(prev) && !p.getName().equals(cur)) target = prev;
		if (target == null) {
			for (int i = 0; i < all.size(); i++) {
				if (all.get(i).getName().equals(cur)) {
					target = all.get((i + 1) % all.size()).getName();
					break;
				}
			}
		}
		if (target == null) target = all.get(0).getName();
		switchPhone(target);
	}

	private void refreshGames() {
		androidx.fragment.app.Fragment f = getSupportFragmentManager().findFragmentById(R.id.container);
		if (f instanceof AppsListFragment) {
			((AppsListFragment) f).onPhoneChanged();
		}
	}

	private void promptNewPhone() {
		EditText edit = new EditText(this);
		edit.setText(getString(R.string.phone_new));
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(this)
				.setTitle(R.string.phone_new)
				.setView(edit)
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					String n = edit.getText().toString().trim();
					if (n.isEmpty() || n.contains("/") || new File(Config.getProfilesDir(), n).exists()) {
						screenToast(R.string.phone_name_invalid);
						return;
					}
					final Profile created = PhoneProfiles.create(this, n);
					PhoneProfiles.setActive(this, n);
					applyHomeStyle();
					refreshGames();
					new AlertDialog.Builder(this)
							.setTitle(R.string.phone_preset_title)
							.setItems(R.array.phone_preset_entries, (d2, which) -> {
								PhoneProfiles.applyPreset(created, which);
								applyHomeStyle();
							})
							.show();
				}).create());
	}

	/** The three-dot menu on the home screen, drawn in the phone's own style. */
	private void showMoreMenu(View anchor) {
		if (screenMenu.isShowing()) return;
		final String[] items = {"Settings", "Fullscreen", "Exit"};
		icons(R.drawable.ic_menu_settings, R.drawable.ic_menu_display, R.drawable.ic_menu_settings);
		screenMenu(getString(R.string.home_options), items, 0, which -> {
			if (which == 0) {
				openMini(MenuGridView.SETTINGS);
			} else if (which == 1) {
				final android.content.SharedPreferences sp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
				final String[] names = {"Normal", "Hide top bar", "Hide status bar", "Fullscreen (both)"};
				final String[] vals = {"normal", "notop", "nostatus", "full"};
				String cur = sp.getString("screen_mode", "normal");
				int sel = 0;
				for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) sel = i;
				screenMenu("Fullscreen", names, sel, i -> {
					sp.edit().putString("screen_mode", vals[i]).apply();
					applyHomeStyle();
				});
			} else {
				finish();
			}
		});
	}

	@Override
	public void onWindowFocusChanged(boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		if (hasFocus) ru.playsoftware.j2meloader.util.Immersive.apply(this);
	}

	private Integer softDefaultColor;
	private android.graphics.drawable.Drawable centerBg;
	private android.graphics.drawable.Drawable softDefaultBar;

	/** Soft-key bar: the theme's key pictures and font colour, or the plain look when no theme is on. */
	private void applySoftTheme() {
		final TextView[] ts = {findViewById(R.id.soft_left), findViewById(R.id.soft_center), findViewById(R.id.soft_right)};
		View bar = (View) ts[0].getParent();
		if (softDefaultColor == null) {
			softDefaultColor = ts[0].getCurrentTextColor();
			softDefaultBar = bar.getBackground();
		}
		ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		final String[] imgs = th == null ? new String[3] : new String[]{th.softL, th.softC, th.softR};
		final android.graphics.Bitmap[] kb = new android.graphics.Bitmap[3];
		boolean keys = th != null;
		for (int i = 0; i < 3; i++) {
			kb[i] = th == null ? null : th.bmp(imgs[i]);
			if (kb[i] == null) keys = false;
		}
		android.graphics.Bitmap area = th == null ? null : th.bmp(th.softArea);
		int barColor = th == null ? 0 : th.accentDark();
		for (int i = 0; i < 3; i++) {
			ts[i].setBackground(keys ? new android.graphics.drawable.BitmapDrawable(getResources(), kb[i]) : null);
			int fc = softDefaultColor;
			if (th != null) {
				int bgc = barColor;
				android.graphics.Bitmap sample = keys ? kb[i] : area;
				if (sample != null) {
					try {
						bgc = sample.getPixel(sample.getWidth() / 2, sample.getHeight() / 2);
					} catch (Exception ignored) {
					}
				}
				int contrast = ru.playsoftware.j2meloader.util.Theme.lum(bgc) > 140 ? 0xFF000000 : 0xFFFFFFFF;
				fc = th.softkeyFont != 0 ? th.softkeyFont : contrast;
				if (Math.abs(ru.playsoftware.j2meloader.util.Theme.lum(fc) - ru.playsoftware.j2meloader.util.Theme.lum(bgc)) < 70) {
					fc = contrast;
				}
			}
			if (i == 1) centerBg = ts[1].getBackground();
			ts[i].setTextColor(fc);
			ts[i].setShadowLayer(2.5f, 0f, 0f, ru.playsoftware.j2meloader.util.Fonts.outlineFor(fc));
		}
		if (area != null) bar.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(), area));
		else if (th != null) bar.setBackgroundColor(barColor);
		else bar.setBackground(softDefaultBar);
	}

	private void applyHomeStyle() {
		ActionBar bar = getSupportActionBar();
		if (bar != null) bar.hide();
		ru.playsoftware.j2meloader.util.Fonts.reload(this);
		try {
			// fullscreen: the bar above the phone and the status strip inside the screen can be hidden on every screen
			String sm = preferences.getString("screen_mode", "normal");
			findViewById(R.id.home_top_bar).setVisibility("notop".equals(sm) || "full".equals(sm) ? View.GONE : View.VISIBLE);
			findViewById(R.id.status_bar).setVisibility("nostatus".equals(sm) || "full".equals(sm) ? View.GONE : View.VISIBLE);
		} catch (Throwable ignored) {
		}
		ru.playsoftware.j2meloader.util.Fonts.apply((TextView) findViewById(R.id.soft_left), 1f);
		ru.playsoftware.j2meloader.util.Fonts.apply((TextView) findViewById(R.id.soft_center), 1f);
		ru.playsoftware.j2meloader.util.Fonts.apply((TextView) findViewById(R.id.soft_right), 1f);
		applySoftTheme();
		ru.playsoftware.j2meloader.util.Fonts.deepApply(findViewById(R.id.home_root));
		Profile active = PhoneProfiles.active(this);
		try {
			// each phone keeps its own theme: switching phones switches the theme
			String want = PhoneProfiles.loadModel(active).nthTheme;
			String have = ru.playsoftware.j2meloader.util.NthTheme.activeId(this);
			if (want != null && !want.equals(have == null ? "" : have)) {
				boolean ok = ru.playsoftware.j2meloader.util.NthTheme.apply(this, want.isEmpty() ? null : want);
				if (!ok) {
					ProfileModel bad = PhoneProfiles.loadModel(active);
					bad.nthTheme = null;
					PhoneProfiles.saveModel(bad);
				} else {
					findViewById(R.id.home_root).post(this::recreate);
					return;
				}
			}
		} catch (Throwable ignored) {
		}
		try {
			((TextView) findViewById(R.id.home_phone_chip))
					.setText(PhoneProfiles.label(active) + " \u25BE");
		} catch (Exception ignored) {
		}
		boolean land = getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		ProfileModel pm = PhoneProfiles.loadModel(active);
		homeSkin.setSkin(pm.phoneSkin == null || !"none".equals(pm.phoneSkin), land);
		phoneLayout.refresh();
		findViewById(R.id.home_root).setBackgroundColor(phoneLayout.panelColor());
		ImageView wallpaper = findViewById(R.id.home_wallpaper);
		wallpaper.setVisibility(View.VISIBLE);
		Brand.setCurrent(pm.phoneBrand, "light".equals(pm.uiTheme));
		ru.playsoftware.j2meloader.home.PhoneKeypadView.setSoundPack(pm.keySound);
		homeSkin.setBrand(ru.playsoftware.j2meloader.util.Theme.cur == null ? "ArigatoMe" : "", phoneLayout.panelColor());
		Drawable drawable = Wallpaper.resolve(this);
		wallpaper.setLayerType(drawable instanceof ru.playsoftware.j2meloader.util.MovieDrawable
				? View.LAYER_TYPE_SOFTWARE : View.LAYER_TYPE_NONE, null);
		wallpaper.setImageDrawable(drawable);
	}

	private int lastCount;

	private void checkAndCreateDirs() {
		String emulatorDir = Config.getEmulatorDir();
		File dir = new File(emulatorDir);
		if (dir.isDirectory() && dir.canWrite()) {
			FileUtils.initWorkDir(dir);
			appListModel.onWorkDirReady();
			return;
		}
		if (dir.exists() || dir.getParentFile() == null || !dir.getParentFile().isDirectory()
				|| !dir.getParentFile().canWrite()) {
			alertDirCannotCreate(emulatorDir);
			return;
		}
		alertCreateDir();
	}

	private void alertDirCannotCreate(String emulatorDir) {
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(this)
				.setTitle(R.string.error)
				.setCancelable(false)
				.setMessage(getString(R.string.create_apps_dir_failed, emulatorDir))
				.setNegativeButton(R.string.exit, (d, w) -> finish())
				.setPositiveButton(R.string.choose, (d, w) -> openDirLauncher.launch(null))
				.create());
	}

	private void onPermissionResult(Map<String, Boolean> status) {
		if (!status.containsValue(false)) {
			checkAndCreateDirs();
		} else if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
			ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(this)
					.setTitle(android.R.string.dialog_alert_title)
					.setCancelable(false)
					.setMessage(R.string.permission_request_failed)
					.setNegativeButton(R.string.retry, (d, w) ->
							permissionsLauncher.launch(STORAGE_PERMISSIONS))
					.setPositiveButton(R.string.exit, (d, w) -> finish())
					.create());
		} else {
			screenToast(R.string.permission_request_failed);
			finish();
		}
	}

	private void showScopedStorageDialog() {
		String message = getString(R.string.scoped_storage_warning) + Config.getEmulatorDir();
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(this)
				.setTitle(R.string.warning)
				.setCancelable(false)
				.setMessage(message)
				.setPositiveButton(android.R.string.ok, null)
				.create());
	}

	private void onPickDirResult(Uri uri) {
		if (uri == null) {
			checkAndCreateDirs();
			return;
		}
		File file = new File(uri.getPath());
		applyWorkDir(file);
	}

	private void alertCreateDir() {
		String emulatorDir = Config.getEmulatorDir();
		String lblChange = getString(R.string.change);
		String msg = getString(R.string.alert_msg_workdir_not_exists, emulatorDir, lblChange);
		ru.playsoftware.j2meloader.util.ScreenBounds.showContained(new AlertDialog.Builder(this)
				.setTitle(android.R.string.dialog_alert_title)
				.setCancelable(false)
				.setMessage(msg)
				.setPositiveButton(R.string.create, (d, w) -> applyWorkDir(new File(emulatorDir)))
				.setNeutralButton(lblChange, (d, w) -> openDirLauncher.launch(emulatorDir))
				.setNegativeButton(R.string.exit, (d, w) -> finish())
				.create());
	}

	private void applyWorkDir(File file) {
		String path = file.getAbsolutePath();
		if (!FileUtils.initWorkDir(file)) {
			alertDirCannotCreate(path);
			return;
		}
		preferences.edit().putString(PREF_EMULATOR_DIR, path).apply();
	}

	/** A .zip with many .jar files: install them all (themes inside are imported too). */
	private void installZip(final Uri zip) {
		screenToast("Reading zip...");
		new Thread(() -> {
			final java.util.List<Uri> jars = ru.playsoftware.j2meloader.util.NthTheme.jarsFromZip(this, zip);
			final java.util.List<String> themes = ru.playsoftware.j2meloader.util.NthTheme.importUris(this,
					java.util.Collections.singletonList(zip));
			runOnUiThread(() -> {
				if (!themes.isEmpty()) screenToast(themes.size() + " theme(s) added");
				if (!jars.isEmpty()) {
					ru.woesss.j2me.installer.BatchInstallerDialog.newInstance(jars)
							.show(getSupportFragmentManager(), "installer");
				} else if (themes.isEmpty()) {
					screenToast("No .jar files in the zip");
				}
			});
		}, "ZipImport").start();
	}

	private void applyNth(Uri uri) {
		String nm = ru.playsoftware.j2meloader.util.NthTheme.install(this, uri);
		if (nm != null) {
			applyHomeStyle();
			homeScreen.invalidate();
			menuGrid.invalidate();
			screenToast(getString(R.string.nth_applied) + ": " + nm);
		} else {
			screenToast(R.string.nth_bad);
		}
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		receiveShared(intent);
		if (intent.getBooleanExtra("alarm_ring", false)) {
			try {
				ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
				java.io.File tone = th != null && th.ringTone != null ? th.file(th.ringTone) : null;
				String mine = preferences.getString("tone_ring", null);
				if (mine != null && new java.io.File(mine).isFile()) tone = new java.io.File(mine);
				if (tone != null && tone.isFile()) {
					final android.media.MediaPlayer mp = new android.media.MediaPlayer();
					mp.setDataSource(tone.getPath());
					mp.prepare();
					float vol = preferences.getInt("ring_vol", 5) / 7f;
					mp.setVolume(vol, vol);
					mp.start();
					new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
						try {
							mp.release();
						} catch (Exception ignored) {
						}
					}, 30000);
				} else {
					android.media.Ringtone rt = android.media.RingtoneManager.getRingtone(this,
							android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM));
					if (rt != null) rt.play();
				}
				preferences.edit().putBoolean("alarm_on", false).apply();
				screenMessage("Alarm", String.format(java.util.Locale.US, "%02d:%02d",
						preferences.getInt("alarm_h", 0), preferences.getInt("alarm_m", 0)));
			} catch (Exception ignored) {
			}
			return;
		}
		if (intent.getBooleanExtra("open_phones", false)) {
			openMini(MenuGridView.PHONES);
			return;
		}
		if (intent.getBooleanExtra("open_gallery", false)) {
			openGallery();
			return;
		}
		if (intent.getBooleanExtra("manage_apps", false)) {
			AppsListFragment fm = list();
			if (fm != null) fm.showManageApps();
			return;
		}
		final String relaunch = intent.getStringExtra("relaunch_path");
		if (relaunch != null) {
			// Sent by "Load state": start the game again once its old process has ended.
			final String rname = intent.getStringExtra("relaunch_name");
			new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
					() -> Config.startApp(this, rname == null ? "" : rname, relaunch, false), 1600);
			return;
		}
		Uri uri = intent.getData();
		if (uri != null && ru.playsoftware.j2meloader.util.NthTheme.looksLikeNth(uri)) {
			applyNth(uri);
			return;
		}
		if (uri != null) {
			InstallerDialog.newInstance(uri).show(getSupportFragmentManager(), "installer");
		}
	}
}
