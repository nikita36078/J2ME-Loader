package ru.playsoftware.j2meloader.util;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import ru.playsoftware.j2meloader.home.Brand;

/** Gives system dialogs the phone's own look: coloured title strip, flat soft-key bar, no material style. */
public final class NokiaStyle {
	private NokiaStyle() {
	}

	public static void apply(AlertDialog d) {
		if (d == null || d.getWindow() == null) return;
		try {
			View root = d.getWindow().getDecorView();
			int bar = Brand.cur().title, barFg = Brand.titleFg(), bg = 0xFF000000 | Brand.bg(), fg = Brand.fg();
			View title = root.findViewById(androidx.appcompat.R.id.title_template);
			if (title != null) {
				title.setBackgroundColor(bar);
				title.setPadding(24, 14, 24, 14);
			}
			TextView t = root.findViewById(androidx.appcompat.R.id.alertTitle);
			if (t != null) {
				t.setTextColor(barFg);
				t.setTypeface(Fonts.bold(d.getContext()));
				Fonts.apply(t, 1.1f);
			}
			TextView m = root.findViewById(android.R.id.message);
			if (m != null) {
				m.setTextColor(fg);
				m.setTypeface(Fonts.regular(d.getContext()));
				Fonts.apply(m, 0.95f);
				m.setPadding(24, 18, 24, 18);
			}
			for (int id : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
				Button b = d.getButton(id == android.R.id.button1 ? -1 : id == android.R.id.button2 ? -2 : -3);
				if (b == null) continue;
				b.setAllCaps(false);
				b.setBackground(null);
				b.setTextColor(barFg);
				b.setTypeface(Fonts.bold(d.getContext()));
				Fonts.apply(b, 1f);
				if (b.getParent() instanceof ViewGroup) {
					ViewGroup p = (ViewGroup) b.getParent();
					p.setBackgroundColor(bar);
					if (p.getParent() instanceof View) ((View) p.getParent()).setBackgroundColor(bar);
				}
			}
			View content = root.findViewById(androidx.appcompat.R.id.parentPanel);
			if (content != null) content.setBackgroundColor(bg);
		} catch (Throwable ignored) {
		}
	}
}
