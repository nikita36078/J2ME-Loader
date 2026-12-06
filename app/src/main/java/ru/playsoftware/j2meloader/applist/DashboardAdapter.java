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
import android.graphics.drawable.Drawable;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.StatsDaily;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.databinding.DashboardHeatmapBinding;
import ru.playsoftware.j2meloader.databinding.DashboardRowBinding;
import ru.playsoftware.j2meloader.databinding.DashboardSectionBinding;
import ru.playsoftware.j2meloader.databinding.DashboardStatsBinding;

/**
 * Fourth view: a read-only stats dashboard. Aggregates the already loaded
 * app list in memory (no extra DB query) and shows a 2x2 summary block plus
 * four Top-5 sections (longest played, recently favorited, recently installed,
 * recently played). Tapping a row launches the game; long-press opens the
 * shared context menu.
 */
class DashboardAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
	private static final int TYPE_STATS = 0;
	private static final int TYPE_HEATMAP = 1;
	private static final int TYPE_SECTION = 2;
	private static final int TYPE_ITEM = 3;

	private static final int TOP_N = 5;

	/** a flat row: a special block (item==null, section<0), a section header
	 *  (item==null, section>=0) or a Top-5 entry */
	private static final int BLOCK_STATS = -1;
	private static final int BLOCK_HEATMAP = -2;

	private static final class Row {
		final int section;
		final AppItem item;

		Row(int section, AppItem item) {
			this.section = section;
			this.item = item;
		}
	}

	// section ids double as the section-header string lookup
	private static final int SEC_PLAYTIME = 0;
	private static final int SEC_FAVORITE = 1;
	private static final int SEC_INSTALLED = 2;
	private static final int SEC_LASTPLAYED = 3;
	private static final int[] SECTIONS = {SEC_LASTPLAYED, SEC_PLAYTIME, SEC_FAVORITE, SEC_INSTALLED};

	private final View.OnCreateContextMenuListener contextMenuListener;
	private final List<Row> rows = new ArrayList<>();
	private final List<StatsDaily> heatmapData = new ArrayList<>();
	private Stats stats;

	DashboardAdapter(View.OnCreateContextMenuListener contextMenuListener) {
		this.contextMenuListener = contextMenuListener;
	}

	void setItems(List<AppItem> items) {
		List<AppItem> all = items == null ? Collections.<AppItem>emptyList() : items;
		stats = computeStats(all);
		rebuild(all);
	}

	/** per-day play totals for the activity heatmap (see AppRepository) */
	void setHeatmapData(List<StatsDaily> data) {
		heatmapData.clear();
		if (data != null) {
			heatmapData.addAll(data);
		}
		notifyDataSetChanged();
	}

	private static Stats computeStats(List<AppItem> all) {
		Stats s = new Stats();
		s.total = all.size();
		for (AppItem item : all) {
			if (item.getLastPlayed() > 0) {
				s.played++;
			}
			s.totalSize += Math.max(0, item.getJarSize());
			s.totalPlaytime += Math.max(0, item.getPlaytimeMs());
		}
		return s;
	}

	private void rebuild(List<AppItem> all) {
		rows.clear();
		rows.add(new Row(BLOCK_STATS, null)); // stats block
		rows.add(new Row(BLOCK_HEATMAP, null)); // activity heatmap
		for (int section : SECTIONS) {
			List<AppItem> top = topN(all, section);
			rows.add(new Row(section, null)); // section header
			if (top.isEmpty()) {
				continue;
			}
			for (AppItem item : top) {
				rows.add(new Row(section, item));
			}
		}
		notifyDataSetChanged();
	}

	/** the Top-5 games of one section, sorted by that section's metric desc */
	private static List<AppItem> topN(List<AppItem> all, int section) {
		List<AppItem> pool = new ArrayList<>();
		for (AppItem item : all) {
			if (hasMetric(item, section)) {
				pool.add(item);
			}
		}
		pool.sort(sectionComparator(section));
		return pool.size() > TOP_N ? new ArrayList<>(pool.subList(0, TOP_N)) : pool;
	}

	/** a game only qualifies for a section when its metric is actually set */
	private static boolean hasMetric(AppItem item, int section) {
		switch (section) {
			case SEC_PLAYTIME:
				return item.getPlaytimeMs() > 0;
			case SEC_FAVORITE:
				return item.isFavorite() && item.getFavoritedAt() > 0;
			case SEC_INSTALLED:
				return item.getInstalledAt() > 0;
			case SEC_LASTPLAYED:
				return item.getLastPlayed() > 0;
			default:
				return false;
		}
	}

	private static Comparator<AppItem> sectionComparator(int section) {
		switch (section) {
			case SEC_PLAYTIME:
				return (a, b) -> Long.compare(b.getPlaytimeMs(), a.getPlaytimeMs());
			case SEC_FAVORITE:
				return (a, b) -> Long.compare(b.getFavoritedAt(), a.getFavoritedAt());
			case SEC_INSTALLED:
				return (a, b) -> Long.compare(b.getInstalledAt(), a.getInstalledAt());
			case SEC_LASTPLAYED:
				return (a, b) -> Long.compare(b.getLastPlayed(), a.getLastPlayed());
			default:
				return (a, b) -> 0;
		}
	}

	@Override
	public int getItemViewType(int position) {
		Row row = rows.get(position);
		if (row.section == BLOCK_STATS) {
			return TYPE_STATS;
		}
		if (row.section == BLOCK_HEATMAP) {
			return TYPE_HEATMAP;
		}
		return row.item == null ? TYPE_SECTION : TYPE_ITEM;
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
			case TYPE_STATS:
				return new StatsViewHolder(DashboardStatsBinding.inflate(inflater, parent, false));
			case TYPE_HEATMAP:
				return new HeatmapViewHolder(DashboardHeatmapBinding.inflate(inflater, parent, false));
			case TYPE_SECTION:
				return new SectionViewHolder(DashboardSectionBinding.inflate(inflater, parent, false));
			default:
				return new ItemViewHolder(DashboardRowBinding.inflate(inflater, parent, false));
		}
	}

	@Override
	public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
		Row row = rows.get(position);
		if (holder instanceof StatsViewHolder) {
			((StatsViewHolder) holder).onBind(stats);
		} else if (holder instanceof HeatmapViewHolder) {
			((HeatmapViewHolder) holder).heatmap.setData(heatmapData);
		} else if (holder instanceof SectionViewHolder) {
			((SectionViewHolder) holder).onBind(row.section);
		} else {
			((ItemViewHolder) holder).onBind(row.item, row.section);
		}
	}

	private static int sectionTitleRes(int section) {
		switch (section) {
			case SEC_PLAYTIME:
				return R.string.dash_top_playtime;
			case SEC_FAVORITE:
				return R.string.dash_recent_favorite;
			case SEC_INSTALLED:
				return R.string.dash_recent_installed;
			case SEC_LASTPLAYED:
				return R.string.dash_recent_played;
			default:
				return R.string.dash_top_playtime;
		}
	}

	/** the right-hand metric text for a row, per its section */
	private static String metricFor(AppItem item, int section) {
		switch (section) {
			case SEC_PLAYTIME:
				return item.getPlaytimeText();
			case SEC_FAVORITE:
			case SEC_INSTALLED:
			case SEC_LASTPLAYED:
				long ts = section == SEC_FAVORITE ? item.getFavoritedAt()
						: section == SEC_INSTALLED ? item.getInstalledAt() : item.getLastPlayed();
				return DateUtils.getRelativeTimeSpanString(ts, System.currentTimeMillis(),
						DateUtils.DAY_IN_MILLIS).toString();
			default:
				return "";
		}
	}

	private static final class Stats {
		int total;
		int played;
		long totalSize;
		long totalPlaytime;
	}

	private final class StatsViewHolder extends RecyclerView.ViewHolder {
		private final TextView totalValue;
		private final TextView totalLabel;
		private final TextView playedValue;
		private final TextView playedLabel;
		private final TextView sizeValue;
		private final TextView timeValue;

		StatsViewHolder(DashboardStatsBinding binding) {
			super(binding.getRoot());
			totalValue = binding.statTotalValue;
			totalLabel = binding.statTotalLabel;
			playedValue = binding.statPlayedValue;
			playedLabel = binding.statPlayedLabel;
			sizeValue = binding.statSizeValue;
			timeValue = binding.statTimeValue;
		}

		void onBind(Stats s) {
			Context context = totalValue.getContext();
			totalValue.setText(String.valueOf(s.total));
			playedValue.setText(String.valueOf(s.played));
			// "已玩过 · 7.5%"
			String pct = s.total == 0 ? "0%"
					: String.format(java.util.Locale.getDefault(),
					"%.1f%%", s.played * 100.0 / s.total);
			playedLabel.setText(context.getString(R.string.dash_played_pct, pct));
			sizeValue.setText(formatSize(s.totalSize));
			timeValue.setText(formatDuration(s.totalPlaytime));
		}
	}

	private static final class HeatmapViewHolder extends RecyclerView.ViewHolder {
		final HeatmapView heatmap;

		HeatmapViewHolder(DashboardHeatmapBinding binding) {
			super(binding.getRoot());
			heatmap = binding.dashboardHeatmap;
		}
	}

	private static final class SectionViewHolder extends RecyclerView.ViewHolder {
		private final TextView title;

		SectionViewHolder(DashboardSectionBinding binding) {
			super(binding.getRoot());
			title = binding.dashboardSectionTitle;
		}

		void onBind(int section) {
			title.setText(sectionTitleRes(section));
		}
	}

	private final class ItemViewHolder extends RecyclerView.ViewHolder {
		private final ImageView icon;
		private final TextView title;
		private final TextView metric;

		ItemViewHolder(DashboardRowBinding binding) {
			super(binding.getRoot());
			icon = binding.dashboardRowIcon;
			title = binding.dashboardRowTitle;
			metric = binding.dashboardRowMetric;
			itemView.setOnClickListener(v -> {
				AppItem item = (AppItem) itemView.getTag();
				if (item != null) {
					Config.startApp(v.getContext(), item.getTitle(), item.getPathExt(), false);
				}
			});
			itemView.setOnCreateContextMenuListener(contextMenuListener);
		}

		void onBind(AppItem item, int section) {
			Drawable d = Drawable.createFromPath(item.getImagePathExt());
			if (d != null) {
				d.setFilterBitmap(false);
				icon.setImageDrawable(d);
			} else {
				icon.setImageResource(R.mipmap.ic_launcher);
			}
			title.setText(item.getTitle());
			metric.setText(metricFor(item, section));
			itemView.setTag(item);
		}
	}

	/** human readable total size, e.g. "2.8 GB" / "412 MB" */
	private static String formatSize(long bytes) {
		if (bytes <= 0) {
			return "0 B";
		}
		final String[] units = {"B", "KB", "MB", "GB", "TB"};
		int u = 0;
		double v = bytes;
		while (v >= 1024 && u < units.length - 1) {
			v /= 1024;
			u++;
		}
		if (u == 0) {
			return ((long) v) + " " + units[u];
		}
		return (v >= 10 ? Math.round(v) : Math.round(v * 10) / 10.0) + " " + units[u];
	}

	/** human readable total duration, e.g. "41h 23m" or "23m" */
	private static String formatDuration(long ms) {
		if (ms <= 0) {
			return "0m";
		}
		long minutes = ms / 60000;
		if (minutes == 0) {
			return "<1m";
		}
		long hours = minutes / 60;
		minutes %= 60;
		if (hours >= 24) {
			long days = hours / 24;
			hours %= 24;
			return days + "d " + hours + "h";
		}
		if (hours > 0) {
			return hours + "h " + minutes + "m";
		}
		return minutes + "m";
	}
}
