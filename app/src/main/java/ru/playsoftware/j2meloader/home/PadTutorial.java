package ru.playsoftware.j2meloader.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** The "show key labels" overlay: names what every key sends for a few seconds. */
final class PadTutorial {
	private long until;

	void show(ImageKeypadView v, long ms) {
		until = System.currentTimeMillis() + ms;
		v.invalidate();
	}

	boolean active() {
		return until > System.currentTimeMillis();
	}

	void draw(ImageKeypadView v, Canvas c) {
		try {
			int n = v.ch.keys.size();
			v.fx.setTextAlign(Paint.Align.CENTER);
			v.fx.setTextSize(v.dp(11));
			for (int i = 0; i < v.items() && i < v.cdx.length; i++) {
				if (!v.live(i) || v.hid[i]) continue;
				String t;
				if (i == n) t = "D-pad";
				else if (i > n) t = v.typ[i] == 1 ? "Stick" : v.typ[i] != 0 ? "Swipe" : PadCodes.name(v.cod[i]);
				else {
					int code = v.cod[i] != 0 ? v.cod[i] : v.resolve(v.ch.keys.get(i));
					t = v.ch.keys.get(i).mod != 0 && v.cod[i] == 0 ? "Shift" : PadCodes.name(code);
					if (v.mac[i] != null && !v.mac[i].isEmpty()) t = "Macro";
				}
				RectF r = v.itemRect(i);
				float w = v.fx.measureText(t) + v.dp(8);
				v.fx.setStyle(Paint.Style.FILL);
				v.fx.setColor(0xCC000000);
				c.drawRoundRect(r.centerX() - w / 2, r.centerY() - v.dp(9), r.centerX() + w / 2, r.centerY() + v.dp(9), v.dp(6), v.dp(6), v.fx);
				v.fx.setColor(0xFFFFFFFF);
				v.fx.setAlpha(255);
				c.drawText(t, r.centerX(), r.centerY() + v.dp(4), v.fx);
			}
			v.fx.setTextAlign(Paint.Align.LEFT);
		} catch (Throwable ignored) {
		}
	}
}
