/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2019 Nikita Shakarun
 * Copyright 2019-2023 Yury Kharchenko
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

import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.databinding.ListRowGridJarBinding;
import ru.playsoftware.j2meloader.databinding.ListRowJarBinding;

class AppsListAdapter extends ListAdapter<AppListEntry, AppsListAdapter.AppViewHolder> implements Filterable {
	static final int LAYOUT_TYPE_LIST = 0;
	static final int LAYOUT_TYPE_GRID = 1;

	private final View.OnCreateContextMenuListener contextMenuListener;
	private final OnFolderClickListener folderClickListener;
	private final AppFilter appFilter = new AppFilter();
	private final Set<Integer> selectedIds = new HashSet<>();
	private List<AppItem> apps = Collections.emptyList();
	private List<AppFolder> folders = Collections.emptyList();
	private int folderId;
	private CharSequence filterConstraint;
	private TextView emptyView;
	private int layout = LAYOUT_TYPE_LIST;
	private boolean selectionMode;
	private OnSelectionChangedListener selectionListener;

	AppsListAdapter(View.OnCreateContextMenuListener contextMenuListener,
					OnFolderClickListener folderClickListener) {
		super(new DiffUtil.ItemCallback<>() {
			@Override
			public boolean areItemsTheSame(@NonNull AppListEntry oldItem, @NonNull AppListEntry newItem) {
				if (oldItem.getEntryType() != newItem.getEntryType()) {
					return false;
				}
				if (oldItem instanceof AppFolder) {
					return ((AppFolder) oldItem).getId() == ((AppFolder) newItem).getId();
				}
				return ((AppItem) oldItem).getId() == ((AppItem) newItem).getId();
			}

			@Override
			public boolean areContentsTheSame(@NonNull AppListEntry oldItem, @NonNull AppListEntry newItem) {
				if (oldItem instanceof AppFolder) {
					return ((AppFolder) oldItem).getName().equals(((AppFolder) newItem).getName());
				}
				AppItem oldApp = (AppItem) oldItem;
				AppItem newApp = (AppItem) newItem;
				return oldApp.getTitle().equals(newApp.getTitle()) &&
						oldApp.getVersion().equals(newApp.getVersion());
			}
		});
		this.contextMenuListener = contextMenuListener;
		this.folderClickListener = folderClickListener;
	}

	@Override
	public int getItemViewType(int position) {
		return layout;
	}

