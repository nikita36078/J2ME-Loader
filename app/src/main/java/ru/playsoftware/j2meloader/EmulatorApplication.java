/*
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

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;

import org.acra.ACRA;
import org.acra.config.CoreConfigurationBuilder;
import org.acra.config.DialogConfigurationBuilder;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.FileUtils;

public class EmulatorApplication extends Application {
	private static final String[] VALID_SIGNATURES = {
			"78EF7758720A9902F731ED706F72C669C39B765C", // GPlay
			"289F84A32207DF89BE749481ED4BD07E15FC268F", // F-Droid
			"FA8AA497194847D5715BAA62C6344D75A936EBA6" // Private
	};

	private static EmulatorApplication instance;

	private final SharedPreferences.OnSharedPreferenceChangeListener themeListener = (sharedPreferences, key) -> {
		if (key.equals(Constants.PREF_THEME)) {
			setNightMode(sharedPreferences.getString(Constants.PREF_THEME, null));
		}
	};
	@Override
	public void onCreate() {
		super.onCreate();
		ru.playsoftware.j2meloader.util.Migrations.run(this);
		// write every crash to a text file so it can be sent for a fix
		final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
			try {
				java.io.StringWriter sw = new java.io.StringWriter();
				e.printStackTrace(new java.io.PrintWriter(sw));
				String txt = new java.util.Date() + "\n" + sw;
				java.io.File f = new java.io.File(getFilesDir(), "crash.log");
				try (java.io.FileOutputStream o = new java.io.FileOutputStream(f, true)) {
					o.write((txt + "\n").getBytes("UTF-8"));
				}
				try {
					java.io.File r = new java.io.File(ru.playsoftware.j2meloader.util.PhoneStore.dir(
							ru.playsoftware.j2meloader.util.PhoneStore.RECEIVED), "arigatome-crash.txt");
					try (java.io.FileOutputStream o = new java.io.FileOutputStream(r, true)) {
						o.write((txt + "\n").getBytes("UTF-8"));
					}
				} catch (Throwable ignored) {
				}
			} catch (Throwable ignored) {
			}
			if (prev != null) prev.uncaughtException(t, e);
		});
	}

	public static EmulatorApplication getInstance() {
		return instance;
	}

	@SuppressWarnings("ConstantConditions")
	@Override
	protected void attachBaseContext(Context base) {
		super.attachBaseContext(base);
		try {
			ru.playsoftware.j2meloader.applist.AppItem.iconDir = new java.io.File(base.getFilesDir(), "game_icons");
		} catch (Throwable ignored) {
		}
		instance = this;

		ACRA.init(this, new CoreConfigurationBuilder()
				.withBuildConfigClass(BuildConfig.class)
				.withParallel(false)
				.withSendReportsInDevMode(false)
				.withPluginConfigurations(new DialogConfigurationBuilder()
						.withTitle(getString(R.string.crash_dialog_title))
						.withText(getString(R.string.crash_dialog_message))
						.withPositiveButtonText(getString(R.string.report_crash))
						.withResTheme(androidx.appcompat.R.style.Theme_AppCompat_DayNight_Dialog)
						.withEnabled(true)
						.build()
				));
		boolean enabled = false; // arigatoMe is offline: crash reports are never sent
		ACRA.getErrorReporter().setEnabled(enabled);
		SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
		sp.registerOnSharedPreferenceChangeListener(themeListener);
		setNightMode(sp.getString(Constants.PREF_THEME, null));
		AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);
		final Thread.UncaughtExceptionHandler prevHandler = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
			try {
				java.io.StringWriter sw = new java.io.StringWriter();
				ex.printStackTrace(new java.io.PrintWriter(sw));
				try (java.io.FileWriter fw = new java.io.FileWriter(new java.io.File(getFilesDir(), "last_crash.txt"))) {
					fw.write(sw.toString());
				}
			} catch (Throwable ignored) {
			}
			if (prevHandler != null) prevHandler.uncaughtException(th, ex);
		});
		try {
			if (new java.io.File(getFilesDir(), "last_crash.txt").exists()) {
				// the last run crashed: start without a theme so the app opens again
				sp.edit().remove("nth_id").apply();
			}
			ru.playsoftware.j2meloader.util.NthTheme.loadActive(this);
		} catch (Throwable ignored) {
		}
		// a game that has just closed may still fire late callbacks on the UI thread: never let them kill the emulator
		new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
			while (true) {
				try {
					android.os.Looper.loop();
				} catch (Throwable t) {
					if (!javax.microedition.shell.MidletThread.recentlyEnded()) {
						if (t instanceof RuntimeException) throw (RuntimeException) t;
						if (t instanceof Error) throw (Error) t;
						throw new RuntimeException(t);
					}
					android.util.Log.e("Emulator", "Ignored late error of a closed game", t);
				}
			}
		});
	}

	@NonNull
	public static String getProcessName() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			return Application.getProcessName();
		} else {
			return FileUtils.getText("/proc/self/cmdline").trim();
		}
	}

	@SuppressLint("PackageManagerGetSignatures")
	private boolean isSignatureValid() {
		try {
			Signature[] signatures;
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
				PackageInfo info = getPackageManager()
						.getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
				signatures = info.signingInfo.getApkContentsSigners();
			} else {
				PackageInfo info = getPackageManager()
						.getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES);
				signatures = info.signatures;
			}
			MessageDigest md = MessageDigest.getInstance("SHA-1");
			for (Signature signature : signatures) {
				md.update(signature.toByteArray());
				String sha1 = String.format("%032X", new BigInteger(1, md.digest()));
				if (Arrays.asList(VALID_SIGNATURES).contains(sha1)) {
					return true;
				}
			}
		} catch (PackageManager.NameNotFoundException e) {
			e.printStackTrace();
		} catch (NoSuchAlgorithmException e) {
			e.printStackTrace();
		}
		return false;
	}

	void setNightMode(String theme) {
		if (theme == null) {
			theme = getString(R.string.pref_theme_default);
		}
		switch (theme) {
			case "light":
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
				break;
			case "dark":
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
				break;
			case "auto-battery":
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY);
				break;
			case "auto-time":
				//noinspection deprecation
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_AUTO_TIME);
				break;
			default:
			case "system":
				AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
				break;
		}
	}
}
