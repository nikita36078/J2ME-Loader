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
import static ru.playsoftware.j2meloader.util.Constants.PREF_CATEGORY_DIMENSION;
import static ru.playsoftware.j2meloader.util.Constants.PREF_LAST_PATH;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDiskIOException;
import android.provider.DocumentsContract;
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
import androidx.activity.result.contract.ActivityResultContracts;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ConfigActivity;
import ru.playsoftware.j2meloader.config.ProfilesActivity;
import ru.playsoftware.j2meloader.databinding.FragmentAppsListBinding;
import ru.playsoftware.j2meloader.info.AboutDialogFragment;
import ru.playsoftware.j2meloader.info.HelpDialogFragment;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.util.AppUtils;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.LogUtils;
import ru.playsoftware.j2meloader.util.PickDirResultContract;
import ru.woesss.j2me.installer.BatchInstallerDialog;
import ru.woesss.j2me.installer.InstallerDialog;

public class AppsListFragment extends Fragment implements MenuProvider {
	private static final String TAG = AppsListFragment.class.getSimpleName();

	private final ActivityResultLauncher<String> openFileLauncher = registerForActivityResult(
			FileUtils.getFilePicker(),
			this::onPickFileResult);
	private final ActivityResultLauncher<String> openDirLauncher = registerForActivityResult(
			new PickDirResultContract(),
			this::onPickDirResult);
	private final ActivityResultLauncher<Uri> openTreeLauncher = registerForActivityResult(
			new ActivityResultContracts.OpenDocumentTree(),
			this::onPickTreeResult);
	private final AppsListAdapter adapter = new AppsListAdapter(this);
	private CategoryAdapter categoryAdapter;
	private DashboardAdapter dashboardAdapter;
	private List<AppItem> currentItems = new ArrayList<>();
	private CharSequence lastConstraint = "";
	private Uri appUri;
	private SharedPreferences preferences;
	private AppRepository appRepository;
	private Disposable searchViewDisposable;
	private GridLayoutManager layoutManager;
	private FragmentAppsListBinding binding;
	private DividerItemDecoration itemDecoration;
	private final CompositeDisposable compositeDisposable = new CompositeDisposable();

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

	@Override
	public void onResume() {
		super.onResume();
		// playtime stats are written asynchronously by the ':midlet' process;
		// refresh now and once more shortly after, so the write has a chance
		// to land before the second query runs
		if (appRepository != null) {
			appRepository.refresh();
			binding.getRoot().postDelayed(() -> {
				if (appRepository != null && isResumed()) {
					appRepository.refresh();
				}
			}, 800);
		}
	}

	@Override
	public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
		MenuHost menuHost = requireActivity();
		menuHost.addMenuProvider(this, getViewLifecycleOwner());

