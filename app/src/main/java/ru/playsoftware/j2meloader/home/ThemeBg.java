package ru.playsoftware.j2meloader.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Background that always paints the active theme's menu picture (or the phone panel colour). */
public final class ThemeBg extends Drawable {
	@Override
	public void draw(Canvas c) {
		Brand.paintBg(c, getBounds().width(), getBounds().height());
		if (ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.MENU) instanceof ru.playsoftware.j2meloader.util.MovieDrawable
				|| ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.WALLPAPER) instanceof ru.playsoftware.j2meloader.util.MovieDrawable
				|| ru.playsoftware.j2meloader.util.Wallpaper.everywhere instanceof ru.playsoftware.j2meloader.util.MovieDrawable) {
			invalidateSelf();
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
		return PixelFormat.OPAQUE;
	}
}
