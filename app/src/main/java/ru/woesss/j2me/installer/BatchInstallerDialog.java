/*
 *  Copyright 2020-2023 Yury Kharchenko
 *  Copyright 2026 Nikita Shakarun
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.databinding.DialogBatchInstallerBinding;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.ZipUtils;
import ru.woesss.j2me.jar.Descriptor;

public class BatchInstallerDialog extends DialogFragment {
	private static final int MAX_FAILED_LIST_SIZE = 10;

	// The URI list is handed over through this static holder instead of
	// fragment arguments: thousands of content URIs in a Bundle can exceed
	// the binder transaction buffer and crash with TransactionTooLargeException
	// when the activity state is saved (rotation, backgrounding).
	private static ArrayList<Uri> pendingUris;
	private static HashMap<Uri, String> pendingNames;
	private static HashMap<Uri, Long> pendingSizes;

	private final CompositeDisposable compositeDisposable = new CompositeDisposable();
	private final CompositeDisposable iconDisposables = new CompositeDisposable();
	private final List<Uri> uriQueue = new ArrayList<>();
	private final List<String> failedNames = new ArrayList<>();
	/** failure reason per failed name, parallel to failedNames */
	private final List<String> failedReasons = new ArrayList<>();
	private final Map<Uri, String> uriNames = new HashMap<>();
	/** live copy of the installed source keys, updated as installs succeed */
	private final Set<String> installedSrcKeys = new HashSet<>();
	/** base names of games installed by this run, to skip their JAD twins */
	private final Set<String> installedBases = new HashSet<>();
	private boolean started;
	private boolean cancelled;
	private boolean jarAttempted;
	private int total;
	/**
	 * Files consumed so far - every queue entry is counted exactly once,
	 * whether it was dropped by the dedup pre-pass, skipped as a JAD twin
	 * or stale key, pulled for processing, or grabbed as the JAR of a JAD.
	 * This is the progress numerator; {@link #installed}, {@link #skipped}
	 * and the failed list are outcome counters and may overlap with it
	 * (a processed file can later be skipped as an equal version).
	 */
	private int consumed;
	private int installed;
	private int skipped;
	private String currentSourceName;
	private Uri currentUri;
	private final Map<Uri, Long> uriSizes = new HashMap<>();

	private AppRepository appRepository;
	private Button btnClose;
	private AppInstaller installer;
	private AlertDialog mDialog;
	private File iconTmpFile;

	private DialogBatchInstallerBinding binding;

	public static BatchInstallerDialog newInstance(List<Uri> uris) {
		return newInstance(uris, null);
	}

	/**
	 * @param names optional pre-resolved display names (uri -&gt; file name),
	 *              e.g. collected during a folder scan, to avoid re-querying
	 *              ContentResolver for every file.
	 */
	public static BatchInstallerDialog newInstance(List<Uri> uris, @Nullable Map<Uri, String> names) {
		return newInstance(uris, names, null);
	}

	/**
	 * @param names optional pre-resolved display names (uri -&gt; file name),
	 *              e.g. collected during a folder scan, to avoid re-querying
	 *              ContentResolver for every file.
	 * @param sizes optional pre-resolved file sizes (uri -&gt; bytes), same idea.
	 */
	public static BatchInstallerDialog newInstance(List<Uri> uris, @Nullable Map<Uri, String> names,
	                                               @Nullable Map<Uri, Long> sizes) {
		pendingUris = new ArrayList<>(uris);
		pendingNames = names == null ? null : new HashMap<>(names);
		pendingSizes = sizes == null ? null : new HashMap<>(sizes);
		return new BatchInstallerDialog();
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
		setCancelable(false);
		if (savedInstanceState != null) {
			// the queue is not persisted, drop the recreated shell
			dismissAllowingStateLoss();
		}
	}

	@NonNull
	@Override
	public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
		binding = DialogBatchInstallerBinding.inflate(LayoutInflater.from(getContext()));
		mDialog = new AlertDialog.Builder(requireActivity(), getTheme())
				.setIcon(R.mipmap.ic_launcher)
				.setView(binding.getRoot())
				.setTitle("MIDlet installer")
				.setCancelable(false)
				.setNegativeButton(android.R.string.cancel, null)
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
		// Avoid crash when the dialog is dismissed while the dexer is running
		//compositeDisposable.dispose();
		iconDisposables.dispose();
		deleteIconTmp();
		super.onDestroy();
	}

	@Override
	public void onStart() {
		super.onStart();
		if (started) {
			return;
		}
		started = true;
		btnClose = mDialog.getButton(DialogInterface.BUTTON_NEGATIVE);
		// visible from the start as Cancel so the batch can be aborted midway
		btnClose.setOnClickListener(v -> cancelBatch());
		final ArrayList<Uri> uris = pendingUris;
		final HashMap<Uri, String> names = pendingNames;
		final HashMap<Uri, Long> sizes = pendingSizes;
		pendingUris = null;
		pendingNames = null;
		pendingSizes = null;
		if (uris == null || uris.isEmpty()) {
			// queue was lost (process death) - nothing to install
			dismissAllowingStateLoss();
			return;
		}
		total = uris.size();
		binding.installationProgress.setMax(total);
		binding.installationProgress.setProgress(0);
		updateCounters();
		final Context context = requireContext();
		// resolving display names and sizes for thousands of content URIs is
		// too slow for the UI thread
		Disposable disposable = Single.fromCallable(() -> {
			ScanData data = new ScanData();
			for (Uri uri : uris) {
				String name = names != null ? names.get(uri) : null;
				if (name == null) {
					name = FileUtils.getDisplayName(context, uri);
				}
				Long size = sizes != null ? sizes.get(uri) : null;
				data.names.put(uri, name);
				data.sizes.put(uri, size != null ? size : FileUtils.getFileSize(context, uri));
			}
			// single indexed DB read: keys of everything already installed
			try {
				data.srcKeys = appRepository.getSrcNames();
			} catch (Exception e) {
				data.srcKeys = new ArrayList<>();
			}
			return data;
		})
				.subscribeOn(Schedulers.io())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(data -> {
					uriNames.putAll(data.names);
					uriSizes.putAll(data.sizes);
					startWithDedup(uris, data.sizes, data.srcKeys);
				}, t -> {
					// metadata resolution failed: fall back to installing all
					uriQueue.addAll(uris);
					for (Uri uri : uris) {
						String name = names != null ? names.get(uri) : null;
						uriNames.put(uri, name != null ? name : "");
					}
					nextFile();
				});
		compositeDisposable.add(disposable);
	}

	private static final class ScanData {
		final HashMap<Uri, String> names = new HashMap<>();
		final HashMap<Uri, Long> sizes = new HashMap<>();
		List<String> srcKeys;
	}

	/** aborts the whole batch on user request */
	private void cancelBatch() {
		if (cancelled) {
			return;
		}
		cancelled = true;
		compositeDisposable.clear();
		iconDisposables.clear();
		showMessage(buildSummary(
				getString(R.string.batch_cancelled, installed, skipped)));
	}

	/**
	 * Disposing the install disposable only detaches the observer: the
	 * computation thread keeps running briefly inside
	 * {@link AppInstaller#install}. No waiting is needed here - the
	 * installer guards itself: it checks {@code emitter.isDisposed()} at
	 * every exit path (including right before touching the real app dir)
	 * and uses a uniquely named temp dir per install, so a zombie thread
	 * can neither raise an undeliverable error nor interfere with a newly
	 * started install's files.
	 */

	/** common tail for the finish and cancel summaries */
	private SpannableStringBuilder buildSummary(String headline) {
		SpannableStringBuilder message = new SpannableStringBuilder(headline);
		if (!failedNames.isEmpty()) {
			message.append('\n');
			message.append(getString(R.string.install_multiple_failed, failedNames.size()));
			int count = Math.min(failedNames.size(), MAX_FAILED_LIST_SIZE);
			for (int i = 0; i < count; i++) {
				message.append('\n').append(failedNames.get(i))
						.append(" — ").append(failedReasons.get(i));
			}
			if (failedNames.size() > count) {
				message.append('\n').append(getString(R.string.install_multiple_more,
						failedNames.size() - count));
			}
		}
		return message;
	}

	/**
	 * Filters out files that were already installed from the very same source
	 * (same base file name + same JAR size): one indexed DB read fills an
	 * in-memory key set, every queue entry is then matched in O(1) without
	 * opening or parsing the file at all.
	 */
	private void startWithDedup(List<Uri> uris, Map<Uri, Long> sizes, List<String> keys) {
		Set<String> srcKeys = keys != null ? new HashSet<>(keys) : new HashSet<>();
		installedSrcKeys.clear();
		installedSrcKeys.addAll(srcKeys);
		Set<String> skippedBases = new HashSet<>();
		for (Uri uri : uris) {
			if (cancelled) {
				return;
			}
			String name = uriNames.get(uri);
			if (name == null) {
				uriQueue.add(uri);
				continue;
			}
			String lower = name.toLowerCase();
			// a JAD whose same-named JAR was just skipped is its pair: skip too
			if (lower.endsWith(".jad")) {
				String base = lower.substring(0, lower.length() - 4);
				if (skippedBases.contains(base)) {
					skipped++;
					consumed++;
					continue;
				}
			}
			long size = sizes.get(uri) != null ? sizes.get(uri) : -1;
			if (srcKeys.contains(AppInstaller.srcKey(name, size))) {
				skipped++;
				consumed++;
				if (lower.endsWith(".jar")) {
					skippedBases.add(lower.substring(0, lower.length() - 4));
				}
				continue;
			}
			uriQueue.add(uri);
		}
		updateCounters();
		nextFile();
	}

	private void nextFile() {
		if (cancelled) {
			return;
		}
		if (uriQueue.isEmpty()) {
			onFinished();
			return;
		}
		if (installer != null) {
			installer.clearCache();
		}
		deleteIconTmp();
		Uri uri = uriQueue.remove(0);
		currentUri = uri;
		// duplicates within this very queue (or just installed by this run)
		String name = uriNames.get(uri);
		if (name != null) {
			String lower = name.toLowerCase();
			if (lower.endsWith(".jad") && installedBases.contains(
					lower.substring(0, lower.length() - 4))) {
				skipped++;
				consumed++;
				updateCounters();
				nextFile();
				return;
			}
			if (!installedSrcKeys.isEmpty()) {
				Long size = uriSizes.get(uri);
				if (installedSrcKeys.contains(AppInstaller.srcKey(name, size != null ? size : -1))) {
					skipped++;
					consumed++;
					updateCounters();
					nextFile();
					return;
				}
			}
		}
		consumed++;
		jarAttempted = false;
		currentSourceName = uriNames.get(uri);
		binding.installationFile.setText(currentSourceName);
		// reset to placeholder while the new icon is being extracted
		binding.installationIcon.setImageResource(R.mipmap.ic_launcher);
		binding.installationStatus.setText(R.string.batch_status_parsing);
		advanceProgress();
		installer = new AppInstaller(null, uri, currentSourceName,
				requireActivity().getApplication(), appRepository);
		Disposable disposable = Single.create(installer::loadInfo)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	private void onProgress(@NonNull Integer status) {
		if (cancelled || !isAdded()) {
			return;
		}
		switch (status) {
			case AppInstaller.STATUS_SUCCESS:
				installed++;
				rememberInstalledKey();
				showInstalledIcon();
				updateCounters();
				nextFile();
				return;
			case AppInstaller.STATUS_NEW:
			case AppInstaller.STATUS_NEWEST:
				convert();
				return;
			case AppInstaller.STATUS_EQUAL:
			case AppInstaller.STATUS_OLDEST: {
				// already installed with the same or a newer version:
				// re-dexing would be pointless - record the source key
				// (backfilling rows installed before the key existed) and skip
				AppItem existing = installer.getExistsApp();
				Long size = uriSizes.get(currentUri);
				String key = currentSourceName != null
						? AppInstaller.srcKey(currentSourceName, size != null ? size : -1)
						: null;
				if (key != null) {
					installedSrcKeys.add(key);
					if (existing != null && existing.getSrcName() == null) {
						existing.setSrcName(key);
						appRepository.update(existing);
					}
				}
				skipped++;
				showInstalledIcon();
				updateCounters();
				nextFile();
				return;
			}
			default:
				if ((status == AppInstaller.STATUS_NEED_JAD || status == AppInstaller.STATUS_UNMATCHED)
						&& installFromSelectedJar()) {
					return;
				}
				// NEED_JAD reaches here only when no matching JAR exists in the queue
				String reason = status == AppInstaller.STATUS_NEED_JAD
						? getString(R.string.batch_fail_reason_jar_missing)
						: getString(R.string.batch_fail_reason_status);
				failCurrentFile(reason);
		}
	}

	private boolean installFromSelectedJar() {
		if (jarAttempted) {
			return false;
		}
		jarAttempted = true;
		Uri jar = findSelectedJar();
		if (jar == null) {
			return false;
		}
		// the JAR is consumed by this JAD: count it once here so it never
		// goes through nextFile's counter again
		if (uriQueue.remove(jar)) {
			consumed++;
		}
		Disposable disposable = installer.updateInfo(jar)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
		return true;
	}

	@Nullable
	private Uri findSelectedJar() {
		Descriptor nd = installer.getNewDescriptor();
		if (nd == null) {
			return null;
		}
		Set<String> candidates = new HashSet<>();
		String jarUrl = nd.getJarUrl();
		if (jarUrl != null) {
			int i = Math.max(jarUrl.lastIndexOf('/'), jarUrl.lastIndexOf('\\'));
			candidates.add(jarUrl.substring(i + 1).toLowerCase());
		}
		String current = currentSourceName.toLowerCase();
		int dot = current.lastIndexOf('.');
		if (dot > 0) {
			candidates.add(current.substring(0, dot) + ".jar");
		}
		Uri processedUri = null;
		for (Map.Entry<Uri, String> entry : uriNames.entrySet()) {
			String name = entry.getValue().toLowerCase();
			if (!name.endsWith(".jar") || !candidates.contains(name)) {
				continue;
			}
			Uri uri = entry.getKey();
			if (uriQueue.contains(uri)) {
				return uri;
			}
			if (processedUri == null) {
				processedUri = uri;
			}
		}
		return processedUri;
	}

	private void convert() {
		if (installer.getJar() == null) {
			binding.installationStatus.setText(getString(R.string.warn_install_from_net));
		} else {
			binding.installationStatus.setText(R.string.batch_status_converting);
		}
		extractIconAsync();
		Disposable disposable = Single.<Integer>create(installer::install)
				.subscribeOn(Schedulers.computation())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(this::onProgress, this::onError);
		compositeDisposable.add(disposable);
	}

	/**
	 * Extracts the icon from the local JAR on a background thread while the
	 * dex converter is busy on the computation pool, then shows it. Cheap
	 * (one small zip entry) and fully parallel to the real work.
	 */
	private void extractIconAsync() {
		final Descriptor nd = installer.getNewDescriptor();
		final String jarPath = installer.getJar();
		if (nd == null || jarPath == null) {
			return;
		}
		final File jar = new File(jarPath);
		if (!jar.isFile()) {
			return;
		}
		final String iconEntry;
		try {
			iconEntry = nd.getIcon();
		} catch (Exception e) {
			return;
		}
		if (iconEntry == null || iconEntry.isEmpty()) {
			return;
		}
		final File tmp = new File(requireContext().getCacheDir(),
				"batch_icon_" + System.currentTimeMillis());
		iconTmpFile = tmp;
		Disposable disposable = Single.fromCallable(() -> {
			ZipUtils.unzipEntry(jar, iconEntry, tmp);
			return tmp.isFile() ? tmp : null;
		})
				.subscribeOn(Schedulers.io())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(file -> {
					if (cancelled || !isAdded() || binding == null) {
						return;
					}
					if (file != null && file.length() > 0) {
						Drawable drawable = Drawable.createFromPath(file.getAbsolutePath());
						if (drawable != null) {
							binding.installationIcon.setImageDrawable(drawable);
						}
					}
					deleteIconTmp();
				}, t -> deleteIconTmp());
		iconDisposables.add(disposable);
	}

	/** after conversion the extracted icon is available at its final location */
	private void showInstalledIcon() {
		if (installer == null) {
			return;
		}
		String path = installer.getIconPath();
		if (path != null) {
			File file = new File(path);
			if (file.isFile()) {
				Drawable drawable = Drawable.createFromPath(path);
				if (drawable != null) {
					binding.installationIcon.setImageDrawable(drawable);
					return;
				}
			}
		}
		binding.installationIcon.setImageResource(R.mipmap.ic_launcher);
	}

	private void deleteIconTmp() {
		if (iconTmpFile != null) {
			//noinspection ResultOfMethodCallIgnored
			iconTmpFile.delete();
			iconTmpFile = null;
		}
	}

	private void advanceProgress() {
		// "consumed" counts every queue entry exactly once, so it can never
		// exceed total; the outcome counters (installed / skipped / failed)
		// overlap with it by design and must not be summed into the progress
		int done = Math.min(consumed, total);
		binding.installationProgress.setProgress(done);
		// compact numeric form: the long localized sentence would overflow
		// the 24sp counter line and get ellipsized
		binding.installationCounter.setText(getString(R.string.install_multiple_counter,
				done, total));
	}

	private void updateCounters() {
		binding.installationInstalled.setText(
				getString(R.string.batch_installed_count, installed));
		binding.installationSkipped.setText(
				getString(R.string.batch_skipped_count, skipped));
		// always visible: users expect a stable three-column counter row
		binding.installationFailed.setVisibility(View.VISIBLE);
		binding.installationFailed.setText(
				getString(R.string.batch_failed_count, failedNames.size()));
	}

	/** keeps the dedup set in sync with what this run has just installed */
	private void rememberInstalledKey() {
		String key = installer != null ? installer.getRecordedSrcKey() : null;
		if (key != null) {
			installedSrcKeys.add(key);
			int bar = key.lastIndexOf('|');
			if (bar > 0) {
				installedBases.add(key.substring(0, bar));
			}
		}
	}

	private void failCurrentFile(String reason) {
		addFailedName(reason);
		updateCounters();
		installer.deleteTemp();
		installer.clearCache();
		nextFile();
	}

	private void addFailedName(String reason) {
		String name = currentSourceName;
		Descriptor nd = installer != null ? installer.getNewDescriptor() : null;
		if (nd != null && nd.getName() != null && !nd.getName().isEmpty()) {
			name = nd.getName();
		}
		failedNames.add(name);
		failedReasons.add(reason);
	}

	private void onError(Throwable e) {
		e.printStackTrace();
		if (installer != null) {
			installer.deleteTemp();
			installer.clearCache();
		}
		if (cancelled || !isAdded()) {
			return;
		}
		// keep the root cause: ConverterException carries a readable message,
		// anything else falls back to the class name
		String reason = e instanceof ConverterException && e.getMessage() != null
				? e.getMessage()
				: e.getClass().getSimpleName();
		addFailedName(reason);
		updateCounters();
		nextFile();
	}

	private void onFinished() {
		SpannableStringBuilder message = new SpannableStringBuilder(
				getString(R.string.install_multiple_done, installed));
		if (skipped > 0) {
			message.append('\n');
			message.append(getString(R.string.install_multiple_skipped, skipped));
		}
		if (!failedNames.isEmpty()) {
			message.append('\n');
			message.append(getString(R.string.install_multiple_failed, failedNames.size()));
			int count = Math.min(failedNames.size(), MAX_FAILED_LIST_SIZE);
			for (int i = 0; i < count; i++) {
				message.append('\n').append(failedNames.get(i))
						.append(" — ").append(failedReasons.get(i));
			}
			if (failedNames.size() > count) {
				message.append('\n').append(getString(R.string.install_multiple_more,
						failedNames.size() - count));
			}
		}
		showMessage(message);
	}

	private void showMessage(SpannableStringBuilder message) {
		// hide the progress views and show the summary in their place
		binding.installationIcon.setVisibility(View.GONE);
		binding.installationFile.setVisibility(View.GONE);
		binding.installationCounter.setVisibility(View.GONE);
		binding.installationProgress.setVisibility(View.GONE);
		binding.installationStatus.setVisibility(View.GONE);
		binding.installationInstalled.setVisibility(View.GONE);
		binding.installationSkipped.setVisibility(View.GONE);
		binding.installationFailed.setVisibility(View.GONE);
		binding.summaryText.setVisibility(View.VISIBLE);
		binding.summaryText.setText(message);
		btnClose.setText(R.string.close);
		btnClose.setVisibility(View.VISIBLE);
		btnClose.setOnClickListener(v -> dismiss());
	}
}
