package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.SparseArray;
import android.util.SparseIntArray;
import android.view.MotionEvent;
import android.view.View;

import ru.playsoftware.j2meloader.R;

/** Landscape gamepad drawn over the game screen: soft keys in the corners, 2/4/6/8 cross + analog stick on
 * the left, 7/9/3/1 and OK on the right, * 0 # along the bottom. */
public class LandscapePadView extends View {
	private static final int STICK = -1;
	private static final int[] KEYS = {PhoneKeypadView.SOFT_LEFT, PhoneKeypadView.SOFT_RIGHT,
			PhoneKeypadView.NUM0 + 2, PhoneKeypadView.NUM0 + 4, PhoneKeypadView.NUM0 + 6, PhoneKeypadView.NUM0 + 8,
			PhoneKeypadView.NUM0 + 7, PhoneKeypadView.NUM0 + 9, PhoneKeypadView.NUM0 + 3, PhoneKeypadView.NUM0 + 1,
			PhoneKeypadView.FIRE, PhoneKeypadView.STAR, PhoneKeypadView.NUM0, PhoneKeypadView.POUND};
	private static final int[] RES = {R.drawable.pad_s_left, R.drawable.pad_s_right,
			R.drawable.pad_k_2, R.drawable.pad_k_4, R.drawable.pad_k_6, R.drawable.pad_k_8,
			R.drawable.pad_k_7, R.drawable.pad_k_9, R.drawable.pad_k_3, R.drawable.pad_k_1,
			R.drawable.pad_ok, R.drawable.pad_k_star, R.drawable.pad_k_0, R.drawable.pad_k_hash};
	/** centre x, centre y (fractions of width / height) and size (fraction of height) per key. */
	private static final float[][] POS = {
			{0.065f, 0.075f, 0.24f}, {0.935f, 0.075f, 0.24f},
			{0.097f, 0.305f, 0.19f}, {0.057f, 0.39f, 0.19f}, {0.134f, 0.39f, 0.19f}, {0.097f, 0.47f, 0.19f},
			{0.852f, 0.497f, 0.19f}, {0.953f, 0.497f, 0.19f}, {0.751f, 0.607f, 0.19f}, {0.751f, 0.82f, 0.19f},
			{0.895f, 0.764f, 0.27f}, {0.45f, 0.927f, 0.13f}, {0.499f, 0.927f, 0.13f}, {0.55f, 0.927f, 0.13f}};
	private static final float STICK_X = 0.147f, STICK_Y = 0.71f, STICK_R = 0.155f;

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
	private final Bitmap[] bmps = new Bitmap[KEYS.length];
	private final RectF r = new RectF();
	private final SparseIntArray pointerKey = new SparseIntArray();
	private final SparseArray<int[]> stickKeys = new SparseArray<>();
	private final boolean[] down = new boolean[KEYS.length];
	private PhoneKeypadView.KeyListener listener;
	private float stickDx, stickDy;
	private boolean stickActive;

	public LandscapePadView(Context c) {
		super(c);
	}

	public void setKeyListener(PhoneKeypadView.KeyListener l) {
		listener = l;
	}

	private float cx(int i) {
		return POS[i][0] * getWidth();
	}

	private float cy(int i) {
		return POS[i][1] * getHeight();
	}

	private float sz(int i) {
		return POS[i][2] * getHeight();
	}

	@Override
	protected void onDraw(Canvas c) {
		int alpha = 215;
		try {
			alpha = Math.max(60, Math.min(255, 255 * Integer.parseInt(android.preference.PreferenceManager
					.getDefaultSharedPreferences(getContext()).getString("pref_keypad_alpha", "100")) / 100 - 40));
		} catch (Exception ignored) {
		}
		for (int i = 0; i < KEYS.length; i++) {
			if (bmps[i] == null) bmps[i] = BitmapFactory.decodeResource(getResources(), RES[i]);
			float s = sz(i) * (down[i] ? 0.92f : 1f);
			r.set(cx(i) - s / 2, cy(i) - s / 2, cx(i) + s / 2, cy(i) + s / 2);
			paint.setAlpha(down[i] ? 255 : alpha);
			c.drawBitmap(bmps[i], null, r, paint);
		}
		// analog stick: ring + knob
		float sx = STICK_X * getWidth(), sy = STICK_Y * getHeight(), sr = STICK_R * getHeight();
		paint.setAlpha(255);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(sr * 0.06f);
		paint.setColor(0xFFC8CCD6);
		paint.setAlpha(alpha);
		c.drawCircle(sx, sy, sr, paint);
		paint.setStrokeWidth(sr * 0.03f);
		c.drawCircle(sx, sy, sr * 0.93f, paint);
		float kx = sx + (stickActive ? stickDx : 0), ky = sy + (stickActive ? stickDy : 0);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(sr * 0.07f);
		c.drawCircle(kx, ky, sr * 0.55f, paint);
		paint.setStrokeWidth(sr * 0.025f);
		c.drawCircle(kx, ky, sr * 0.48f, paint);
		paint.setStyle(Paint.Style.FILL);
		paint.setAlpha(alpha);
		float t = sr * 0.12f;
		android.graphics.Path p = new android.graphics.Path();
		p.moveTo(sx, sy - sr * 0.8f - t);
		p.lineTo(sx - t, sy - sr * 0.8f + t);
		p.lineTo(sx + t, sy - sr * 0.8f + t);
		p.close();
		for (int k = 0; k < 4; k++) {
			c.save();
			c.rotate(90 * k, sx, sy);
			c.drawPath(p, paint);
			c.restore();
		}
		paint.setAlpha(255);
	}

