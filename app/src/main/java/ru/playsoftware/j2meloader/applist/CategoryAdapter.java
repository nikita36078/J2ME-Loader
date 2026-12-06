/*
 * Copyright 2026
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

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;

/**
 * Collapsible grouped list used by the third (category) view.
 * Groups can be built by vendor, original JAR size bucket or play status.
 */
class CategoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
	static final int DIM_VENDOR = 0;
	static final int DIM_SIZE = 1;
	static final int DIM_PLAY = 2;
	/** shows only favorited games in a single group */
	static final int DIM_FAVORITE = 3;

	private static final int TYPE_HEADER = 0;
	private static final int TYPE_ITEM = 1;
	private static final int TYPE_SHOW_ALL = 2;

	/** how many items are visible in an expanded-but-not-fully group */
	private static final int PREVIEW_COUNT = 5;

	private static final long WEEK_MS = 7L * 24 * 3600 * 1000;
	private static final long MONTH_MS = 30L * 24 * 3600 * 1000;

	private static final class Group {
		final String key;
		final List<AppItem> items = new ArrayList<>();
		/**
		 * Display name resolved once when the group is created (vendor
		 * dimension). Without this, header labels and the group sort would
		 * re-scan all items per comparison / per bind - O(N^2 log N) for
		 * thousands of vendors, which froze the dimension switch.
		 */
		String label;
		/** 0 collapsed, 1 preview, 2 fully expanded */
		int state;

		Group(String key) {
			this.key = key;
		}
	}

	private final View.OnCreateContextMenuListener contextMenuListener;
	private final List<Group> groups = new ArrayList<>();
	private final List<Object> rows = new ArrayList<>();
	private List<AppItem> allItems = new ArrayList<>();
	private CharSequence constraint = "";
	private int dimension;
	private View emptyView;
	private int totalAll;

	CategoryAdapter(View.OnCreateContextMenuListener contextMenuListener, int dimension) {
		this.contextMenuListener = contextMenuListener;
		this.dimension = dimension;
	}

	void setEmptyView(View emptyView) {
		this.emptyView = emptyView;
	}

	int getDimension() {
		return dimension;
	}

	void setItems(List<AppItem> items) {
		allItems = items == null ? new ArrayList<>() : new ArrayList<>(items);
		rebuild();
	}

	void setDimension(int dimension) {
		if (this.dimension == dimension) {
			return;
		}
		this.dimension = dimension;
		rebuild();
	}

	void setConstraint(CharSequence constraint) {
		this.constraint = constraint == null ? "" : constraint;
		rebuild();
	}

	int getTotalAll() {
		return totalAll;
	}

	// ---------------------------------------------------------------- data

	private void rebuild() {
		groups.clear();
		rows.clear();
		totalAll = allItems.size();

		List<AppItem> filtered = applyFilter(allItems);
		boolean filtering = !isEmpty(constraint);
		long now = System.currentTimeMillis();

		Map<String, Group> byKey = new HashMap<>();
		for (AppItem item : filtered) {
			String key = groupKey(item, now);
			Group g = byKey.get(key);
			if (g == null) {
				g = new Group(key);
				if (dimension == DIM_VENDOR && !key.equals("v?")) {
					String a = item.getAuthor() == null ? "" : item.getAuthor().trim();
					g.label = a.isEmpty() ? key.substring(1) : a;
				}
				byKey.put(key, g);
			}
			g.items.add(item);
		}

		List<Group> sorted = new ArrayList<>(byKey.values());
		sortGroups(sorted);
		Collator collator = Collator.getInstance(Locale.getDefault());
		for (Group g : sorted) {
			g.items.sort(itemComparator(collator));
			// groups are expanded by default (preview + show all);
			// searching expands fully to surface every match
			g.state = filtering ? 2 : 1;
			groups.add(g);
		}

		rebuildRows();
		notifyDataSetChanged();
		if (emptyView != null) {
			if (filtered.isEmpty()) {
				if (allItems.isEmpty() || isEmpty(constraint)) {
					// no search text: an empty result is not "no matches for ..."
					((TextView) emptyView).setText(R.string.no_data_for_display);
				} else {
					String msg = emptyView.getResources().getString(
							R.string.msg_no_matches, constraint.toString().trim());
					((TextView) emptyView).setText(msg);
				}
				emptyView.setVisibility(View.VISIBLE);
			} else {
				emptyView.setVisibility(View.GONE);
			}
		}
	}

	private List<AppItem> applyFilter(List<AppItem> items) {
		String q = constraint == null ? "" : constraint.toString().trim().toLowerCase(Locale.ROOT);
		boolean noText = q.isEmpty();
		// the favorites dimension only ever shows favorited games
		boolean onlyFav = dimension == DIM_FAVORITE;
		if (noText && !onlyFav) {
			return items;
		}
		List<AppItem> out = new ArrayList<>();
		for (AppItem item : items) {
			if (onlyFav && !item.isFavorite()) {
				continue;
			}
			if (noText || item.getTitle().toLowerCase(Locale.ROOT).contains(q)
					|| (item.getAuthor() != null
					&& item.getAuthor().toLowerCase(Locale.ROOT).contains(q))) {
				out.add(item);
			}
		}
		return out;
	}

	private static boolean isEmpty(CharSequence cs) {
		return cs == null || cs.toString().trim().isEmpty();
	}

	private String groupKey(AppItem item, long now) {
		switch (dimension) {
			case DIM_FAVORITE:
				return "f"; // single group holding all favorites
			case DIM_SIZE:
				return "s" + item.getSizeBucket();
			case DIM_PLAY:
				return "p" + playBucket(item, now);
			case DIM_VENDOR:
			default:
				String a = item.getAuthor() == null ? "" : item.getAuthor().trim();
				return a.isEmpty() ? "v?" : "v" + a.toLowerCase(Locale.ROOT);
		}
	}

	private static int playBucket(AppItem item, long now) {
		long lp = item.getLastPlayed();
		if (lp <= 0) {
			return 3; // never
		}
		long age = now - lp;
		if (age < WEEK_MS) {
			return 0;
		}
		if (age < MONTH_MS) {
			return 1;
		}
		return 2;
	}

	private void sortGroups(List<Group> sorted) {
		switch (dimension) {
			case DIM_FAVORITE:
				// only one group exists, nothing to order
				break;
			case DIM_SIZE: {
				// fixed bucket order: small, medium, large, huge, unknown
				sorted.sort(Comparator.comparingInt(g -> bucketOrder(g.key)));
				break;
			}
			case DIM_PLAY: {
				// week, month, stale, never
				sorted.sort(Comparator.comparingInt(g -> Integer.parseInt(g.key.substring(1))));
				break;
			}
			case DIM_VENDOR:
			default: {
				// vendor groups are always ordered alphabetically (A-Z),
				// regardless of the app sort order setting
				Collator collator = Collator.getInstance(Locale.getDefault());
				sorted.sort((a, b) -> {
					boolean au = a.key.equals("v?");
					boolean bu = b.key.equals("v?");
					if (au != bu) {
						return au ? 1 : -1; // unknown vendor last
					}
					return collator.compare(headerLabel(a), headerLabel(b));
				});
				break;
			}
		}
	}

	private static int bucketOrder(String key) {
		int b = Integer.parseInt(key.substring(1));
		// 0 small,1 medium,2 large,3 huge,4 unknown
		return b;
	}

	private static Comparator<AppItem> itemComparator(Collator collator) {
		// mirror the SQL ORDER BY used by the list and grid views:
		// favorites pinned first (by favorited time), then the app sort order
		int variant = androidx.preference.PreferenceManager
				.getDefaultSharedPreferences(ru.playsoftware.j2meloader.EmulatorApplication.getInstance())
				.getInt(ru.playsoftware.j2meloader.util.Constants.PREF_APP_SORT,
						ru.playsoftware.j2meloader.appsdb.MutableSortSQLiteQuery.SORT_DEFAULT);
		int idx = variant & 0x7FFFFFFF;
		if (idx >= 5) {
			idx = 3; // stale removed option: fall back to recently played
		}
		final int field = idx;
		final int dir = variant < 0 ? -1 : 1;
		return (a, b) -> {
			if (a.isFavorite() != b.isFavorite()) {
				return a.isFavorite() ? -1 : 1;
			}
			if (a.isFavorite() && a.getFavoritedAt() != b.getFavoritedAt()) {
				return Long.compare(b.getFavoritedAt(), a.getFavoritedAt());
			}
			int c = compareByField(a, b, field, collator);
			if (c != 0) {
				return dir * c;
			}
			// secondary tie-breakers are always ascending, like in the SQL
			switch (field) {
				case 0:
					return collator.compare(nvl(a.getAuthor()), nvl(b.getAuthor()));
				case 1:
					return Integer.compare(a.getId(), b.getId());
				default:
					return collator.compare(a.getTitle(), b.getTitle());
			}
		};
	}

	private static int compareByField(AppItem a, AppItem b, int field, Collator collator) {
		switch (field) {
			case 0:
				return collator.compare(a.getTitle(), b.getTitle());
			case 1:
				return Integer.compare(a.getId(), b.getId());
			case 2:
				return collator.compare(nvl(a.getAuthor()), nvl(b.getAuthor()));
			case 3:
				return Long.compare(a.getLastPlayed(), b.getLastPlayed());
			case 4:
				return Long.compare(a.getPlaytimeMs(), b.getPlaytimeMs());
			default:
				return collator.compare(a.getTitle(), b.getTitle());
		}
	}

	private static String nvl(String s) {
		return s == null ? "" : s;
	}

	private void rebuildRows() {
		rows.clear();
		for (Group g : groups) {
			rows.add(g);
			if (g.state == 0) {
				continue;
			}
			int limit = g.state == 2 ? g.items.size() : Math.min(PREVIEW_COUNT, g.items.size());
			for (int i = 0; i < limit; i++) {
				rows.add(g.items.get(i));
			}
			if (g.state == 1 && g.items.size() > PREVIEW_COUNT) {
				rows.add(new ShowAll(g));
			}
		}
	}

	private static final class ShowAll {
		final Group group;

		ShowAll(Group group) {
			this.group = group;
		}
	}

	private String headerLabel(Group g) {
		// used only for vendor sorting: the label was resolved at group creation
		if (g.key.equals("v?")) {
			return "";
		}
		return g.label != null ? g.label : g.key;
	}

	String groupLabel(Context context, Group g) {
		Resources res = context.getResources();
		switch (dimension) {
			case DIM_FAVORITE:
				return res.getString(R.string.category_dim_favorite);
			case DIM_SIZE:
				switch (Integer.parseInt(g.key.substring(1))) {
					case AppItem.SIZE_BUCKET_SMALL: return res.getString(R.string.category_size_small);
					case AppItem.SIZE_BUCKET_MEDIUM: return res.getString(R.string.category_size_medium);
					case AppItem.SIZE_BUCKET_LARGE: return res.getString(R.string.category_size_large);
					case AppItem.SIZE_BUCKET_HUGE: return res.getString(R.string.category_size_huge);
					default: return res.getString(R.string.category_size_unknown);
				}
			case DIM_PLAY:
				switch (Integer.parseInt(g.key.substring(1))) {
					case 0: return res.getString(R.string.category_play_week);
					case 1: return res.getString(R.string.category_play_month);
					case 2: return res.getString(R.string.category_play_stale);
					default: return res.getString(R.string.category_play_never);
				}
			case DIM_VENDOR:
			default:
				if (g.key.equals("v?")) {
					return res.getString(R.string.category_unknown_vendor);
				}
				return g.label != null ? g.label : g.key.substring(1);
		}
	}

	// ---------------------------------------------------------------- view

	@Override
	public int getItemViewType(int position) {
		Object row = rows.get(position);
		if (row instanceof Group) {
			return TYPE_HEADER;
		}
		if (row instanceof ShowAll) {
			return TYPE_SHOW_ALL;
		}
		return TYPE_ITEM;
	}

	@Override
	public int getItemCount() {
		return rows.size();
	}

	@NonNull
	@Override
	public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		LayoutInflater inflater = LayoutInflater.from(parent.getContext());
		switch (viewType) {
			case TYPE_HEADER:
				return new HeaderHolder(inflater.inflate(R.layout.list_row_category_header, parent, false));
			case TYPE_SHOW_ALL:
				return new ShowAllHolder(inflater.inflate(R.layout.list_row_category_showall, parent, false));
			default:
				return new ItemHolder(inflater.inflate(R.layout.list_row_jar, parent, false));
		}
	}

	@Override
	public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
		Object row = rows.get(position);
		if (holder instanceof HeaderHolder) {
			((HeaderHolder) holder).onBind((Group) row);
		} else if (holder instanceof ShowAllHolder) {
			((ShowAllHolder) holder).onBind(((ShowAll) row).group);
		} else if (holder instanceof ItemHolder) {
			((ItemHolder) holder).onBind((AppItem) row);
		}
	}

	private class HeaderHolder extends RecyclerView.ViewHolder {
		private final TextView arrow;
		private final TextView title;
		private final TextView count;
		private final ProgressBar ratio;

		HeaderHolder(View itemView) {
			super(itemView);
			arrow = itemView.findViewById(R.id.category_arrow);
			title = itemView.findViewById(R.id.category_title);
			count = itemView.findViewById(R.id.category_count);
			ratio = itemView.findViewById(R.id.category_ratio);
			itemView.setOnClickListener(v -> {
				int pos = getLayoutPosition();
				if (pos < 0 || pos >= rows.size() || !(rows.get(pos) instanceof Group)) {
					return;
				}
				Group g = (Group) rows.get(pos);
				g.state = g.state == 0 ? 1 : 0;
				rebuildRows();
				notifyDataSetChanged();
			});
		}

		void onBind(Group g) {
			Context context = itemView.getContext();
			arrow.setText(g.state == 0 ? "▸" : "▾");
			title.setText(groupLabel(context, g));
			count.setText(String.valueOf(g.items.size()));
			ratio.setMax(Math.max(totalAll, 1));
			ratio.setProgress(g.items.size());
		}
	}

	private class ShowAllHolder extends RecyclerView.ViewHolder {
		private final TextView label;

		ShowAllHolder(View itemView) {
			super(itemView);
			label = (TextView) itemView;
			itemView.setOnClickListener(v -> {
				int pos = getLayoutPosition();
				if (pos < 0 || pos >= rows.size() || !(rows.get(pos) instanceof ShowAll)) {
					return;
				}
				Group g = ((ShowAll) rows.get(pos)).group;
				g.state = 2;
				rebuildRows();
				notifyDataSetChanged();
			});
		}

		void onBind(Group g) {
			label.setText(itemView.getContext().getString(R.string.category_show_all_fmt, g.items.size()));
		}
	}

	private class ItemHolder extends RecyclerView.ViewHolder {
		private final ImageView icon;
		private final TextView name;
		private final TextView author;
		private final TextView version;
		private final TextView stats;
		private final ImageView favorite;

		ItemHolder(View itemView) {
			super(itemView);
			icon = itemView.findViewById(R.id.list_image);
			name = itemView.findViewById(R.id.list_title);
			author = itemView.findViewById(R.id.list_author);
			version = itemView.findViewById(R.id.list_version);
			stats = itemView.findViewById(R.id.list_stats);
			favorite = itemView.findViewById(R.id.list_favorite);
			itemView.setOnClickListener(v -> {
				AppItem item = (AppItem) v.getTag();
				if (item != null) {
					Config.startApp(v.getContext(), item.getTitle(), item.getPathExt(), false);
				}
			});
			itemView.setOnCreateContextMenuListener(contextMenuListener);
		}

		void onBind(AppItem item) {
			Drawable d = Drawable.createFromPath(item.getImagePathExt());
			if (d != null) {
				d.setFilterBitmap(false);
				icon.setImageDrawable(d);
			} else {
				icon.setImageResource(R.mipmap.ic_launcher);
			}
			name.setText(item.getTitle());
			author.setText(item.getAuthor());
			version.setText(item.getVersion());
			favorite.setVisibility(item.isFavorite() ? View.VISIBLE : View.GONE);

			String playtime = item.getPlaytimeText();
			String jarSize = item.getJarSizeText();
			StringBuilder sb = new StringBuilder();
			Context context = stats.getContext();
			if (playtime != null) {
				sb.append(context.getString(R.string.playtime_fmt, playtime));
				if (item.getLastPlayed() > 0) {
					sb.append(" · ").append(context.getString(R.string.last_played_fmt,
							DateUtils.getRelativeTimeSpanString(item.getLastPlayed())));
				}
			} else {
				sb.append(context.getString(R.string.never_played));
			}
			if (jarSize != null) {
				sb.append(" · ").append(jarSize);
			}
			stats.setText(sb);
			stats.setVisibility(View.VISIBLE);
			itemView.setTag(item);
		}
	}
}
