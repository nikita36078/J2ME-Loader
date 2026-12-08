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

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.view.ActionMode;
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

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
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
import ru.playsoftware.j2meloader.info.AboutDialogFragment;
import ru.playsoftware.j2meloader.info.HelpDialogFragment;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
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
	private final AppsListAdapter adapter = new AppsListAdapter(this, this::openFolder);
	private final List<AppFolder> folders = new ArrayList<>();
	private Uri appUri;
	private SharedPreferences preferences;
	private AppRepository appRepository;
	private Disposable searchViewDisposable;
	private GridLayoutManager layoutManager;
	private FragmentAppsListBinding binding;
	private DividerItemDecoration itemDecoration;
	private SearchView searchView;
	private OnBackPressedCallback backCallback;
	private ActionMode actionMode;
	private int folderId;

	private final ActionMode.Callback actionModeCallback = new ActionMode.Callback() {
		@Override
		public boolean onCreateActionMode(ActionMode mode, Menu menu) {
			mode.getMenuInflater().inflate(R.menu.selection, menu);
			return true;
		}

		@Override
		public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
			int count = adapter.getSelectedCount();
			mode.setTitle(count == 0
					? getString(R.string.action_select)
					: String.valueOf(count));
			MenuItem selectAll = menu.findItem(R.id.action_selection_select_all);
			if (selectAll != null) {
				selectAll.setVisible(!adapter.areAllSelected());
			}
			return true;
		}

		@Override
		public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
			int itemId = item.getItemId();
			if (itemId == R.id.action_selection_select_all) {
				adapter.selectAll();
			} else if (itemId == R.id.action_selection_move) {
				alertMoveSelected();
			} else if (itemId == R.id.action_selection_delete) {
				alertDeleteSelected();
			} else {
				return false;
			}
			return true;
		}

		@Override
		public void onDestroyActionMode(ActionMode mode) {
			if (actionMode == mode) {
				actionMode = null;
			}
			adapter.stopSelection();
			if (binding != null) {
				binding.floatingActionButton.show();
			}
		}
	};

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
		appRepository.observeApps(this, this::onAppsUpdated);
		appRepository.observeFolders(this, this::onFoldersUpdated);
	}

	@Override
	public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
		binding = FragmentAppsListBinding.inflate(inflater, container, false);
		return binding.getRoot();
	}

	@Override
	public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
		MenuHost menuHost = requireActivity();
		menuHost.addMenuProvider(this, getViewLifecycleOwner());

		adapter.setEmptyView(binding.empty);
		int viewType = preferences.getInt(PREF_APPS_VIEW, AppsListAdapter.LAYOUT_TYPE_GRID);
		int spanCount;
		if (viewType == AppsListAdapter.LAYOUT_TYPE_GRID) {
			spanCount = getResources().getConfiguration().screenWidthDp / 90;
		} else {
			spanCount = 1;
			itemDecoration = new DividerItemDecoration(view.getContext(), DividerItemDecoration.VERTICAL);
			binding.list.addItemDecoration(itemDecoration);
		}
		adapter.setLayout(viewType);
		layoutManager = new GridLayoutManager(requireContext(), spanCount);
		requireActivity().addOnConfigurationChangedListener(configuration -> {
			if (adapter.getItemViewType(0) == AppsListAdapter.LAYOUT_TYPE_GRID) {
				layoutManager.setSpanCount(configuration.screenWidthDp / 90);
			}
		});
		binding.list.setLayoutManager(layoutManager);
		binding.list.setAdapter(adapter);
		adapter.setFolderId(folderId);
		adapter.setSelectionListener(() -> {
			if (actionMode == null) {
				return;
			}
			if (adapter.isSelectionMode()) {
				actionMode.invalidate();
			} else {
				actionMode.finish();
			}
		});
		backCallback = new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				if (actionMode != null) {
					actionMode.finish();
				} else if (folderId != 0) {
					openFolder(null);
				} else {
					setEnabled(false);
					requireActivity().getOnBackPressedDispatcher().onBackPressed();
				}
			}
		};
		requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
		updateActionBar();
		binding.floatingActionButton.setOnClickListener(v -> {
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
		});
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

	private void alertRename(AppItem item) {
		alertTextInput(R.string.action_context_rename, item.getTitle(),
				title -> appRepository.renameApp(item.getId(), title));
	}

	private void alertRenameFolder(AppFolder folder) {
		alertTextInput(R.string.action_context_rename, folder.getName(), name -> {
			if (isFolderNameTaken(name, folder.getId())) {
				Toast.makeText(requireContext(), R.string.error_name_exists, Toast.LENGTH_SHORT).show();
				return;
			}
			appRepository.renameFolder(folder.getId(), name);
		});
	}

	private void alertNewFolder() {
		alertTextInput(R.string.action_new_folder, "", name -> {
			if (isFolderNameTaken(name, 0)) {
				Toast.makeText(requireContext(), R.string.error_name_exists, Toast.LENGTH_SHORT).show();
				return;
			}
			appRepository.insertFolder(new AppFolder(name));
		});
	}

	private boolean isFolderNameTaken(String name, int excludeId) {
		for (AppFolder folder : folders) {
			if (folder.getId() != excludeId && folder.getName().equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	private void alertTextInput(int titleRes, String text, TextInputCallback callback) {
		FragmentActivity activity = requireActivity();
		EditText editText = new EditText(activity);
		editText.setText(text);
		editText.setSingleLine();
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
				.setTitle(titleRes)
				.setView(linearLayout)
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> {
					String value = editText.getText().toString().trim();
					if (value.isEmpty()) {
						Toast.makeText(activity, R.string.error_name, Toast.LENGTH_SHORT).show();
					} else {
						callback.onTextInput(value);
					}
				})
				.setNegativeButton(android.R.string.cancel, null);
		builder.show();
	}

	private void alertDelete(AppItem item) {
		AlertDialog.Builder builder = new AlertDialog.Builder(requireActivity())
				.setTitle(android.R.string.dialog_alert_title)
				.setMessage(R.string.message_delete)
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) ->
						appRepository.deleteWithFiles(Collections.singletonList(item)))
				.setNegativeButton(android.R.string.cancel, null);
		builder.show();
	}

	private void alertDeleteFolder(AppFolder folder) {
		AlertDialog.Builder builder = new AlertDialog.Builder(requireActivity())
				.setTitle(android.R.string.dialog_alert_title)
				.setMessage(getString(R.string.applist_message_delete_folder, folder.getName()))
				.setPositiveButton(android.R.string.ok, (dialogInterface, i) ->
						appRepository.deleteFolder(folder))
				.setNegativeButton(android.R.string.cancel, null);
		builder.show();
	}

	private void alertMoveToFolder(AppItem appItem) {
		if (folders.isEmpty()) {
			Toast.makeText(requireContext(), R.string.applist_error_no_folders, Toast.LENGTH_SHORT).show();
			return;
		}
		String[] names = new String[folders.size() + 1];
		names[0] = getString(R.string.applist_folder_root);
		int checked = 0;
		for (int i = 0; i < folders.size(); i++) {
			AppFolder folder = folders.get(i);
			names[i + 1] = folder.getName();
			if (folder.getId() == appItem.getFolderId()) {
				checked = i + 1;
			}
		}
		new AlertDialog.Builder(requireActivity())
				.setTitle(R.string.action_context_move)
				.setSingleChoiceItems(names, checked, (dialog, which) -> {
					int targetId = which == 0 ? 0 : folders.get(which - 1).getId();
					if (targetId != appItem.getFolderId()) {
						appRepository.moveApp(appItem, targetId);
					}
					dialog.dismiss();
				})
				.show();
	}

	private void startSelectionMode(@Nullable AppItem item) {
		if (actionMode == null) {
			actionMode = ((AppCompatActivity) requireActivity()).startSupportActionMode(actionModeCallback);
			if (actionMode == null) {
				return;
			}
			if (binding != null) {
				binding.floatingActionButton.hide();
			}
		}
		adapter.startSelection(item);
	}

	private void alertDeleteSelected() {
		List<AppItem> items = adapter.getSelectedApps();
		int count = items.size();
		if (count == 0) {
			return;
		}
		new AlertDialog.Builder(requireActivity())
				.setTitle(android.R.string.dialog_alert_title)
				.setMessage(getResources().getString(R.string.applist_message_delete_selected, count))
				.setPositiveButton(android.R.string.ok, (dialog, which) -> {
					appRepository.deleteWithFiles(items);
					if (actionMode != null) {
						actionMode.finish();
					}
				})
				.setNegativeButton(android.R.string.cancel, null)
				.show();
	}

	private void alertMoveSelected() {
		List<AppItem> items = adapter.getSelectedApps();
		if (items.isEmpty()) {
			return;
		}
		if (folders.isEmpty()) {
			Toast.makeText(requireContext(), R.string.applist_error_no_folders, Toast.LENGTH_SHORT).show();
			return;
		}
		String[] names = new String[folders.size() + 1];
		names[0] = getString(R.string.applist_folder_root);
		int commonFolderId = items.get(0).getFolderId();
		for (AppItem item : items) {
			if (item.getFolderId() != commonFolderId) {
				commonFolderId = -1;
				break;
			}
		}
		int checked = -1;
		if (commonFolderId != -1) {
			checked = 0;
			for (int i = 0; i < folders.size(); i++) {
				AppFolder folder = folders.get(i);
				names[i + 1] = folder.getName();
				if (folder.getId() == commonFolderId) {
					checked = i + 1;
				}
			}
		} else {
			for (int i = 0; i < folders.size(); i++) {
				names[i + 1] = folders.get(i).getName();
			}
		}
		int selectedFolderId = commonFolderId;
		new AlertDialog.Builder(requireActivity())
				.setTitle(R.string.action_context_move)
				.setSingleChoiceItems(names, checked, (dialog, which) -> {
					int targetId = which == 0 ? 0 : folders.get(which - 1).getId();
					if (targetId != selectedFolderId) {
						appRepository.moveApps(items, targetId);
					}
					dialog.dismiss();
					if (actionMode != null) {
						actionMode.finish();
					}
				})
				.show();
	}

	@Override
	public void onCreateContextMenu(@NonNull ContextMenu menu, @NonNull View v,
									ContextMenu.ContextMenuInfo menuInfo) {
		if (adapter.isSelectionMode()) {
			menu.clear();
			return;
		}
		MenuInflater inflater = requireActivity().getMenuInflater();
		inflater.inflate(R.menu.context_main, menu);
		AppListEntry entry = ((AppItemLayout.EntryMenuInfo) menuInfo).entry;
		if (entry instanceof AppFolder) {
			menu.findItem(R.id.action_context_select).setVisible(false);
			menu.findItem(R.id.action_context_shortcut).setVisible(false);
			menu.findItem(R.id.action_context_move).setVisible(false);
			menu.findItem(R.id.action_context_settings).setVisible(false);
			menu.findItem(R.id.action_context_reinstall).setVisible(false);
			return;
		}

		if (!ShortcutManagerCompat.isRequestPinShortcutSupported(requireContext())) {
			menu.findItem(R.id.action_context_shortcut).setVisible(false);
		}
		AppItem appItem = (AppItem) entry;
		if (!new File(appItem.getPathExt() + Config.MIDLET_RES_FILE).exists()) {
			menu.findItem(R.id.action_context_reinstall).setVisible(false);
		}
	}

	@Override
	public boolean onContextItemSelected(MenuItem item) {
		AppListEntry entry = ((AppItemLayout.EntryMenuInfo) item.getMenuInfo()).entry;
		int itemId = item.getItemId();
		if (itemId == R.id.action_context_select) {
			startSelectionMode((AppItem) entry);
		} else if (itemId == R.id.action_context_shortcut) {
			requestAddShortcut((AppItem) entry);
		} else if (itemId == R.id.action_context_rename) {
			if (entry instanceof AppFolder) {
				alertRenameFolder((AppFolder) entry);
			} else {
				alertRename((AppItem) entry);
			}
		} else if (itemId == R.id.action_context_move) {
			alertMoveToFolder((AppItem) entry);
		} else if (itemId == R.id.action_context_settings) {
			AppItem appItem = (AppItem) entry;
			Config.startApp(requireActivity(), appItem.getTitle(), appItem.getPathExt(), true);
		} else if (itemId == R.id.action_context_reinstall) {
			InstallerDialog.newInstance(((AppItem) entry).getId())
					.show(getParentFragmentManager(), "installer");
		} else if (itemId == R.id.action_context_delete) {
			if (entry instanceof AppFolder) {
				alertDeleteFolder((AppFolder) entry);
			} else {
				alertDelete((AppItem) entry);
			}
		} else {
			return super.onContextItemSelected(item);
		}
		return true;
	}

	private void openFolder(@Nullable AppFolder folder) {
		int id = folder == null ? 0 : folder.getId();
		if (folderId == id) {
			return;
		}
		if (actionMode != null) {
			actionMode.finish();
		}
		folderId = id;
		if (searchView != null) {
			searchView.setQuery("", false);
			searchView.setIconified(true);
		}
		adapter.setFolderId(id);
		adapter.getFilter().filter(null);
		updateActionBar();
	}

	private AppFolder getFolder(int id) {
		for (AppFolder folder : folders) {
			if (folder.getId() == id) {
				return folder;
			}
		}
		return null;
	}

	private void updateActionBar() {
		ActionBar actionBar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
		if (actionBar == null) {
			return;
		}
		AppFolder folder = getFolder(folderId);
		if (folderId != 0 && folder == null) {
			return;
		}
		if (folder == null) {
			actionBar.setTitle(R.string.app_name);
			actionBar.setDisplayHomeAsUpEnabled(false);
		} else {
			actionBar.setTitle(folder.getName());
			actionBar.setDisplayHomeAsUpEnabled(true);
		}
	}

	private interface TextInputCallback {
		void onTextInput(String text);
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
		MenuItem searchItem = menu.findItem(R.id.action_search);
		searchView = (SearchView) searchItem.getActionView();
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
		int type = preferences.getInt(PREF_APPS_VIEW, AppsListAdapter.LAYOUT_TYPE_GRID);
		if (type == AppsListAdapter.LAYOUT_TYPE_LIST) {
			menu.findItem(R.id.action_view).setIcon(R.drawable.ic_action_apps_view_grid);
		}
	}

	@Override
	public void onPrepareMenu(@NonNull Menu menu) {
		MenuItem item = menu.findItem(R.id.action_new_folder);
		if (item != null) {
			item.setVisible(folderId == 0);
		}
		MenuItem selectItem = menu.findItem(R.id.action_select);
		if (selectItem != null) {
			selectItem.setVisible(adapter.hasApps());
		}
	}

	@SuppressLint("NotifyDataSetChanged")
	@Override
	public boolean onMenuItemSelected(MenuItem item) {
		FragmentActivity activity = requireActivity();
		int itemId = item.getItemId();
		if (itemId == android.R.id.home) {
			if (folderId != 0) {
				openFolder(null);
				return true;
			}
			return false;
		} else if (itemId == R.id.action_select) {
			startSelectionMode(null);
		} else if (itemId == R.id.action_new_folder) {
			alertNewFolder();
		} else if (itemId == R.id.action_about) {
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
			int viewType = adapter.getItemViewType(0);
			viewType = (viewType + 1) % 2;
			if (viewType == AppsListAdapter.LAYOUT_TYPE_LIST) {
				item.setIcon(R.drawable.ic_action_apps_view_grid);
			} else {
				item.setIcon(R.drawable.ic_action_apps_view_list);
			}
			int spanCount;
			if (viewType == AppsListAdapter.LAYOUT_TYPE_GRID) {
				spanCount = getResources().getConfiguration().screenWidthDp / 90;
				if (itemDecoration != null) {
					binding.list.removeItemDecoration(itemDecoration);
				}
			} else {
				spanCount = 1;
				if (itemDecoration == null) {
					itemDecoration = new DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL);
				}
				binding.list.addItemDecoration(itemDecoration);
			}
			layoutManager.setSpanCount(spanCount);
			adapter.setLayout(viewType);
			adapter.notifyDataSetChanged();
			preferences.edit().putInt(PREF_APPS_VIEW, viewType).apply();
		} else {
			return false;
		}
		return true;
	}

	private void showSortDialog() {
		int variant = preferences.getInt(PREF_APP_SORT, 0);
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

	private void onAppsUpdated(List<AppItem> items) {
		adapter.setApps(items);
		if (appUri != null) {
			InstallerDialog.newInstance(appUri).show(getParentFragmentManager(), "installer");
			appUri = null;
		}
	}

	private void onFoldersUpdated(List<AppFolder> items) {
		folders.clear();
		folders.addAll(items);
		adapter.setFolders(new ArrayList<>(folders));
		if (folderId != 0 && getFolder(folderId) == null) {
			folderId = 0;
			adapter.setFolderId(0);
		}
		updateActionBar();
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
		if (actionMode != null) {
			actionMode.finish();
		}
		super.onDestroyView();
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