		adapter.setEmptyView(binding.empty);
		int viewType = preferences.getInt(PREF_APPS_VIEW, AppsListAdapter.LAYOUT_TYPE_GRID);
		applyViewType(viewType);
		binding.floatingActionButton.setOnClickListener(v -> showInstallChooser());
	}

	/** shows the install source chooser: a single file or a whole folder scan */
	private void showInstallChooser() {
		new AlertDialog.Builder(requireContext())
				.setTitle(R.string.install)
				.setItems(new CharSequence[]{
								getString(R.string.install_single_file),
								getString(R.string.action_install_folder)},
						(d, which) -> {
							if (which == 0) {
								startInstallFile();
							} else {
								startInstallFolder();
							}
						})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	/** opens the file picker for a single JAR/JAD */
	private void startInstallFile() {
		String path = preferences.getString(PREF_LAST_PATH, null);
		if (path == null) {
			File dir = Environment.getExternalStorageDirectory();
			if (dir.canRead()) {
				path = dir.getAbsolutePath();
			}
		}
		try {
			openFileLauncher.launch(path);
		} catch (ActivityNotFoundException e) {
			Toast.makeText(getContext(), R.string.error_no_picker, Toast.LENGTH_SHORT).show();
			e.printStackTrace();
		}
	}

	/** opens the folder picker, then batch-installs every game file inside */
	private void startInstallFolder() {
		if (FileUtils.isExternalStorageLegacy()) {
			// direct File scanning is allowed on legacy storage
			String path = preferences.getString(PREF_LAST_PATH, null);
			if (path == null) {
				File dir = Environment.getExternalStorageDirectory();
				if (dir.canRead()) {
					path = dir.getAbsolutePath();
				}
			}
			try {
				openDirLauncher.launch(path);
			} catch (ActivityNotFoundException e) {
				Toast.makeText(getContext(), R.string.error_no_picker, Toast.LENGTH_SHORT).show();
				e.printStackTrace();
			}
		} else {
			// scoped storage: SAF document tree
			openTreeLauncher.launch(null);
		}
	}

	/**
	 * Switches between the three list views: list, grid and category browsing.
	 * The chosen view is persisted, so the app reopens in the same view.
	 */
	private void applyViewType(int viewType) {
		RecyclerView rv = binding.list;
		if (viewType == AppsListAdapter.LAYOUT_TYPE_DASHBOARD) {
			if (dashboardAdapter == null) {
				dashboardAdapter = new DashboardAdapter(this);
			}
			dashboardAdapter.setItems(currentItems);
			loadHeatmap();
			if (itemDecoration != null) {
				rv.removeItemDecoration(itemDecoration);
			}
			layoutManager = null;
			rv.setLayoutManager(new LinearLayoutManager(requireContext()));
			rv.setAdapter(dashboardAdapter);
			// the dashboard always has content (the stats block), so the
			// shared empty view must not linger from another view's filter
			binding.empty.setVisibility(View.GONE);
			binding.categoryChips.setVisibility(View.GONE);
		} else if (viewType == AppsListAdapter.LAYOUT_TYPE_CATEGORY) {
			if (categoryAdapter == null) {
				categoryAdapter = new CategoryAdapter(this,
						preferences.getInt(PREF_CATEGORY_DIMENSION, CategoryAdapter.DIM_VENDOR));
				categoryAdapter.setEmptyView(binding.empty);
				categoryAdapter.setItems(currentItems);
				categoryAdapter.setConstraint(lastConstraint);
			} else {
				// re-sync the shared empty view: it may still be left visible
				// by the other adapter's last filter result
				categoryAdapter.setItems(currentItems);
			}
			if (itemDecoration != null) {
				rv.removeItemDecoration(itemDecoration);
			}
			layoutManager = null;
			rv.setLayoutManager(new LinearLayoutManager(requireContext()));
			rv.setAdapter(categoryAdapter);
			updateChips();
			binding.categoryChips.setVisibility(View.VISIBLE);
		} else {
			int spanCount;
			if (viewType == AppsListAdapter.LAYOUT_TYPE_GRID) {
				spanCount = getResources().getConfiguration().screenWidthDp / 90;
				if (itemDecoration != null) {
					rv.removeItemDecoration(itemDecoration);
				}
			} else {
				spanCount = 1;
				if (itemDecoration == null) {
					itemDecoration = new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL);
				}
				rv.addItemDecoration(itemDecoration);
			}
			adapter.setLayout(viewType);
			if (layoutManager == null) {
				layoutManager = new GridLayoutManager(requireContext(), spanCount);
				requireActivity().addOnConfigurationChangedListener(configuration -> {
					if (layoutManager != null
							&& adapter.getItemViewType(0) == AppsListAdapter.LAYOUT_TYPE_GRID) {
						layoutManager.setSpanCount(configuration.screenWidthDp / 90);
					}
				});
			} else {
				layoutManager.setSpanCount(spanCount);
			}
			rv.setLayoutManager(layoutManager);
			rv.setAdapter(adapter);
			binding.categoryChips.setVisibility(View.GONE);
			// re-run the filter so publishResults() re-evaluates the shared
			// empty view, which the category adapter may have left visible
			adapter.setItems(currentItems);
		}
	}

	/**
	 * Loads the per-day play totals for the dashboard activity heatmap
	 * (last HeatmapView.WEEKS weeks) and feeds them to the adapter.
	 */
	private void loadHeatmap() {
		if (dashboardAdapter == null || appRepository == null) {
			return;
		}
		long sinceDay = ru.playsoftware.j2meloader.appsdb.StatsDaily.epochDay(
				System.currentTimeMillis()) - HeatmapView.WEEKS * 7L;
		compositeDisposable.add(appRepository.getStatsDaily(sinceDay)
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(rows -> {
					if (dashboardAdapter != null) {
						dashboardAdapter.setHeatmapData(rows);
					}
				}, throwable -> Log.w(TAG, "heatmap load failed", throwable)));
	}

	private void updateChips() {
		if (categoryAdapter == null) {
			return;
		}
		int dim = categoryAdapter.getDimension();
		styleChip(binding.chipFavorite, dim == CategoryAdapter.DIM_FAVORITE);
		styleChip(binding.chipVendor, dim == CategoryAdapter.DIM_VENDOR);
		styleChip(binding.chipSize, dim == CategoryAdapter.DIM_SIZE);
		styleChip(binding.chipPlay, dim == CategoryAdapter.DIM_PLAY);
		binding.chipFavorite.setOnClickListener(v -> setDimension(CategoryAdapter.DIM_FAVORITE));
		binding.chipVendor.setOnClickListener(v -> setDimension(CategoryAdapter.DIM_VENDOR));
		binding.chipSize.setOnClickListener(v -> setDimension(CategoryAdapter.DIM_SIZE));
		binding.chipPlay.setOnClickListener(v -> setDimension(CategoryAdapter.DIM_PLAY));
	}

	private void styleChip(TextView chip, boolean selected) {
		chip.setBackgroundResource(selected
				? R.drawable.category_chip_selected : R.drawable.category_chip_normal);
		if (selected) {
			chip.setTextColor(0xFFFFFFFF);
			return;
		}
		// textColorSecondary is a theme attr whose TypedValue.data is a
		// reference, not a raw color - resolve its resource id first,
		// ContextCompat.getColor(tv.data) would throw Resources$NotFoundException
		android.util.TypedValue tv = new android.util.TypedValue();
		requireContext().getTheme().resolveAttribute(
				android.R.attr.textColorSecondary, tv, true);
		int res = tv.resourceId != 0 ? tv.resourceId : android.R.color.darker_gray;
		chip.setTextColor(androidx.appcompat.content.res.AppCompatResources.getColorStateList(
				requireContext(), res));
	}

	private void setDimension(int dimension) {
		if (categoryAdapter == null || categoryAdapter.getDimension() == dimension) {
			return;
		}
		categoryAdapter.setDimension(dimension);
		preferences.edit().putInt(PREF_CATEGORY_DIMENSION, dimension).apply();
		updateChips();
	}

	private void alertDbError(Throwable throwable) {
		Activity activity = getActivity();
		if (activity == null) {
			Log.e(TAG, "Db error detected", throwable);
			return;
		}
		if (throwable instanceof SQLiteDiskIOException) {
			Toast.makeText(activity, R.string.error_disk_io, Toast.LENGTH_SHORT).show();
		} else {
			String msg = activity.getString(R.string.error) + ": " + throwable.getMessage();
			Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
		}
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

	private void onPickDirResult(Uri dirUri) {
		if (dirUri == null) {
			return;
		}
		String path = dirUri.getPath();
		if (path == null) {
			return;
		}
		preferences.edit().putString(PREF_LAST_PATH, path).apply();
		File dir = new File(path);
		if (!dir.isDirectory()) {
			Toast.makeText(requireActivity(), R.string.scan_folder_failed, Toast.LENGTH_SHORT).show();
			return;
		}
		// legacy storage only: direct File access is allowed there
		Map<Uri, String> names = new HashMap<>();
		Map<Uri, Long> sizes = new HashMap<>();
		List<Uri> found = scanFolder(dir, names, sizes);
		showScanResult(found, names, sizes);
	}

	private void onPickTreeResult(Uri treeUri) {
		if (treeUri == null) {
			return;
		}
		FragmentActivity activity = requireActivity();
		// keep read access to the whole selected tree
		try {
			activity.getContentResolver().takePersistableUriPermission(treeUri,
					Intent.FLAG_GRANT_READ_URI_PERMISSION);
		} catch (SecurityException ignored) {
			// transient grant is still enough for this scan
		}
		preferences.edit().putString(PREF_LAST_PATH,
				DocumentsContract.getTreeDocumentId(treeUri)).apply();
		// scanning a big tree must not block the UI thread
		android.app.ProgressDialog pd = new android.app.ProgressDialog(activity);
		pd.setTitle(getString(R.string.action_install_folder));
		pd.setMessage(getString(R.string.converting_wait));
		pd.show();
		Disposable disposable = Single.fromCallable(() -> scanTree(activity, treeUri))
				.subscribeOn(Schedulers.io())
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(result -> {
					pd.dismiss();
					showScanResult(result.uris, result.names, result.sizes);
				}, t -> {
					pd.dismiss();
					Log.e(TAG, "scanTree failed", t);
					Toast.makeText(activity, R.string.error + ": " + t.getMessage(),
							Toast.LENGTH_SHORT).show();
				});
		compositeDisposable.add(disposable);
	}

	private void showScanResult(@NonNull List<Uri> found, @Nullable Map<Uri, String> names) {
		showScanResult(found, names, null);
	}

	private void showScanResult(@NonNull List<Uri> found, @Nullable Map<Uri, String> names,
								@Nullable Map<Uri, Long> sizes) {
		if (found.isEmpty()) {
			Toast.makeText(requireActivity(), R.string.scan_folder_failed, Toast.LENGTH_SHORT).show();
			return;
		}
		BatchInstallerDialog.newInstance(found, names, sizes).show(getParentFragmentManager(), "installer");
	}

	/**
	 * Recursively collects all .jar/.jad/.kjx files under {@code dir}
	 * (JAR before JAD of the same base name, so batch install can pair them).
	 * Names and sizes are captured for free for the dedup pre-filter.
	 */
	@NonNull
	private static List<Uri> scanFolder(@NonNull File dir,
										@NonNull Map<Uri, String> names,
										@NonNull Map<Uri, Long> sizes) {
		List<File> jars = new ArrayList<>();
		List<File> others = new ArrayList<>();
		collectGameFiles(dir, jars, others);
		List<Uri> result = new ArrayList<>(jars.size() + others.size());
		for (File f : jars) {
			Uri uri = Uri.fromFile(f);
			names.put(uri, f.getName());
			sizes.put(uri, f.length());
			result.add(uri);
		}
		for (File f : others) {
			Uri uri = Uri.fromFile(f);
			names.put(uri, f.getName());
			sizes.put(uri, f.length());
			result.add(uri);
		}
		return result;
	}

	private static void collectGameFiles(@NonNull File dir,
										@NonNull List<File> jars,
										@NonNull List<File> others) {
		File[] files = dir.listFiles();
		if (files == null) {
			return;
		}
		for (File f : files) {
			String name = f.getName();
			if (f.isDirectory()) {
				if (!name.startsWith(".") && !name.equals("Android")) {
					collectGameFiles(f, jars, others);
				}
			} else if (name.toLowerCase().endsWith(".jar")) {
				jars.add(f);
			} else if (name.toLowerCase().endsWith(".jad") || name.toLowerCase().endsWith(".kjx")) {
				others.add(f);
			}
		}
	}

	private static final int MAX_TREE_DEPTH = 12;
	private static final int MAX_TREE_FILES = 20000;

	/**
	 * SAF counterpart of {@link #scanFolder(File)}: walks a document tree
	 * (ACTION_OPEN_DOCUMENT_TREE result) and returns content URIs, JARs first.
	 * Display names are collected along the way - re-querying ContentResolver
	 * per file in the installer would be far too slow for thousands of games.
	 */
	@NonNull
	private static ScanResult scanTree(@NonNull Context context, @NonNull Uri treeUri) {
		List<Uri> jars = new ArrayList<>();
		List<Uri> others = new ArrayList<>();
		Map<Uri, String> names = new HashMap<>();
		Map<Uri, Long> sizes = new HashMap<>();
		String rootId = DocumentsContract.getTreeDocumentId(treeUri);
		walkTree(context, treeUri, rootId, 0, jars, others, names, sizes);
		ScanResult result = new ScanResult();
		result.uris = new ArrayList<>(jars.size() + others.size());
		result.uris.addAll(jars);
		result.uris.addAll(others);
		result.names = names;
		result.sizes = sizes;
		return result;
	}

	private static final class ScanResult {
		List<Uri> uris;
		Map<Uri, String> names;
		Map<Uri, Long> sizes;
	}

	private static void walkTree(@NonNull Context context, @NonNull Uri treeUri,
								 @NonNull String parentDocId, int depth,
								 @NonNull List<Uri> jars, @NonNull List<Uri> others,
								 @NonNull Map<Uri, String> names, @NonNull Map<Uri, Long> sizes) {
		if (depth > MAX_TREE_DEPTH || jars.size() + others.size() >= MAX_TREE_FILES) {
			return;
		}
		Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
		String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
				DocumentsContract.Document.COLUMN_DISPLAY_NAME,
				DocumentsContract.Document.COLUMN_MIME_TYPE,
				DocumentsContract.Document.COLUMN_SIZE};
		try (Cursor c = context.getContentResolver().query(childrenUri, projection, null, null, null)) {
			if (c == null) {
				return;
			}
			while (c.moveToNext()) {
				if (jars.size() + others.size() >= MAX_TREE_FILES) {
					return;
				}
				String docId = c.getString(0);
				String name = c.getString(1);
				String mime = c.getString(2);
				if (name == null) {
					continue;
				}
				if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
					if (!name.startsWith(".") && !name.equals("Android")) {
						walkTree(context, treeUri, docId, depth + 1, jars, others, names, sizes);
					}
				} else {
					String lower = name.toLowerCase();
					Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
					if (lower.endsWith(".jar")) {
						jars.add(docUri);
						names.put(docUri, name);
						sizes.put(docUri, c.isNull(3) ? -1 : c.getLong(3));
					} else if (lower.endsWith(".jad") || lower.endsWith(".kjx")) {
						others.add(docUri);
						names.put(docUri, name);
						sizes.put(docUri, c.isNull(3) ? -1 : c.getLong(3));
					}
				}
			}
		}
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
						Toast.makeText(getActivity(), R.string.error, Toast.LENGTH_SHORT).show();
					} else {
						item.setTitle(title);
						appRepository.update(item);
					}
				})
				.setNegativeButton(android.R.string.cancel, null);
		builder.show();
	}

	private void alertDelete(AppItem item) {
		AlertDialog.Builder builder = new AlertDialog.Builder(requireActivity())
				.setTitle(android.R.string.dialog_alert_title)
				.setMessage(R.string.message_delete)
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> {
					AppUtils.deleteApp(item);
					appRepository.delete(item);
				})
				.setNegativeButton(android.R.string.cancel, null);
		builder.show();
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
		menu.findItem(R.id.action_context_favorite)
				.setTitle(appItem.isFavorite()
						? R.string.action_context_unfavorite
						: R.string.action_context_favorite);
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
		} else if (itemId == R.id.action_context_favorite) {
			appRepository.setFavorite(appItem.getId(), !appItem.isFavorite());
		} else if (itemId == R.id.action_context_rename) {
			alertRename(appItem);
		} else if (itemId == R.id.action_context_settings) {
			Config.startApp(requireActivity(), appItem.getTitle(), appItem.getPathExt(), true);
		} else if (itemId == R.id.action_context_reinstall) {
			InstallerDialog.newInstance(appItem.getId()).show(getParentFragmentManager(), "installer");
		} else if (itemId == R.id.action_context_delete) {
			alertDelete(appItem);
		} else {
			return super.onContextItemSelected(item);
		}
		return true;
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
				.subscribe(charSequence -> {
					lastConstraint = charSequence;
					if (isDashboardViewActive()) {
						// the dashboard is a fixed aggregate view: search is a no-op
						return;
					}
					if (isCategoryViewActive()) {
						categoryAdapter.setConstraint(charSequence);
					} else {
						adapter.getFilter().filter(charSequence);
					}
				});
		int type = preferences.getInt(PREF_APPS_VIEW, AppsListAdapter.LAYOUT_TYPE_GRID);
		menu.findItem(R.id.action_view).setIcon(nextViewIcon(type));
	}

	private boolean isCategoryViewActive() {
		return categoryAdapter != null && binding.list.getAdapter() == categoryAdapter;
	}

	private boolean isDashboardViewActive() {
		return dashboardAdapter != null && binding.list.getAdapter() == dashboardAdapter;
	}

	/** icon shows the next view in the cycle: list → grid → category → dashboard */
	private static int nextViewIcon(int currentType) {
		int next = (currentType + 1) % 4;
		switch (next) {
			case AppsListAdapter.LAYOUT_TYPE_GRID:
				return R.drawable.ic_action_apps_view_list;
			case AppsListAdapter.LAYOUT_TYPE_CATEGORY:
				return R.drawable.ic_action_apps_view_grid;
			case AppsListAdapter.LAYOUT_TYPE_DASHBOARD:
				return R.drawable.ic_action_apps_view_category;
			default:
				return R.drawable.ic_action_apps_view_dashboard;
		}
	}

	@SuppressLint("NotifyDataSetChanged")
	@Override
	public boolean onMenuItemSelected(MenuItem item) {
		FragmentActivity activity = requireActivity();
		int itemId = item.getItemId();
		if (itemId == R.id.action_about) {
			AboutDialogFragment aboutDialogFragment = new AboutDialogFragment();
			aboutDialogFragment.show(getChildFragmentManager(), "about");
		} else if (itemId == R.id.action_profiles) {
			Intent intentProfiles = new Intent(activity, ProfilesActivity.class);
			startActivity(intentProfiles);
		} else if (item.getItemId() == R.id.action_settings) {
			startActivity(new Intent(activity, SettingsActivity.class));
		} else if (itemId == R.id.action_help) {
			HelpDialogFragment helpDialogFragment = new HelpDialogFragment();
			helpDialogFragment.show(getChildFragmentManager(), "help");
		} else if (itemId == R.id.action_save_log) {
			try {
				LogUtils.writeLog();
				Toast.makeText(activity, R.string.log_saved, Toast.LENGTH_SHORT).show();
			} catch (IOException e) {
				e.printStackTrace();
				Toast.makeText(activity, R.string.error, Toast.LENGTH_SHORT).show();
			}
		} else if (itemId == R.id.action_exit_app) {
			activity.finish();
		} else if (itemId == R.id.action_sort) {
			showSortDialog();
		} else if (itemId == R.id.action_view) {
			int current = preferences.getInt(PREF_APPS_VIEW, AppsListAdapter.LAYOUT_TYPE_GRID);
			int viewType = (current + 1) % 4;
			item.setIcon(nextViewIcon(viewType));
			applyViewType(viewType);
			preferences.edit().putInt(PREF_APPS_VIEW, viewType).apply();
		} else {
			return false;
		}
		return true;
	}

	private void showSortDialog() {
		int variant = preferences.getInt(PREF_APP_SORT,
				ru.playsoftware.j2meloader.appsdb.MutableSortSQLiteQuery.SORT_DEFAULT);
		if ((variant & 0x7FFFFFFF) >= requireContext().getResources()
				.getStringArray(R.array.pref_app_sort_values).length) {
			// stale option removed in newer versions: fall back to the default
			variant = ru.playsoftware.j2meloader.appsdb.MutableSortSQLiteQuery.SORT_DEFAULT
					| (variant & 0x80000000);
			preferences.edit().putInt(PREF_APP_SORT, variant).apply();
		}
		FragmentActivity activity = requireActivity();
		AlertDialog.Builder builder = new AlertDialog.Builder(activity)
				.setTitle(R.string.pref_app_sort_title)
				.setAdapter(new SortAdapter(activity, variant), (d, v) -> setSort(v));
		builder.show();
	}

	private void setSort(int sortVariant) {
		if (preferences.getInt(PREF_APP_SORT, 0) == sortVariant) {
			sortVariant |= 0x80000000;
		}
		preferences.edit().putInt(PREF_APP_SORT, sortVariant).apply();
	}

	private void onDbUpdated(List<AppItem> items) {
		currentItems = items == null ? new ArrayList<>() : new ArrayList<>(items);
		adapter.setItems(currentItems);
		if (categoryAdapter != null) {
			categoryAdapter.setItems(currentItems);
		}
		if (dashboardAdapter != null) {
			dashboardAdapter.setItems(currentItems);
			if (isDashboardViewActive()) {
				loadHeatmap();
			}
		}
		if (appUri != null) {
			InstallerDialog.newInstance(appUri).show(getParentFragmentManager(), "installer");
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
		binding = null;
	}

	@Override
	public void onDestroy() {
		compositeDisposable.dispose();
		if (searchViewDisposable != null) {
			searchViewDisposable.dispose();
		}
		super.onDestroy();
	}
}
