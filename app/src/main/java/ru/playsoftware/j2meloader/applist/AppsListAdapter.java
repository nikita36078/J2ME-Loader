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
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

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
	private List<AppItem> apps = Collections.emptyList();
	private List<AppFolder> folders = Collections.emptyList();
	private int folderId;
	private CharSequence filterConstraint;
	private View emptyView;
	private int layout = LAYOUT_TYPE_LIST;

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
			holder.onBind((AppItem) entry);
		}
	}

	void setApps(List<AppItem> apps) {
		this.apps = apps;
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

	void setEmptyView(View emptyView) {
		this.emptyView = emptyView;
	}

	void setLayout(int layout) {
		this.layout = layout;
	}

	interface OnFolderClickListener {
		void onFolderClick(AppFolder folder);
	}

	static class AppViewHolder extends RecyclerView.ViewHolder {
		private final ImageView icon;
		private final TextView name;

		AppViewHolder(ListRowGridJarBinding binding, View.OnCreateContextMenuListener contextMenuListener) {
			this(binding.getRoot(), binding.listTitle, binding.listImage, contextMenuListener);
		}

		AppViewHolder(View itemView,
					  TextView listTitle,
					  ImageView listImage,
					  View.OnCreateContextMenuListener contextMenuListener) {
			super(itemView);
			icon = listImage;
			name = listTitle;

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
					adapter.folderClickListener.onFolderClick((AppFolder) entry);
				} else {
					AppItem item = (AppItem) entry;
					Config.startApp(v.getContext(), item.getTitle(), item.getPathExt(), false);
				}
			});
			itemView.setOnCreateContextMenuListener(contextMenuListener);
		}

		void onBind(AppItem item) {
			Drawable icon = Drawable.createFromPath(item.getImagePathExt());
			if (icon != null) {
				icon.setFilterBitmap(false);
				this.icon.setImageDrawable(icon);
			} else {
				this.icon.setImageResource(R.mipmap.ic_launcher);
			}
			name.setText(item.getTitle());
			itemView.setTag(item);
		}

		void onBind(AppFolder folder) {
			icon.setImageResource(R.drawable.ic_folder);
			name.setText(folder.getName());
			itemView.setTag(folder);
		}
	}

	static class AppListViewHolder extends AppViewHolder {
		private final TextView author;
		private final TextView version;

		AppListViewHolder(ListRowJarBinding binding, View.OnCreateContextMenuListener contextMenuListener) {
			super(binding.getRoot(), binding.listTitle, binding.listImage, contextMenuListener);
			author = binding.listAuthor;
			version = binding.listVersion;
		}

		@Override
		void onBind(AppItem item) {
			super.onBind(item);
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
					((TextView) emptyView).setText(R.string.no_data_for_display);
				} else {
					String msg = emptyView.getResources().getString(R.string.msg_no_matches, constraint);
					((TextView) emptyView).setText(msg);
				}
				emptyView.setVisibility(View.VISIBLE);
			}
		}
	}
}
