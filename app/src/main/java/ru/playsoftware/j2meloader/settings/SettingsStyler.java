package ru.playsoftware.j2meloader.settings;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.preference.PreferenceFragmentCompat;
import androidx.recyclerview.widget.RecyclerView;

import ru.playsoftware.j2meloader.config.PhoneProfiles;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.home.Brand;
import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.Theme;

/** One look for every settings screen (phone settings and app settings): themed list, accent headers, thin dividers. */
final class SettingsStyler {
	private SettingsStyler() {}

	/** The menu background of the active theme (or the phone's panel colour). */
	static Drawable bg() {
		return new ru.playsoftware.j2meloader.home.ThemeBg();
	}

	/** A row background: optional fill (theme picture or colour) and a thin line under it. */
	private static final class RowBg extends Drawable {
		private final Drawable fill;
		private final int line;
		private final Paint p = new Paint();

		RowBg(Drawable fill, int line) {
			this.fill = fill;
			this.line = line;
		}

		@Override
		public void draw(Canvas c) {
			if (fill != null) {
				fill.setBounds(getBounds());
				fill.draw(c);
			}
			if (line != 0) {
				p.setColor(line);
				c.drawRect(getBounds().left, getBounds().bottom - 1, getBounds().right, getBounds().bottom, p);
			}
		}

		@Override
		public void setAlpha(int a) {
		}

		@Override
		public void setColorFilter(ColorFilter f) {
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}
	}

	static void useActivePhone(android.content.Context c) {
		ProfileModel pm = PhoneProfiles.loadModel(PhoneProfiles.active(c));
		Brand.setCurrent(pm.phoneBrand, "light".equals(pm.uiTheme));
	}

	/** Colours, background and fonts of one settings row. */
	static void rowLook(View v, boolean header, boolean selected, float titleScale) {
		TextView t = v.findViewById(android.R.id.title);
		TextView sm = v.findViewById(android.R.id.summary);
		ImageView ic = v.findViewById(android.R.id.icon);
		float d = v.getResources().getDisplayMetrics().density;
		Theme th = Theme.cur;
		if (header) {
			Drawable bar = null;
			if (th != null && th.bmp(th.statusBar) != null) {
				bar = new BitmapDrawable(v.getResources(), th.bmp(th.statusBar));
			}
			v.setBackground(new RowBg(bar != null ? bar : new ColorDrawable(Brand.cur().title), 0));
			if (t != null) {
				t.setTextColor(Brand.titleFg());
				Fonts.apply(t, 0.9f);
				t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
			}
			if (sm != null) sm.setVisibility(View.GONE);
			v.setMinimumHeight(Math.round(30 * d));
			Fonts.deepApply(v);
			return;
		}
		Drawable fill = null;
		if (selected) {
			fill = th != null && th.bmp(th.listSel) != null
					? new BitmapDrawable(v.getResources(), th.bmp(th.listSel)) : new ColorDrawable(Brand.cur().hi);
		}
		v.setBackground(new RowBg(fill, selected ? 0 : (Brand.fg2() & 0x00FFFFFF) | 0x33000000));
		if (t != null) {
			t.setTextColor(selected ? Brand.selFg() : Brand.fg());
			Fonts.apply(t, titleScale);
		}
		if (sm != null) {
			sm.setTextColor(selected ? Brand.selFg() : Brand.fg2());
			Fonts.apply(sm, 0.8f);
		}
		if (ic != null) ic.clearColorFilter();
		v.setMinimumHeight(Math.round(52 * d));
		Fonts.deepApply(v);
	}

	/** App settings: same list look as the phone settings. */
	static void apply(PreferenceFragmentCompat fragment) {
		RecyclerView list = fragment.getListView();
		useActivePhone(list.getContext());
		list.setBackground(bg());
		list.setPadding(0, 0, 0, list.getPaddingBottom());
		list.setClipToPadding(false);
		list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
			@Override
			public void onChildViewAttachedToWindow(View v) {
				rowLook(v, !v.isClickable(), false, 1f);
			}

			@Override
			public void onChildViewDetachedFromWindow(View v) {
			}
		});
	}
}
