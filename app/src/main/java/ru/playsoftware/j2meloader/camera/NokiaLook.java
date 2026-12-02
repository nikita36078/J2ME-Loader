package ru.playsoftware.j2meloader.camera;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import java.util.Random;

/** Makes a photo look like a 2 MP fixed-focus Nokia C2-03: soft detail, punchy daylight colours,
 * low dynamic range, noisy shadows and a little vignette. */
final class NokiaLook {
	private NokiaLook() {
	}

	static Bitmap process(byte[] jpeg, int rotation) {
		BitmapFactory.Options bo = new BitmapFactory.Options();
		bo.inJustDecodeBounds = true;
		BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, bo);
		int sample = 1;
		while (bo.outWidth / (sample * 2) >= 1600) sample *= 2;
		BitmapFactory.Options o = new BitmapFactory.Options();
		o.inSampleSize = sample;
		Bitmap src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
		if (src == null) return null;
		// portrait viewfinder: rotate the sensor image upright
		Matrix m = new Matrix();
		m.postRotate(rotation);
		Bitmap up = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
		// portrait 1200x1600 / landscape 1600x1200 max
		int w = up.getWidth(), h = up.getHeight();
		float k = Math.min(1f, Math.min(1600f / Math.max(w, h), 1200f / Math.min(w, h)));
		int ow = Math.max(1, Math.round(w * k)), oh = Math.max(1, Math.round(h * k));
		// soft detail: shrink then enlarge (fixed-focus lens + cheap sensor)
		Bitmap small = Bitmap.createScaledBitmap(up, Math.max(1, Math.round(ow * 0.72f)), Math.max(1, Math.round(oh * 0.72f)), true);
		Bitmap out = Bitmap.createScaledBitmap(small, ow, oh, true);
		if (out == small) out = small.copy(Bitmap.Config.ARGB_8888, true);
		else if (!out.isMutable()) out = out.copy(Bitmap.Config.ARGB_8888, true);
		int[] px = new int[ow * oh];
		out.getPixels(px, 0, ow, 0, 0, ow, oh);
		Random rnd = new Random(42);
		float cx = ow / 2f, cy = oh / 2f, maxd = cx * cx + cy * cy;
		for (int y = 0; y < oh; y++) {
			float dy = y - cy;
			for (int x = 0; x < ow; x++) {
				float dx = x - cx;
				int c = px[y * ow + x];
				float r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
				float lum = 0.299f * r + 0.587f * g + 0.114f * b;
				// punchy colour: boost saturation
				r = lum + (r - lum) * 1.35f;
				g = lum + (g - lum) * 1.35f;
				b = lum + (b - lum) * 1.35f;
				// low dynamic range: lifted blacks, clipped highlights, slight warm cast
				r = 22f + r * 0.88f + 6f;
				g = 22f + g * 0.88f + 2f;
				b = 22f + b * 0.88f - 4f;
				if (lum > 215f) {
					float hl = (lum - 215f) * 0.6f;
					r += hl;
					g += hl;
					b += hl;
				}
				// heavy shadow noise (stronger in the dark), faint grain elsewhere
				float shadow = 1f - Math.min(1f, lum / 140f);
				float n = (rnd.nextFloat() - 0.5f) * (10f + 46f * shadow);
				float cn = (rnd.nextFloat() - 0.5f) * 16f * shadow;
				r += n + cn;
				g += n;
				b += n - cn;
				// vignette
				float v = 1f - 0.22f * ((dx * dx + dy * dy) / maxd);
				r *= v;
				g *= v;
				b *= v;
				int ri = r < 0 ? 0 : (r > 255 ? 255 : (int) r);
				int gi = g < 0 ? 0 : (g > 255 ? 255 : (int) g);
				int bi = b < 0 ? 0 : (b > 255 ? 255 : (int) b);
				px[y * ow + x] = 0xFF000000 | (ri << 16) | (gi << 8) | bi;
			}
		}
		out.setPixels(px, 0, ow, 0, 0, ow, oh);
		return out;
	}
}
