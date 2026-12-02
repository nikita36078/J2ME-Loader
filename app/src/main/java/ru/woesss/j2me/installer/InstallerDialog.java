/*
 *  Copyright 2020-2023 Yury Kharchenko
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package ru.woesss.j2me.installer;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;

import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.databinding.DialogInstallerBinding;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.woesss.j2me.jar.Descriptor;

public class InstallerDialog extends DialogFragment {
	private static final String ARG_URI = "InstallerDialog.uri";
	private static final String ARG_ID = "InstallerDialog.id";
	private static final String ARG_COMPACT = "InstallerDialog.compact";
	private final CompositeDisposable compositeDisposable = new CompositeDisposable();

	private AppRepository appRepository;
	private Button btnOk;
	private Button btnClose;
	private Button btnRun;
	private AppInstaller installer;
	private AlertDialog mDialog;

	private DialogInstallerBinding binding;

	private static java.lang.ref.WeakReference<InstallerDialog> activeRef;
	/** Called when the installer's state changes, so the phone's soft keys can follow it. */
	public static Runnable onChange;

	public static InstallerDialog active() {
		InstallerDialog d = activeRef == null ? null : activeRef.get();
		return d != null && d.isAdded() && d.mDialog != null && d.mDialog.isShowing() ? d : null;
	}

	private static boolean shown(Button b) {
		return b != null && b.getVisibility() == View.VISIBLE && b.isEnabled();
	}

	/** D-pad OK / left soft key: Install (or Open when the install is done). */
	public boolean pressOk() {
		if (shown(btnOk)) {
			btnOk.performClick();
			return true;
		}
		if (shown(btnRun)) {
			btnRun.performClick();
			return true;
		}
		return false;
	}

	private boolean focusClose;

	private void paintFocus() {
		for (Button b : new Button[]{btnOk, btnRun, btnClose}) {
			if (b != null) b.setPaintFlags(b.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG);
		}
		Button f = focusClose ? btnClose : shown(btnOk) ? btnOk : btnRun;
		if (shown(f)) f.setPaintFlags(f.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
	}

	private static android.widget.ScrollView findScroll(View v) {
		if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
		if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup) v;
			for (int i = 0; i < g.getChildCount(); i++) {
				android.widget.ScrollView r = findScroll(g.getChildAt(i));
				if (r != null) return r;
			}
		}
		return null;
	}

	/** D-pad: left/right pick Install or Cancel, up/down scroll the details. */
	public void moveFocus(int dRow, int dCol) {
		if (dCol != 0 && shown(btnClose)) {
			focusClose = dCol > 0 && (shown(btnOk) || shown(btnRun)) || !(shown(btnOk) || shown(btnRun));
			paintFocus();
		}
		if (dRow != 0 && mDialog != null) {
			android.widget.ScrollView sv = findScroll(mDialog.getWindow().getDecorView());
			if (sv != null) sv.smoothScrollBy(0, dRow * 120);
		}
	}

	/** D-pad OK: presses the underlined button. */
	public boolean pressFocused() {
		if (focusClose && shown(btnClose)) return pressCancel();
		return pressOk() || pressCancel();
	}

	/** Right soft key / End: Cancel or Close. */
	public boolean pressCancel() {
		if (shown(btnClose)) {
			btnClose.performClick();
			return true;
		}
		return false;
	}

	public String okLabel() {
		return shown(btnOk) ? String.valueOf(btnOk.getText()) : shown(btnRun) ? String.valueOf(btnRun.getText()) : "";
	}

	public String cancelLabel() {
		return shown(btnClose) ? String.valueOf(btnClose.getText()) : "";
	}

	private void refit() {
		try {
			if (getDialog() != null) {
				ru.playsoftware.j2meloader.util.ScreenBounds.fill(getDialog());
				paintFocus();
			}
		} catch (Throwable ignored) {
		}
	}

	private static void changed() {
		InstallerDialog d = activeRef == null ? null : activeRef.get();
		if (d != null && d.isAdded()) {
			android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
			h.postDelayed(d::refit, 100);
			h.postDelayed(d::refit, 500);
		}
		Runnable r = onChange;
		if (r != null) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(r, 150);
	}

	private final ActivityResultLauncher<String> openFileLauncher = registerForActivityResult(
			FileUtils.getFilePicker(),
			this::onPickFileResult);

	/**
	 * @param uri original uri from intent.
	 * @return A new instance of fragment InstallerDialog.
	 */
	public static InstallerDialog newInstance(Uri uri) {
		InstallerDialog fragment = new InstallerDialog();
		Bundle args = new Bundle();
		args.putParcelable(ARG_URI, uri);
		fragment.setArguments(args);
		fragment.setCancelable(false);
		return fragment;
	}

	/** External install (opened from a file manager): shows only "Installing" and a progress bar. */
	public static InstallerDialog newCompact(Uri uri) {
		InstallerDialog fragment = newInstance(uri);
		fragment.requireArguments().putBoolean(ARG_COMPACT, true);
		return fragment;
	}

	private boolean compact() {
		return getArguments() != null && getArguments().getBoolean(ARG_COMPACT);
	}

	private void showCompact() {
		mDialog.setIcon(null);
		mDialog.setTitle("Installing");
		mDialog.setMessage("");
		showProgress();
		binding.installationStatus.setVisibility(View.GONE);
	}

	public static InstallerDialog newInstance(int id) {
		InstallerDialog fragment = new InstallerDialog();
		Bundle args = new Bundle();
		args.putInt(ARG_ID, id);
		fragment.setArguments(args);
		fragment.setCancelable(false);
		return fragment;
	}

	@Override
	public void onAttach(@NonNull Context context) {
		super.onAttach(context);
		AppListModel appListModel = new ViewModelProvider(requireActivity()).get(AppListModel.class);
		appRepository = appListModel.getAppRepository();
	}

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (savedInstanceState != null) {
			dismissAllowingStateLoss();
		}
	}

	@NonNull
	@Override
	public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
		binding = DialogInstallerBinding.inflate(LayoutInflater.from(getContext()));
		mDialog = new AlertDialog.Builder(requireActivity(), getTheme())
				.setView(binding.getRoot())
				.setTitle("Install?")
				.setMessage("")
				.setCancelable(false)
				.setPositiveButton(R.string.install, null)
				.setNegativeButton(android.R.string.cancel, null)
				.setNeutralButton(R.string.START_CMD, null)
				.create();
		return mDialog;
	}

	@Override
	public void onDestroyView() {
		super.onDestroyView();
		binding = null;
	}

	@Override
	public void onDestroy() {
		compositeDisposable.dispose();
		super.onDestroy();
		changed();
	}

	@Override
	public void onStart() {
		super.onStart();
		activeRef = new java.lang.ref.WeakReference<>(this);
		changed();
		try {
			// touches outside the dialog (phone keypad, soft keys) still reach the phone
			getDialog().getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
		} catch (Throwable ignored) {
		}
		ru.playsoftware.j2meloader.util.ScreenBounds.fill(getDialog());
		ru.playsoftware.j2meloader.util.NokiaStyle.apply(mDialog);
		if (installer != null) {
			return;
		}
		btnOk = mDialog.getButton(DialogInterface.BUTTON_POSITIVE);
		btnClose = mDialog.getButton(DialogInterface.BUTTON_NEGATIVE);
		btnRun = mDialog.getButton(DialogInterface.BUTTON_NEUTRAL);
		hideButtons();
		if (compact()) showCompact();
		Bundle args = requireArguments();
		Uri uri = args.getParcelable(ARG_URI);
		if (uri != null) {
			installApp(null, uri);
			return;
		}
		int id = args.getInt(ARG_ID);
		reinstallApp(id);
	}

	private void installApp(String path, Uri uri) {
		installer = new AppInstaller(path, uri, requireActivity().getApplication(), appRepository);
		btnClose.setOnClickListener(v -> {
			installer.deleteTemp();
			installer.clearCache();
			dismiss();
		});
		Disposable disposable = Single.create(installer::loadInfo)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void reinstallApp(int id) {
		installer = new AppInstaller(id, requireActivity().getApplication(), appRepository);
		btnClose.setOnClickListener(v -> {
			installer.deleteTemp();
			installer.clearCache();
			dismiss();
		});
		Disposable disposable = Single.create(installer::loadInfo)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	@SuppressLint("CheckResult")
	private void onPickFileResult(List<Uri> uris) {
		if (uris == null || uris.isEmpty()) {
			return;
		}
		Disposable disposable = installer.updateInfo(uris.get(0))
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void hideProgress() {
		binding.installationProgress.setVisibility(View.GONE);
		binding.installationStatus.setVisibility(View.GONE);
	}

	private void showProgress() {
		binding.installationProgress.setVisibility(View.VISIBLE);
		binding.installationStatus.setVisibility(View.VISIBLE);
	}

	private void hideButtons() {
		btnOk.setVisibility(View.GONE);
		btnClose.setVisibility(View.GONE);
		btnRun.setVisibility(View.GONE);
	}

	private void showButtons() {
		btnOk.setVisibility(View.VISIBLE);
		btnClose.setVisibility(View.VISIBLE);
	}

	private void convert() {
		Descriptor nd = installer.getNewDescriptor();
		SpannableStringBuilder info = nd.getInfo(requireActivity());
		mDialog.setMessage(info);
		mDialog.setTitle("Installing");
		binding.installationStatus.setText("Please wait...");
		showProgress();
		hideButtons();
		if (compact()) showCompact();
		Disposable disposable = Single.create(installer::install)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void alertConfirm(SpannableStringBuilder message,
							  View.OnClickListener positive) {
		hideProgress();
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		mDialog.setMessage(message);
		btnOk.setOnClickListener(positive);
		showButtons();
	}

	private void alertSelectJar(View.OnClickListener positive) {
		hideProgress();
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		mDialog.setMessage(getString(R.string.install_jar_needed));
		btnOk.setOnClickListener(positive);
		showButtons();
	}

	private void onProgress(@NonNull Integer status) {
		if (!isAdded()) {
			return;
		}
		changed();
		if (mDialog != null) {
			mDialog.getWindow().getDecorView().post(() -> {
				ru.playsoftware.j2meloader.util.ScreenBounds.fill(mDialog);
				ru.playsoftware.j2meloader.util.NokiaStyle.apply(mDialog);
			});
		}
		if (status == AppInstaller.STATUS_SUCCESS) {
			// No pop-up: just say "Installed" and highlight the game so OK opens it.
			AppItem app = installer.getExistsApp();
			android.content.Context ctx = requireContext().getApplicationContext();
			androidx.preference.PreferenceManager.getDefaultSharedPreferences(ctx).edit()
					.putString("pending_select", app.getPathExt()).putBoolean("installed_notice", true).apply();
			dismiss();
			return;
		}
		Descriptor nd = installer.getNewDescriptor();
		SpannableStringBuilder message;
		switch (status) {
			case AppInstaller.STATUS_NEW:
				if (installer.getJar() != null && compact()) {
					convert();
					return;
				}
				message = nd.getInfo(requireActivity());
				break;
			case AppInstaller.STATUS_OLDEST:
				message = new SpannableStringBuilder(getString(
						R.string.reinstall_older,
						nd.getVersion(),
						installer.getCurrentVersion()));
				break;
			case AppInstaller.STATUS_EQUAL:
				message = new SpannableStringBuilder(getString(R.string.reinstall));
				AppItem app = installer.getExistsApp();
				btnRun.setVisibility(View.VISIBLE);
				btnRun.setOnClickListener(v -> {
					installer.clearCache();
					installer.deleteTemp();
					Config.startApp(v.getContext(), app.getTitle(), app.getPathExt(), false);
					dismiss();
				});
				break;
			case AppInstaller.STATUS_NEWEST:
				message = new SpannableStringBuilder(getString(
						R.string.reinstall_newest,
						nd.getVersion(),
						installer.getCurrentVersion()));
				break;
			case AppInstaller.STATUS_UNMATCHED:
				SpannableStringBuilder info = installer.getManifest().getInfo(requireActivity());
				info.append(getString(R.string.install_jar_non_matched_jad));
				alertConfirm(info, v -> installApp(installer.getJar(), null));
				return;
			case AppInstaller.STATUS_NEED_JAD:
				alertSelectJar(v -> openFileLauncher.launch(null));
				return;
			default:
				throw new IllegalStateException("Unexpected value: " + status);
		}
		if (installer.getJar() == null) {
			message.append('\n').append(getString(R.string.warn_install_from_net));
		}
		Drawable drawable = Drawable.createFromPath(installer.getIconPath());
		if (drawable != null) mDialog.setIcon(drawable);
		mDialog.setTitle("Install " + nd.getName() + "?");
		btnOk.setText("Install");
		btnClose.setText("Cancel");
		mDialog.setCancelable(false);
		mDialog.setCanceledOnTouchOutside(false);
		mDialog.setMessage(message);
		btnOk.setOnClickListener(v -> convert());
		hideProgress();
		showButtons();
	}

	private void onError(Throwable e) {
		e.printStackTrace();
		installer.clearCache();
		installer.deleteTemp();
		if (!isAdded()) return;
		hideProgress();
		ru.playsoftware.j2meloader.util.ScreenToast.show(requireActivity(), "Installation failed: " + e.getMessage());
		dismissAllowingStateLoss();
	}
}
