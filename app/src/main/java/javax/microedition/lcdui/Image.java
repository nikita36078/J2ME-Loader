/*
 * Copyright 2012 Kulikov Dmitriy
 * Copyright 2017-2018 Nikita Shakarun
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;

import java.io.IOException;
import java.io.InputStream;

import javax.microedition.lcdui.game.Sprite;
import javax.microedition.shell.AppClassLoader;

import ru.playsoftware.j2meloader.util.PNGUtils;

public class Image {
	private Bitmap bitmap;
	private Graphics graphics;
	private final Rect bounds;
	private boolean isBlackWhiteAlpha;
	/** Bitmap pixels per logical pixel (HD mode); bounds and all game-visible sizes stay logical. */
	private int scale = 1;
	private boolean drawTarget;
	private Bitmap hdBitmap;
	private int hdFactor;
	private boolean hdFailed;
	private static int upscaleMode;

	/** 0 = Scale2x/3x (pixel art), 1 = smooth (bilinear), 2 = off (nearest). */
	public static void setUpscaleMode(int m) {
		upscaleMode = m;
	}

	/** Smoothed copy of a loaded (never drawn-on) image for HD canvases; null if not applicable. */
	Bitmap hdBitmap(int factor) {
		if (scale != 1 || drawTarget || bitmap.isMutable() || hdFailed || upscaleMode == 2) return null;
		if (hdBitmap != null && hdFactor == factor) return hdBitmap;
		Bitmap b = upscaleMode == 1
				? Bitmap.createScaledBitmap(bitmap, bitmap.getWidth() * factor, bitmap.getHeight() * factor, true)
				: ImageUpscaler.scale(bitmap, factor);
		if (b == null) {
			hdFailed = true;
			return null;
		}
		hdBitmap = b;
		hdFactor = factor;
		return b;
	}

	public int getScale() {
		return scale;
	}

	/** Back buffer drawn at `scale` times the game resolution. */
	public static Image createScaled(int width, int height, int scale) {
		Bitmap b = Bitmap.createBitmap(width * scale, height * scale, Bitmap.Config.ARGB_8888);
		Image img = new Image(b);
		img.scale = scale;
		img.bounds.right = width;
		img.bounds.bottom = height;
		return img;
	}

	/** Source rectangle in bitmap pixels for a logical rectangle. */
	public Rect pixelRect(Rect r) {
		if (scale == 1) return r;
		return new Rect(r.left * scale, r.top * scale, r.right * scale, r.bottom * scale);
	}

	public Image(Bitmap bitmap) {
		if (bitmap == null) {
			throw new NullPointerException();
		}
		this.bitmap = bitmap;
		bounds = new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
	}

	public Bitmap getBitmap() {
		return bitmap;
	}

	public static Image createImage(int width, int height) {
		return createImage(width, height, Color.WHITE);
	}

	public static Image createImage(int width, int height, int argb) {
		Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
		if (argb != 0) bitmap.eraseColor(argb);
		return new Image(bitmap);
	}

	public static Image createImage(String resname) throws IOException {
		Bitmap b;
		try (InputStream stream = AppClassLoader.getResourceAsStream(null, resname)) {
			if (stream == null) {
				throw new IOException("Can't read image: " + resname);
			}
			b = PNGUtils.getFixedBitmap(stream);
		}
		if (b == null) {
			throw new IOException("Can't decode image: " + resname);
		}
		return new Image(b);
	}

	public static Image createImage(InputStream stream) throws IOException {
		Bitmap b = PNGUtils.getFixedBitmap(stream);
		if (b == null) {
			throw new IOException("Can't decode image");
		}
		return new Image(b);
	}

	public static Image createImage(byte[] imageData, int imageOffset, int imageLength) {
		Bitmap b = PNGUtils.getFixedBitmap(imageData, imageOffset, imageLength);
		if (b == null) {
			throw new IllegalArgumentException("Can't decode image");
		}
		return new Image(b);
	}

	public static Image createImage(Image image, int x, int y, int width, int height, int transform) {
		Matrix m = transform == 0 ? null : Sprite.transformMatrix(transform, width / 2.0f, height / 2.0f);
		return new Image(Bitmap.createBitmap(image.bitmap, x, y, width, height, m, false));
	}

	public static Image createImage(Image source) {
		if (source.isMutable())
			return new Image(Bitmap.createBitmap(source.bitmap));
		return source;
	}

	public static Image createRGBImage(int[] rgb, int width, int height, boolean processAlpha) {
		if (!processAlpha) {
			final int length = width * height;
			int[] tmp = new int[length];
			for (int i = 0; i < length; i++) {
				tmp[i] = rgb[i] | 0xFF000000;
			}
			rgb = tmp;
		}
		return new Image(Bitmap.createBitmap(rgb, width, height, Bitmap.Config.ARGB_8888));
	}

	public Graphics getGraphics() {
		drawTarget = true;
		return new Graphics(this);
	}

	public boolean isMutable() {
		return bitmap.isMutable();
	}

	public int getWidth() {
		return bounds.right;
	}

	public int getHeight() {
		return bounds.bottom;
	}

	public void getRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height) {
		if (scale == 1) {
			bitmap.getPixels(rgbData, offset, scanlength, x, y, width, height);
			return;
		}
		int[] tmp = new int[width * scale * height * scale];
		bitmap.getPixels(tmp, 0, width * scale, x * scale, y * scale, width * scale, height * scale);
		int half = scale / 2;
		for (int j = 0; j < height; j++) {
			for (int i = 0; i < width; i++) {
				rgbData[offset + j * scanlength + i] = tmp[(j * scale + half) * width * scale + i * scale + half];
			}
		}
	}

	void copyTo(Image dst) {
		dst.getSingleGraphics().getCanvas().drawBitmap(bitmap, pixelRect(bounds), bounds, null);
	}

	void copyTo(Image dst, int x, int y) {
		Rect r = new Rect(x, y, x + bounds.right, y + bounds.bottom);
		dst.getSingleGraphics().getCanvas().drawBitmap(bitmap, pixelRect(bounds), r, null);
	}

	public Graphics getSingleGraphics() {
		if (graphics == null) {
			graphics = getGraphics();
		}
		return graphics;
	}

	void setSize(int width, int height) {
		if (width * scale > bitmap.getWidth() || height * scale > bitmap.getHeight()) {
			Bitmap b = bitmap;
			bitmap = Bitmap.createBitmap(width * scale, height * scale, Bitmap.Config.ARGB_8888);
			bounds.right = width;
			bounds.bottom = height;
			if (graphics != null) {
				graphics.reset(0, 0, width, height);
				graphics.getCanvas().drawBitmap(b, null,
						new android.graphics.RectF(0, 0, b.getWidth() / (float) scale, b.getHeight() / (float) scale), null);
			}
		} else {
			bounds.right = width;
			bounds.bottom = height;
			if (graphics != null) {
				graphics.reset(0, 0, width, height);
			}
		}
	}

	public Rect getBounds() {
		return bounds;
	}

	public boolean isBlackWhiteAlpha() {
		return isBlackWhiteAlpha;
	}

	public void setBlackWhiteAlpha(boolean blackWhiteAlpha) {
		isBlackWhiteAlpha = blackWhiteAlpha;
	}
}
