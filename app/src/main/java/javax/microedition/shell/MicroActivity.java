/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2021 Nikita Shakarun
 * Copyright 2019-2023 Yury Kharchenko
 * Copyright 2022-2024 Arman Jussupgaliyev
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

package javax.microedition.shell;

import static ru.playsoftware.j2meloader.util.Constants.*;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.DigitsKeyListener;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import ru.playsoftware.j2meloader.home.PhoneKeypadView;
import ru.playsoftware.j2meloader.home.PhoneLayout;
import ru.playsoftware.j2meloader.home.SkinFrame;
import ru.playsoftware.j2meloader.home.ScreenFilterView;
import ru.playsoftware.j2meloader.config.PhoneProfiles;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.AppCompatCheckBox;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

import org.acra.ACRA;
import org.acra.ErrorReporter;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Objects;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.ViewHandler;
import javax.microedition.lcdui.event.SimpleEvent;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.location.LocationProviderImpl;
import javax.microedition.util.ContextHolder;

import io.reactivex.SingleObserver;
import io.reactivex.disposables.Disposable;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.home.PadPrefs;
import ru.playsoftware.j2meloader.util.GameStats;
import ru.playsoftware.j2meloader.databinding.ActivityMicroBinding;
import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.LogUtils;

public class MicroActivity extends AppCompatActivity implements ru.playsoftware.j2meloader.home.ScreenHost {
	private static final int ORIENTATION_DEFAULT = 0;
	private static final int ORIENTATION_AUTO = 1;
	private static final int ORIENTATION_PORTRAIT = 2;
	private static final int ORIENTATION_LANDSCAPE = 3;

	Displayable current;
	private boolean visible;
	private boolean pauseSuppressed;
	private boolean pauseDisabled;
	private boolean actionBarEnabled;
	private boolean statusBarEnabled;
	private boolean cutoutsEnabled;
	private MicroLoader microLoader;
	private String appName;
	private InputMethodManager inputMethodManager;
	private boolean imeVisible;
	private int statusBarInset;
	private int toolbarHeight;
	private int menuKey;
	String appPath;

	public ActivityMicroBinding binding;

