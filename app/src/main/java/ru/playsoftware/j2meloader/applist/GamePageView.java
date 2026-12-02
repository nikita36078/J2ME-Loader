package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.playsoftware.j2meloader.home.Brand;
import ru.playsoftware.j2meloader.home.GameMeta;
import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.GameStats;

/** Fullscreen page for one game: icon strip on top (swipe to change game), gallery card below. */
public class GamePageView extends LinearLayout {
	public interface Play {
		void play(AppItem item);
	}

	public interface Actions {
		boolean isFavorite(AppItem item);

		void toggleFavorite(AppItem item);

		void rename(AppItem item);

		void delete(AppItem item);
	}

	private Actions actions;
	private final java.util.Set<String> tried = new java.util.HashSet<>();

	private final LinearLayout strip;
	private final HorizontalScrollView stripScroll;
	private final LinearLayout card;
	private final ScrollView body;
	private final android.view.GestureDetector gd;
	private final List<AppItem> items = new ArrayList<>();
	private int cur;
	private Play play;

	public GamePageView(Context c) {
		super(c);
		setOrientation(VERTICAL);
		stripScroll = new HorizontalScrollView(c);
		stripScroll.setHorizontalScrollBarEnabled(false);
		strip = new LinearLayout(c);
		strip.setOrientation(HORIZONTAL);
		int u = Fonts.f(6);
		strip.setPadding(u, u, u, u);
		stripScroll.addView(strip);
		addView(stripScroll, new LayoutParams(-1, -2));
		body = new ScrollView(c);
		card = new LinearLayout(c);
		card.setOrientation(VERTICAL);
		card.setPadding(u * 2, u * 2, u * 2, u * 2);
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(0x33808080);
		bg.setCornerRadius(Fonts.f(14));
		card.setBackground(bg);
		body.addView(card, new ScrollView.LayoutParams(-1, -2));
		LayoutParams bl = new LayoutParams(-1, 0, 1f);
		bl.setMargins(u, 0, u, u);
		addView(body, bl);
		final float minDx = 80 * c.getResources().getDisplayMetrics().density;
		gd = new android.view.GestureDetector(c, new android.view.GestureDetector.SimpleOnGestureListener() {
			@Override
			public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
				if (a == null || b == null) return false;
				float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
				if (Math.abs(dx) > minDx && Math.abs(dx) > Math.abs(dy) * 1.6f) {
					select(cur + (dx < 0 ? 1 : -1), true);
					return true;
				}
				return false;
			}
		});
	}

	@Override
	public boolean onInterceptTouchEvent(MotionEvent e) {
		gd.onTouchEvent(e);
		return false;
	}

	public void setPlay(Play p) {
		play = p;
	}

	public void setActions(Actions a) {
		actions = a;
	}

	private android.content.SharedPreferences memo() {
		return getContext().getSharedPreferences("card_page", Context.MODE_PRIVATE);
	}

	/** D-pad left/right: previous/next game, wrapping around. */
	public void step(int d) {
		if (items.size() < 2) return;
		select((cur + d + items.size()) % items.size(), true);
	}

	/** D-pad up/down: scroll the card. */
	public void scrollStep(int d) {
		body.smoothScrollBy(0, d * Fonts.f(140));
	}

	/** D-pad OK: boot the game on show. */
	public void playCurrent() {
		if (play != null && cur >= 0 && cur < items.size()) play.play(items.get(cur));
	}

	public int current() {
		return cur;
	}

	/** Replaces the games, keeping the same game selected when it is still there. */
	public void setItems(List<AppItem> list) {
		String keep = cur >= 0 && cur < items.size() ? items.get(cur).getPathExt()
				: memo().getString("last", null);
		items.clear();
		for (AppItem a : list) if (!a.isBuiltin()) items.add(a);
		int idx = 0;
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).getPathExt().equals(keep)) idx = i;
		}
		cur = idx;
		buildStrip();
		showCard();
	}

	private void select(int i, boolean scroll) {
		if (items.isEmpty()) return;
		cur = Math.max(0, Math.min(items.size() - 1, i));
		memo().edit().putString("last", items.get(cur).getPathExt()).apply();
		for (int k = 0; k < strip.getChildCount(); k++) strip.getChildAt(k).setAlpha(k == cur ? 1f : 0.45f);
		View v = strip.getChildAt(cur);
		if (v != null && scroll) {
			final View tv = v;
			stripScroll.post(() -> stripScroll.smoothScrollTo(tv.getLeft() - (stripScroll.getWidth() - tv.getWidth()) / 2, 0));
		}
		showCard();
	}

	private void buildStrip() {
		Context c = getContext();
		strip.removeAllViews();
		int isz = Fonts.f(48);
		for (int i = 0; i < items.size(); i++) {
			final int idx = i;
			AppItem it = items.get(i);
			LinearLayout cell = new LinearLayout(c);
			cell.setOrientation(VERTICAL);
			cell.setGravity(Gravity.CENTER_HORIZONTAL);
			int p = Fonts.f(4);
			cell.setPadding(p, p, p, p);
			ImageView iv = new ImageView(c);
			Drawable d = Drawable.createFromPath(it.getImagePathExt());
			if (d == null) d = androidx.core.content.ContextCompat.getDrawable(c, ru.playsoftware.j2meloader.R.mipmap.ic_launcher);
			if (d != null) {
				d.setFilterBitmap(false);
				int[] sk = GameStats.streakInfo(c, GameStats.snapshot(c), new File(it.getPathExt()).getName());
				if (sk[0] >= 1) d = AppsListAdapter.badged(d, "🔥" + sk[0], sk[1] == 1);
				iv.setImageDrawable(d);
			}
			cell.addView(iv, new LayoutParams(isz, isz));
			TextView t = new TextView(c);
			t.setText((actions != null && actions.isFavorite(it) ? "\u2605 " : "") + it.getTitle());
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			t.setGravity(Gravity.CENTER);
			t.setTextColor(Brand.fg());
			Fonts.applyFixed(t, 0.7f);
			cell.addView(t, new LayoutParams(isz + Fonts.f(24), -2));
			cell.setOnClickListener(v -> select(idx, true));
			cell.setAlpha(i == cur ? 1f : 0.45f);
			strip.addView(cell);
		}
		select(cur, true);
	}

	private TextView text(String s, float size, boolean bold, int color) {
		TextView t = new TextView(getContext());
		t.setText(s);
		t.setTextColor(color);
		t.setTypeface(bold ? Fonts.bold(getContext()) : Fonts.regular(getContext()));
		Fonts.applyFixed(t, size);
		return t;
	}

	private void showCard() {
		Context c = getContext();
		card.removeAllViews();
		if (items.isEmpty() || cur >= items.size()) return;
		AppItem it = items.get(cur);
		String key = new File(it.getPathExt()).getName();
		int gap = Fonts.f(8);
		LinearLayout head = new LinearLayout(c);
		head.setGravity(Gravity.CENTER_VERTICAL);
		TextView tt = text(it.getTitle(), 1.3f, true, Brand.fg());
		head.addView(tt, new LayoutParams(0, -2, 1f));
		if (items.size() > 1) {
			TextView pos = text((cur + 1) + "/" + items.size(), 0.8f, false, Brand.fg2());
			pos.setPadding(Fonts.f(8), 0, 0, 0);
			head.addView(pos);
		}
		tt.setSingleLine(true);
		tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
		final boolean fav = actions != null && actions.isFavorite(it);
		TextView star = text(fav ? "\u2605" : "\u2606", 1.5f, false, fav ? 0xFFFFC107 : Brand.fg2());
		star.setPadding(Fonts.f(10), 0, 0, 0);
		star.setOnClickListener(v -> {
			if (actions != null) actions.toggleFavorite(it);
		});
		head.addView(star);
		card.addView(head);
		card.setOnLongClickListener(v -> {
			menu(it);
			return true;
		});
		tt.setOnLongClickListener(v -> {
			menu(it);
			return true;
		});
		long played = GameStats.time(c, key);
		String sub = "v" + it.getVersion()
				+ (it.getAuthor() == null || it.getAuthor().isEmpty() ? "" : " · " + it.getAuthor());
		card.addView(text(sub, 0.8f, false, Brand.fg2()));
		if (played > 0) {
			card.addView(text("\u23F1 Total playtime: " + GameStats.format(played) + " · " + GameStats.plays(c, key) + " plays",
					0.9f, true, Brand.fg()));
		}
		long lp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(c).getLong("lp_" + key, 0);
		card.addView(text(lp == 0 ? "Not played yet" : "Last played " + android.text.format.DateUtils
				.getRelativeTimeSpanString(lp, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS),
				0.8f, false, Brand.fg2()));

		TextView pb = text("▶  Play", 1f, true, 0xFFFFFFFF);
		pb.setGravity(Gravity.CENTER);
		GradientDrawable pg = new GradientDrawable();
		pg.setColor(Brand.accent != 0 ? Brand.accent : 0xFF3D7BFF);
		pg.setCornerRadius(Fonts.f(10));
		pb.setBackground(pg);
		pb.setPadding(gap, gap, gap, gap);
		pb.setOnClickListener(v -> {
			if (play != null) play.play(it);
		});
		LayoutParams pl = new LayoutParams(-1, -2);
		pl.topMargin = gap;
		card.addView(pb, pl);

		// cover
		File cf = GameMeta.cover(c, key);
		Bitmap cb = cf.isFile() ? decode(cf, 700) : null;
		if (cb == null) {
			Drawable idr = Drawable.createFromPath(it.getImagePathExt());
			if (idr == null) idr = androidx.core.content.ContextCompat.getDrawable(c, ru.playsoftware.j2meloader.R.mipmap.ic_launcher);
			if (idr != null) {
				idr.setFilterBitmap(false);
				ImageView iconView = new ImageView(c);
				iconView.setImageDrawable(idr);
				LayoutParams il = new LayoutParams(Math.round(96 * getResources().getDisplayMetrics().density),
						Math.round(96 * getResources().getDisplayMetrics().density));
				il.topMargin = gap;
				il.gravity = Gravity.CENTER_HORIZONTAL;
				card.addView(iconView, il);
			}
		}
		if (cb != null) {
			ImageView cv = new ImageView(c);
			cv.setImageBitmap(cb);
			cv.setAdjustViewBounds(true);
			final java.util.List<File> one = new ArrayList<>();
			one.add(cf);
			cv.setOnClickListener(v -> viewer(one, 0));
			try {
				Bitmap tiny = Bitmap.createScaledBitmap(cb, 16, Math.max(1, 16 * cb.getHeight() / cb.getWidth()), true);
				android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(getResources(), tiny);
				bd.setFilterBitmap(true);
				bd.setAlpha(110);
				GradientDrawable base = new GradientDrawable();
				base.setColor(0x33808080);
				base.setCornerRadius(Fonts.f(14));
				android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
						new Drawable[]{base, bd});
				card.setBackground(ld);
			} catch (Throwable ignored) {
			}
			cv.setScaleType(ImageView.ScaleType.FIT_CENTER);
			LayoutParams cl = new LayoutParams(-1, -2);
			cl.topMargin = gap;
			card.addView(cv, cl);
		}
		// description
		JSONObject m = GameMeta.get(c, key);
		if (m != null && !m.optBoolean("none", false)) {
			StringBuilder info = new StringBuilder();
			String y = m.optString("year", ""), g = m.optString("genres", "");
			if (!y.isEmpty()) info.append(y);
			if (!g.isEmpty()) info.append(info.length() > 0 ? " · " : "").append(g);
			if (info.length() > 0) {
				TextView ti = text(info.toString(), 0.8f, false, Brand.fg2());
				ti.setPadding(0, gap, 0, 0);
				card.addView(ti);
			}
			String d = m.optString("description", "");
			if (!d.isEmpty()) {
				TextView td = text(d, 0.9f, false, Brand.fg());
				td.setPadding(0, gap, 0, 0);
				card.addView(td);
			}
		}
		// gallery
		File dir = new File(new File(c.getApplicationContext().getFilesDir(), "game_shots"),
				it.getTitle().replaceAll("[^A-Za-z0-9 ._-]", "_"));
		File[] fs = dir.listFiles();
		List<Bitmap> bs = new ArrayList<>();
		final List<File> files = new ArrayList<>();
		for (File mf : GameMeta.shots(c, key)) {
			Bitmap mb = decode(mf, 480);
			if (mb != null) {
				bs.add(mb);
				files.add(mf);
			}
		}
		if (fs != null) {
			Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
			for (File f : fs) {
				Bitmap b = decode(f, 480);
				if (b != null) {
					bs.add(b);
					files.add(f);
				}
			}
		}
		if (!bs.isEmpty()) {
			TextView th = text("Screenshots (" + bs.size() + ")", 0.85f, true, Brand.fg());
			th.setPadding(0, gap, 0, gap / 2);
			card.addView(th);
			HorizontalScrollView hs = new HorizontalScrollView(c);
			hs.setHorizontalScrollBarEnabled(false);
			LinearLayout row = new LinearLayout(c);
			for (int bi = 0; bi < bs.size(); bi++) {
				final int bidx = bi;
				Bitmap b = bs.get(bi);
				ImageView iv = new ImageView(c);
				iv.setOnClickListener(v -> viewer(files, bidx));
				iv.setOnLongClickListener(v -> {
					shotMenu(it, key, files.get(bidx));
					return true;
				});
				iv.setImageBitmap(b);
				iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
				int h = Fonts.f(200);
				int w = Math.max(Fonts.f(80), Math.round(h * (float) b.getWidth() / b.getHeight()));
				LayoutParams ip = new LayoutParams(w, h);
				ip.rightMargin = Fonts.f(6);
				row.addView(iv, ip);
			}
			hs.addView(row);
			card.addView(hs, new LayoutParams(-1, -2));
			final TextView dots = text("", 0.8f, false, Brand.fg2());
			dots.setGravity(Gravity.CENTER);
			final int nb = bs.size();
			final int step = Fonts.f(200) * 3 / 4 + Fonts.f(6);
			final Runnable upd = () -> {
				int at = Math.max(0, Math.min(nb - 1, Math.round(hs.getScrollX() / (float) step)));
				StringBuilder sb = new StringBuilder();
				for (int d = 0; d < nb; d++) sb.append(d == at ? "\u25CF " : "\u25CB ");
				dots.setText(sb.toString().trim());
			};
			upd.run();
			hs.setOnScrollChangeListener((v, x, y, ox, oy) -> upd.run());
			if (nb > 1) card.addView(dots, new LayoutParams(-1, -2));
		} else if (cb == null && (m == null || m.optBoolean("none", false))) {
			TextView n = text("No cover, description or screenshots yet", 0.85f, false, Brand.fg2());
			n.setPadding(0, gap, 0, 0);
			card.addView(n);
		}
		body.scrollTo(0, 0);
		autoFetch(it, key);
	}

	private void autoFetch(final AppItem it, final String key) {
		final Context c = getContext();
		JSONObject have = GameMeta.get(c, key);
		boolean needImg = have != null && have.optBoolean("local") && !have.optString("cp").isEmpty()
				&& !GameMeta.cover(c, key).isFile();
		if ((have != null && !needImg) || !tried.add(key)) return;
		new Thread(() -> {
			boolean got;
			try {
				got = GameMeta.fetchNow(c, key, it.getTitle());
			} catch (Throwable t) {
				got = false;
			}
			if (got) post(() -> {
				if (cur < items.size() && items.get(cur).getPathExt().equals(it.getPathExt())) showCard();
			});
		}).start();
	}

	private void menu(final AppItem it) {
		if (actions == null) return;
		final boolean fav = actions.isFavorite(it);
		new android.app.AlertDialog.Builder(getContext()).setTitle(it.getTitle())
				.setItems(new String[]{fav ? "Remove from favourites" : "Add to favourites", "Rename", "Delete"}, (d, k) -> {
					if (k == 0) actions.toggleFavorite(it);
					else if (k == 1) actions.rename(it);
					else actions.delete(it);
				}).show();
	}

	private void shotMenu(final AppItem it, final String key, final File f) {
		new android.app.AlertDialog.Builder(getContext())
				.setItems(new String[]{"Set as cover", "Delete screenshot"}, (d, k) -> {
					if (k == 0) {
						try {
							Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
							if (b != null) try (java.io.FileOutputStream o = new java.io.FileOutputStream(GameMeta.cover(getContext(), key))) {
								b.compress(Bitmap.CompressFormat.JPEG, 90, o);
							}
						} catch (Exception ignored) {
						}
					} else {
						//noinspection ResultOfMethodCallIgnored
						f.delete();
					}
					showCard();
				}).show();
	}

	/** Fullscreen picture pager with an n/N counter. */
	private void viewer(final List<File> files, int start) {
		if (files.isEmpty()) return;
		Context c = getContext();
		final android.app.Dialog dlg = new android.app.Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
		android.widget.FrameLayout fl = new android.widget.FrameLayout(c);
		fl.setBackgroundColor(0xFF000000);
		final androidx.recyclerview.widget.RecyclerView rv = new androidx.recyclerview.widget.RecyclerView(c);
		rv.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(c, androidx.recyclerview.widget.RecyclerView.HORIZONTAL, false));
		new androidx.recyclerview.widget.PagerSnapHelper().attachToRecyclerView(rv);
		rv.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
			@Override
			public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup p, int t) {
				ImageView iv = new ImageView(p.getContext());
				iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
				iv.setLayoutParams(new androidx.recyclerview.widget.RecyclerView.LayoutParams(-1, -1));
				iv.setOnClickListener(v -> dlg.dismiss());
				return new androidx.recyclerview.widget.RecyclerView.ViewHolder(iv) {
				};
			}

			@Override
			public void onBindViewHolder(androidx.recyclerview.widget.RecyclerView.ViewHolder h, int i) {
				Bitmap b = decode(files.get(i), 1400);
				((ImageView) h.itemView).setImageBitmap(b);
			}

			@Override
			public int getItemCount() {
				return files.size();
			}
		});
		fl.addView(rv, new android.widget.FrameLayout.LayoutParams(-1, -1));
		final TextView cnt = text("", 0.9f, false, 0xFFFFFFFF);
		cnt.setPadding(Fonts.f(12), Fonts.f(12), Fonts.f(12), Fonts.f(12));
		android.widget.FrameLayout.LayoutParams cl = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
		fl.addView(cnt, cl);
		final int n = files.size();
		cnt.setText(n > 1 ? (start + 1) + " / " + n : "");
		rv.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
			@Override
			public void onScrolled(androidx.recyclerview.widget.RecyclerView r, int dx, int dy) {
				androidx.recyclerview.widget.LinearLayoutManager lm = (androidx.recyclerview.widget.LinearLayoutManager) r.getLayoutManager();
				int p = lm == null ? -1 : lm.findFirstCompletelyVisibleItemPosition();
				if (p >= 0 && n > 1) cnt.setText((p + 1) + " / " + n);
			}
		});
		dlg.setContentView(fl);
		rv.scrollToPosition(start);
		dlg.show();
	}

	private static Bitmap decode(File f, int maxW) {
		try {
			BitmapFactory.Options o = new BitmapFactory.Options();
			o.inJustDecodeBounds = true;
			BitmapFactory.decodeFile(f.getAbsolutePath(), o);
			if (o.outWidth <= 0) return null;
			o.inSampleSize = Math.max(1, o.outWidth / maxW);
			o.inJustDecodeBounds = false;
			return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
		} catch (Throwable t) {
			return null;
		}
	}
}