	private int hit(float x, float y) {
		float sx = STICK_X * getWidth(), sy = STICK_Y * getHeight(), sr = STICK_R * getHeight();
		if (Math.hypot(x - sx, y - sy) <= sr * 1.25f) return STICK;
		int best = -2;
		float bestD = Float.MAX_VALUE;
		for (int i = 0; i < KEYS.length; i++) {
			float d = (float) Math.hypot(x - cx(i), y - cy(i));
			float lim = sz(i) * 0.6f;
			if (d <= lim && d < bestD) {
				bestD = d;
				best = i;
			}
		}
		return best;
	}

	private void send(int key, int action) {
		if (listener != null) listener.onKey(key, action);
	}

	private void setDown(int idx, boolean d) {
		if (idx >= 0 && down[idx] != d) {
			down[idx] = d;
			send(KEYS[idx], d ? PhoneKeypadView.ACTION_DOWN : PhoneKeypadView.ACTION_UP);
			invalidate();
		}
	}

	private void stickUpdate(int pointerId, float x, float y) {
		float sx = STICK_X * getWidth(), sy = STICK_Y * getHeight(), sr = STICK_R * getHeight();
		float dx = x - sx, dy = y - sy;
		float len = (float) Math.hypot(dx, dy);
		float max = sr * 0.6f;
		if (len > max) {
			dx = dx / len * max;
			dy = dy / len * max;
		}
		stickDx = dx;
		stickDy = dy;
		stickActive = true;
		float dead = sr * 0.28f;
		boolean l = dx < -dead, rr = dx > dead, u = dy < -dead, dn = dy > dead;
		int[] cur = stickKeys.get(pointerId);
		if (cur == null) {
			cur = new int[4];
			stickKeys.put(pointerId, cur);
		}
		int[] want = {u ? 1 : 0, dn ? 1 : 0, l ? 1 : 0, rr ? 1 : 0};
		int[] keys = {PhoneKeypadView.UP, PhoneKeypadView.DOWN, PhoneKeypadView.LEFT, PhoneKeypadView.RIGHT};
		for (int i = 0; i < 4; i++) {
			if (cur[i] != want[i]) {
				cur[i] = want[i];
				send(keys[i], want[i] == 1 ? PhoneKeypadView.ACTION_DOWN : PhoneKeypadView.ACTION_UP);
			}
		}
		invalidate();
	}

	private void stickRelease(int pointerId) {
		int[] cur = stickKeys.get(pointerId);
		if (cur != null) {
			int[] keys = {PhoneKeypadView.UP, PhoneKeypadView.DOWN, PhoneKeypadView.LEFT, PhoneKeypadView.RIGHT};
			for (int i = 0; i < 4; i++) {
				if (cur[i] == 1) send(keys[i], PhoneKeypadView.ACTION_UP);
			}
			stickKeys.remove(pointerId);
		}
		stickActive = false;
		invalidate();
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		int act = e.getActionMasked();
		switch (act) {
			case MotionEvent.ACTION_DOWN:
			case MotionEvent.ACTION_POINTER_DOWN: {
				int idx = e.getActionIndex();
				int id = e.getPointerId(idx);
				int h = hit(e.getX(idx), e.getY(idx));
				if (h == -2) return act == MotionEvent.ACTION_DOWN ? false : true;
				pointerKey.put(id, h);
				if (h == STICK) stickUpdate(id, e.getX(idx), e.getY(idx));
				else setDown(h, true);
				return true;
			}
			case MotionEvent.ACTION_MOVE: {
				for (int i = 0; i < e.getPointerCount(); i++) {
					int id = e.getPointerId(i);
					int h = pointerKey.get(id, -2);
					if (h == STICK) stickUpdate(id, e.getX(i), e.getY(i));
				}
				return true;
			}
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_POINTER_UP:
			case MotionEvent.ACTION_CANCEL: {
				int idx = act == MotionEvent.ACTION_CANCEL ? -1 : e.getActionIndex();
				if (idx < 0) {
					for (int i = 0; i < pointerKey.size(); i++) release(pointerKey.keyAt(i), pointerKey.valueAt(i));
					pointerKey.clear();
				} else {
					int id = e.getPointerId(idx);
					release(id, pointerKey.get(id, -2));
					pointerKey.delete(id);
				}
				return true;
			}
		}
		return true;
	}

	private void release(int id, int h) {
		if (h == STICK) stickRelease(id);
		else if (h >= 0) setDown(h, false);
	}
}
