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

import android.content.SharedPreferences;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.databinding.ListRowGridJarBinding;
import ru.playsoftware.j2meloader.databinding.ListRowJarBinding;

public class AppsListAdapter extends ListAdapter<AppItem, AppsListAdapter.AppViewHolder> implements Filterable {
	static final int LAYOUT_TYPE_LIST = 0;
	static final int LAYOUT_TYPE_GRID = 1;
	static final int LAYOUT_TYPE_CARD = 2;

	private final View.OnCreateContextMenuListener contextMenuListener;
	private List<AppItem> list = new ArrayList<>();
	private final AppFilter appFilter = new AppFilter();
	private CharSequence filterConstraint;
	private View emptyView;
	private int layout = LAYOUT_TYPE_LIST;
	private int selected = -1;
	private SharedPreferences prefs;
	private Set<String> favorites = new HashSet<>();

	AppsListAdapter(View.OnCreateContextMenuListener contextMenuListener) {
		super(new DiffUtil.ItemCallback<AppItem>() {
			@Override
			public boolean areItemsTheSame(@NonNull AppItem oldItem, @NonNull AppItem newItem) {
				return oldItem.getId() == newItem.getId();
			}

			@Override
			public boolean areContentsTheSame(@NonNull AppItem oldItem, @NonNull AppItem newItem) {
				return oldItem.getTitle().equals(newItem.getTitle()) &&
						oldItem.getVersion().equals(newItem.getVersion());
			}
		});
		this.contextMenuListener = contextMenuListener;
	}

	@Override
	public int getItemViewType(int position) {
		return layout;
	}

