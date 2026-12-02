package javax.microedition.lcdui;

import android.graphics.Bitmap;

/** Pixel-art friendly sprite upscaling (Scale2x / Scale3x): sharper than nearest, no blur. */
final class ImageUpscaler {
	private static final int MAX_PIXELS = 4_000_000;

	private ImageUpscaler() {
	}

	/** Returns a bitmap `factor` times larger, or null if the image is too big. */
	static Bitmap scale(Bitmap src, int factor) {
		if (factor < 2 || src == null) return null;
		int w = src.getWidth(), h = src.getHeight();
		if ((long) w * h * factor * factor > MAX_PIXELS) return null;
		try {
			int[] px = new int[w * h];
			src.getPixels(px, 0, w, 0, 0, w, h);
			int cw = w, ch = h, f = factor;
			while (f > 1) {
				if (f % 3 == 0) {
					px = scale3(px, cw, ch);
					cw *= 3;
					ch *= 3;
					f /= 3;
				} else if (f % 2 == 0) {
					px = scale2(px, cw, ch);
					cw *= 2;
					ch *= 2;
					f /= 2;
				} else {
					return null;
				}
			}
			return Bitmap.createBitmap(px, cw, ch, Bitmap.Config.ARGB_8888);
		} catch (OutOfMemoryError e) {
			return null;
		}
	}

	private static boolean eq(int a, int b) {
		return a == b || ((a >>> 24) == 0 && (b >>> 24) == 0);
	}

	private static int[] scale2(int[] s, int w, int h) {
		int[] d = new int[w * 2 * h * 2];
		int dw = w * 2;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = s[y * w + x];
				int a = y > 0 ? s[(y - 1) * w + x] : p;
				int d_ = y < h - 1 ? s[(y + 1) * w + x] : p;
				int c = x > 0 ? s[y * w + x - 1] : p;
				int b = x < w - 1 ? s[y * w + x + 1] : p;
				int e1 = p, e2 = p, e3 = p, e4 = p;
				if (eq(c, a) && !eq(c, d_) && !eq(a, b)) e1 = a;
				if (eq(a, b) && !eq(a, c) && !eq(b, d_)) e2 = b;
				if (eq(d_, c) && !eq(d_, b) && !eq(c, a)) e3 = c;
				if (eq(b, d_) && !eq(b, a) && !eq(d_, c)) e4 = d_;
				int o = y * 2 * dw + x * 2;
				d[o] = e1;
				d[o + 1] = e2;
				d[o + dw] = e3;
				d[o + dw + 1] = e4;
			}
		}
		return d;
	}

	private static int[] scale3(int[] s, int w, int h) {
		int[] d = new int[w * 3 * h * 3];
		int dw = w * 3;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int E = s[y * w + x];
				int xl = x > 0 ? x - 1 : x, xr = x < w - 1 ? x + 1 : x;
				int yu = y > 0 ? y - 1 : y, yd = y < h - 1 ? y + 1 : y;
				int A = s[yu * w + xl], B = s[yu * w + x], C = s[yu * w + xr];
				int D = s[y * w + xl], F = s[y * w + xr];
				int G = s[yd * w + xl], H = s[yd * w + x], I = s[yd * w + xr];
				int e0 = E, e1 = E, e2 = E, e3 = E, e5 = E, e6 = E, e7 = E, e8 = E;
				if (!eq(B, H) && !eq(D, F)) {
					if (eq(D, B)) e0 = D;
					if ((eq(D, B) && !eq(E, C)) || (eq(B, F) && !eq(E, A))) e1 = B;
					if (eq(B, F)) e2 = F;
					if ((eq(D, B) && !eq(E, G)) || (eq(D, H) && !eq(E, A))) e3 = D;
					if ((eq(B, F) && !eq(E, I)) || (eq(F, H) && !eq(E, C))) e5 = F;
					if (eq(D, H)) e6 = D;
					if ((eq(D, H) && !eq(E, I)) || (eq(F, H) && !eq(E, G))) e7 = H;
					if (eq(F, H)) e8 = F;
				}
				int o = y * 3 * dw + x * 3;
				d[o] = e0;
				d[o + 1] = e1;
				d[o + 2] = e2;
				d[o + dw] = e3;
				d[o + dw + 1] = E;
				d[o + dw + 2] = e5;
				d[o + 2 * dw] = e6;
				d[o + 2 * dw + 1] = e7;
				d[o + 2 * dw + 2] = e8;
			}
		}
		return d;
	}
}
