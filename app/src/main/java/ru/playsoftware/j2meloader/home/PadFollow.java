package ru.playsoftware.j2meloader.home;

/** Thumb-follow D-pad: directions come from how far the finger slid from where it landed. */
final class PadFollow {
	private final ImageKeypadView v;

	PadFollow(ImageKeypadView view) {
		v = view;
	}

	void start(int id, float x, float y) {
		fStart.put(id, new float[]{x, y});
	}

	boolean tracking(int id) {
		return fStart.get(id) != null;
	}

	void endAll() {
		for (int i = fStart.size() - 1; i >= 0; i--) end(fStart.keyAt(i));
	}

	final android.util.SparseArray<float[]> fStart = new android.util.SparseArray<>();
	private final android.util.SparseArray<int[]> fCodes = new android.util.SparseArray<>();

	boolean key(int k) {
		if (k < 0 || k >= ImageKeypadView.XB || v.ch == null || v.pi("pad_follow", 0) == 0) return false;
		int idx = v.itemOf(k);
		if (idx >= v.cod.length || v.cod[idx] != 0) return false;
		int code = v.ch.keys.get(k).code;
		return code == PhoneKeypadView.UP || code == PhoneKeypadView.DOWN || code == PhoneKeypadView.LEFT || code == PhoneKeypadView.RIGHT;
	}

	void move(int id, float x, float y) {
		float[] st = fStart.get(id);
		if (st == null) return;
		float dx = x - st[0], dy = y - st[1], th = v.dp(16);
		int[] dirs = PadLogic.followDirs(dx, dy, th);
		int hc = dirs[0], vc = dirs[1];
		int[] cur = fCodes.get(id);
		if (cur == null) {
			cur = new int[2];
			fCodes.put(id, cur);
		}
		if (cur[0] != hc) {
			if (cur[0] != 0) v.emit(cur[0], PhoneKeypadView.ACTION_UP);
			if (hc != 0) {
				v.emit(hc, PhoneKeypadView.ACTION_DOWN);
				v.haptic(hc);
			}
			cur[0] = hc;
		}
		if (cur[1] != vc) {
			if (cur[1] != 0) v.emit(cur[1], PhoneKeypadView.ACTION_UP);
			if (vc != 0) {
				v.emit(vc, PhoneKeypadView.ACTION_DOWN);
				v.haptic(vc);
			}
			cur[1] = vc;
		}
	}

	void end(int id) {
		int[] cur = fCodes.get(id);
		if (cur != null) {
			if (cur[0] != 0) v.emit(cur[0], PhoneKeypadView.ACTION_UP);
			if (cur[1] != 0) v.emit(cur[1], PhoneKeypadView.ACTION_UP);
		}
		fCodes.remove(id);
		fStart.remove(id);
	}
}