	@NonNull
	@Override
	public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		LayoutInflater inflater = LayoutInflater.from(parent.getContext());
		if (viewType == LAYOUT_TYPE_CARD) {
			return new CardViewHolder(parent, contextMenuListener);
		}
		if (viewType == 1) {
			ListRowGridJarBinding binding = ListRowGridJarBinding.inflate(inflater, parent, false);
			int ph = parent.getMeasuredHeight();
			if (ph > 0) {
				binding.getRoot().setMinimumHeight(ph / 6);
			}
			binding.listTitle.setSelected(true);
			return new AppViewHolder(binding, contextMenuListener);
		} else {
			ListRowJarBinding binding = ListRowJarBinding.inflate(inflater, parent, false);
			return new AppListViewHolder(binding, contextMenuListener);
		}
	}

	@Override
	public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
		holder.onBind(getItem(position));
		holder.setSelectedState(position == selected);
		if (holder instanceof AppListViewHolder) {
			View itemView = holder.itemView;
			if (position != selected) {
				android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
				card.setColor(0x22808080);
				card.setCornerRadius(ru.playsoftware.j2meloader.util.Fonts.f(10));
				itemView.setBackground(card);
				android.view.ViewGroup.LayoutParams lp = itemView.getLayoutParams();
				if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
					int m = ru.playsoftware.j2meloader.util.Fonts.f(3);
					((android.view.ViewGroup.MarginLayoutParams) lp).setMargins(m * 2, m, m * 2, m);
				}
			}
		}
		AppItem item = getItem(position);
		boolean isNew = prefs != null
				&& prefs.getLong("lp_" + new java.io.File(item.getPathExt()).getName(), 0) == 0;
		holder.setFavorite(favorites.contains(item.getPathExt()), isNew && !item.isBuiltin(), item);
		if (prefs != null && !item.isBuiltin()) {
			String tk = "gtitle_" + new java.io.File(item.getPathExt()).getName();
			if (!item.getTitle().equals(prefs.getString(tk, null))) {
				prefs.edit().putString(tk, item.getTitle()).apply();
			}
			String ik = "gicon_" + new java.io.File(item.getPathExt()).getName();
			String ip = item.getImagePathExt();
			if (ip != null && !ip.equals(prefs.getString(ik, null))) {
				prefs.edit().putString(ik, ip).apply();
			}
		}
	}

	void setPreferences(SharedPreferences prefs) {
		this.prefs = prefs;
		reloadFavorites();
	}

	void reloadFavorites() {
		if (prefs != null) {
			favorites = new HashSet<>(prefs.getStringSet("pref_favorites", new HashSet<>()));
		}
	}

	/** Re-applies filter and ordering (favorites first, then recently played). */
	void refreshOrder() {
		reloadFavorites();
		appFilter.filter(filterConstraint);
		if (onListChanged != null) onListChanged.run();
	}

	private List<AppItem> reorder(List<AppItem> in) {
		if (prefs == null || in == null) {
			return in;
		}
		List<AppItem> out = new ArrayList<>(in);
		final String order = prefs.getString("pref_list_order", "recent");
		final java.util.Properties stats = emptyView == null ? new java.util.Properties()
				: ru.playsoftware.j2meloader.util.GameStats.snapshot(emptyView.getContext());
		Collections.sort(out, (a, b) -> {
			boolean fa = favorites.contains(a.getPathExt());
			boolean fb = favorites.contains(b.getPathExt());
			if (fa != fb) {
				return fa ? -1 : 1;
			}
			if ("name".equals(order)) {
				return a.getTitle().compareToIgnoreCase(b.getTitle());
			}
			if ("most".equals(order)) {
				long ta = ru.playsoftware.j2meloader.util.GameStats.time(stats, new java.io.File(a.getPathExt()).getName());
				long tb = ru.playsoftware.j2meloader.util.GameStats.time(stats, new java.io.File(b.getPathExt()).getName());
				if (ta != tb) return ta > tb ? -1 : 1;
				return a.getTitle().compareToIgnoreCase(b.getTitle());
			}
			long la = prefs.getLong("lp_" + new java.io.File(a.getPathExt()).getName(), 0);
			long lb = prefs.getLong("lp_" + new java.io.File(b.getPathExt()).getName(), 0);
			if (la == lb) {
				return 0;
			}
			if (la == 0) {
				return 1;
			}
			if (lb == 0) {
				return -1;
			}
			return la > lb ? -1 : 1;
		});
		return out;
	}

	int getSelected() {
		return selected;
	}

	void setSelected(int position) {
		int old = selected;
		selected = position;
		if (old >= 0 && old < getItemCount()) {
			notifyItemChanged(old);
		}
		if (position >= 0 && position < getItemCount()) {
			notifyItemChanged(position);
		}
	}

	AppItem itemAt(int position) {
		return getItem(position);
	}

	private List<AppItem> allItems = new ArrayList<>();
	private String category = "";
	private Runnable onListChanged;

	void setOnListChanged(Runnable r) {
		onListChanged = r;
	}

	int ownedCount() {
		int n = 0;
		for (AppItem a : list) if (!isApp(a)) n++;
		return n;
	}

	/** Selects a freshly installed game once the list shows it. */
	private void applyPendingSelect() {
		if (prefs == null) {
			return;
		}
		String path = prefs.getString("pending_select", null);
		if (path == null) {
			return;
		}
		List<AppItem> cur = getCurrentList();
		for (int i = 0; i < cur.size(); i++) {
			if (path.equals(cur.get(i).getPathExt())) {
				prefs.edit().remove("pending_select").apply();
				setSelected(i);
				return;
			}
		}
	}

	String getCategory() {
		return category;
	}

	void setCategory(String c) {
		category = c == null ? "" : c;
		appFilter.filter(filterConstraint);
	}

	/** Categories used by the games of the active phone. */
	List<String> categories() {
		java.util.TreeSet<String> set = new java.util.TreeSet<>();
		if (prefs != null) {
			for (AppItem a : list) {
				if (isApp(a) != (kind == 1)) continue;
				String c = prefs.getString("cat_" + a.getPathExt(), "");
				if (c != null && !c.trim().isEmpty()) set.add(c.trim());
			}
		}
		return new ArrayList<>(set);
	}

	private int kind = 0;

	/** 0 = games, 1 = applications. */
	void setKind(int k) {
		kind = k;
		category = "";
		appFilter.filter(filterConstraint);
		if (onListChanged != null) onListChanged.run();
	}

	boolean isApp(AppItem a) {
		return prefs != null && prefs.getBoolean("isapp_" + a.getPathExt(), false);
	}

	/** Every game of the active phone (ignores the search filter). */
	List<AppItem> allOwned() {
		return ownedByActive(allItems);
	}

	List<AppItem> favorites() {
		List<AppItem> out = new ArrayList<>();
		if (prefs == null) return out;
		for (AppItem a : list) {
			if (prefs.getBoolean("fav_" + a.getPathExt(), false)) out.add(a);
		}
		final List<String> order = new ArrayList<>(java.util.Arrays.asList(prefs.getString("fav_order", "").split("\\|")));
		Collections.sort(out, (x, y) -> {
			int ix = order.indexOf(x.getPathExt()), iy = order.indexOf(y.getPathExt());
			if (ix < 0) ix = Integer.MAX_VALUE;
			if (iy < 0) iy = Integer.MAX_VALUE;
			return Integer.compare(ix, iy);
		});
		return out.size() > 8 ? new ArrayList<>(out.subList(0, 8)) : out;
	}

	private void saveFavOrder(List<AppItem> favs) {
		StringBuilder sb = new StringBuilder();
		for (AppItem a : favs) {
			if (sb.length() > 0) sb.append('|');
			sb.append(a.getPathExt());
		}
		prefs.edit().putString("fav_order", sb.toString()).apply();
	}

	void moveFavorite(AppItem item, int delta) {
		List<AppItem> favs = favorites();
		int i = -1;
		for (int k = 0; k < favs.size(); k++) if (favs.get(k).getPathExt().equals(item.getPathExt())) i = k;
		int j = i + delta;
		if (i < 0 || j < 0 || j >= favs.size()) return;
		Collections.swap(favs, i, j);
		saveFavOrder(favs);
	}

	void reorderFavorite(int from, int to) {
		List<AppItem> favs = favorites();
		if (from < 0 || to < 0 || from >= favs.size() || to >= favs.size() || from == to) return;
		AppItem it = favs.remove(from);
		favs.add(to, it);
		saveFavOrder(favs);
	}

	private List<AppItem> inCategory(List<AppItem> all) {
		List<AppItem> in = new ArrayList<>();
		for (AppItem a : all) {
			// in List mode Music Player and Gallery are the two rows above the list
			if (layout == LAYOUT_TYPE_LIST && a.isBuiltin() && !a.getPath().endsWith("/__camera")) continue;
			if (isApp(a) == (kind == 1)) in.add(a);
		}
		if (prefs != null && kind == 0) {
			String flt = prefs.getString("games_filter", "all");
			if (!"all".equals(flt)) {
				List<AppItem> keep = new ArrayList<>();
				for (AppItem a : in) {
					if (a.isBuiltin()) {
						keep.add(a);
						continue;
					}
					String k = new java.io.File(a.getPathExt()).getName();
					boolean ok;
					if ("fav".equals(flt)) ok = favorites.contains(a.getPathExt());
					else if ("unplayed".equals(flt)) ok = prefs.getLong("lp_" + k, 0) == 0
							&& prefs.getLong("lp_" + a.getTitle().replace(' ', '_'), 0) == 0;
					else ok = prefs.getInt("compat_" + k, 0) == 1;
					if (ok) keep.add(a);
				}
				in = keep;
			}
		}
		if (category.isEmpty() || prefs == null) {
			return in;
		}
		List<AppItem> out = new ArrayList<>();
		for (AppItem a : in) {
			if (category.equals(prefs.getString("cat_" + a.getPathExt(), "").trim())) out.add(a);
		}
		return out;
	}

	void setItems(List<AppItem> items) {
		allItems = items;
		list = ownedByActive(items);
		appFilter.filter(filterConstraint);
		if (onListChanged != null) onListChanged.run();
	}

	/** Re-reads which games belong to the active phone (after switching phones). */
	void refreshOwner() {
		list = ownedByActive(allItems);
		appFilter.filter(filterConstraint);
		if (onListChanged != null) onListChanged.run();
	}

	/** Every phone has its own games: a game belongs to the phone it was added on. */
	private List<AppItem> ownedByActive(List<AppItem> items) {
		if (prefs == null || emptyView == null) {
			return items;
		}
		android.content.Context ctx = emptyView.getContext();
		String active = ru.playsoftware.j2meloader.config.PhoneProfiles.active(ctx).getName();
		Set<String> phones = new HashSet<>();
		for (ru.playsoftware.j2meloader.config.Profile ph : ru.playsoftware.j2meloader.config.PhoneProfiles.list()) {
			phones.add(ph.getName());
		}
		SharedPreferences.Editor ed = null;
		List<AppItem> out = new ArrayList<>();
		for (AppItem a : items) {
			if (a.isBuiltin()) {
				out.add(a);
				continue;
			}
			String key = "own_" + a.getPathExt();
			String owner = prefs.getString(key, null);
			boolean known = false;
			if (owner != null) {
				for (String s : owner.split("\\|")) {
					if (phones.contains(s)) known = true;
				}
			}
			if (!known) {
				owner = active;
				if (ed == null) ed = prefs.edit();
				ed.putString(key, owner);
			}
			if (ru.playsoftware.j2meloader.config.PhoneProfiles.owns(owner, active)) {
				out.add(a);
			}
		}
		if (ed != null) ed.apply();
		return out;
	}

	@Override
	public Filter getFilter() {
		return appFilter;
	}

	void setEmptyView(View emptyView) {
		this.emptyView = emptyView;
	}

	void setLayout(int layout) {
		boolean changed = this.layout != layout;
		this.layout = layout;
		if (changed && !allItems.isEmpty()) appFilter.filter(filterConstraint);
	}

	private static java.util.Properties statsSnap;
	private static long statsAt;

	/** Stats file read at most every 2 seconds, so scrolling does not hit the disk on every bind. */
	static synchronized java.util.Properties stats(android.content.Context c) {
		long now = android.os.SystemClock.uptimeMillis();
		if (statsSnap == null || now - statsAt > 2000) {
			statsSnap = ru.playsoftware.j2meloader.util.GameStats.snapshot(c);
			statsAt = now;
		}
		return statsSnap;
	}

	private static final android.util.LruCache<String, android.graphics.Bitmap> COVERS =
			new android.util.LruCache<>(48);

	static android.graphics.Bitmap coverBitmap(java.io.File f) {
		String k = f.getPath() + f.lastModified();
		android.graphics.Bitmap b = COVERS.get(k);
		if (b != null) return b;
		android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
		o.inJustDecodeBounds = true;
		android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
		if (o.outWidth <= 0) return null;
		o.inSampleSize = Math.max(1, o.outWidth / 160);
		o.inJustDecodeBounds = false;
		b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
		if (b != null) COVERS.put(k, b);
		return b;
	}

	static class AppViewHolder extends RecyclerView.ViewHolder {
		private final ImageView icon;
		private final TextView name;
		private Drawable normalBackground;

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
				if (adapter != null) {
					AppItem item = adapter.getItem(getLayoutPosition());
					Config.startApp(v.getContext(), item.getTitle(), item.getPathExt(), false);
				}
			});
			itemView.setOnCreateContextMenuListener(contextMenuListener);
			normalBackground = itemView.getBackground();
		}

		void setFavorite(boolean favorite, boolean isNew, AppItem item) {
			String t = (favorite ? "\u2605 " : "") + (isNew ? "\u25CF " : "") + item.getTitle();
			if (!(this instanceof AppListViewHolder) && !item.isBuiltin()) {
				long ms = ru.playsoftware.j2meloader.util.GameStats.time(stats(itemView.getContext()),
						new java.io.File(item.getPathExt()).getName());
				if (ms > 0) t += "\n\u23F1 " + ru.playsoftware.j2meloader.util.GameStats.format(ms);
			}
			name.setText(t);
		}

		void setSelectedState(boolean isSelected) {
			float s = isSelected ? 1.08f : 1f;
			itemView.animate().scaleX(s).scaleY(s).setDuration(120).start();
			ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
			if (isSelected) {
				if (th != null && th.bmp(th.listSel) != null) {
					itemView.setBackground(new android.graphics.drawable.BitmapDrawable(itemView.getResources(), th.bmp(th.listSel)));
				} else {
					android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
					gd.setColor(th != null ? (0xAA000000 | (th.hi() & 0xFFFFFF)) : 0x663C8DFF);
					gd.setCornerRadius(14f * itemView.getResources().getDisplayMetrics().density);
					itemView.setBackground(gd);
				}
				name.setTextColor(ru.playsoftware.j2meloader.home.Brand.selFg());
			} else {
				itemView.setBackground(normalBackground);
				name.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg());
			}
		}

		void onBind(AppItem item) {
			Drawable icon = null;
			if (!item.isBuiltin()) {
				try {
					java.io.File cf = ru.playsoftware.j2meloader.home.GameMeta.cover(itemView.getContext(),
							new java.io.File(item.getPathExt()).getName());
					if (cf.isFile()) {
						android.graphics.Bitmap cb = coverBitmap(cf);
						if (cb != null) {
							icon = new android.graphics.drawable.BitmapDrawable(itemView.getResources(), cb);
						}
					}
				} catch (Throwable ignored) {
				}
			}
			if (icon == null) icon = Drawable.createFromPath(item.getImagePathExt());
			if (icon == null && !item.isBuiltin()) {
				icon = androidx.core.content.ContextCompat.getDrawable(itemView.getContext(), R.mipmap.ic_launcher);
			}
			if (icon != null) {
				icon.setFilterBitmap(false);
				int[] sk = item.isBuiltin() ? new int[]{0, 0} : ru.playsoftware.j2meloader.util.GameStats.streakInfo(
						itemView.getContext(), ru.playsoftware.j2meloader.util.GameStats.snapshot(itemView.getContext()),
						new java.io.File(item.getPathExt()).getName());
				if (sk[0] >= 1) icon = badged(icon, "\uD83D\uDD25" + sk[0], sk[1] == 1);
				this.icon.setImageDrawable(icon);
			} else if (item.isBuiltin()) {
				this.icon.setImageResource(item.getPath().endsWith("/__music") ? R.drawable.ic_app_music
						: item.getPath().endsWith("/__gallery") ? R.drawable.ic_app_gallery : R.drawable.ic_camera_bar);
			}
			name.setText(item.getTitle());
			name.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg());
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(name, this instanceof AppListViewHolder ? 1f : 0.87f);
			itemView.setTag(item);
		}
	}

	/** The icon with a very small streak badge centred at the bottom; grey when the streak is not active today. */
	public static Drawable badged(Drawable d, String text, boolean active) {
		try {
			int sz = 96;
			android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888);
			android.graphics.Canvas c = new android.graphics.Canvas(bm);
			d.setBounds(0, 0, sz, sz);
			d.draw(c);
			android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
			p.setTextSize(sz * 0.22f);
			p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
			float w = p.measureText(text) + sz * 0.1f, h = sz * 0.28f;
			float x0 = (sz - w) / 2f;
			p.setColor(0xB0000000);
			c.drawRoundRect(x0, sz - h, x0 + w, sz, h / 2f, h / 2f, p);
			if (!active) {
				android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
				cm.setSaturation(0f);
				p.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
			}
			p.setColor(active ? 0xFFFFFFFF : 0xFF9A9A9A);
			c.drawText(text, x0 + sz * 0.05f, sz - h * 0.27f, p);
			return new android.graphics.drawable.BitmapDrawable(bm);
		} catch (Throwable e) {
			return d;
		}
	}

	/** One big page per game for the swipeable Card view: icon, title, details and screenshots. */
	static class CardViewHolder extends AppViewHolder {
		private final TextView sub;
		private final android.widget.LinearLayout shots;
		private final TextView none;

		private static android.widget.LinearLayout build(ViewGroup parent, TextView[] out, ImageView[] icon,
														  android.widget.LinearLayout[] shotsOut) {
			android.content.Context c = parent.getContext();
			int u = ru.playsoftware.j2meloader.util.Fonts.f(8);
			android.widget.LinearLayout root = new android.widget.LinearLayout(c);
			root.setOrientation(android.widget.LinearLayout.VERTICAL);
			root.setPadding(u, u, u, u);
			android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
			bg.setColor(0x33808080);
			bg.setCornerRadius(ru.playsoftware.j2meloader.util.Fonts.f(14));
			root.setBackground(bg);
			int pw = parent.getWidth() > 0 ? parent.getWidth() : c.getResources().getDisplayMetrics().widthPixels;
			int ph = parent.getHeight() > 0 ? parent.getHeight() : c.getResources().getDisplayMetrics().heightPixels / 2;
			RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Math.round(pw * 0.84f), Math.max(ph - u, 1));
			lp.setMargins(Math.round(pw * 0.04f), u / 2, Math.round(pw * 0.04f), u / 2);
			root.setLayoutParams(lp);

			android.widget.LinearLayout head = new android.widget.LinearLayout(c);
			head.setGravity(android.view.Gravity.CENTER_VERTICAL);
			ImageView ic = new ImageView(c);
			int isz = ru.playsoftware.j2meloader.util.Fonts.f(40);
			android.widget.LinearLayout.LayoutParams il = new android.widget.LinearLayout.LayoutParams(isz, isz);
			il.rightMargin = u;
			head.addView(ic, il);
			android.widget.LinearLayout tx = new android.widget.LinearLayout(c);
			tx.setOrientation(android.widget.LinearLayout.VERTICAL);
			TextView t = new TextView(c);
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			t.setTypeface(ru.playsoftware.j2meloader.util.Fonts.bold(c));
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(t, 1f);
			TextView sb = new TextView(c);
			sb.setSingleLine(true);
			sb.setEllipsize(android.text.TextUtils.TruncateAt.END);
			sb.setTypeface(ru.playsoftware.j2meloader.util.Fonts.regular(c));
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(sb, 0.75f);
			tx.addView(t);
			tx.addView(sb);
			head.addView(tx, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
			root.addView(head, new android.widget.LinearLayout.LayoutParams(-1, -2));

			android.widget.LinearLayout sh = new android.widget.LinearLayout(c);
			android.widget.LinearLayout.LayoutParams sl = new android.widget.LinearLayout.LayoutParams(-1, 0, 1f);
			sl.topMargin = u;
			root.addView(sh, sl);
			out[0] = t;
			out[1] = sb;
			icon[0] = ic;
			shotsOut[0] = sh;
			return root;
		}

		private CardViewHolder(ViewGroup parent, TextView[] t, ImageView[] ic, android.widget.LinearLayout[] sh,
							   View.OnCreateContextMenuListener l) {
			super(build(parent, t, ic, sh), t[0], ic[0], l);
			sub = t[1];
			shots = sh[0];
			none = new TextView(parent.getContext());
		}

		CardViewHolder(ViewGroup parent, View.OnCreateContextMenuListener l) {
			this(parent, new TextView[2], new ImageView[1], new android.widget.LinearLayout[1], l);
		}

		@Override
		void onBind(AppItem item) {
			super.onBind(item);
			android.content.Context c = itemView.getContext();
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(sub, 0.75f);
			sub.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
			long played = ru.playsoftware.j2meloader.util.GameStats.time(stats(c),
					new java.io.File(item.getPathExt()).getName());
			String yr = "";
			try {
				org.json.JSONObject mj = ru.playsoftware.j2meloader.home.GameMeta.get(c, new java.io.File(item.getPathExt()).getName());
				if (mj != null && !mj.optBoolean("none")) yr = mj.optString("year", "");
			} catch (Throwable ignored) {
			}
			sub.setText("v" + item.getVersion()
					+ (played > 0 ? " \u00B7 \u23F1 " + ru.playsoftware.j2meloader.util.GameStats.format(played) : "")
					+ (yr.isEmpty() ? "" : " \u00B7 " + yr)
					+ (item.getAuthor() == null || item.getAuthor().isEmpty() ? "" : " \u00B7 " + item.getAuthor()));
			shots.removeAllViews();
			java.io.File dir = new java.io.File(new java.io.File(c.getApplicationContext().getFilesDir(), "game_shots"),
					item.getTitle().replaceAll("[^A-Za-z0-9 ._-]", "_"));
			java.io.File[] fs = dir.listFiles();
			int n = 0;
			if (fs != null) {
				java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
				int gap = ru.playsoftware.j2meloader.util.Fonts.f(4);
				for (java.io.File f : fs) {
					if (n >= 3) break;
					android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
					o.inJustDecodeBounds = true;
					android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
					if (o.outWidth <= 0) continue;
					o.inSampleSize = Math.max(1, o.outWidth / 300);
					o.inJustDecodeBounds = false;
					android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
					if (b == null) continue;
					ImageView iv = new ImageView(c);
					iv.setImageBitmap(b);
					iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
					android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, -1, 1f);
					if (n > 0) lp.leftMargin = gap;
					shots.addView(iv, lp);
					n++;
				}
			}
			if (n == 0) {
				TextView t = new TextView(c);
				t.setText("No screenshots yet");
				t.setGravity(android.view.Gravity.CENTER);
				t.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
				ru.playsoftware.j2meloader.util.Fonts.applyFixed(t, 0.8f);
				shots.addView(t, new android.widget.LinearLayout.LayoutParams(-1, -1));
			}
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
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(author, 0.8f);
			ru.playsoftware.j2meloader.util.Fonts.applyFixed(version, 0.8f);
			author.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
			version.setTextColor(ru.playsoftware.j2meloader.home.Brand.fg2());
			author.setText(item.getAuthor());

			long played = ru.playsoftware.j2meloader.util.GameStats.time(itemView.getContext(),
					new java.io.File(item.getPathExt()).getName());
			int cr = androidx.preference.PreferenceManager.getDefaultSharedPreferences(itemView.getContext())
					.getInt("compat_" + new java.io.File(item.getPathExt()).getName(), 0);
			version.setText("v" + item.getVersion() + " \u00B7 "
					+ ru.playsoftware.j2meloader.util.GameStats.format(played)
					+ (cr == 1 ? " \u2714" : cr == 2 ? " ~" : cr == 3 ? " \u2716" : ""));
		}
	}

	class AppFilter extends Filter {

		@Override
		protected FilterResults performFiltering(CharSequence constraint) {
			FilterResults results = new FilterResults();
			List<AppItem> base = inCategory(list);
			if (isEmpty(constraint)) {
				results.count = base.size();
				results.values = base;
			} else {
				ArrayList<AppItem> resultList = new ArrayList<>();
				for (AppItem item : base) {
					String category = prefs == null ? "" : prefs.getString("cat_" + item.getPathExt(), "");
					if (item.getTitle().toLowerCase().contains(constraint) ||
							item.getAuthor().toLowerCase().contains(constraint) ||
							category.toLowerCase().contains(constraint)) {
						resultList.add(item);
					}
				}
				results.count = resultList.size();
				results.values = resultList;
			}
			return results;
		}

		boolean isEmpty(CharSequence constraint) {
			return constraint == null || constraint.toString().trim().length() == 0;
		}

		@Override
		protected void publishResults(CharSequence constraint, FilterResults results) {
			filterConstraint = constraint;
			//noinspection unchecked
			submitList(reorder((List<AppItem>) results.values), AppsListAdapter.this::applyPendingSelect);
			if (results.count > 0) {
				emptyView.setVisibility(View.GONE);
			} else {
				if (list.isEmpty() || isEmpty(constraint)) {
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
