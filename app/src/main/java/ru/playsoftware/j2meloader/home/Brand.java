package ru.playsoftware.j2meloader.home;

/** Look of a phone brand (Nokia, Sony Ericsson, Samsung): colours, boot screen and jingle. */
public final class Brand {
	public final String id, name, tagline;
	public final int title, hi, darkBg, lightBg;
	/** {frequency Hz, duration ms} pairs, original short motifs. */
	public final int[][] jingle;
	public final String defaultWallpaper;

	private static Brand current;
	private static boolean light;
	/** High-contrast mode: plain black / white, no theme colours. */
	public static boolean highContrast;
	/** Pure black backgrounds on dark phones (saves battery on OLED screens). */
	public static boolean amoled;
	/** Own accent colour (0 = the brand's). */
	public static int accent;

	private Brand(String id, String name, String tagline, int title, int hi, int darkBg, int lightBg,
				  int[][] jingle, String wp) {
		this.id = id;
		this.name = name;
		this.tagline = tagline;
		this.title = title;
		this.hi = hi;
		this.darkBg = darkBg;
		this.lightBg = lightBg;
		this.jingle = jingle;
		this.defaultWallpaper = wp;
	}

	private static final Brand NOKIA = new Brand("nokia", "NOKIA", "Connecting People",
			0xFF1B5FBF, 0xFF3C8DFF, 0xFF0B1B3A, 0xFFEAF2FC,
			new int[][]{{440, 160}, {523, 160}, {659, 160}, {880, 420}}, "");
	private static final Brand SE = new Brand("se", "Sony Ericsson", "make.believe",
			0xFF1B8A3C, 0xFF52C26B, 0xFF08170D, 0xFFEAF6EC,
			new int[][]{{659, 180}, {880, 460}}, "forest");
	private static final Brand SAMSUNG = new Brand("samsung", "SAMSUNG", "Turn on tomorrow",
			0xFF1428A0, 0xFF4A6BFF, 0xFF060A26, 0xFFECEFFC,
			new int[][]{{523, 140}, {784, 140}, {659, 140}, {1047, 440}}, "ocean");

	public static Brand get(String id) {
		Brand b = NOKIA;
		if ("se".equals(id)) b = SE;
		else if ("samsung".equals(id)) b = SAMSUNG;
		b = accented(b);
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t == null) return b;
		return new Brand(b.id, b.name, b.tagline, t.title(), t.hi(), t.bg(), t.bg(), b.jingle, b.defaultWallpaper);
	}

	private static Brand accented(Brand b) {
		if (accent == 0) return b;
		return new Brand(b.id, b.name, b.tagline, accent, accent, b.darkBg, b.lightBg, b.jingle, b.defaultWallpaper);
	}

	/** The brand and light/dark setting of the phone that is currently shown. */
	public static void setCurrent(String id, boolean isLight) {
		current = get(id);
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		light = t != null ? t.light() : isLight;
	}

	public static Brand cur() {
		return current == null ? NOKIA : current;
	}

	public static boolean isLight() {
		return light;
	}

	/** Menu background: the theme's picture when a theme is active, else the translucent panel colour. */
	public static void paintBg(android.graphics.Canvas c, float w, float h) {
		android.graphics.drawable.Drawable my = ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.MENU);
		if (my == null) my = ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.WALLPAPER);
		if (my == null) my = ru.playsoftware.j2meloader.util.Wallpaper.everywhere;
		if (my != null) {
			ru.playsoftware.j2meloader.util.MyTheme.cover(c, my, w, h, 255);
			ru.playsoftware.j2meloader.util.MyTheme.shade(c, w, h);
			return;
		}
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t != null && t.fill(c, t.menuBg(), 0, 0, w, h)) return;
		c.drawColor(panel());
	}

	public static int titleFg() {
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		return t != null ? t.titleFg() : 0xFFFFFFFF;
	}

	public static int selFg() {
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		return t != null ? t.selFg() : 0xFFFFFFFF;
	}

	public static int bg() {
		if (highContrast) return light ? 0xFFFFFFFF : 0xFF000000;
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t != null) return t.bg();
		if (amoled && !light) return 0xFF000000;
		return light ? cur().lightBg : cur().darkBg;
	}

	/** Translucent panel colour so the wallpaper stays visible behind every system screen. */
	public static int panel() {
		if (highContrast) return light ? 0xFFFFFFFF : 0xFF000000;
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t != null) return t.bg();
		return (bg() & 0x00FFFFFF) | 0xB8000000;
	}

	public static int fg() {
		if (highContrast) return light ? 0xFF000000 : 0xFFFFFFFF;
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t != null) return t.fg();
		return light ? 0xFF111827 : 0xFFFFFFFF;
	}

	public static int fg2() {
		if (highContrast) return light ? 0xFF000000 : 0xFFFFFFFF;
		ru.playsoftware.j2meloader.util.Theme t = ru.playsoftware.j2meloader.util.Theme.cur;
		if (t != null) return t.fg2();
		return light ? 0xFF4B5563 : 0xFFBBD6FF;
	}
}
