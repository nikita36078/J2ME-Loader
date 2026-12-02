/*
 * Copyright 2018-2019 Nikita Shakarun
 * Copyright 2020-2023 Yury Kharchenko
 * Copyright 2022 Arman Jussupgaliyev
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

package ru.playsoftware.j2meloader.config;

import static ru.playsoftware.j2meloader.util.Constants.ACTION_EDIT;
import static ru.playsoftware.j2meloader.util.Constants.KEY_MIDLET_NAME;
import static ru.playsoftware.j2meloader.util.Constants.PREF_EMULATOR_DIR;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;

import androidx.annotation.Keep;
import androidx.preference.PreferenceManager;

import java.io.File;

import javax.microedition.shell.MicroActivity;
import javax.microedition.util.ContextHolder;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;

import static ru.playsoftware.j2meloader.util.Constants.*;

import ru.playsoftware.j2meloader.util.FileUtils;

public class Config {
	public static final String DEX_OPT_CACHE_DIR = "dex_opt";
	public static final String FS_DIR = "/fs/";
	public static final String MIDLET_CONFIG_FILE = "/config.json";
	public static final String MIDLET_CONFIGS_DIR = "/configs/";
	public static final String MIDLET_DATA_DIR = "/data/";
	public static final String MIDLET_DEX_FILE = "/converted.dex";
	public static final String MIDLET_ICON_FILE = "/icon.png";
	public static final String MIDLET_KEY_LAYOUT_FILE = "/VirtualKeyboardLayout";
	public static final String MIDLET_MANIFEST_FILE = MIDLET_DEX_FILE + ".conf";
	public static final String MIDLET_RES_DIR = "/res";
	public static final String MIDLET_RES_FILE = "/res.jar";
	public static final String SCREENSHOTS_DIR;
	public static final String SHADERS_DIR = "/shaders/";
	public static final String SOUNDBANKS_DIR = "/soundbanks/";
	public static final String APPS_DB_NAME = "/J2ME-apps.db";

	private static String emulatorDir;
	private static String dataDir;
	private static String configsDir;
	private static String profilesDir;
	private static String appDir;

	@Keep
	private static final SharedPreferences.OnSharedPreferenceChangeListener sPrefListener =
			(sharedPreferences, key) -> {
				if (PREF_EMULATOR_DIR.equals(key)) {
					initDirs(sharedPreferences.getString(key, emulatorDir));
				}
			};

	static {
		Context context = ContextHolder.getAppContext();
		String appName = "J2ME-Loader";
		if (!BuildConfig.FULL_EMULATOR) {
			appName = context.getString(R.string.app_name);
		}
		SCREENSHOTS_DIR = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
				+ "/ArigatoMe";
		SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
		String path = FileUtils.isExternalStorageLegacy() ?
				preferences.getString(PREF_EMULATOR_DIR, null) :
				context.getExternalFilesDir(null).getPath();
		if (path == null) {
			path = Environment.getExternalStorageDirectory() + "/" + appName;
		}
		initDirs(path);
		preferences.registerOnSharedPreferenceChangeListener(sPrefListener);
	}

	public static String getEmulatorDir() {
		return emulatorDir;
	}

	public static String getDataDir() {
		return dataDir;
	}

	public static String getConfigsDir() {
		return configsDir;
	}

	public static String getProfilesDir() {
		return profilesDir;
	}

	public static String getAppDir() {
		return appDir;
	}

	public static String getShadersDir() {
		return emulatorDir + SHADERS_DIR;
	}

	public static String getSoundbanksDir() {
		return emulatorDir + SOUNDBANKS_DIR;
	}

	public static String getFsInternalDir() {
		return emulatorDir + FS_DIR + "c/";
	}

	public static String getFsExternalDir() {
		if (FileUtils.isExternalStorageLegacy()) {
			return Environment.getExternalStorageDirectory().getPath() + "/";
		} else {
			return emulatorDir + FS_DIR + "e/";
		}
	}

	public static void startApp(Context context, String name, String path, boolean showSettings) {
		startApp(context, name, path, showSettings, null);
	}

	public static void startApp(Context context, String name, String path, boolean showSettings, String arguments) {
		File appDir = new File(path);
		try {
			androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).edit()
					.putLong("lp_" + (name == null ? "" : name).replace(' ', '_'), System.currentTimeMillis()).apply();
		} catch (Throwable ignored) {
		}
		String warn = ru.playsoftware.j2meloader.util.Preflight.check(appDir);
		if (warn != null) {
			android.content.SharedPreferences sp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
			String wk = "warned_" + appDir.getName();
			boolean missing = warn.contains("missing");
			if (missing || !sp.getBoolean(wk, false)) {
				ru.playsoftware.j2meloader.util.ScreenToast.show(context, warn);
				if (!missing) sp.edit().putBoolean(wk, true).apply();
			}
			if (missing) return;
		}
		// one game per phone: the same game just comes back to the front, another one has to wait until the phone is off
		String phone = PhoneProfiles.active(context).getName();
		int slot = ru.playsoftware.j2meloader.util.PhoneStates.slotOf(context, phone);
		String running = ru.playsoftware.j2meloader.util.PhoneStates.game(context, phone);
		if (running != null && !(context instanceof javax.microedition.shell.MicroActivity)) {
			if (running.equals(name) && ru.playsoftware.j2meloader.util.PhoneStates.bringToFront(context, phone)) return;
			if (!running.equals(name)) {
				ru.playsoftware.j2meloader.util.ScreenToast.show(context, running + " is still running on this phone. Turn the phone off in Phones first.");
				return;
			}
		}
		String workDir = appDir.getParentFile().getParent();
		File configDir = new File(workDir + Config.MIDLET_CONFIGS_DIR + appDir.getName());
		// Every game uses the shared phone settings; there is no per-game settings screen.
		PhoneProfiles.applyTo(context, configDir, appDir.getName());
		// every phone plays in its own process (slot), so several phones can run games at the same time
		Intent intent = new Intent(Intent.ACTION_DEFAULT, Uri.parse(path),
				context, ru.playsoftware.j2meloader.util.PhoneStates.activityFor(slot));
		intent.putExtra("phone_name", phone);
		intent.putExtra(KEY_MIDLET_NAME, name);
		intent.putExtra(KEY_START_ARGUMENTS, arguments);
		if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		context.startActivity(intent);
		if (context instanceof android.app.Activity) {
			((android.app.Activity) context).overridePendingTransition(0, 0);
		}
	}

	private static void initDirs(String path) {
		emulatorDir = path;
		dataDir = emulatorDir + MIDLET_DATA_DIR;
		configsDir = emulatorDir + MIDLET_CONFIGS_DIR;
		profilesDir = emulatorDir + "/templates/";
		appDir = emulatorDir + "/converted/";
	}
}
