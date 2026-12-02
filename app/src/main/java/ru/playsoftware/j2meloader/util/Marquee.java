package ru.playsoftware.j2meloader.util;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Draws a label centred in a cell; if it is too wide it scrolls sideways with a short pause at each end. */
public final class Marquee {
	private Marquee() {
	}

	/** Returns true while an animation is running (caller should keep invalidating). */
	public static boolean draw(Canvas c, Paint p, String text, float left, float right, float baseline, float top, float bottom) {
		float room = right - left;
		float tw = p.measureText(text);
		Paint.Align old = p.getTextAlign();
		if (tw <= room) {
			p.setTextAlign(Paint.Align.CENTER);
			Fonts.text(c, text, (left + right) / 2f, baseline, p);
			p.setTextAlign(old);
			return false;
		}
		float travel = tw - room + 4f;
		float speed = Math.max(24f, room * 0.45f); // px per second
		long pause = 900;
		long move = (long) (travel / speed * 1000f);
		long cycle = pause + move + pause + move;
		long t = System.currentTimeMillis() % cycle;
		float off;
		if (t < pause) off = 0;
		else if (t < pause + move) off = travel * (t - pause) / (float) move;
		else if (t < pause + move + pause) off = travel;
		else off = travel * (1f - (t - pause - move - pause) / (float) move);
		c.save();
		c.clipRect(left, top, right, bottom);
		p.setTextAlign(Paint.Align.LEFT);
		Fonts.text(c, text, left - off, baseline, p);
		c.restore();
		p.setTextAlign(old);
		return true;
	}
}
