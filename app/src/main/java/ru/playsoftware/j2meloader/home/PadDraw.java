package ru.playsoftware.j2meloader.home;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Edit-mode outlines and the tint / label decoration drawn over the keys. */
final class PadDraw {
	private PadDraw() {
	}

	static void editOverlay(ImageKeypadView v, Canvas c) {
		v.fx.setStyle(Paint.Style.STROKE);
		for (int i = 0; i < v.items(); i++) {
			if (!v.live(i)) continue;
			v.fx.setColor(i == v.selItem ? 0xFFFFD54F : 0x66FFFFFF);
			v.fx.setAlpha(i == v.selItem ? 255 : 110);
			v.fx.setStrokeWidth(i == v.selItem ? v.dp(2.5f) : v.dp(1));
			c.drawRoundRect(v.itemRect(i), v.dp(6), v.dp(6), v.fx);
		}
		for (int i = 0; i < v.cdx.length; i++) {
			if (!v.live(i)) continue;
			if (i < v.msel.length && v.msel[i]) {
				v.fx.setColor(0xFF4DD0E1);
				v.fx.setAlpha(255);
				v.fx.setStrokeWidth(v.dp(2.5f));
				c.drawRoundRect(v.itemRect(i), v.dp(6), v.dp(6), v.fx);
			}
			if (i != v.selItem && (v.cdx[i] != 0 || v.cdy[i] != 0 || v.csx[i] != 1f || v.csy[i] != 1f)) {
				v.fx.setColor(0xFFFFFFFF);
				v.fx.setAlpha(90);
				v.fx.setStrokeWidth(v.dp(1));
				v.fx.setPathEffect(new android.graphics.DashPathEffect(new float[]{v.dp(4), v.dp(4)}, 0));
				c.drawRoundRect(v.baseRect(i), v.dp(6), v.dp(6), v.fx);
				v.fx.setPathEffect(null);
			}
		}
		if (v.selItem >= 0 && v.selItem < v.cdx.length && v.live(v.selItem)) {
			RectF cur = v.itemRect(v.selItem);
			if (v.cdx[v.selItem] != 0 || v.cdy[v.selItem] != 0 || v.csx[v.selItem] != 1f || v.csy[v.selItem] != 1f) {
				// where the button started, dashed
				v.fx.setColor(0xFFFFFFFF);
				v.fx.setAlpha(170);
				v.fx.setStrokeWidth(v.dp(1.5f));
				v.fx.setPathEffect(new android.graphics.DashPathEffect(new float[]{v.dp(5), v.dp(4)}, 0));
				c.drawRoundRect(v.baseRect(v.selItem), v.dp(6), v.dp(6), v.fx);
				v.fx.setPathEffect(null);
			}
			// corner handle: drag it to give the button any shape
			v.fx.setStyle(Paint.Style.FILL);
			v.fx.setColor(0xFFFFD54F);
			v.fx.setAlpha(255);
			c.drawCircle(cur.right, cur.bottom, v.dp(7), v.fx);
		}
		// alignment guides
		v.fx.setStyle(Paint.Style.STROKE);
		v.fx.setColor(0xFF4DD0E1);
		v.fx.setAlpha(230);
		v.fx.setStrokeWidth(v.dp(1));
		if (!Float.isNaN(v.guideX)) c.drawLine(v.guideX, 0, v.guideX, v.getHeight(), v.fx);
		if (!Float.isNaN(v.guideY)) c.drawLine(0, v.guideY, v.getWidth(), v.guideY, v.fx);
		v.fx.setStyle(Paint.Style.FILL);
	}

	static void decor(ImageKeypadView v, Canvas c) {
		try {
			for (int i = 0; i < v.items() && i < v.ctint.length; i++) {
				if (!v.live(i)) continue;
				if (v.hid[i] && !v.editing) continue;
				String lab = v.labelFor(i);
				if (v.ctint[i] == 0 && lab == null) continue;
				RectF r = v.itemRect(i);
				v.fx.setStyle(Paint.Style.FILL);
				if (v.ctint[i] != 0) {
					v.fx.setColor(v.ctint[i]);
					v.fx.setAlpha(Math.round(110 * v.cal[i]));
					c.drawRoundRect(r, v.dp(8), v.dp(8), v.fx);
				}
				if (lab != null) {
					v.fx.setTextAlign(Paint.Align.CENTER);
					v.fx.setFakeBoldText(true);
					v.fx.setTextSize(Math.min(r.height() * 0.4f, v.dp(18)));
					float ty = r.centerY() + v.fx.getTextSize() / 3f;
					v.fx.setColor(0xFF000000);
					v.fx.setAlpha(200);
					c.drawText(lab, r.centerX() + 1.5f, ty + 1.5f, v.fx);
					v.fx.setColor(v.fgc[i] != 0 ? v.fgc[i] : 0xFFFFFFFF);
					v.fx.setAlpha(Math.round(255 * v.cal[i]));
					c.drawText(lab, r.centerX(), ty, v.fx);
					v.fx.setTextAlign(Paint.Align.LEFT);
					v.fx.setFakeBoldText(false);
				}
			}
		} catch (Throwable ignored) {
		}
	}
}