	@Override
	public void onCreate(Bundle savedInstanceState) {
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
		if (sp.getBoolean(PREF_BLACK_BACKGROUND, false)) {
			getTheme().applyStyle(R.style.ThemeOverlay_App_Dark, true);
		}
		lockNightMode();

		super.onCreate(savedInstanceState);
		// Android 16 no longer sends the back key to the app: handle back through the dispatcher
		getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				if (screenMenu != null && screenMenu.isShowing()) {
					screenMenu.cancel();
				} else {
					showExitConfirmation();
				}
			}
		});
		ContextHolder.setCurrentActivity(this);

		binding = ActivityMicroBinding.inflate(getLayoutInflater());
		View view = binding.getRoot();
		view.setBackgroundColor(0xFF14141F);
		setContentView(view);
		setSupportActionBar(binding.toolbar);

		actionBarEnabled = sp.getBoolean(PREF_TOOLBAR, false);
		statusBarEnabled = false;
		actionBarEnabled = false;
		ru.playsoftware.j2meloader.util.Immersive.cutout(this);
		cutoutsEnabled = sp.getBoolean(PREF_ADD_CUTOUT_AREA, false) &&
				Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
		setupInsets();
		if (sp.getBoolean(PREF_KEEP_SCREEN, false)) {
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}
		ContextHolder.setVibration(sp.getBoolean(PREF_VIBRATION, true));
		Canvas.setScreenshotRawMode(sp.getBoolean(PREF_SCREENSHOT_SWITCH, false));
		Intent intent = getIntent();
		if (BuildConfig.FULL_EMULATOR) {
			appName = intent.getStringExtra(KEY_MIDLET_NAME);
			Uri data = intent.getData();
			if (data == null) {
				showErrorDialog("Invalid intent: app path is null");
				return;
			}
			appPath = data.toString();
		} else {
			appName = getTitle().toString();
			appPath = getApplicationInfo().dataDir + "/files/converted/midlet";
			File dir = new File(appPath);
			if (!dir.exists() && !dir.mkdirs()) {
				throw new RuntimeException("Can't access file system");
			}
		}
		String arguments = intent.getStringExtra(KEY_START_ARGUMENTS);
		if (arguments != null) {
			MidletSystem.setProperty("com.nokia.mid.cmdline", arguments);
			String[] arr = arguments.split(";");
			for (String s: arr) {
				if (s.length() == 0) {
					continue;
				}
				if (s.contains("=")) {
					int i = s.indexOf('=');
					String k = s.substring(0, i);
					String v = s.substring(i + 1);
					MidletSystem.setProperty(k, v);
				} else {
					MidletSystem.setProperty(s, "");
				}
			}
		}
		MidletSystem.setProperty("com.nokia.mid.cmdline.instance", "1");
		microLoader = new MicroLoader(this, appPath);
		if (!microLoader.init()) {
			Config.startApp(this, appName, appPath, true, arguments);
			quietFinish = true;
			finish();
			return;
		}
		microLoader.applyConfiguration();
		VirtualKeyboard vk = ContextHolder.getVk();
		int orientation = microLoader.getOrientation();
		if (vk != null) {
			vk.setView(binding.overlayView);
			binding.overlayView.addLayer(vk);
			if (vk.isPhone()) {
				orientation = ORIENTATION_PORTRAIT;
			}
		}
		setOrientation(orientation);
		android.widget.FrameLayout dc = binding.displayableContainer;
		android.view.ViewGroup dcParent = (android.view.ViewGroup) dc.getParent();
		int dcIndex = dcParent.indexOfChild(dc);
		dcParent.removeView(dc);
		padBody = new android.widget.LinearLayout(this);
		dcParent.addView(padBody, dcIndex, new android.widget.LinearLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		screenFrame = new android.widget.FrameLayout(this);
		screenFrame.setBackgroundColor(0xFF000000);
		dc.setBackgroundColor(0xFF000000);
		screenFrame.addView(dc, new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT));
		filterView = new ScreenFilterView(this);
		filterView.setMode(microLoader.getFilterMode());
		screenFrame.addView(filterView, new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT));
		screenMenu = new ru.playsoftware.j2meloader.home.ScreenMenuView(this);
		screenFrame.addView(screenMenu, new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT));
		skinFrame = new SkinFrame(this);
		skinFrame.setQuickSwitch(this::quickSwitchPhone);
		skinFrame.addView(screenFrame, new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT));
		parseKeyMap(microLoader.getKeyMap());
		gameKey = new File(appPath).getName();
		{
			String ct = getIntent().getStringExtra(KEY_MIDLET_NAME);
			ru.playsoftware.j2meloader.util.CompatDb.applyIfNew(this, gameKey, ct != null ? ct : gameKey);
		}
		javax.microedition.util.GameFx.load(this, gameKey);
		applyPendingState();
		layoutSlot = PadPrefs.get(this).getInt("layout_" + gameKey, 0);
		PhoneKeypadView.setLayouts(true, layoutSlot);
		MidletSystem.setSpeed(PadPrefs.get(this).getFloat("speed_" + gameKey, 1f));
		phoneLayout = new PhoneLayout(this, padBody, skinFrame, this::onPadKey, true);
		phoneLayout.setGamepad(false);
		if (microLoader.isTouchPhone() || "fullscreen".equals(
				PreferenceManager.getDefaultSharedPreferences(this).getString("pref_keypad_mode", "normal"))) {
			phoneLayout.setHidden(true);
		}
		applyPadLayout();
		setupGameBar();
		setupSlideHandle();
		startPhoneBeat();
		registerPhoneOff();
		if (!sp.getBoolean("hint_slide", false)) {
			sp.edit().putBoolean("hint_slide", true).apply();
			new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
					() -> gameToast("Swipe the keypad down to hide the number keys"), 2500);
		}
		final String note = PadPrefs.get(this).getString("note_" + gameKey, "");
		if (!note.isEmpty()) {
			new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> gameToast(note), 1200);
		}
		applyGameQuality();
		watchGamepad();
		pauseDisabled = true; // phones keep playing in the background so several can run at once
		javax.microedition.lcdui.Canvas.keepRunning = true;
		startKeepAlive();
		menuKey = microLoader.getMenuKeyCode();
		inputMethodManager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);

		GameStats.addPlay(this, gameKey);
		try {
			loadMIDlet();
		} catch (Exception e) {
			e.printStackTrace();
			showErrorDialog(e.toString());
		}
	}

	public void lockNightMode() {
		int current = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
		if (current == Configuration.UI_MODE_NIGHT_YES) {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
		} else {
			AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
		}
	}

	@Override
	protected void onStart() {
		super.onStart();
		javax.microedition.media.PlayerRegistry.setMuted(false);
	}

	@Override
	protected void onStop() {
		super.onStop();
		// behind another phone or the home screen: keep playing, but silently (unless the screen is simply off)
		try {
			android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
			if (PadPrefs.get(this).getBoolean("bg_mute", true) && pm != null && pm.isInteractive()) {
				javax.microedition.media.PlayerRegistry.setMuted(true);
			}
		} catch (Throwable ignored) {
		}
	}

	@Override
	public void onResume() {
		super.onResume();
		visible = true;
		sessionStart = System.currentTimeMillis();
		statsHandler.removeCallbacks(statsFlush);
		statsHandler.postDelayed(statsFlush, 60000);
		if (!pauseSuppressed) {
			if (backgroundPaused && PreferenceManager.getDefaultSharedPreferences(this)
					.getBoolean("pref_pause_screen", true)) {
				backgroundPaused = false;
				screenMenu.showNotice(getString(R.string.paused_title), getString(R.string.paused_hint),
						MidletThread::resumeApp);
			} else {
				backgroundPaused = false;
				MidletThread.resumeApp();
			}
		}
	}

	@Override
	public void onPause() {
		if (tiltOn) toggleTilt();
		hideSoftInput();
		statsHandler.removeCallbacks(statsFlush);
		if (sessionStart > 0) {
			long rest = System.currentTimeMillis() - sessionStart;
			GameStats.addTime(this, gameKey, rest);
			GameStats.addSession(this, gameKey, sessionAccum + rest);
			ru.playsoftware.j2meloader.util.GoalNotifier.check(this);
			sessionAccum = 0;
			sessionStart = 0;
		}
		if (!pauseSuppressed && !pauseDisabled) {
			visible = false;
			backgroundPaused = true;
			MidletThread.pauseApp();
		}
		super.onPause();
	}

	private void hideSoftInput() {
		if (inputMethodManager != null) {
			IBinder windowToken = binding.displayableContainer.getWindowToken();
			inputMethodManager.hideSoftInputFromWindow(windowToken, 0);
		}
	}

	@SuppressLint("SourceLockedOrientationActivity")
	private void setOrientation(int orientation) {
		int ov = PadPrefs.get(this).getInt("rot_" + gameKey, 0);
		if (ov == 1) orientation = ORIENTATION_PORTRAIT;
		else if (ov == 2) orientation = ORIENTATION_LANDSCAPE;
		switch (orientation) {
			case ORIENTATION_AUTO:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
				break;
			case ORIENTATION_PORTRAIT:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
				break;
			case ORIENTATION_LANDSCAPE:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
				break;
			case ORIENTATION_DEFAULT:
			default:
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
				break;
		}
	}

	private void loadMIDlet() throws Exception {
		LinkedHashMap<String, String> midlets = microLoader.loadMIDletList();
		int size = midlets.size();
		String[] midletsNameArray = midlets.values().toArray(new String[0]);
		String[] midletsClassArray = midlets.keySet().toArray(new String[0]);
		if (size == 0) {
			throw new Exception("No MIDlets found");
		} else if (size == 1) {
			MidletThread.create(microLoader, midletsClassArray[0]);
		} else {
			showMidletDialog(midletsNameArray, midletsClassArray);
		}
	}

	private void showMidletDialog(String[] names, final String[] classes) {
		AlertDialog.Builder builder = new AlertDialog.Builder(this)
				.setTitle(R.string.select_dialog_title)
				.setItems(names, (d, n) -> {
					String clazz = classes[n];
					ErrorReporter errorReporter = ACRA.getErrorReporter();
					String report = errorReporter.getCustomData(Constants.KEY_APPCENTER_ATTACHMENT);
					StringBuilder sb = new StringBuilder();
					if (report != null) {
						sb.append(report).append("\n");
					}
					sb.append("Begin app: ").append(names[n]).append(", ").append(clazz);
					errorReporter.putCustomData(Constants.KEY_APPCENTER_ATTACHMENT, sb.toString());
					MidletThread.create(microLoader, clazz);
					MidletThread.resumeApp();
				})
				.setOnCancelListener(d -> {
					d.dismiss();
					MidletThread.notifyDestroyed();
				});
		builder.show();
	}

	void showErrorDialog(String message) {
		AlertDialog.Builder builder = new AlertDialog.Builder(this)
				.setIcon(android.R.drawable.ic_dialog_alert)
				.setTitle(R.string.error)
				.setMessage(message)
				.setPositiveButton(android.R.string.ok, (d, w) -> MidletThread.notifyDestroyed());
		builder.setOnCancelListener(dialogInterface -> MidletThread.notifyDestroyed());
		builder.show();
	}

	private int getToolBarHeight() {
		int[] attrs = new int[]{androidx.appcompat.R.attr.actionBarSize};
		TypedArray ta = obtainStyledAttributes(attrs);
		int toolBarHeight = ta.getDimensionPixelSize(0, -1);
		ta.recycle();
		return toolBarHeight;
	}

	private void setupInsets() {
		EdgeToEdge.enable(
				this,
				SystemBarStyle.dark(ContextCompat.getColor(this, R.color.primary)),
				SystemBarStyle.dark(Color.BLACK)
		);

		ViewCompat.setOnApplyWindowInsetsListener(binding.midletFrame, (v, windowInsets) -> {
			// True fullscreen: only the on-screen keyboard may take space.
			Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
			statusBarInset = 0;

			ViewGroup.LayoutParams params = binding.statusbarView.getLayoutParams();
			params.height = 0;
			binding.statusbarView.setLayoutParams(params);

			v.setPadding(0, 0, 0, insets.bottom);
			updateOverlayLocation();
			return WindowInsetsCompat.CONSUMED;
		});

		// On API < 30 the IME insets are not dispatched
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
			getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(() -> {
				WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(binding.midletFrame);
				boolean visible = rootInsets != null
						&& rootInsets.isVisible(WindowInsetsCompat.Type.ime());
				if (visible == imeVisible) {
					return;
				}
				imeVisible = visible;
				if (current instanceof Canvas) {
					if (visible) {
						showSystemUI();
					} else {
						hideSystemUI();
					}
				} else { ViewCompat.requestApplyInsets(binding.midletFrame); }
			});
		}
	}

	private void updateOverlayLocation() {
		binding.overlayView.setLocation(0, statusBarInset + toolbarHeight);
	}

	private WindowInsetsControllerCompat getWindowInsetsController() {
		Window window = getWindow();
		return WindowCompat.getInsetsController(window, window.getDecorView());
	}

	private void hideSystemUI() {
		int typeMask = WindowInsetsCompat.Type.systemBars();

		WindowInsetsControllerCompat windowInsetsController = getWindowInsetsController();
		windowInsetsController.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
		windowInsetsController.hide(typeMask);
		// For API < 30
		ViewCompat.requestApplyInsets(binding.midletFrame);
	}

	private void showSystemUI() {
		hideSystemUI();
	}

	@Override
	public void onWindowFocusChanged(boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		if (hasFocus) hideSystemUI();
	}

	public void setCurrent(Displayable displayable) {
		ViewHandler.postEvent(new SetCurrentEvent(current, displayable));
		current = displayable;
	}

	public Displayable getCurrent() {
		return current;
	}

	public boolean isVisible() {
		return visible;
	}

	public void setPauseSuppressed(boolean pauseSuppressed) {
		this.pauseSuppressed = pauseSuppressed;
	}

	public void showExitConfirmation() {
		screenConfirm(getString(R.string.exit_title), getString(R.string.confirm_exit), () -> {
			hideSoftInput();
			MidletThread.destroyApp();
		});
	}

	@Override
	public boolean dispatchGenericMotionEvent(MotionEvent ev) {
		if ((ev.getSource() & InputDevice.SOURCE_JOYSTICK) != 0 && ev.getAction() == MotionEvent.ACTION_MOVE) {
			float x = ev.getAxisValue(MotionEvent.AXIS_HAT_X);
			float y = ev.getAxisValue(MotionEvent.AXIS_HAT_Y);
			if (x == 0) x = ev.getAxisValue(MotionEvent.AXIS_X);
			if (y == 0) y = ev.getAxisValue(MotionEvent.AXIS_Y);
			int mask = (x < -0.5f ? 1 << PhoneKeypadView.LEFT : 0) | (x > 0.5f ? 1 << PhoneKeypadView.RIGHT : 0)
					| (y < -0.5f ? 1 << PhoneKeypadView.UP : 0) | (y > 0.5f ? 1 << PhoneKeypadView.DOWN : 0);
			for (int k = PhoneKeypadView.UP; k <= PhoneKeypadView.RIGHT; k++) {
				boolean was = (gpMask & (1 << k)) != 0, now = (mask & (1 << k)) != 0;
				if (was != now) {
					onPadKey(k, now ? PhoneKeypadView.ACTION_DOWN : PhoneKeypadView.ACTION_UP);
				}
			}
			gpMask = mask;
			return true;
		}
		return super.dispatchGenericMotionEvent(ev);
	}

	private int gamepadKey(int code) {
		int saved = PadPrefs.get(this).getInt("gp_" + gameKey + "_" + code, PadPrefs.get(this).getInt("gp_" + code, -1));
		if (saved >= 0) return saved;
		switch (code) {
			case KeyEvent.KEYCODE_DPAD_UP: return PhoneKeypadView.UP;
			case KeyEvent.KEYCODE_DPAD_DOWN: return PhoneKeypadView.DOWN;
			case KeyEvent.KEYCODE_DPAD_LEFT: return PhoneKeypadView.LEFT;
			case KeyEvent.KEYCODE_DPAD_RIGHT: return PhoneKeypadView.RIGHT;
			case KeyEvent.KEYCODE_DPAD_CENTER:
			case KeyEvent.KEYCODE_BUTTON_A: return PhoneKeypadView.FIRE;
			case KeyEvent.KEYCODE_BUTTON_B: return PhoneKeypadView.SOFT_RIGHT;
			case KeyEvent.KEYCODE_BUTTON_X: return PhoneKeypadView.SOFT_LEFT;
			case KeyEvent.KEYCODE_BUTTON_Y: return PhoneKeypadView.STAR;
			case KeyEvent.KEYCODE_BUTTON_L1: return PhoneKeypadView.NUM0 + 1;
			case KeyEvent.KEYCODE_BUTTON_R1: return PhoneKeypadView.NUM0 + 3;
			case KeyEvent.KEYCODE_BUTTON_L2: return PhoneKeypadView.NUM0 + 7;
			case KeyEvent.KEYCODE_BUTTON_R2: return PhoneKeypadView.NUM0 + 9;
			case KeyEvent.KEYCODE_BUTTON_THUMBL: return PhoneKeypadView.NUM0 + 5;
			case KeyEvent.KEYCODE_BUTTON_START: return PhoneKeypadView.SEND;
			case KeyEvent.KEYCODE_BUTTON_SELECT: return PhoneKeypadView.POUND;
			default: return 0;
		}
	}

	@Override
	public boolean dispatchKeyEvent(KeyEvent event) {
		if ((event.getSource() & (InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_JOYSTICK
				| InputDevice.SOURCE_DPAD)) != 0 && event.getKeyCode() != KeyEvent.KEYCODE_BACK) {
			int pk = gamepadKey(event.getKeyCode());
			if (pk != 0) {
				int a = event.getAction() == KeyEvent.ACTION_UP ? PhoneKeypadView.ACTION_UP
						: (event.getRepeatCount() > 0 ? PhoneKeypadView.ACTION_REPEAT : PhoneKeypadView.ACTION_DOWN);
				onPadKey(pk, a);
				return true;
			}
		}
		if (event.getKeyCode() == KeyEvent.KEYCODE_MENU)
			if (current instanceof Canvas && binding.displayableContainer.dispatchKeyEvent(event)) {
				return true;
			} else if (event.getAction() == KeyEvent.ACTION_DOWN) {
				if (event.getRepeatCount() == 0) {
					event.startTracking();
					return true;
				} else if (event.isLongPress()) {
					return onKeyLongPress(event.getKeyCode(), event);
				}
			} else if (event.getAction() == KeyEvent.ACTION_UP) {
				return onKeyUp(event.getKeyCode(), event);
			}
		return super.dispatchKeyEvent(event);
	}

	@Override
	public void openOptionsMenu() {
		if (!actionBarEnabled && current instanceof Canvas) {
			showSystemUI();
		}
		super.openOptionsMenu();
	}

	@Override
	public boolean onKeyLongPress(int keyCode, KeyEvent event) {
		if (keyCode == menuKey || keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU) {
			showExitConfirmation();
			return true;
		}
		return super.onKeyLongPress(keyCode, event);
	}

	@Override
	public boolean onKeyDown(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_MENU) {
			return false;
		}
		return super.onKeyDown(keyCode, event);
	}

	@Override
	public boolean onKeyUp(int keyCode, KeyEvent event) {
		if ((keyCode == menuKey || keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU)
				&& (event.getFlags() & (KeyEvent.FLAG_LONG_PRESS | KeyEvent.FLAG_CANCELED)) == 0) {
			if (screenMenu.isShowing()) {
				screenMenu.cancel();
			} else {
				showExitConfirmation();
			}
			return true;
		}
		return super.onKeyUp(keyCode, event);
	}

	private boolean quietFinish;
	private android.content.BroadcastReceiver offReceiver;

	/** Swap to the phone used before this one; the emulator does the switching. */
	void quickSwitchPhone() {
		String ph = phoneName != null ? phoneName : PhoneProfiles.active(this).getName();
		ru.playsoftware.j2meloader.util.PhoneStates.requestQuick(this, ph);
		Intent it = new Intent(this, ru.playsoftware.j2meloader.MainActivity.class);
		it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
		startActivity(it);
	}

	/** "Turn off" from the Phones tab: this phone's game closes itself (and its own process ends). */
	private void registerPhoneOff() {
		try {
			offReceiver = new android.content.BroadcastReceiver() {
				@Override
				public void onReceive(android.content.Context c, Intent intent) {
					String p = intent.getStringExtra("phone");
					if (p == null || !p.equals(phoneName)) return;
					quietFinish = true;
					finish();
					if (MicroActivity.this.getClass() != MicroActivity.class) {
						new Thread(() -> {
							try {
								Thread.sleep(800);
							} catch (InterruptedException ignored) {
							}
							android.os.Process.killProcess(android.os.Process.myPid());
						}, "PhoneOff").start();
					}
				}
			};
			androidx.core.content.ContextCompat.registerReceiver(this, offReceiver,
					new android.content.IntentFilter(ru.playsoftware.j2meloader.util.PhoneStates.ACTION_OFF),
					androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
		} catch (RuntimeException e) {
			offReceiver = null;
		}
	}

	/** When a game ends, the emulator (its own task) comes back instead of dropping the player to Android's home. */
	@Override
	public void finish() {
		if (!quietFinish && !isFinishing()) {
			try {
				Intent it = new Intent(this, ru.playsoftware.j2meloader.MainActivity.class);
				it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
				startActivity(it);
			} catch (RuntimeException ignored) {
			}
		}
		super.finish();
	}

	@Override
	public void onBackPressed() {
		// Intentionally overridden by empty due to support for back-key remapping.
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		MenuInflater inflater = getMenuInflater();
		inflater.inflate(R.menu.midlet_displayable, menu);
		menu.findItem(R.id.action_lock_orientation).setVisible(true);
		if (actionBarEnabled) {
			menu.findItem(R.id.action_ime_keyboard).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
			menu.findItem(R.id.action_take_screenshot).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
		}
		menu.findItem(R.id.action_magic_tool).setVisible(
				PreferenceManager.getDefaultSharedPreferences(this).getBoolean("pref_magic_tool", true));
		if (inputMethodManager == null) {
			menu.findItem(R.id.action_ime_keyboard).setVisible(false);
		}
		if (ContextHolder.getVk() == null) {
			menu.findItem(R.id.action_submenu_vk).setVisible(false);
		}
		return true;
	}

	@Override
	public boolean onPrepareOptionsMenu(Menu menu) {
		if (current instanceof Canvas) {
			menu.setGroupVisible(R.id.action_group_canvas, true);
			VirtualKeyboard vk = ContextHolder.getVk();
			if (vk != null) {
				boolean visible = vk.getLayoutEditMode() != VirtualKeyboard.LAYOUT_EOF;
				menu.findItem(R.id.action_layout_edit_finish).setVisible(visible);
			}
		} else {
			menu.setGroupVisible(R.id.action_group_canvas, false);
		}
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(@NonNull MenuItem item) {
		int id = item.getItemId();
		if (id == R.id.action_exit_midlet) {
			showExitConfirmation();
		} else if (id == R.id.action_save_log) {
			saveLog();
		} else if (id == R.id.action_screen_size) {
			showScreenSizeDialog();
		} else if (id == R.id.action_magic_tool) {
			showMagicTool();
		} else if (id == R.id.action_lock_orientation) {
			if (item.isChecked()) {
				VirtualKeyboard vk = ContextHolder.getVk();
				int orientation = vk != null && vk.isPhone() ? ORIENTATION_PORTRAIT : microLoader.getOrientation();
				setOrientation(orientation);
				item.setChecked(false);
			} else {
				item.setChecked(true);
				setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
			}
		} else if (id == R.id.action_ime_keyboard) {
			inputMethodManager.toggleSoftInputFromWindow(binding.displayableContainer.getWindowToken(),
					InputMethodManager.SHOW_FORCED, 0);
		} else if (id == R.id.action_take_screenshot) {
			takeScreenshot();
		} else if (id == R.id.action_limit_fps) {
			showLimitFpsDialog();
		} else if (ContextHolder.getVk() != null) {
			// Handled only when virtual keyboard is enabled
			handleVkOptions(id);
		}
		return true;
	}

	private void handleVkOptions(int id) {
		VirtualKeyboard vk = ContextHolder.getVk();
		if (id == R.id.action_layout_edit_mode) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_KEYS);
			gameToast(R.string.layout_edit_mode);
		} else if (id == R.id.action_layout_scale_mode) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_SCALES);
			gameToast(R.string.layout_scale_mode);
		} else if (id == R.id.action_layout_edit_finish) {
			vk.setLayoutEditMode(VirtualKeyboard.LAYOUT_EOF);
			gameToast(R.string.layout_edit_finished);
			showSaveVkAlert(false);
		} else if (id == R.id.action_keypad_size) {
			showKeypadSizeDialog();
		} else if (id == R.id.action_layout_switch) {
			showSetLayoutDialog();
		} else if (id == R.id.action_hide_buttons) {
			showHideButtonDialog();
		}
	}

	@SuppressLint("CheckResult")
	void takeScreenshot() {
		microLoader.takeScreenshot((Canvas) current, new SingleObserver<String>() {
			@Override
			public void onSubscribe(@NonNull Disposable d) {
			}

			@Override
			public void onSuccess(@NonNull String s) {
				gameToast("Saved");
				MediaScannerConnection.scanFile(MicroActivity.this, new String[]{s}, null, null);
			}

			@Override
			public void onError(@NonNull Throwable e) {
				e.printStackTrace();
				gameToast(R.string.error);
			}
		});
	}

	private void saveLog() {
		try {
			LogUtils.writeLog();
			gameToast(R.string.log_saved);
		} catch (IOException e) {
			e.printStackTrace();
			gameToast(R.string.error);
		}
	}

	private void showHideButtonDialog() {
		final VirtualKeyboard vk = ContextHolder.getVk();
		boolean[] states = vk.getKeysVisibility();
		boolean[] changed = states.clone();
		new AlertDialog.Builder(this)
				.setTitle(R.string.hide_buttons)
				.setMultiChoiceItems(vk.getKeyNames(), changed, (dialog, which, isChecked) -> {})
				.setPositiveButton(android.R.string.ok, (dialog, which) -> {
					if (!Arrays.equals(states, changed)) {
						vk.setKeysVisibility(changed);
						showSaveVkAlert(true);
					}
				}).show();
	}

	private void showSaveVkAlert(boolean keepScreenPreferred) {
		AlertDialog.Builder builder = new AlertDialog.Builder(this);
		builder.setTitle(R.string.CONFIRMATION_REQUIRED);
		builder.setMessage(R.string.pref_vk_save_alert);
		builder.setNegativeButton(android.R.string.no, null);
		AlertDialog dialog = builder.create();

		final VirtualKeyboard vk = ContextHolder.getVk();
		if (vk.isPhone()) {
			AppCompatCheckBox cb = new AppCompatCheckBox(this);
			cb.setText(R.string.opt_save_screen_params);
			cb.setChecked(keepScreenPreferred);

			TypedValue out = new TypedValue();
			getTheme().resolveAttribute(androidx.appcompat.R.attr.dialogPreferredPadding, out, true);
			int paddingH = getResources().getDimensionPixelOffset(out.resourceId);
			int paddingT = getResources().getDimensionPixelOffset(androidx.appcompat.R.dimen.abc_dialog_padding_top_material);
			dialog.setView(cb, paddingH, paddingT, paddingH, 0);

			dialog.setButton(dialog.BUTTON_POSITIVE, getText(android.R.string.yes), (d, w) -> {
				if (cb.isChecked()) {
					vk.saveScreenParams();
				}
				vk.onLayoutChanged(VirtualKeyboard.TYPE_CUSTOM);
			});
		} else {
			dialog.setButton(dialog.BUTTON_POSITIVE, getText(android.R.string.yes), (d, w) ->
					ContextHolder.getVk().onLayoutChanged(VirtualKeyboard.TYPE_CUSTOM));
		}
		dialog.show();
	}

	PhoneLayout phoneLayout;
	private SkinFrame skinFrame;
	private android.widget.LinearLayout padBody;
	private android.widget.FrameLayout screenFrame;
	ru.playsoftware.j2meloader.home.ScreenMenuView screenMenu;

	private boolean editAside;

	/** The edit bar sits above the screen menu: hide it while a menu is open and bring it back after. */
	private void asideEditBar() {
		if (editBar == null || editBar.getVisibility() != View.VISIBLE) return;
		editAside = true;
		editBar.setVisibility(View.INVISIBLE);
		screenMenu.onHideAside = () -> editBar.post(() -> {
			if (editAside && !screenMenu.isShowing() && editBar.getVisibility() == View.INVISIBLE) {
				editAside = false;
				editBar.setVisibility(View.VISIBLE);
			}
		});
	}

	@Override
	public void screenMenu(String title, String[] items, int selected, java.util.function.IntConsumer onPick) {
		asideEditBar();
		screenMenu.showList(title, items, selected, onPick);
	}

	@Override
	public void screenConfirm(String title, String message, Runnable onYes) {
		asideEditBar();
		screenMenu.showConfirm(title, message, onYes);
	}

	@Override
	public void screenMessage(String title, String message) {
		asideEditBar();
		screenMenu.showMessage(title, message);
	}

	private String phoneName;
	private final android.os.Handler beatHandler = new android.os.Handler(android.os.Looper.getMainLooper());

	/** Tells the other processes (the phone grid) that this phone is playing, with a picture of its screen. */
	private void startPhoneBeat() {
		phoneName = getIntent().getStringExtra("phone_name");
		if (phoneName == null) {
			try {
				phoneName = ru.playsoftware.j2meloader.config.PhoneProfiles.active(this).getName();
			} catch (Throwable t) {
				return;
			}
		}
		final String title = getIntent().getStringExtra(Constants.KEY_MIDLET_NAME);
		MicroLoader.shotTitle = title;
		final Runnable beat = new Runnable() {
			@Override
			public void run() {
				ru.playsoftware.j2meloader.util.PhoneStates.gameRunning(MicroActivity.this, phoneName, title);
				if (visible && android.os.Build.VERSION.SDK_INT >= 26) {
					try {
						final View v = getWindow().getDecorView();
						if (v.getWidth() > 0 && v.getHeight() > 0) {
							final android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(
									Math.max(1, v.getWidth() / 3), Math.max(1, v.getHeight() / 3), android.graphics.Bitmap.Config.ARGB_8888);
							android.view.PixelCopy.request(getWindow(), b, r -> {
								if (r == android.view.PixelCopy.SUCCESS) {
									ru.playsoftware.j2meloader.util.PhoneStates.save(
											ru.playsoftware.j2meloader.util.PhoneStates.gameShot(MicroActivity.this, phoneName), b);
								}
							}, beatHandler);
						}
					} catch (Throwable ignored) {
					}
				}
				beatHandler.postDelayed(this, 4000);
			}
		};
		beatHandler.post(beat);
	}

	private View slideHandle;
	private float slideX0, slideY0;
	private boolean slideCand, sliding, handleDown;

	/** Subtle pill at the bottom edge of the game screen: tap or drag it to hide / show the keypad. */
	private void setupSlideHandle() {
		android.widget.FrameLayout root = findViewById(R.id.midletFrame);
		slideHandle = new View(this);
		android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
		g.setColor(0x66FFFFFF);
		g.setCornerRadius(dp(2));
		slideHandle.setBackground(g);
		android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(dp(48), dp(3),
				android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
		root.addView(slideHandle, lp);
		final android.view.View.OnLayoutChangeListener place = (v, l, t, r, b, ol, ot, or, ob) -> placeSlideHandle();
		root.addOnLayoutChangeListener(place);
		screenFrame.addOnLayoutChangeListener(place);
		padBody.addOnLayoutChangeListener(place);
		root.post(this::placeSlideHandle);
	}

	/** Portrait: on the bottom edge of the game screen. Landscape: bottom centre of the display. */
	private void placeSlideHandle() {
		if (slideHandle == null || screenFrame == null) return;
		android.widget.FrameLayout root = findViewById(R.id.midletFrame);
		int[] a = new int[2], b = new int[2];
		screenFrame.getLocationInWindow(a);
		root.getLocationInWindow(b);
		boolean land = getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		int top = land || screenFrame.getHeight() == 0 ? root.getHeight() - dp(10)
				: a[1] - b[1] + screenFrame.getHeight() - dp(8);
		android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) slideHandle.getLayoutParams();
		if (lp.topMargin != top) {
			lp.topMargin = top;
			slideHandle.setLayoutParams(lp);
		}
	}

	private boolean inHandleZone(android.view.MotionEvent ev) {
		int[] r = new int[2];
		slideHandle.getLocationOnScreen(r);
		float x = ev.getRawX(), y = ev.getRawY();
		return x >= r[0] - dp(40) && x <= r[0] + slideHandle.getWidth() + dp(40)
				&& y >= r[1] - dp(18) && y <= r[1] + slideHandle.getHeight() + dp(18);
	}

	private boolean inSlideZone(android.view.MotionEvent ev) {
		float x = ev.getRawX(), y = ev.getRawY();
		int[] r = new int[2];
		if (phoneLayout.isHidden()) {
			android.widget.FrameLayout root = findViewById(R.id.midletFrame);
			root.getLocationOnScreen(r);
			return y >= r[1] + root.getHeight() - dp(130);
		}
		padBody.getLocationOnScreen(r);
		boolean inPad = x >= r[0] && x <= r[0] + padBody.getWidth() && y >= r[1] && y <= r[1] + padBody.getHeight();
		screenFrame.getLocationOnScreen(r);
		boolean inScreen = x >= r[0] && x <= r[0] + screenFrame.getWidth() && y >= r[1] && y <= r[1] + screenFrame.getHeight();
		return inPad && !inScreen;
	}

	private boolean slideBusy;

	/** The keypad slides down off the screen (then the game grows), or slides back up. */
	private void toggleKeypad() {
		if (slideBusy) return;
		final boolean hide = !phoneLayout.isHidden();
		final View[] pads = phoneLayout.pads();
		if (hide && pads.length > 0) {
			slideBusy = true;
			int h = 0;
			for (View v : pads) h = Math.max(h, v.getHeight());
			final int fh = h;
			for (int i = 0; i < pads.length; i++) {
				final boolean last = i == pads.length - 1;
				pads[i].animate().translationY(fh).setDuration(220)
						.setInterpolator(new android.view.animation.AccelerateInterpolator())
						.withEndAction(() -> {
							if (!last) return;
							for (View v : pads) v.setTranslationY(0);
							fold(true);
							placeSlideHandle();
							slideBusy = false;
						});
			}
			return;
		}
		fold(hide);
		placeSlideHandle();
		if (!hide) {
			padBody.post(() -> {
				for (View v : phoneLayout.pads()) {
					v.setTranslationY(v.getHeight());
					v.animate().translationY(0).setDuration(240)
							.setInterpolator(new android.view.animation.DecelerateInterpolator());
				}
			});
		}
	}

	/** Hide / show the keypad: tap the handle, or swipe down on the keypad / up from the bottom. Always active. */
	private boolean handleSlide(android.view.MotionEvent ev) {
		if (phoneLayout == null || slideHandle == null || (editBar != null && editBar.getVisibility() == View.VISIBLE)
				|| screenMenu.isShowing()) {
			return false;
		}
		int act = ev.getActionMasked();
		if (act == android.view.MotionEvent.ACTION_DOWN) {
			slideX0 = ev.getRawX();
			slideY0 = ev.getRawY();
			sliding = false;
			handleDown = inHandleZone(ev);
			slideCand = !handleDown && inSlideZone(ev);
			if (handleDown) return true;
		} else if (handleDown) {
			if (act == android.view.MotionEvent.ACTION_UP) {
				handleDown = false;
				toggleKeypad();
			} else if (act == android.view.MotionEvent.ACTION_CANCEL) {
				handleDown = false;
			}
			return true;
		}
		switch (act) {
			case android.view.MotionEvent.ACTION_MOVE:
				if (slideCand && !sliding && ev.getPointerCount() == 1) {
					float dy = ev.getRawY() - slideY0, dx = Math.abs(ev.getRawX() - slideX0);
					boolean hidden = phoneLayout.isHidden();
					if ((!hidden && dy > dp(40) && dy > dx * 1.2f) || (hidden && -dy > dp(30) && -dy > dx)) {
						sliding = true;
						slideCand = false;
						android.view.MotionEvent c = android.view.MotionEvent.obtain(ev);
						c.setAction(android.view.MotionEvent.ACTION_CANCEL);
						super.dispatchTouchEvent(c);
						c.recycle();
						toggleKeypad();
					}
				}
				break;
			case android.view.MotionEvent.ACTION_UP:
			case android.view.MotionEvent.ACTION_CANCEL:
				slideCand = false;
				if (sliding) {
					sliding = false;
					return true;
				}
				break;
			default:
				break;
		}
		return sliding;
	}

	private void fold(boolean hide) {
		phoneLayout.setHidden(hide);
		applyPadLayout();
		padBody.requestLayout();
	}
	private ScreenFilterView filterView;
	private final android.util.SparseIntArray padMap = new android.util.SparseIntArray();
	View gameMenuButton;
	View gameBarPanel;
	View editBar;
	String gameKey = "";
	int layoutSlot;
	private long sessionStart, sessionAccum;
	private final android.os.Handler statsHandler = new android.os.Handler(android.os.Looper.getMainLooper());
	/** Saves playtime every minute so charts fill in even if the game process is killed. */
	private final Runnable statsFlush = new Runnable() {
		@Override
		public void run() {
			if (sessionStart > 0) {
				long now = System.currentTimeMillis();
				GameStats.addTime(MicroActivity.this, gameKey, now - sessionStart);
				sessionAccum += now - sessionStart;
				sessionStart = now;
			}
			statsHandler.postDelayed(this, 60000);
		}
	};
	private boolean backgroundPaused;
	private int gpMask;
	private float lastFastSpeed = 1f;

	File dataDir() {
		String d = AppClassLoader.getDataDir();
		if (d != null) return new File(d);
		File app = new File(appPath);
		return new File(app.getParentFile().getParent() + Config.MIDLET_DATA_DIR + gameKey);
	}

	/** Per-game options saved in the game's own prefs: FPS counter, battery saver and screen scale. */
	private void applyGameQuality() {
		android.content.SharedPreferences pp = PadPrefs.get(this);
		if (pp.getBoolean("fps_" + gameKey, false)) Canvas.setShowFps(true);
		if (pp.getBoolean("saver_" + gameKey, false)) Canvas.setLimitFps(20);
		int sc = pp.getInt("scale_" + gameKey, -1);
		if (sc >= 0) Canvas.setScaleType(sc);
	}

	void toggleFps() {
		android.content.SharedPreferences pp = PadPrefs.get(this);
		boolean on = !pp.getBoolean("fps_" + gameKey, false);
		pp.edit().putBoolean("fps_" + gameKey, on).apply();
		Canvas.setShowFps(on);
		screenMessage(getString(R.string.x_show_fps), on ? "On" : "Off");
	}

	void toggleSaver() {
		android.content.SharedPreferences pp = PadPrefs.get(this);
		boolean on = !pp.getBoolean("saver_" + gameKey, false);
		pp.edit().putBoolean("saver_" + gameKey, on).apply();
		Canvas.setLimitFps(on ? 20 : 0);
		screenMessage(getString(R.string.x_battery_saver), on ? "On (20 FPS)" : "Off");
	}

	void showRotationLock() {
		final String[] n = {"Phone default", "Portrait", "Landscape"};
		screenMenu(getString(R.string.x_rotation), n, 0, i -> {
			PadPrefs.get(this).edit().putInt("rot_" + gameKey, i).apply();
			setOrientation(ORIENTATION_DEFAULT);
		});
	}

	void showGameScale() {
		final String[] n = {"Phone default", "Original size", "Fit to window", "Fill window", "Whole-number (sharp pixels)"};
		screenMenu(getString(R.string.x_game_scale), n, 0, i -> {
			PadPrefs.get(this).edit().putInt("scale_" + gameKey, i - 1).apply();
			if (i > 0) Canvas.setScaleType(i - 1);
			screenMessage(getString(R.string.x_game_scale), getString(R.string.x_scale_next));
		});
	}

	private void showExtras() {
		String[] items = {getString(R.string.x_show_fps), getString(R.string.x_battery_saver),
				getString(R.string.x_game_scale), getString(R.string.x_rotation), getString(R.string.x_speed), getString(R.string.x_fast), getString(R.string.x_stick_size),
				getString(R.string.x_button_size), getString(R.string.x_layouts), getString(R.string.x_copy_layout),
				getString(R.string.x_gp_buttons), getString(R.string.x_hd), getString(R.string.x_record)};
		screenMenu.setIcons(new int[]{R.drawable.ic_game_show_fps, R.drawable.ic_game_battery_saver,
				R.drawable.ic_game_screen_scale, R.drawable.ic_game_rotation_lock, R.drawable.ic_game_speed,
				R.drawable.ic_game_fast_forward, R.drawable.ic_game_stick_size, R.drawable.ic_game_button_size,
				R.drawable.ic_game_layouts, R.drawable.ic_game_copy_layout, R.drawable.ic_game_gamepad_buttons,
				R.drawable.ic_game_screen_scale, R.drawable.ic_game_screenshot});
		screenMenu(getString(R.string.x_title), items, 0, which -> {
			switch (which) {
				case 0: toggleFps(); break;
				case 1: toggleSaver(); break;
				case 2: showGameScale(); break;
				case 3: showRotationLock(); break;
				case 4: showSpeed(); break;
				case 5: toggleFast(); break;
				case 6: showScaleMenu("pad_stick_scale"); break;
				case 7: showScaleMenu("pad_face_scale"); break;
				case 8: showLayouts(); break;
				case 9: showCopyLayout(); break;
				case 10: showGamepadMap(); break;
				case 11: showHd(); break;
				default: toggleRecording(); break;
			}
		});
	}

	private final androidx.activity.result.ActivityResultLauncher<Intent> recordLauncher = registerForActivityResult(
			new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), r -> {
				if (r.getResultCode() == RESULT_OK && r.getData() != null) {
					Intent it = new Intent(this, ScreenRecordService.class)
							.putExtra(ScreenRecordService.EXTRA_CODE, r.getResultCode())
							.putExtra(ScreenRecordService.EXTRA_DATA, r.getData());
					androidx.core.content.ContextCompat.startForegroundService(this, it);
					gameToast("Recording");
				}
			});

	// ---- states (a snapshot of the game's saved data) and tilt keys

	private File stateDir(int slot) {
		return new File(Config.getEmulatorDir() + "/states/" + gameKey + "/" + slot);
	}

	private static void copyTree(File src, File dst) throws java.io.IOException {
		if (src.isDirectory()) {
			//noinspection ResultOfMethodCallIgnored
			dst.mkdirs();
			File[] l = src.listFiles();
			if (l != null) for (File f : l) copyTree(f, new File(dst, f.getName()));
		} else {
			ru.playsoftware.j2meloader.util.FileUtils.copyFileUsingChannel(src, dst);
		}
	}

	private File slotShot(int slot) {
		return new File(stateDir(slot).getParentFile(), slot + ".png");
	}

	/** Three slots with a picture and the time they were saved; tap one to save or load. */
	void pickStateSlot(final boolean save) {
		android.widget.LinearLayout row = new android.widget.LinearLayout(this);
		row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
		row.setGravity(android.view.Gravity.CENTER);
		row.setPadding(dp(8), dp(8), dp(8), dp(8));
		final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
		for (int i = 1; i <= 3; i++) {
			final int slot = i;
			File d = stateDir(slot);
			android.widget.LinearLayout cell = new android.widget.LinearLayout(this);
			cell.setOrientation(android.widget.LinearLayout.VERTICAL);
			cell.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
			cell.setPadding(dp(4), dp(4), dp(4), dp(4));
			android.widget.ImageView th = new android.widget.ImageView(this);
			th.setBackgroundColor(0x33808080);
			th.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
			if (slotShot(slot).isFile()) {
				android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeFile(slotShot(slot).getAbsolutePath());
				if (bm != null) th.setImageBitmap(bm);
			}
			cell.addView(th, new android.widget.LinearLayout.LayoutParams(dp(84), dp(112)));
			android.widget.TextView lb = new android.widget.TextView(this);
			lb.setGravity(android.view.Gravity.CENTER);
			lb.setTextSize(11);
			lb.setText("Slot " + slot + "\n" + (d.exists() ? java.text.DateFormat.getDateTimeInstance(
					java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new java.util.Date(d.lastModified())) : "empty"));
			cell.addView(lb);
			cell.setOnClickListener(v -> {
				dlg[0].dismiss();
				doState(save, slot);
			});
			row.addView(cell, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
		}
		dlg[0] = new android.app.AlertDialog.Builder(this).setTitle(save ? "Save state" : "Load state")
				.setView(row).setNegativeButton(android.R.string.cancel, null).create();
		dlg[0].show();
	}

	private void doState(boolean save, int slot) {
		if (save) {
			try {
				File d = stateDir(slot);
				ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(d);
				copyTree(dataDir(), d);
				//noinspection ResultOfMethodCallIgnored
				d.setLastModified(System.currentTimeMillis());
				try {
					File shot = ru.playsoftware.j2meloader.util.PhoneStates.gameShot(this, phoneName);
					if (shot != null && shot.isFile()) copyTree(shot, slotShot(slot));
				} catch (Throwable ignored) {
				}
				gameToast(R.string.x_state_saved);
			} catch (Exception e) {
				gameToast(R.string.error);
			}
			return;
		}
		if (!stateDir(slot).exists()) {
			screenMessage("Load state", "Slot " + slot + " is empty.");
			return;
		}
		// restore now: the game is restarted with the saved data straight away
		PadPrefs.get(this).edit().putInt("pending_state_" + gameKey, slot).apply();
		gameToast("Loading state\u2026");
		final android.content.Context app = getApplicationContext();
		final String p = appPath, n = gameKey;
		new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
				() -> ru.playsoftware.j2meloader.config.Config.startApp(app, n, p, false), 500);
		MidletThread.destroyApp();
	}

	/** Restores a pending state before the game reads its saved data. */
	private void applyPendingState() {
		android.content.SharedPreferences pp = PadPrefs.get(this);
		int slot = pp.getInt("pending_state_" + gameKey, 0);
		if (slot <= 0) return;
		pp.edit().remove("pending_state_" + gameKey).apply();
		try {
			File src = stateDir(slot);
			if (!src.exists()) return;
			File dst = dataDir();
			ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(dst);
			copyTree(src, dst);
		} catch (Exception e) {
			android.util.Log.w("MicroActivity", "state restore failed", e);
		}
	}

	boolean tiltOn;
	private int tiltKey = 0;
	private android.hardware.SensorEventListener tiltListener;

	void toggleTilt() {
		android.hardware.SensorManager sm = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
		android.hardware.Sensor acc = sm == null ? null : sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
		if (acc == null) {
			gameToast(R.string.error);
			return;
		}
		if (tiltOn) {
			sm.unregisterListener(tiltListener);
			tiltOn = false;
			if (tiltKey != 0) onPadKey(tiltKey, PhoneKeypadView.ACTION_UP);
			tiltKey = 0;
			return;
		}
		tiltListener = new android.hardware.SensorEventListener() {
			@Override
			public void onSensorChanged(android.hardware.SensorEvent e) {
				float x = e.values[0], y = e.values[1];
				boolean land = getResources().getConfiguration().orientation
						== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
				float h = land ? y : -x, v = land ? x : y; // tilt right/left, tilt toward/away
				int key = 0;
				if (Math.abs(h) > Math.abs(v - 4.5f) && Math.abs(h) > 2.5f) key = h > 0 ? PhoneKeypadView.RIGHT : PhoneKeypadView.LEFT;
				else if (Math.abs(v - 4.5f) > 2.5f) key = v - 4.5f > 0 ? PhoneKeypadView.UP : PhoneKeypadView.DOWN;
				if (key != tiltKey) {
					if (tiltKey != 0) onPadKey(tiltKey, PhoneKeypadView.ACTION_UP);
					if (key != 0) onPadKey(key, PhoneKeypadView.ACTION_DOWN);
					tiltKey = key;
				}
			}

			@Override
			public void onAccuracyChanged(android.hardware.Sensor sensor, int accuracy) {
			}
		};
		sm.registerListener(tiltListener, acc, android.hardware.SensorManager.SENSOR_DELAY_GAME);
		tiltOn = true;
	}

	void toggleRecording() {
		if (ScreenRecordService.isRunning()) {
			startService(new Intent(this, ScreenRecordService.class).putExtra("stop", true));
			gameToast("Saved");
			return;
		}
		android.media.projection.MediaProjectionManager pm = (android.media.projection.MediaProjectionManager)
				getSystemService(MEDIA_PROJECTION_SERVICE);
		recordLauncher.launch(pm.createScreenCaptureIntent());
	}

	void showHd() {
		final String[] items = {"This game: Default", "This game: Off", "This game: 2x", "This game: 3x",
				"All games: Off", "All games: 2x", "All games: 3x"};
		android.content.SharedPreferences pp = PadPrefs.get(this);
		int own = pp.getInt("hd_" + gameKey, 0);
		screenMenu(getString(R.string.x_hd), items, own == 0 ? 0 : own, i -> {
			android.content.SharedPreferences.Editor ed = PadPrefs.get(this).edit();
			if (i == 0) ed.remove("hd_" + gameKey);
			else if (i <= 3) ed.putInt("hd_" + gameKey, i);
			else ed.putInt("hd_default", i - 3);
			ed.apply();
			screenMessage(getString(R.string.x_hd), getString(R.string.x_hd_next));
		});
	}

	void showSpeed() {
		final float[] v = {0.5f, 0.75f, 1f, 1.5f, 2f, 3f};
		String[] n = {"0.5x", "0.75x", "1x", "1.5x", "2x", "3x"};
		int cur = 2;
		for (int i = 0; i < v.length; i++) if (v[i] == MidletSystem.getSpeed()) cur = i;
		screenMenu(getString(R.string.x_speed), n, cur, i -> setSpeed(v[i]));
	}

	private void setSpeed(float s) {
		MidletSystem.setSpeed(s);
		PadPrefs.get(this).edit().putFloat("speed_" + gameKey, s).apply();
		gameToast(getString(R.string.x_speed) + " " + s + "x");
	}

	/** Fast-forward button of the game bar. */
	void toggleFast() {
		if (MidletSystem.getSpeed() > 1f) {
			setSpeed(1f);
		} else {
			setSpeed(3f);
		}
	}

	private void showScaleMenu(String key) {
		final int[] v = {70, 85, 100, 115, 130};
		String[] n = {"70%", "85%", "100%", "115%", "130%"};
		int now = PadPrefs.get(this).getInt(key, 100), cur = 2;
		for (int i = 0; i < v.length; i++) if (v[i] == now) cur = i;
		screenMenu(getString(R.string.x_stick_size), n, cur, i -> {
			PadPrefs.get(this).edit().putInt(key, v[i]).apply();
			phoneLayout.refresh();
		});
	}

	void showLayouts() {
		final java.util.List<String> styles = ru.playsoftware.j2meloader.home.PadStyles.all(this);
		final String cur = PadPrefs.get(this).getString("style_" + gameKey, "");
		final String[] base = {getString(R.string.x_layout_default), "Layout A", "Layout B", "Layout C", "Layout D"};
		final String[] n = new String[base.length + styles.size() + 1];
		int sel = 0;
		for (int i = 0; i < base.length; i++) {
			n[i] = (layoutSlot == i ? "\u2713 " : "") + base[i];
			if (layoutSlot == i) sel = i;
		}
		for (int j = 0; j < styles.size(); j++) {
			boolean on = layoutSlot >= 1000 && styles.get(j).equals(cur);
			n[base.length + j] = (on ? "\u2713 " : "\u2605 ") + styles.get(j);
			if (on) sel = base.length + j;
		}
		n[n.length - 1] = "Manage styles\u2026";
		screenMenu(getString(R.string.x_layouts), n, sel, i -> {
			if (i < base.length) {
				PadPrefs.get(this).edit().remove("style_" + gameKey).apply();
				setLayoutSlot(i);
			} else if (i < base.length + styles.size()) {
				applyStyle(styles.get(i - base.length));
			} else {
				showStyles();
			}
		});
	}

	private void setLayoutSlot(int i) {
		layoutSlot = i;
		PadPrefs.get(this).edit().putInt("layout_" + gameKey, i).apply();
		PhoneKeypadView.setLayouts(true, i);
		phoneLayout.refresh();
	}

	/** Copies another game's control layout into this game. */
	private void showCopyLayout() {
		final java.util.List<String> games = new java.util.ArrayList<>();
		final java.util.List<Integer> slots = new java.util.ArrayList<>();
		for (java.util.Map.Entry<String, ?> en : PadPrefs.get(this).getAll().entrySet()) {
			String k = en.getKey();
			if (k.startsWith("layout_") && en.getValue() instanceof Integer && (Integer) en.getValue() != 0
					&& !k.equals("layout_" + gameKey)) {
				games.add(k.substring(7));
				slots.add((Integer) en.getValue());
			}
		}
		if (games.isEmpty()) {
			screenMessage(getString(R.string.x_copy_layout), getString(R.string.x_no_layouts));
			return;
		}
		screenMenu(getString(R.string.x_copy_layout), games.toArray(new String[0]), 0, i -> {
			int src = slots.get(i);
			int dest = layoutSlot != 0 ? layoutSlot : 1;
			SharedPreferences.Editor ed = PadPrefs.get(this).edit();
			SharedPreferences pp = PadPrefs.get(this);
			for (int m = 0; m <= PhoneKeypadView.MODE_FACE; m++) {
				String v = pp.getString(PhoneKeypadView.slotKey(src, m), null);
				if (v == null) ed.remove(PhoneKeypadView.slotKey(dest, m));
				else ed.putString(PhoneKeypadView.slotKey(dest, m), v);
			}
			ed.apply();
			setLayoutSlot(dest);
			toast(R.string.x_layout_copied);
		});
	}

	private void showGamepadMap() {
		final int[] codes = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
				KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
				KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_START,
				KeyEvent.KEYCODE_BUTTON_SELECT};
		final String[] names = {"A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Start", "Select"};
		final String[] actions = getResources().getStringArray(R.array.phone_keys_entries);
		final String[] ids = getResources().getStringArray(R.array.phone_keys_values);
		final boolean all = PadPrefs.get(this).getBoolean("gp_all", true);
		String[] labels = new String[codes.length + 1];
		for (int i = 0; i < codes.length; i++) {
			int k = gamepadKey(codes[i]);
			String target = "-";
			for (int j = 0; j < ids.length; j++) if (Integer.parseInt(ids[j]) == k) target = actions[j];
			labels[i] = names[i] + " \u2192 " + target;
		}
		labels[codes.length] = "Use for all games: " + (all ? "On" : "Off");
		screenMenu(getString(R.string.x_gp_buttons), labels, 0, i -> {
			if (i == codes.length) {
				PadPrefs.get(this).edit().putBoolean("gp_all", !all).apply();
				showGamepadMap();
				return;
			}
			screenMenu(names[i], actions, 0, j -> {
				SharedPreferences.Editor ed = PadPrefs.get(this).edit();
				ed.putInt("gp_" + gameKey + "_" + codes[i], Integer.parseInt(ids[j]));
				if (all) ed.putInt("gp_" + codes[i], Integer.parseInt(ids[j]));
				ed.apply();
				showGamepadMap();
			});
		});
	}

	/** Per-game screen layout: everything here is saved for this game only. */
	void showScreenLayout() {
		final String[] items = {getString(R.string.x_layouts), getString(R.string.x_game_scale),
				getString(R.string.x_rotation), getString(R.string.bar_resolution)};
		screenMenu.setIcons(new int[]{R.drawable.ic_game_layouts, R.drawable.ic_game_screen_scale,
				R.drawable.ic_game_rotation_lock, R.drawable.ic_set_screen});
		screenMenu(getString(R.string.bar_screen_layout), items, 0, which -> {
			switch (which) {
				case 0: showLayouts(); break;
				case 1: showGameScale(); break;
				case 2: showRotationLock(); break;
				default: showScreenSizeDialog(); break;
			}
		});
	}

	/** Switch between the T9 keypad and the gamepad (stick + A/B/X/Y). */
	
	/** Drag every key to a new place; Done keeps the layout, Reset restores the default. */
	void startEditControls() {
		if (PadPrefs.get(this).getInt("pad_locked", 0) == 1) {
			toast("Layout is locked (Phone settings > Control feel)");
			return;
		}
		if (phoneLayout.isHidden()) fold(false);
		phoneLayout.setEditing(true);
		phoneLayout.setSelectionListener(() -> {
			String n = phoneLayout.selectedKeyName();
			editName.setText(n == null ? "Tap a button, then drag it" : n);
		});
		editName.setText("Tap a button, then drag it");
		editBar.setVisibility(View.VISIBLE);
	}

	private android.widget.TextView editName;

	/** Like editBtn, but keeps repeating while held, so the key changes live under the finger. */
	@android.annotation.SuppressLint("ClickableViewAccessibility")
	private android.widget.TextView holdBtn(String t, Runnable r) {
		android.widget.TextView b = editBtn(t, 0xFFFFFFFF, null);
		final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
		final Runnable rep = new Runnable() {
			@Override
			public void run() {
				r.run();
				h.postDelayed(this, 70);
			}
		};
		b.setOnTouchListener((v, e) -> {
			int a = e.getActionMasked();
			if (a == android.view.MotionEvent.ACTION_DOWN) {
				v.setPressed(true);
				h.postDelayed(rep, 0);
			} else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
				v.setPressed(false);
				h.removeCallbacks(rep);
			}
			return true;
		});
		return b;
	}

	/** Save, rename and delete keypad styles. */
	private void showStyles() {
		final String[] items = {"Save this layout as a style\u2026", "Rename a style\u2026", "Delete a style\u2026"};
		screenMenu("Keypad styles", items, 0, w -> {
			final java.util.List<String> saved = ru.playsoftware.j2meloader.home.PadStyles.saved(this);
			if (w == 0) {
				askName("Name this style", "", n -> {
					boolean ok = ru.playsoftware.j2meloader.home.PadStyles.saveFromSlot(this, n, layoutSlot);
					gameToast(ok ? R.string.pad_style_saved : R.string.pad_style_bad);
				});
				return;
			}
			if (saved.isEmpty()) {
				gameToast(R.string.pad_style_none);
				return;
			}
			screenMenu(w == 1 ? "Rename which style?" : "Delete which style?", saved.toArray(new String[0]), 0, i -> {
				final String old = saved.get(i);
				if (w == 1) {
					askName("New name", old, n -> gameToast(ru.playsoftware.j2meloader.home.PadStyles.rename(this, old, n)
							? R.string.pad_style_saved : R.string.pad_style_bad));
				} else {
					ru.playsoftware.j2meloader.home.PadStyles.delete(this, old);
					gameToast(R.string.pad_style_deleted);
				}
			});
		});
	}

	void askName(String title, String init, java.util.function.Consumer<String> ok) {
		final android.widget.EditText in = new android.widget.EditText(this);
		in.setText(init);
		in.setHint("Style name");
		new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title).setView(in)
				.setPositiveButton(android.R.string.ok, (d, w) -> ok.accept(in.getText().toString()))
				.setNegativeButton(android.R.string.cancel, null).show();
	}

	/** A style is copied into this game's own layout slot: later edits change only this game. */
	private void applyStyle(String name) {
		int slot = ru.playsoftware.j2meloader.home.PadStyles.slotFor(gameKey);
		if (ru.playsoftware.j2meloader.home.PadStyles.applyToSlot(this, name, slot)) {
			PadPrefs.get(this).edit().putString("style_" + gameKey, name).apply();
			setLayoutSlot(slot);
			phoneLayout.editReloadStyles();
		}
	}

	// ---------------------------------------------------------------- key settings
	private static final String[] COLOR_NAMES = {"Default", "White", "Black", "Red", "Orange", "Yellow", "Green", "Cyan",
			"Blue", "Purple", "Pink", "Grey"};
	private static final int[] COLOR_VALS = {0, 0xFFFFFFFF, 0xFF000000, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047,
			0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF757575};

	private final androidx.activity.result.ActivityResultLauncher<String> skinPicker = registerForActivityResult(
			new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
				if (uri == null) return;
				String name = ru.playsoftware.j2meloader.home.ImageKeypadView.saveSkin(this, uri);
				ru.playsoftware.j2meloader.home.ImageKeypadView v = phoneLayout.selectedPad();
				if (name != null && v != null) v.setSkin(name);
			});

	private String colorName(int c) {
		for (int i = 0; i < COLOR_VALS.length; i++) if (COLOR_VALS[i] == c) return COLOR_NAMES[i];
		return COLOR_NAMES[0];
	}

	private String codeLabel(int c, String none) {
		return c == 0 ? none : ru.playsoftware.j2meloader.home.PadCodes.name(c);
	}

	/** Lets the player choose one key code; 0 = the "none" entry, -1 = toggle auto-fire. */
	private void pickCode(String title, String none, boolean toggle, java.util.function.IntConsumer cb) {
		final String[] names = ru.playsoftware.j2meloader.home.PadCodes.NAMES;
		final int off = toggle ? 2 : 1;
		String[] items = new String[names.length + off];
		items[0] = none;
		if (toggle) items[1] = "Toggle auto-fire";
		System.arraycopy(names, 0, items, off, names.length);
		screenMenu(title, items, 0, i -> {
			if (i == 0) cb.accept(0);
			else if (toggle && i == 1) cb.accept(-1);
			else cb.accept(ru.playsoftware.j2meloader.home.PadCodes.CODES[i - off]);
		});
	}

	private void showKeySettings() {
		final ru.playsoftware.j2meloader.home.ImageKeypadView v = phoneLayout.selectedPad();
		if (v == null) {
			gameToast(R.string.pad_pick_key);
			return;
		}
		final String[] shapes = {"Picture", "Round", "Square", "Rounded"};
		final String[] hapN = {"Default", "Off", "Light", "Strong"};
		int turbo = v.getProp("turbo"), dbl = v.getProp("dbl");
		final String[] it = {
				"Press: " + ru.playsoftware.j2meloader.home.PadCodes.name(v.codeOfSelected()),
				"Hold: " + codeLabel(v.getProp("hold"), "Off"),
				"Double tap: " + (dbl == -1 ? "Toggle auto-fire" : codeLabel(dbl, "Off")),
				"Auto-fire: " + (turbo == 0 ? "Off" : turbo + " per second"),
				"Combo: " + ru.playsoftware.j2meloader.home.PadCodes.comboName(v.getCombo()),
				"Shape: " + shapes[Math.max(0, Math.min(3, v.getProp("shape")))],
				"Button colour: " + colorName(v.getProp("bg")),
				"Label colour: " + colorName(v.getProp("fg")),
				"Feedback: " + hapN[Math.max(0, Math.min(3, v.getProp("hap")))],
				v.hasSkin() ? "Remove picture skin" : "Picture skin…",
				v.isExtra() ? "Delete this button" : v.isHiddenKey() ? "Show this key" : "Hide this key"};
		final String[] colorNames = COLOR_NAMES;
		screenMenu("Key settings", it, 0, w -> {
			switch (w) {
				case 0:
					pickCode("Press sends", "Default", false, c -> {
						v.setProp("code", c);
						showKeySettings();
					});
					break;
				case 1:
					pickCode("Hold sends", "Off", false, c -> {
						v.setProp("hold", c);
						showKeySettings();
					});
					break;
				case 2:
					pickCode("Double tap sends", "Off", true, c -> {
						v.setProp("dbl", c);
						showKeySettings();
					});
					break;
				case 3:
					screenMenu("Auto-fire", new String[]{"Off", "3 per second", "6 per second", "10 per second", "15 per second"},
							0, i -> {
								v.setProp("turbo", new int[]{0, 3, 6, 10, 15}[i]);
								showKeySettings();
							});
					break;
				case 4:
					showComboDialog(v);
					break;
				case 5:
					screenMenu("Shape", shapes, 0, i -> {
						v.setProp("shape", i);
						showKeySettings();
					});
					break;
				case 6:
					screenMenu("Button colour", colorNames, 0, i -> {
						v.setProp("bg", COLOR_VALS[i]);
						showKeySettings();
					});
					break;
				case 7:
					screenMenu("Label colour", colorNames, 0, i -> {
						v.setProp("fg", COLOR_VALS[i]);
						showKeySettings();
					});
					break;
				case 8:
					screenMenu("Feedback", hapN, 0, i -> {
						v.setProp("hap", i);
						showKeySettings();
					});
					break;
				case 9:
					if (v.hasSkin()) {
						v.setSkin(null);
						showKeySettings();
					} else skinPicker.launch("image/*");
					break;
				default:
					if (v.isExtra()) v.deleteSelected();
					else {
						v.setProp("hidden", v.isHiddenKey() ? 0 : 1);
						showKeySettings();
					}
					break;
			}
		});
	}

	/** A combo: one tap sends several keys together, or one after another. */
	private void showComboDialog(final ru.playsoftware.j2meloader.home.ImageKeypadView v) {
		screenMenu("Combo", new String[]{"Off", "Keys together", "Keys one after another"}, 0, mode -> {
			if (mode == 0) {
				v.setCombo("");
				showKeySettings();
				return;
			}
			final int[] codes = ru.playsoftware.j2meloader.home.PadCodes.CODES;
			final boolean[] on = new boolean[codes.length];
			new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Keys in the combo")
					.setMultiChoiceItems(ru.playsoftware.j2meloader.home.PadCodes.NAMES, on, (d, i, c) -> on[i] = c)
					.setPositiveButton(android.R.string.ok, (d, w) -> {
						StringBuilder sb = new StringBuilder(mode == 2 ? "s:" : "");
						boolean any = false;
						for (int i = 0; i < codes.length; i++) {
							if (!on[i]) continue;
							if (any) sb.append('+');
							sb.append(codes[i]);
							any = true;
						}
						v.setCombo(any ? sb.toString() : "");
						showKeySettings();
					}).setNegativeButton(android.R.string.cancel, null).show();
		});
	}

	private void showAddKey() {
		screenMenu("Add to the keypad", new String[]{"Button", "Analog stick (8 directions)", "Swipe zone (4 directions)"}, 0, i -> {
			if (!phoneLayout.padForAdd().addExtra(i)) toast("Cannot add more here");
		});
	}

	private void showMorePad() {
		final boolean land = getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		final int fade = PadPrefs.get(this).getInt("pad_fade", 0);
		final String[] it = {
				"Copy this layout to " + (land ? "portrait" : "landscape"),
				"Resize a group…",
				"Idle fade: " + (fade == 0 ? "Off" : fade + " seconds"),
				"Key tester: " + (ru.playsoftware.j2meloader.home.ImageKeypadView.tester ? "On" : "Off"),
				"Save layout as a file…",
				"Load layout file…",
				"Gamepad buttons…",
				"Landscape controls: " + (PadPrefs.get(this).getBoolean("land_classic", true) ? "Classic" : "Skin"),
				"Control notes for this game…",
				"Layout lock: " + (PadPrefs.get(this).getInt("pad_locked", 0) == 1 ? "Locked" : "Unlocked"),
				"Show key labels (6 s)",
				"Game profile…"};
		screenMenu("More keypad tools", it, 0, w -> {
			switch (w) {
				case 0:
					toast(phoneLayout.editCopyOrientation() ? "Copied" : "Nothing to copy");
					break;
				case 1:
					screenMenu("Resize which?", new String[]{"D-pad", "Number keys", "Soft and call keys", "Everything"}, 0, g -> {
						final String grp = new String[]{"dpad", "nums", "soft", "all"}[g];
						screenMenu("Resize", new String[]{"Bigger", "Smaller"}, 0, d ->
								phoneLayout.editScaleGroup(grp, d == 0 ? 1.1f : 0.9f));
					});
					break;
				case 2:
					screenMenu("Idle fade", new String[]{"Off", "After 3 seconds", "After 6 seconds", "After 10 seconds"}, 0, i ->
							PadPrefs.get(this).edit().putInt("pad_fade", new int[]{0, 3, 6, 10}[i]).apply());
					break;
				case 3:
					ru.playsoftware.j2meloader.home.ImageKeypadView.tester = !ru.playsoftware.j2meloader.home.ImageKeypadView.tester;
					toast(ru.playsoftware.j2meloader.home.ImageKeypadView.tester ? "Key tester on: pressed codes show on the keypad"
							: "Key tester off");
					break;
				case 4:
					askName("File name", "", n -> {
						java.io.File f = null;
						if (ru.playsoftware.j2meloader.home.PadStyles.saveFromSlot(this, n, layoutSlot)) {
							f = ru.playsoftware.j2meloader.home.PadStyles.exportFile(this, n);
						}
						toast(f != null ? "Saved " + f.getName() + " in Received files" : "Could not save");
					});
					break;
				case 5: {
					final java.util.List<java.io.File> fs = ru.playsoftware.j2meloader.home.PadStyles.importable();
					if (fs.isEmpty()) {
						toast("No .style files in Received files");
						break;
					}
					String[] names = new String[fs.size()];
					for (int i = 0; i < names.length; i++) names[i] = fs.get(i).getName();
					screenMenu("Load layout file", names, 0, i -> {
						String n = ru.playsoftware.j2meloader.home.PadStyles.importFile(this, fs.get(i));
						toast(n != null ? "Added style " + n + ": choose it in Layouts" : "Could not load");
					});
					break;
				}
				case 6:
					showGamepadMap();
					break;
				case 8:
					askName("Control notes (shown when the game starts)", PadPrefs.get(this).getString("note_" + gameKey, ""), n -> {
						PadPrefs.get(this).edit().putString("note_" + gameKey, n).apply();
						toast(n.isEmpty() ? "Notes removed" : "Notes saved");
					});
					break;
				case 9: {
					android.content.SharedPreferences lk = PadPrefs.get(this);
					boolean on = lk.getInt("pad_locked", 0) != 1;
					lk.edit().putInt("pad_locked", on ? 1 : 0).apply();
					toast(on ? "Layout locked" : "Layout unlocked");
					break;
				}
				case 10:
					phoneLayout.editTutorial();
					break;
				case 11:
					showGameProfile();
					break;
				default: {
					android.content.SharedPreferences lp = PadPrefs.get(this);
					boolean now = !lp.getBoolean("land_classic", true);
					lp.edit().putBoolean("land_classic", now).apply();
					phoneLayout.refresh();
					toast("Landscape controls: " + (now ? "Classic" : "Skin"));
					break;
				}
			}
		});
	}

	private GameProfile profile;

	private void showGameProfile() {
		if (profile == null) profile = new GameProfile(this);
		profile.show();
	}

	private void edgeSwipe(android.view.MotionEvent ev) {
		if (profile == null) profile = new GameProfile(this);
		profile.edge(ev);
	}

	/** Quick switch between this game's control layouts (also on the game bar). */
	void cycleLayout() {
		java.util.List<Integer> slots = new java.util.ArrayList<>();
		for (int i = 0; i < 5; i++) {
			if (i == 0 || slotHasData(i)) slots.add(i);
		}
		int styleSlot = ru.playsoftware.j2meloader.home.PadStyles.slotFor(gameKey);
		if (slotHasData(styleSlot) || layoutSlot == styleSlot) slots.add(styleSlot);
		int at = slots.indexOf(layoutSlot);
		int next = slots.get((at + 1) % slots.size());
		setLayoutSlot(next);
		phoneLayout.editReloadStyles();
		String nm = next == styleSlot ? PadPrefs.get(this).getString("style_" + gameKey, "Style")
				: next == 0 ? getString(R.string.x_layout_default) : "Layout " + (char) ('A' + next - 1);
		toast(nm);
	}

	private boolean slotHasData(int slot) {
		String tail = "_" + slot;
		for (String k : PadPrefs.get(this).getAll().keySet()) {
			if (k.startsWith("kc_") && k.endsWith(tail)) return true;
		}
		return false;
	}

	private void showLabelDialog() {
		if (!phoneLayout.editHasSelection()) {
			gameToast(R.string.pad_pick_key);
			return;
		}
		final android.widget.EditText in = new android.widget.EditText(this);
		in.setText(phoneLayout.editLabelText());
		in.setHint("Up to 6 letters");
		new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Key label").setView(in)
				.setPositiveButton(android.R.string.ok, (d, w) -> phoneLayout.editLabel(in.getText().toString()))
				.setNegativeButton(android.R.string.cancel, null).show();
	}

	private android.widget.TextView editBtn(String t, int color, Runnable r) {
		android.widget.TextView b = new android.widget.TextView(this);
		b.setText(t);
		b.setTextColor(color);
		b.setTextSize(13);
		b.setTypeface(null, android.graphics.Typeface.BOLD);
		b.setPadding(dp(9), dp(8), dp(9), dp(8));
		if (r != null) b.setOnClickListener(v -> r.run());
		return b;
	}

	private void parseKeyMap(String map) {
		padMap.clear();
		if (map == null || map.isEmpty()) {
			return;
		}
		for (String pair : map.split(";")) {
			String[] kv = pair.split("=");
			if (kv.length == 2) {
				try {
					padMap.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1]));
				} catch (NumberFormatException ignored) {
				}
			}
		}
	}

	/** Portrait: screen above keypad. Landscape: screen on the left, keypad on the right. */
	private void applyPadLayout() {
		if (phoneLayout == null || skinFrame == null) {
			return;
		}
		boolean land = getResources().getConfiguration().orientation
				== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		ru.playsoftware.j2meloader.home.Brand.setCurrent(microLoader.getBrand(), microLoader.isLightUi());
		PhoneKeypadView.setSoundPack(microLoader.getKeySound());
		skinFrame.setSkin(!"none".equals(microLoader.getSkin()), land);
		skinFrame.setBrand("ArigatoMe", phoneLayout.panelColor());
		phoneLayout.setChassisId(microLoader.getChassis());
		phoneLayout.apply(land);
	}

	@Override
	public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
		try {
			applyPadLayout();
		} catch (Throwable t) {
			android.util.Log.e("MicroActivity", "rotate", t);
		}
	}

	int dp(int v) {
		return Math.round(v * getResources().getDisplayMetrics().density);
	}

	private android.widget.ImageButton barButton(int icon, View.OnClickListener click) {
		android.widget.ImageButton b = new android.widget.ImageButton(this);
		b.setImageResource(icon);
		b.setColorFilter(0xFFFFFFFF);
		b.setBackgroundColor(0);
		b.setPadding(dp(14), dp(10), dp(14), dp(10));
		b.setOnClickListener(click);
		return b;
	}

	private android.graphics.drawable.GradientDrawable pillBg(int radiusDp) {
		android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
		ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		g.setColor(th != null ? (0xE6000000 | (th.accentDark() & 0xFFFFFF)) : 0xE62C2C2E);
		g.setCornerRadius(dp(radiusDp));
		return g;
	}

	private android.widget.TextView gameToastView;
	private final Runnable hideGameToast = () -> {
		if (gameToastView != null) {
			gameToastView.animate().alpha(0f).setDuration(300)
					.withEndAction(() -> gameToastView.setVisibility(View.GONE)).start();
		}
	};

	/** Notice drawn inside the virtual screen; fades out after one second. */
	private void gameToast(CharSequence text) {
		if (screenFrame == null) return;
		runOnUiThread(() -> {
			if (gameToastView == null) {
				gameToastView = new android.widget.TextView(this);
				gameToastView.setTextColor(0xFFFFFFFF);
				gameToastView.setBackgroundColor(0xCC000000);
				gameToastView.setPadding(dp(14), dp(6), dp(14), dp(6));
				screenFrame.addView(gameToastView, new android.widget.FrameLayout.LayoutParams(
						-2, -2, android.view.Gravity.CENTER));
			}
			gameToastView.animate().cancel();
			gameToastView.setText(text);
			gameToastView.setAlpha(1f);
			gameToastView.setVisibility(View.VISIBLE);
			gameToastView.removeCallbacks(hideGameToast);
			gameToastView.postDelayed(hideGameToast, 1000);
		});
	}

	private void gameToast(int res) {
		gameToast(getString(res));
	}

	private final Runnable hideMenuButton = () -> {
		if (gameMenuButton != null) gameMenuButton.animate().alpha(0f).setDuration(300).start();
	};

	/** Shows the 3-bar button and hides it again after 5 s without touches. */
	private void wakeMenuButton() {
		if (gameMenuButton == null) return;
		gameMenuButton.removeCallbacks(hideMenuButton);
		gameMenuButton.animate().cancel();
		gameMenuButton.setAlpha(0.7f);
		gameMenuButton.postDelayed(hideMenuButton, 3000);
	}

	// ------------------------------------------------ pull-down shade (status, weather, now playing)
	private android.widget.LinearLayout shade;
	private android.widget.TextView shadeTrack;
	private android.widget.LinearLayout shadeControls;
	private final Runnable shadeHide = this::hideShade;
	private float shadeDownX, shadeDownY;
	private boolean shadeTracking, shadeDragging;

	private android.widget.TextView shadeBtn(String t, Runnable r) {
		android.widget.TextView b = new android.widget.TextView(this);
		b.setText(t);
		b.setTextColor(0xFFFFFFFF);
		b.setTextSize(22);
		b.setGravity(android.view.Gravity.CENTER);
		b.setPadding(dp(14), dp(6), dp(14), dp(6));
		b.setOnClickListener(v -> {
			r.run();
			updateShade();
			shade.removeCallbacks(shadeHide);
			shade.postDelayed(shadeHide, 3000);
		});
		return b;
	}

	private void buildShade() {
		shade = new android.widget.LinearLayout(this);
		shade.setOrientation(android.widget.LinearLayout.VERTICAL);
		shade.setBackgroundColor(0xF0101820);
		shade.setVisibility(View.GONE);
		shade.addView(new ru.playsoftware.j2meloader.home.StatusBarView(this),
				new android.widget.LinearLayout.LayoutParams(-1, -2));
		shadeTrack = new android.widget.TextView(this);
		shadeTrack.setTextColor(0xFFFFFFFF);
		shadeTrack.setSingleLine(true);
		shadeTrack.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
		shadeTrack.setGravity(android.view.Gravity.CENTER);
		shadeTrack.setPadding(dp(12), dp(4), dp(12), 0);
		shade.addView(shadeTrack, new android.widget.LinearLayout.LayoutParams(-1, -2));
		shadeControls = new android.widget.LinearLayout(this);
		shadeControls.setGravity(android.view.Gravity.CENTER);
		shade.addView(shadeControls, new android.widget.LinearLayout.LayoutParams(-1, -2));
		android.widget.TextView grip = new android.widget.TextView(this);
		grip.setText("\u2015\u2015");
		grip.setTextColor(0x88FFFFFF);
		grip.setGravity(android.view.Gravity.CENTER);
		shade.addView(grip, new android.widget.LinearLayout.LayoutParams(-1, -2));
		addContentView(shade, new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP));
	}

	private void updateShade() {
		shadeControls.removeAllViews();
		String radio = ru.playsoftware.j2meloader.home.RadioApp.nowPlaying();
		ru.playsoftware.j2meloader.home.MusicPlayerView mv = ru.playsoftware.j2meloader.home.MusicPlayerView.current;
		String track = mv == null ? null : mv.trackName();
		if (radio != null) {
			shadeTrack.setText("\uD83D\uDCFB " + radio);
			shadeControls.addView(shadeBtn("\u25A0", ru.playsoftware.j2meloader.home.RadioApp::stopAll));
		} else if (track != null) {
			shadeTrack.setText("\u266B " + track);
			shadeControls.addView(shadeBtn("\u23EE", mv::prev));
			shadeControls.addView(shadeBtn(mv.isPlaying() ? "\u23F8" : "\u25B6", mv::playPause));
			shadeControls.addView(shadeBtn("\u23ED", mv::next));
			shadeControls.addView(shadeBtn("\u25A0", mv::stop));
		} else {
			shadeTrack.setText("Nothing playing");
			shadeTrack.setTextColor(0x99FFFFFF);
			return;
		}
		shadeTrack.setTextColor(0xFFFFFFFF);
	}

	private void showShade() {
		if (shade == null) buildShade();
		updateShade();
		ru.playsoftware.j2meloader.home.Weather.refresh(this, null);
		View scr = binding.virtualDisplay;
		int[] a = new int[2], b = new int[2];
		scr.getLocationInWindow(a);
		((View) shade.getParent()).getLocationInWindow(b);
		android.widget.FrameLayout.LayoutParams slp = (android.widget.FrameLayout.LayoutParams) shade.getLayoutParams();
		slp.width = scr.getWidth();
		slp.leftMargin = a[0] - b[0];
		slp.topMargin = a[1] - b[1];
		shade.setLayoutParams(slp);
		shade.setVisibility(View.VISIBLE);
		shade.bringToFront();
		shade.setTranslationY(-dp(160));
		shade.animate().translationY(0).setDuration(180).start();
		shade.removeCallbacks(shadeHide);
		shade.postDelayed(shadeHide, 3000);
	}

	private void hideShade() {
		if (shade == null || shade.getVisibility() != View.VISIBLE) return;
		shade.animate().translationY(-shade.getHeight() - dp(20)).setDuration(180)
				.withEndAction(() -> shade.setVisibility(View.GONE)).start();
	}

	/** A drag that starts at the very top edge pulls the shade down; everything else reaches the game. */
	private boolean handleShade(android.view.MotionEvent ev) {
		switch (ev.getActionMasked()) {
			case android.view.MotionEvent.ACTION_DOWN:
				shadeDragging = false;
				int[] vd = new int[2];
				View scr = binding.virtualDisplay;
				scr.getLocationOnScreen(vd);
				// only the phone's screen reacts, not the bezel around it
				shadeTracking = ev.getRawX() >= vd[0] && ev.getRawX() <= vd[0] + scr.getWidth()
						&& ev.getRawY() >= vd[1] && ev.getRawY() < vd[1] + dp(22)
						&& (shade == null || shade.getVisibility() != View.VISIBLE);
				shadeDownX = ev.getRawX();
				shadeDownY = ev.getRawY();
				return false;
			case android.view.MotionEvent.ACTION_MOVE:
				if (shadeDragging) return true;
				if (shadeTracking && ev.getRawY() - shadeDownY > dp(36)
						&& ev.getRawY() - shadeDownY > Math.abs(ev.getRawX() - shadeDownX)) {
					shadeDragging = true;
					android.view.MotionEvent c = android.view.MotionEvent.obtain(ev);
					c.setAction(android.view.MotionEvent.ACTION_CANCEL);
					super.dispatchTouchEvent(c);
					c.recycle();
					showShade();
					return true;
				}
				return false;
			case android.view.MotionEvent.ACTION_UP:
			case android.view.MotionEvent.ACTION_CANCEL:
				boolean was = shadeDragging;
				shadeDragging = false;
				shadeTracking = false;
				return was;
			default:
				return shadeDragging;
		}
	}

	@Override
	public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
		edgeSwipe(ev);
		if (handleShade(ev)) {
			return true;
		}
		if (handleSlide(ev)) {
			return true;
		}
		if (gameMenuButton != null && (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
				|| ev.getActionMasked() == android.view.MotionEvent.ACTION_MOVE)) {
			// only a finger on or near the button brings it back; playing the game must not keep it awake
			int[] loc = new int[2];
			gameMenuButton.getLocationOnScreen(loc);
			int m = dp(28);
			float x = ev.getRawX(), y = ev.getRawY();
			if (x >= loc[0] - m && x <= loc[0] + gameMenuButton.getWidth() + m
					&& y >= loc[1] - m && y <= loc[1] + gameMenuButton.getHeight() + m) {
				if (gameMenuButton.getAlpha() < 0.3f && ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
						&& x >= loc[0] && x <= loc[0] + gameMenuButton.getWidth()
						&& y >= loc[1] && y <= loc[1] + gameMenuButton.getHeight()) {
					wakeMenuButton();
					return true; // first touch only shows the button
				}
				wakeMenuButton();
			}
		}
		return super.dispatchTouchEvent(ev);
	}

	private void closeGameBar() {
		gameBarPanel.setVisibility(View.GONE);
		gameMenuButton.setVisibility(View.VISIBLE);
		wakeMenuButton();
	}

	/** Bar button with a fixed square slot and a long-press label with its exact name. */
	private android.widget.ImageButton tipButton(int icon, int name, View.OnClickListener click) {
		android.widget.ImageButton b = barButton(icon, click);
		b.setPadding(dp(12), dp(12), dp(12), dp(12));
		b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
		b.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(52), dp(52)));
		final String label = getString(name);
		b.setContentDescription(label);
		b.setOnLongClickListener(v -> {
			gameToast(label);
			return true;
		});
		return b;
	}

	private GameTools tools;

	void showGameTools() {
		if (tools == null) tools = new GameTools(this);
		tools.show();
	}


	
	/** Keeps the 3-bar button on the phone's top-right bezel, just above the virtual screen. */
	private void placeMenuButton() {
		if (gameMenuButton == null || padBody == null || padBody.getWidth() == 0) return;
		android.widget.FrameLayout root = findViewById(R.id.midletFrame);
		int[] a = new int[2], b = new int[2];
		padBody.getLocationInWindow(a);
		root.getLocationInWindow(b);
		android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) gameMenuButton.getLayoutParams();
		int w = lp.width;
		// always the top-right corner of the whole phone body, in portrait and landscape
		int left = a[0] - b[0] + padBody.getWidth() - w - dp(8);
		int top = a[1] - b[1] + dp(8);
		if (lp.leftMargin != left || lp.topMargin != top) {
			lp.setMargins(left, top, 0, 0);
			gameMenuButton.setLayoutParams(lp);
		}
	}

	/** The three-bar button: opens a small bar with screenshot, keypad and rotate. */
	private void setupGameBar() {
		android.widget.FrameLayout root = findViewById(R.id.midletFrame);
		android.widget.ImageButton menu = barButton(R.drawable.ic_bars, v -> {
			v.setVisibility(View.GONE);
			gameBarPanel.setVisibility(View.VISIBLE);
		});
		menu.setBackground(pillBg(20));
		menu.setAlpha(0.7f);
		menu.setPadding(dp(8), dp(8), dp(8), dp(8));
		android.widget.FrameLayout.LayoutParams mlp = new android.widget.FrameLayout.LayoutParams(
				dp(32), dp(32), android.view.Gravity.TOP | android.view.Gravity.START);
		mlp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
		root.addView(menu, mlp);
		final android.view.View.OnLayoutChangeListener place = (v, l, t, r, b, ol, ot, or, ob) -> placeMenuButton();
		root.addOnLayoutChangeListener(place);
		screenFrame.addOnLayoutChangeListener(place);
		root.post(this::placeMenuButton);
		gameMenuButton = menu;
		menu.setOnTouchListener((v, ev) -> {
			if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && v.getAlpha() < 0.3f) {
				wakeMenuButton();
				return true;
			}
			wakeMenuButton();
			return false;
		});
		wakeMenuButton();

		android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
		panel.setOrientation(android.widget.LinearLayout.VERTICAL);
		panel.setGravity(android.view.Gravity.END);
		android.widget.ImageButton close = barButton(R.drawable.ic_close_bar, v -> {
			gameBarPanel.setVisibility(View.GONE);
			gameMenuButton.setVisibility(View.VISIBLE); wakeMenuButton();
		});
		close.setBackground(pillBg(20));
		panel.addView(close, new android.widget.LinearLayout.LayoutParams(dp(64), dp(40)));
		android.widget.LinearLayout row = new android.widget.LinearLayout(this);
		row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
		row.setBackground(pillBg(28));
		row.setPadding(dp(6), 0, dp(6), 0);
		row.addView(tipButton(R.drawable.ic_camera_bar, R.string.bar_screenshot, v -> {
			if (current instanceof Canvas) {
				takeScreenshot();
			}
		}));
		row.addView(tipButton(R.drawable.ic_rotate_bar, R.string.bar_landscape, v -> {
			closeGameBar();
			boolean land = getResources().getConfiguration().orientation
					== android.content.res.Configuration.ORIENTATION_LANDSCAPE;
			setRequestedOrientation(land ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
					: ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
			// 360x640 <-> 640x360: remember the flip for the next start
			android.content.SharedPreferences pp = PadPrefs.get(this);
			int w = microLoader.getScreenWidth(), h = microLoader.getScreenHeight();
			if ((w == 360 && h == 640) || (w == 640 && h == 360)) {
				pp.edit().putInt("rot_" + gameKey, land ? 1 : 2).apply();
				ru.playsoftware.j2meloader.config.PhoneProfiles.setGameResolution(this, gameKey,
						land ? 360 : 640, land ? 640 : 360);
				if (new File(appPath).isDirectory()) {
					// flip now: close this run and start the game again at the new size
					final android.content.Context app = getApplicationContext();
					final String p = appPath, n = gameKey;
					new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
							() -> ru.playsoftware.j2meloader.config.Config.startApp(app, n, p, false), 1500);
					MidletThread.destroyApp();
				} else {
					android.widget.Toast.makeText(this, land ? "360x640 on next start" : "640x360 on next start",
							android.widget.Toast.LENGTH_SHORT).show();
				}
			}
		}));
		row.addView(tipButton(R.drawable.ic_bar_phones, R.string.home_change_phones, v -> {
			closeGameBar();
			Intent it = new Intent(this, ru.playsoftware.j2meloader.MainActivity.class);
			it.putExtra("open_phones", true);
			it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
			startActivity(it);
		}));
		row.addView(tipButton(R.drawable.ic_tools_bar, R.string.bar_tools, v -> {
			closeGameBar();
			showGameTools();
		}));
		android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(52));
		rlp.topMargin = dp(8);
		panel.addView(row, rlp);
		android.widget.LinearLayout eb = new android.widget.LinearLayout(this);
		eb.setOrientation(android.widget.LinearLayout.VERTICAL);
		eb.setBackground(pillBg(24));
		eb.setPadding(dp(10), dp(6), dp(10), dp(6));
		editName = new android.widget.TextView(this);
		editName.setText("Tap a button, drag it; drag the dot to reshape");
		editName.setTextColor(0xFFFFFFFF);
		editName.setGravity(android.view.Gravity.CENTER);
		editName.setPadding(dp(8), dp(4), dp(8), dp(2));
		eb.addView(editName);
		android.widget.LinearLayout r1 = new android.widget.LinearLayout(this);
		r1.setGravity(android.view.Gravity.CENTER);
		r1.addView(editBtn("Hand", 0xFFFFFFFF, () -> {
			boolean left = phoneLayout.toggleHanded();
			gameToast(left ? R.string.hand_left : R.string.hand_right);
		}));
		r1.addView(editBtn("Screen", 0xFFFFFFFF, this::showScreenSizeDialog));
		r1.addView(editBtn("Pad size", 0xFFFFFFFF, this::showKeypadSizeDialog));
		r1.addView(editBtn("Layouts", 0xFFFFFFFF, this::showLayouts));
		r1.addView(editBtn("Copy", 0xFFFFFFFF, this::showCopyLayout));
		eb.addView(r1);
		android.widget.LinearLayout r2 = new android.widget.LinearLayout(this);
		r2.setGravity(android.view.Gravity.CENTER);
		r2.addView(holdBtn("W \u2212", () -> phoneLayout.editAdjust(-0.03f, 0f, 0f)));
		r2.addView(holdBtn("W +", () -> phoneLayout.editAdjust(0.03f, 0f, 0f)));
		r2.addView(holdBtn("H \u2212", () -> phoneLayout.editAdjust(0f, -0.03f, 0f)));
		r2.addView(holdBtn("H +", () -> phoneLayout.editAdjust(0f, 0.03f, 0f)));
		r2.addView(holdBtn("Fade", () -> phoneLayout.editAdjust(0f, 0f, -0.04f)));
		r2.addView(holdBtn("Solid", () -> phoneLayout.editAdjust(0f, 0f, 0.04f)));
		r2.addView(editBtn(getString(R.string.pad_reset), 0xFFFFB4A8, () -> {
			PhoneKeypadView.resetPositions(this);
			phoneLayout.editResetImages();
			phoneLayout.refresh();
		}));
		r2.addView(editBtn(getString(R.string.pad_done), 0xFF7FE0A0, () -> {
			phoneLayout.setEditing(false);
			editBar.setVisibility(View.GONE);
		}));
		eb.addView(r2);
		android.widget.LinearLayout r3 = new android.widget.LinearLayout(this);
		r3.setGravity(android.view.Gravity.CENTER);
		r3.addView(editBtn("Undo", 0xFFFFFFFF, () -> phoneLayout.editUndo()));
		final android.widget.TextView alignB = editBtn("Align: on", 0xFFFFFFFF, null);
		alignB.setOnClickListener(v -> alignB.setText(phoneLayout.editToggleAlign() ? "Align: on" : "Align: off"));
		r3.addView(alignB);
		final android.widget.TextView snapB = editBtn("Grid: off", 0xFFFFFFFF, null);
		snapB.setOnClickListener(v -> snapB.setText(phoneLayout.editToggleSnap() ? "Grid: on" : "Grid: off"));
		r3.addView(snapB);
		final android.widget.TextView mirB = editBtn("Mirror: off", 0xFFFFFFFF, null);
		mirB.setOnClickListener(v -> mirB.setText(phoneLayout.editToggleSymmetric() ? "Mirror: on" : "Mirror: off"));
		r3.addView(mirB);
		eb.addView(r3);
		android.widget.LinearLayout r4 = new android.widget.LinearLayout(this);
		r4.setGravity(android.view.Gravity.CENTER);
		r4.addView(editBtn("Redo", 0xFFFFFFFF, () -> phoneLayout.editRedo()));
		final android.widget.TextView mulB = editBtn("Multi: off", 0xFFFFFFFF, null);
		mulB.setOnClickListener(v -> mulB.setText(phoneLayout.editToggleMulti() ? "Multi: on" : "Multi: off"));
		r4.addView(mulB);
		final android.widget.TextView preB = editBtn("Preview: off", 0xFFFFFFFF, null);
		preB.setOnClickListener(v -> preB.setText(phoneLayout.editTogglePreview() ? "Preview: on" : "Preview: off"));
		r4.addView(preB);
		r4.addView(editBtn("Tint", 0xFFFFFFFF, () -> phoneLayout.editTint()));
		r4.addView(editBtn("Label", 0xFFFFFFFF, this::showLabelDialog));
		r4.addView(editBtn("Styles", 0xFFFFD54F, this::showStyles));
		eb.addView(r4);
		android.widget.LinearLayout r5 = new android.widget.LinearLayout(this);
		r5.setGravity(android.view.Gravity.CENTER);
		r5.addView(editBtn("Key settings", 0xFF7FD0FF, this::showKeySettings));
		r5.addView(editBtn("Add key", 0xFF7FD0FF, this::showAddKey));
		r5.addView(editBtn("More", 0xFF7FD0FF, this::showMorePad));
		eb.addView(r5);
		eb.setVisibility(View.GONE);
		android.widget.FrameLayout.LayoutParams elp = new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
				android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
		elp.setMargins(0, dp(48), 0, 0);
		root.addView(eb, elp);
		editBar = eb;
		panel.setVisibility(View.GONE);
		android.widget.FrameLayout.LayoutParams plp = new android.widget.FrameLayout.LayoutParams(
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
				android.view.Gravity.TOP | android.view.Gravity.END);
		plp.setMargins(0, dp(48), dp(8), 0);
		root.addView(panel, plp);
		gameBarPanel = panel;
	}

	/** Gamepad button of the bar: hide or show the keypad, size, colours. */
	
	private void onCharKey(int key, int action) {
		if (current instanceof Canvas) {
			int code = ru.playsoftware.j2meloader.home.QwertyKeys.gameCode(ru.playsoftware.j2meloader.home.QwertyKeys.ch(key));
			Canvas c = (Canvas) current;
			if (action == PhoneKeypadView.ACTION_DOWN) c.postKeyPressed(code);
			else if (action == PhoneKeypadView.ACTION_UP) c.postKeyReleased(code);
			else c.postKeyRepeated(code);
		} else {
			ru.playsoftware.j2meloader.home.QwertyKeys.dispatch(this, key, action);
		}
	}

	private void onPadKey(int key, int action) {
		if (screenMenu.handleKey(key, action)) {
			return;
		}
		if (ru.playsoftware.j2meloader.home.QwertyKeys.isChar(key)) {
			onCharKey(key, action);
			return;
		}
		if (key == ru.playsoftware.j2meloader.home.QwertyKeys.KEY_CONTACTS) key = PhoneKeypadView.SOFT_LEFT;
		else if (key == ru.playsoftware.j2meloader.home.QwertyKeys.KEY_MESSAGES) key = PhoneKeypadView.SOFT_RIGHT;
		key = padMap.get(key, key);
		if (key == PhoneKeypadView.END) {
			if (action == PhoneKeypadView.ACTION_DOWN) {
				// red key: confirm, then stop this game only and go back to the game list
				showExitConfirmation();
			}
			return;
		}
		if (current instanceof Canvas) {
			int code;
			if (key >= PhoneKeypadView.NUM0 && key <= PhoneKeypadView.NUM0 + 9) {
				code = Canvas.KEY_NUM0 + (key - PhoneKeypadView.NUM0);
			} else {
				switch (key) {
					case PhoneKeypadView.UP: code = Canvas.KEY_UP; break;
					case PhoneKeypadView.DOWN: code = Canvas.KEY_DOWN; break;
					case PhoneKeypadView.LEFT: code = Canvas.KEY_LEFT; break;
					case PhoneKeypadView.RIGHT: code = Canvas.KEY_RIGHT; break;
					case PhoneKeypadView.FIRE: code = Canvas.KEY_FIRE; break;
					case PhoneKeypadView.SOFT_LEFT: code = Canvas.KEY_SOFT_LEFT; break;
					case PhoneKeypadView.SOFT_RIGHT: code = Canvas.KEY_SOFT_RIGHT; break;
					case PhoneKeypadView.SEND: code = Canvas.KEY_SEND; break;
					case PhoneKeypadView.STAR: code = Canvas.KEY_STAR; break;
					case PhoneKeypadView.POUND: code = Canvas.KEY_POUND; break;
					default: return;
				}
			}
			Canvas c = (Canvas) current;
			if (action == PhoneKeypadView.ACTION_DOWN) c.postKeyPressed(code);
			else if (action == PhoneKeypadView.ACTION_UP) c.postKeyReleased(code);
			else c.postKeyRepeated(code);
			return;
		}
		// Forms and lists: multi-tap text entry in text fields, otherwise a normal Android key.
		ru.playsoftware.j2meloader.home.MultiTap.commitIfIdle();
		if (ru.playsoftware.j2meloader.home.MultiTap.handle(this, key, action)) return;
		int ak;
		switch (key) {
			case PhoneKeypadView.UP: ak = KeyEvent.KEYCODE_DPAD_UP; break;
			case PhoneKeypadView.DOWN: ak = KeyEvent.KEYCODE_DPAD_DOWN; break;
			case PhoneKeypadView.LEFT: ak = KeyEvent.KEYCODE_DPAD_LEFT; break;
			case PhoneKeypadView.RIGHT: ak = KeyEvent.KEYCODE_DPAD_RIGHT; break;
			case PhoneKeypadView.FIRE: ak = KeyEvent.KEYCODE_DPAD_CENTER; break;
			default:
				if (key >= PhoneKeypadView.NUM0 && key <= PhoneKeypadView.NUM0 + 9) {
					ak = KeyEvent.KEYCODE_0 + (key - PhoneKeypadView.NUM0);
				} else {
					return;
				}
		}
		if (action == PhoneKeypadView.ACTION_DOWN) {
			dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, ak));
		} else if (action == PhoneKeypadView.ACTION_UP) {
			dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, ak));
		}
	}

	void showScreenSizeDialog() {
		PhoneProfiles.showResolutionDialog(this, new File(appPath).getName());
	}

	/** Quick tools: one list with the most used in-game actions. */
	private void showMagicTool() {
		final VirtualKeyboard vk = ContextHolder.getVk();
		screenMenu(getString(R.string.magic_tool), getResources().getStringArray(R.array.magic_tool_entries), 0,
				which -> {
					switch (which) {
						case 0:
							takeScreenshot();
							break;
						case 1:
							showLimitFpsDialog();
							break;
						case 2:
							showScreenSizeDialog();
							break;
						case 3:
							showKeypadSizeDialog();
							break;
						case 4:
							if (vk != null) {
								showSetLayoutDialog();
							}
							break;
						case 6:
							showFilterDialog();
							break;
						case 5:
							if (inputMethodManager != null) {
								inputMethodManager.toggleSoftInputFromWindow(
										binding.displayableContainer.getWindowToken(),
										InputMethodManager.SHOW_FORCED, 0);
							}
							break;
						default:
							break;
					}
				});
	}

	/** Screen filter for this session (the phone's default is set in Phone settings). */
	void showFilterDialog() {
		final String[] values = getResources().getStringArray(R.array.phone_filter_values);
		screenMenu(getString(R.string.phone_filter), getResources().getStringArray(R.array.phone_filter_entries), 0,
				which -> filterView.setMode(values[which]));
	}

	private void showKeypadSizeDialog() {
		if (phoneLayout != null && phoneLayout.hasKeypad()) {
			final SharedPreferences sp0 = PreferenceManager.getDefaultSharedPreferences(this);
			int cur = 3;
			try {
				cur = Integer.parseInt(sp0.getString("pref_keypad_size", "3"));
			} catch (Exception ignored) {
			}
			screenMenu(getString(R.string.keypad_size), getResources().getStringArray(R.array.keypad_size_entries),
					cur, which -> {
						sp0.edit().putString("pref_keypad_size", String.valueOf(which)).apply();
						phoneLayout.refresh();
					});
			return;
		}
		final VirtualKeyboard vk = ContextHolder.getVk();
		if (!vk.isPhone()) {
			gameToast(R.string.keypad_size_not_phone);
			return;
		}
		new AlertDialog.Builder(this)
				.setTitle(R.string.keypad_size)
				.setSingleChoiceItems(R.array.keypad_size_entries, vk.getPhonePreset(), (d, which) -> {
					vk.applyPhonePreset(which);
					d.dismiss();
				})
				.show();
	}

	private void showSetLayoutDialog() {
		final VirtualKeyboard vk = ContextHolder.getVk();
		AlertDialog.Builder builder = new AlertDialog.Builder(this)
				.setTitle(R.string.layout_switch)
				.setSingleChoiceItems(R.array.PREF_VK_TYPE_ENTRIES, vk.getLayout(), null)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					vk.setLayout(((AlertDialog) d).getListView().getCheckedItemPosition());
					if (vk.isPhone()) {
						setOrientation(ORIENTATION_PORTRAIT);
					} else {
						setOrientation(microLoader.getOrientation());
					}
				});
		builder.show();
	}

	private void showLimitFpsDialog() {
		EditText editText = new EditText(this);
		editText.setHint(R.string.unlimited);
		editText.setInputType(InputType.TYPE_CLASS_NUMBER);
		editText.setKeyListener(DigitsKeyListener.getInstance("0123456789"));
		editText.setMaxLines(1);
		editText.setSingleLine(true);
		float density = getResources().getDisplayMetrics().density;
		LinearLayout linearLayout = new LinearLayout(this);
		LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT);
		int margin = (int) (density * 20);
		params.setMargins(margin, 0, margin, 0);
		linearLayout.addView(editText, params);
		int paddingVertical = (int) (density * 16);
		int paddingHorizontal = (int) (density * 8);
		editText.setPadding(paddingHorizontal, paddingVertical, paddingHorizontal, paddingVertical);
		new AlertDialog.Builder(this)
				.setTitle(R.string.PREF_LIMIT_FPS)
				.setView(linearLayout)
				.setPositiveButton(android.R.string.ok, (d, w) -> {
					Editable text = editText.getText();
					int fps = 0;
					try {
						fps = TextUtils.isEmpty(text) ? 0 : Integer.parseInt(text.toString().trim());
					} catch (NumberFormatException ignored) {
					}
					microLoader.setLimitFps(fps);
				})
				.setNegativeButton(android.R.string.cancel, null)
				.setNeutralButton(R.string.reset, ((d, which) -> microLoader.setLimitFps(-1)))
				.show();
	}

	@Override
	public boolean onContextItemSelected(@NonNull MenuItem item) {
		if (current instanceof Form) {
			((Form) current).contextMenuItemSelected(item);
		}

		return super.onContextItemSelected(item);
	}

	public void onActivityResult(int requestCode, int resultCode, Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		ContextHolder.notifyOnActivityResult(requestCode, resultCode, data);
	}

	public String getAppName() {
		return appName;
	}

	public void toast(@StringRes int message) {
		runOnUiThread(() -> gameToast(message));
	}

	private class SetCurrentEvent extends SimpleEvent {
		private final Displayable current;
		private final Displayable next;

		private SetCurrentEvent(Displayable current, Displayable next) {
			this.current = current;
			this.next = next;
		}

		@Override
		public void process() {
			closeOptionsMenu();
			if (current != null) {
				current.clearDisplayableView();
			}
			if (next instanceof Alert) {
				return;
			}
			binding.displayableContainer.removeAllViews();
			ActionBar actionBar = Objects.requireNonNull(getSupportActionBar());
			LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) binding.toolbar.getLayoutParams();
			int toolbarPadding = binding.toolbar.getPaddingTop();
			toolbarHeight = 0;
			if (next instanceof Canvas) {
				hideSystemUI();
				if (!actionBarEnabled) {
					actionBar.hide();
				} else {
					final String title = next.getTitle();
					actionBar.setTitle(title == null ? appName : title);
					toolbarHeight = (int) (getToolBarHeight() / 1.5);
					layoutParams.height = toolbarHeight;
				}
			} else {
				hideSystemUI();
				actionBar.hide();
				toolbarHeight = 0;
			}
			updateOverlayLocation();
			binding.toolbar.setLayoutParams(layoutParams);
			binding.toolbar.setPadding(0, toolbarPadding, 0, 0);
			invalidateOptionsMenu();
			if (next != null) {
				binding.displayableContainer.addView(next.getDisplayableView());
			}
		}
	}

	private boolean padAutoHid;
	private android.hardware.input.InputManager.InputDeviceListener padListener;

	private boolean gamepadConnected() {
		for (int id : android.view.InputDevice.getDeviceIds()) {
			android.view.InputDevice d = android.view.InputDevice.getDevice(id);
			if (d == null || d.isVirtual()) continue;
			int src = d.getSources();
			if ((src & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD
					|| (src & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK) {
				return true;
			}
		}
		return false;
	}

	/** Hides the on-screen keypad while a Bluetooth/USB gamepad is connected, and brings it back afterwards. */
	private void syncGamepad() {
		try {
			if (phoneLayout == null || (editBar != null && editBar.getVisibility() == View.VISIBLE)) return;
			if (!PreferenceManager.getDefaultSharedPreferences(this)
					.getBoolean("hide_pad_on_gamepad", true)) return;
			boolean c = gamepadConnected();
			if (c && !phoneLayout.isHidden()) {
				padAutoHid = true;
				fold(true);
			} else if (!c && padAutoHid) {
				padAutoHid = false;
				if (phoneLayout.isHidden()) fold(false);
			}
		} catch (Throwable ignored) {
		}
	}

	private void watchGamepad() {
		try {
			final android.hardware.input.InputManager im =
					(android.hardware.input.InputManager) getSystemService(INPUT_SERVICE);
			padListener = new android.hardware.input.InputManager.InputDeviceListener() {
				@Override
				public void onInputDeviceAdded(int id) {
					syncGamepad();
				}

				@Override
				public void onInputDeviceRemoved(int id) {
					syncGamepad();
				}

				@Override
				public void onInputDeviceChanged(int id) {
				}
			};
			im.registerInputDeviceListener(padListener, new android.os.Handler(android.os.Looper.getMainLooper()));
			new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this::syncGamepad, 1200);
		} catch (Throwable ignored) {
		}
	}

	/** The keep-alive service that lives in this phone's own process. */
	private Class<?> keepAliveClass() {
		String n = getClass().getSimpleName();
		char last = n.charAt(n.length() - 1);
		try {
			return Class.forName("javax.microedition.shell.KeepAliveService" + (Character.isDigit(last) ? last : ""));
		} catch (ClassNotFoundException e) {
			return KeepAliveService.class;
		}
	}

	private void startKeepAlive() {
		try {
			android.content.Intent i = new android.content.Intent(this, keepAliveClass());
			i.putExtra("name", phoneName);
			if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
			else startService(i);
		} catch (Throwable ignored) {
		}
	}

	@Override
	protected void onDestroy() {
		try {
			stopService(new android.content.Intent(this, keepAliveClass()));
		} catch (Throwable ignored) {
		}
		try {
			if (padListener != null) ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
					.unregisterInputDeviceListener(padListener);
		} catch (Throwable ignored) {
		}
		beatHandler.removeCallbacksAndMessages(null);
		// copy the save data once the game ends, off the main thread, only when it changed
		final File saves = dataDir();
		final String saveKey = gameKey;
		if (saveKey != null) new Thread(() -> ru.playsoftware.j2meloader.util.SaveBackup.backup(saves, saveKey, false), "SaveBackup").start();
		if (offReceiver != null) {
			try {
				unregisterReceiver(offReceiver);
			} catch (RuntimeException ignored) {
			}
			offReceiver = null;
		}
		if (phoneName != null) ru.playsoftware.j2meloader.util.PhoneStates.gameEnded(this, phoneName);
		// Stop the MIDlet thread explicitly (fixes stuck audio) - but never a newer game's
		if (ContextHolder.getActivity() == this) {
			MidletThread.destroyApp();
		}
		binding = null;
		super.onDestroy();
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == 1) {
			synchronized (LocationProviderImpl.permissionLock) {
				LocationProviderImpl.permissionLock.notify();
			}
			LocationProviderImpl.permissionResult = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
		}
	}
}