	@NonNull
	@Override
	public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		LayoutInflater inflater = LayoutInflater.from(parent.getContext());
		if (viewType == LAYOUT_TYPE_GRID) {
			ListRowGridJarBinding binding = ListRowGridJarBinding.inflate(inflater, parent, false);
			return new AppViewHolder(binding, contextMenuListener);
		} else {
			ListRowJarBinding binding = ListRowJarBinding.inflate(inflater, parent, false);
			return new AppListViewHolder(binding, contextMenuListener);
		}
	}

	@Override
	public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
		AppListEntry entry = getItem(position);
		if (entry instanceof AppFolder) {
			holder.onBind((AppFolder) entry);
		} else {
			AppItem item = (AppItem) entry;
			holder.onBind(item, selectionMode && selectedIds.contains(item.getId()));
		}
	}

	void setApps(List<AppItem> apps) {
		this.apps = apps;
		if (selectionMode) {
			Set<Integer> existingIds = new HashSet<>();
			for (AppItem item : apps) {
				existingIds.add(item.getId());
			}
			boolean changed = selectedIds.retainAll(existingIds);
			if (selectedIds.isEmpty()) {
				stopSelection();
			} else if (changed) {
				notifySelectionChanged();
			}
		}
		appFilter.filter(filterConstraint);
	}

	void setFolders(List<AppFolder> folders) {
		this.folders = folders;
		appFilter.filter(filterConstraint);
	}

	void setFolderId(int folderId) {
		if (this.folderId != folderId) {
			this.folderId = folderId;
			appFilter.filter(filterConstraint);
		}
	}

	@Override
	public Filter getFilter() {
		return appFilter;
	}

	void setEmptyView(TextView emptyView) {
		this.emptyView = emptyView;
	}

	void setLayout(int layout) {
		this.layout = layout;
	}

	void setSelectionListener(OnSelectionChangedListener listener) {
		this.selectionListener = listener;
	}

	boolean isSelectionMode() {
		return selectionMode;
	}

	boolean hasApps() {
		for (AppListEntry entry : getCurrentList()) {
			if (entry instanceof AppItem) {
				return true;
			}
		}
		return false;
	}

	int getSelectedCount() {
		return selectedIds.size();
	}

	List<AppItem> getSelectedApps() {
		if (selectedIds.isEmpty()) {
			return Collections.emptyList();
		}
		List<AppItem> result = new ArrayList<>(selectedIds.size());
		for (AppItem item : apps) {
			if (selectedIds.contains(item.getId())) {
				result.add(item);
			}
		}
		return result;
	}

	boolean areAllSelected() {
		boolean hasApps = false;
		for (AppListEntry entry : getCurrentList()) {
			if (entry instanceof AppItem) {
				hasApps = true;
				if (!selectedIds.contains(((AppItem) entry).getId())) {
					return false;
				}
			}
		}
		return hasApps;
	}

	void startSelection(@Nullable AppItem item) {
		selectionMode = true;
		if (item != null) {
			selectedIds.add(item.getId());
		}
		notifySelectionChanged();
	}

	void toggleSelection(AppItem item) {
		if (!selectedIds.remove(item.getId())) {
			selectedIds.add(item.getId());
		}
		if (selectedIds.isEmpty()) {
			stopSelection();
		} else {
			notifySelectionChanged();
		}
	}

	void selectAll() {
		for (AppListEntry entry : getCurrentList()) {
			if (entry instanceof AppItem) {
				selectedIds.add(((AppItem) entry).getId());
			}
		}
		notifySelectionChanged();
	}

	void stopSelection() {
		if (!selectionMode) {
			return;
		}
		selectionMode = false;
		selectedIds.clear();
		notifySelectionChanged();
	}

	private void notifySelectionChanged() {
		for (int i = 0, count = getItemCount(); i < count; i++) {
			if (getItem(i) instanceof AppItem) {
				notifyItemChanged(i);
			}
		}
		if (selectionListener != null) {
			selectionListener.onSelectionChanged();
		}
	}

	interface OnFolderClickListener {
		void onFolderClick(AppFolder folder);
	}

	interface OnSelectionChangedListener {
		void onSelectionChanged();
	}

	static class AppViewHolder extends RecyclerView.ViewHolder {
		private final ImageView icon;
		private final TextView name;
		private final Drawable normalBackground;
		private final Drawable selectedBackground;

		AppViewHolder(ListRowGridJarBinding binding,
					  View.OnCreateContextMenuListener contextMenuListener) {
			this(binding.getRoot(), binding.listTitle, binding.listImage,
					contextMenuListener);
		}

		AppViewHolder(View itemView,
					  TextView listTitle,
					  ImageView listImage,
					  View.OnCreateContextMenuListener contextMenuListener) {
			super(itemView);
			icon = listImage;
			name = listTitle;
			normalBackground = itemView.getBackground();
			selectedBackground = AppCompatResources.getDrawable(itemView.getContext(),
					R.drawable.bg_app_item_selected);

			itemView.setOnClickListener(v -> {
				AppsListAdapter adapter = (AppsListAdapter) getBindingAdapter();
				if (adapter == null) {
					return;
				}
				int position = getLayoutPosition();
				if (position == RecyclerView.NO_POSITION) {
					return;
				}
				AppListEntry entry = adapter.getItem(position);
				if (entry instanceof AppFolder) {
					if (!adapter.selectionMode) {
						adapter.folderClickListener.onFolderClick((AppFolder) entry);
					}
				} else if (adapter.selectionMode) {
					adapter.toggleSelection((AppItem) entry);
				} else {
					AppItem item = (AppItem) entry;
					Config.startApp(v.getContext(), item.getTitle(), item.getPathExt(), false);
				}
			});
			itemView.setOnCreateContextMenuListener(contextMenuListener);
		}

		void onBind(AppItem item, boolean highlighted) {
			Drawable icon = Drawable.createFromPath(item.getImagePathExt());
			if (icon != null) {
				icon.setFilterBitmap(false);
				this.icon.setImageDrawable(icon);
			} else {
				this.icon.setImageResource(R.mipmap.ic_launcher);
			}
			name.setText(item.getTitle());
			itemView.setTag(item);
			bindBackground(highlighted);
		}

		void onBind(AppFolder folder) {
			icon.setImageResource(R.drawable.ic_folder);
			name.setText(folder.getName());
			itemView.setTag(folder);
			bindBackground(false);
		}

		private void bindBackground(boolean highlighted) {
			itemView.setActivated(highlighted);
			itemView.setBackground(highlighted ? selectedBackground : normalBackground);
		}
	}

	static class AppListViewHolder extends AppViewHolder {
		private final TextView author;
		private final TextView version;

		AppListViewHolder(ListRowJarBinding binding,
						  View.OnCreateContextMenuListener contextMenuListener) {
			super(binding.getRoot(), binding.listTitle, binding.listImage,
					contextMenuListener);
			author = binding.listAuthor;
			version = binding.listVersion;
		}

		@Override
		void onBind(AppItem item, boolean highlighted) {
			super.onBind(item, highlighted);
			author.setText(item.getAuthor());
			version.setText(item.getVersion());
		}

		@Override
		void onBind(AppFolder folder) {
			super.onBind(folder);
			author.setText(R.string.applist_folder_label);
			version.setText(null);
		}
	}

	class AppFilter extends Filter {

		@Override
		protected FilterResults performFiltering(CharSequence constraint) {
			FilterResults results = new FilterResults();
			List<AppListEntry> resultList = new ArrayList<>();
			if (isEmpty(constraint)) {
				if (folderId == 0) {
					resultList.addAll(folders);
				}
				for (AppItem item : apps) {
					if (item.getFolderId() == folderId) {
						resultList.add(item);
					}
				}
			} else {
				String query = constraint.toString().toLowerCase(Locale.getDefault());
				for (AppFolder folder : folders) {
					if (folder.getId() != folderId &&
							folder.getName().toLowerCase(Locale.getDefault()).contains(query)) {
						resultList.add(folder);
					}
				}
				for (AppItem item : apps) {
					if (item.getTitle().toLowerCase(Locale.getDefault()).contains(query) ||
							item.getAuthor().toLowerCase(Locale.getDefault()).contains(query)) {
						resultList.add(item);
					}
				}
			}
			results.count = resultList.size();
			results.values = resultList;
			return results;
		}

		boolean isEmpty(CharSequence constraint) {
			return constraint == null || constraint.toString().trim().isEmpty();
		}

		@Override
		protected void publishResults(CharSequence constraint, FilterResults results) {
			filterConstraint = constraint;
			//noinspection unchecked
			submitList((List<AppListEntry>) results.values);
			if (emptyView == null) {
				return;
			}
			if (results.count > 0) {
				emptyView.setVisibility(View.GONE);
			} else {
				if (isEmpty(constraint)) {
					emptyView.setText(R.string.no_data_for_display);
				} else {
					String msg = emptyView.getResources().getString(R.string.msg_no_matches, constraint);
					emptyView.setText(msg);
				}
				emptyView.setVisibility(View.VISIBLE);
			}
		}
	}
}
