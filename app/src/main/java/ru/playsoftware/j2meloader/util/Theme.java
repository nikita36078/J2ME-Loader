package ru.playsoftware.j2meloader.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

/** A Nokia Series 40 theme (.nth, unpacked): colours, backgrounds, highlights, icons. Both descriptor formats. */
public final class Theme {
	/** The theme that is applied everywhere, or null. */
	public static volatile Theme cur;

	private static final Paint PAINT = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

	public final String id;
	public final File dir;
	public int listFont, listSelFont, gridFont, gridSelFont, idleFont, headerFont, statusFont, softkeyFont;
	public String listBg, listSel, gridBg, gridSel, wallpaper, statusBar, softArea, softL, softR, softC, popupBg,
			popupSel, startupTone;
	public final Map<String, String> gridIcons = new HashMap<>();
	public final Map<String, String> animGrid = new HashMap<>();
	public String startupGfx, shutdownGfx, shutdownTone, screensaver, ringTone, msgTone, calTone;
	private final Map<String, android.graphics.Movie> movies = new HashMap<>();

	/** Animated GIF from the theme folder, or null. */
	public synchronized android.graphics.Movie movie(String name) {
		if (name == null) return null;
		if (movies.containsKey(name)) return movies.get(name);
		android.graphics.Movie m = null;
		try {
			File f = file(name);
			if (f.isFile()) m = android.graphics.Movie.decodeFile(f.getPath());
			if (m != null && (m.duration() <= 0 || m.width() <= 0)) m = null;
		} catch (Throwable ignored) {
		}
		movies.put(name, m);
		return m;
	}

	private final Map<String, File> files = new HashMap<>();
	private final Map<String, Bitmap> cache = new HashMap<>();
	private int cBg, cHi, cTitle;
	private boolean derived;

	private Theme(String id, File dir) {
		this.id = id;
		this.dir = dir;
		File[] l = dir.listFiles();
		if (l != null) for (File f : l) files.put(f.getName().toLowerCase(Locale.ROOT), f);
	}

	// ---------------------------------------------------------------- loading

	public static Theme load(String id, File dir) {
		try {
			Theme t = new Theme(id, dir);
			File desc = t.files.get("theme_descriptor.xml");
			if (desc == null) desc = t.files.get("theme.xml");
			if (desc == null) return null;
			byte[] raw = new byte[(int) desc.length()];
			try (FileInputStream in = new FileInputStream(desc)) {
				int off = 0, n;
				while (off < raw.length && (n = in.read(raw, off, raw.length - off)) > 0) off += n;
			}
			String xml = new String(raw, "UTF-8");
			if (xml.startsWith("﻿")) xml = xml.substring(1);
			xml = xml.replaceAll("(?s)<!DOCTYPE[^>]*>", "");
			Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
					.parse(new ByteArrayInputStream(xml.getBytes("UTF-8")));
			Element root = doc.getDocumentElement();
			if (desc(root, "toolbox") != null) t.parseSimple(root);
			else t.parseRich(root);
			return t;
		} catch (Throwable e) {
			return null;
		}
	}

	private void parseSimple(Element root) {
		Element tb = desc(root, "toolbox");
		Element list = child(tb, "list");
		Element item = child(list, "item");
		listSelFont = col(path(item, "selected", "font"), "color");
		listFont = col(path(item, "unselected", "font"), "color");
		listSel = src(path(item, "selected", "background"));
		listBg = src(child(list, "background"));
		Element pl = path(tb, "popup-list", "list");
		popupBg = src(child(pl, "background"));
		popupSel = src(path(pl, "item", "selected", "background"));
		Element screens = desc(root, "screens");
		Element idle = child(screens, "idle");
		idleFont = col(child(idle, "font"), "color");
		statusFont = col(path(idle, "status-area", "font"), "color");
		statusBar = src(path(idle, "status-area", "background"));
		softkeyFont = col(path(idle, "softkey-area", "font"), "color");
		softArea = src(path(idle, "softkey-area", "background"));
		wallpaper = src(path(idle, "wallpaper", "image"));
		Element grid = path(screens, "menu-app", "menu", "grid-menu");
		gridBg = src(child(grid, "background"));
		gridFont = col(path(grid, "unselected", "font"), "color");
		gridSelFont = col(path(grid, "selected", "font"), "color");
		gridSel = src(path(grid, "selected", "background"));
		headerFont = col(path(screens, "menu-app", "header", "font"), "color");
		if (screens != null) {
			NodeList sk = screens.getElementsByTagName("softkey");
			for (int i = 0; i < sk.getLength(); i++) {
				Element e = (Element) sk.item(i);
				String p = e.getAttribute("position");
				String s = src(child(e, "background"));
				if ("left".equals(p)) softL = s;
				else if ("right".equals(p)) softR = s;
				else if ("center".equals(p)) softC = s;
			}
		}
	}

	private void parseRich(Element root) {
		Element colors = desc(root, "colors");
		listFont = col(colors, "menu_font_color");
		listSelFont = col(colors, "menu_highlight_font_color");
		gridFont = col(colors, "grid_menu_font_color");
		gridSelFont = col(colors, "grid_menu_highlight_font_color");
		idleFont = col(colors, "idle_font_color");
		headerFont = col(colors, "header_font_color");
		statusFont = col(colors, "status_area_font_color");
		softkeyFont = col(colors, "softkey_font_color");
		Element bg = desc(root, "background");
		if (bg != null) {
			listBg = nz(bg.getAttribute("main_default_bg"));
			gridBg = nz(bg.getAttribute("grid_menu_bg"));
		}
		Element wp = desc(root, "wallpaper");
		if (wp != null) wallpaper = nz(wp.getAttribute("main_display_graphics"));
		Element sk = desc(root, "softkey_bg");
		if (sk != null) {
			softL = nz(sk.getAttribute("left"));
			softR = nz(sk.getAttribute("right"));
			softC = nz(sk.getAttribute("middle"));
		}
		Element hl = desc(root, "highlight");
		if (hl != null) {
			listSel = nz(hl.getAttribute("list"));
			gridSel = nz(hl.getAttribute("grid"));
		}
		NodeList mi = root.getElementsByTagName("menu_item");
		for (int i = 0; i < mi.getLength(); i++) {
			Element e = (Element) mi.item(i);
			String icon = nz(e.getAttribute("grid_view_icon"));
			if (icon != null) gridIcons.put(e.getAttribute("item_id"), icon);
			String ani = nz(e.getAttribute("animating_grid"));
			if (ani != null) animGrid.put(e.getAttribute("item_id"), ani);
		}
		Element sd = desc(root, "shutdown");
		if (sd != null) {
			shutdownGfx = nz(sd.getAttribute("main_display_graphics"));
			shutdownTone = nz(sd.getAttribute("tone"));
		}
		Element ss = desc(root, "screensaver");
		if (ss != null) screensaver = nz(ss.getAttribute("main_display_graphics"));
		Element tn = desc(root, "tones");
		if (tn != null) {
			ringTone = nz(tn.getAttribute("ringtone"));
			msgTone = nz(tn.getAttribute("msg_alert"));
			calTone = nz(tn.getAttribute("cal_alert"));
		}
		Element su = desc(root, "startup");
		if (su != null) {
			startupTone = nz(su.getAttribute("tone"));
			startupGfx = nz(su.getAttribute("main_display_graphics"));
		}
	}

	private static String nz(String s) {
		return s == null || s.trim().isEmpty() ? null : s.trim();
	}

	private static Element child(Element e, String tag) {
		if (e == null) return null;
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && n.getNodeName().equals(tag)) return (Element) n;
		}
		return null;
	}

	private static Element path(Element e, String... tags) {
		for (String t : tags) e = child(e, t);
		return e;
	}

	private static Element desc(Element e, String tag) {
		if (e == null) return null;
		NodeList l = e.getElementsByTagName(tag);
		return l.getLength() > 0 ? (Element) l.item(0) : null;
	}

	private static String src(Element e) {
		return e == null ? null : nz(e.getAttribute("source"));
	}

	private static int col(Element e, String attr) {
		if (e == null) return 0;
		String s = e.getAttribute(attr).trim();
		if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
		else if (s.startsWith("#")) s = s.substring(1);
		try {
			return 0xFF000000 | ((int) Long.parseLong(s, 16) & 0xFFFFFF);
		} catch (Exception ex) {
			return 0;
		}
	}

	// ---------------------------------------------------------------- images

	public File file(String name) {
		return name == null ? null : files.get(name.toLowerCase(Locale.ROOT));
	}

	public synchronized Bitmap bmp(String name) {
		if (name == null) return null;
		String k = name.toLowerCase(Locale.ROOT);
		if (cache.containsKey(k)) return cache.get(k);
		Bitmap b = null;
		File f = files.get(k);
		if (f != null && !k.endsWith(".swf")) {
			try {
				BitmapFactory.Options o = new BitmapFactory.Options();
				o.inJustDecodeBounds = true;
				BitmapFactory.decodeFile(f.getPath(), o);
				int big = Math.max(o.outWidth, o.outHeight), s = 1;
				while (big / s > 1280) s *= 2;
				o = new BitmapFactory.Options();
				o.inSampleSize = s;
				b = BitmapFactory.decodeFile(f.getPath(), o);
			} catch (Throwable ignored) {
			}
		}
		cache.put(k, b);
		return b;
	}

	/** The background used behind menus and lists. */
	public String menuBg() {
		if (bmp(listBg) != null) return listBg;
		if (bmp(gridBg) != null) return gridBg;
		return popupBg;
	}

	/** Idle wallpaper; falls back to the menu background when the wallpaper is Flash (.swf). */
	public Bitmap wallpaperBmp() {
		Bitmap b = bmp(wallpaper);
		if (b == null) b = bmp(gridBg);
		if (b == null) b = bmp(menuBg());
		return b;
	}

	private static int avg(Bitmap b) {
		if (b == null) return 0;
		long r = 0, g = 0, bl = 0, n = 0;
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int p = b.getPixel(Math.min(b.getWidth() - 1, x * b.getWidth() / 16 + b.getWidth() / 32),
						Math.min(b.getHeight() - 1, y * b.getHeight() / 16 + b.getHeight() / 32));
				if ((p >>> 24) >= 128) {
					r += p >> 16 & 255;
					g += p >> 8 & 255;
					bl += p & 255;
					n++;
				}
			}
		}
		return n == 0 ? 0 : 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (bl / n);
	}

	public static int lum(int c) {
		return ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10;
	}

	public static int mix(int a, int b, float t) {
		int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
		int g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	private synchronized void derive() {
		if (derived) return;
		int bg = avg(bmp(menuBg()));
		if (bg == 0) bg = listFont != 0 && lum(listFont) < 128 ? 0xFFF2F2F2 : 0xFF1A1A1A;
		cBg = bg;
		int hi = avg(bmp(listSel));
		if (hi == 0) hi = avg(bmp(gridSel));
		if (hi == 0) hi = 0xFF3C8DFF;
		cHi = hi;
		int t = avg(bmp(statusBar));
		cTitle = t != 0 ? t : hi;
		derived = true;
	}

	public int bg() {
		derive();
		return cBg;
	}

	public int hi() {
		derive();
		return cHi;
	}

	public int title() {
		derive();
		return cTitle;
	}

	public boolean light() {
		return lum(bg()) > 128;
	}

	public int fg() {
		return listFont != 0 ? listFont : (light() ? 0xFF111111 : 0xFFFFFFFF);
	}

	public int fg2() {
		return mix(fg(), bg(), 0.4f);
	}

	public int selFg() {
		return listSelFont != 0 ? listSelFont : (lum(hi()) > 140 ? 0xFF000000 : 0xFFFFFFFF);
	}

	/** A text colour that is readable on the title bar. */
	public int titleFg() {
		int f = headerFont != 0 ? headerFont : statusFont;
		if (f != 0 && Math.abs(lum(f) - lum(title())) > 90) return f;
		return lum(title()) > 140 ? 0xFF000000 : 0xFFFFFFFF;
	}

	/** An accent colour dark enough to sit under white icons. */
	public int accentDark() {
		int a = hi();
		return lum(a) > 120 ? mix(a, 0xFF000000, 0.55f) : a;
	}

	// ---------------------------------------------------------------- drawing

	/** Draws the image to cover the rectangle (centre-cropped). */
	public boolean fill(Canvas c, String name, float l, float t, float r, float b) {
		Bitmap bm = bmp(name);
		if (bm == null) return false;
		float w = r - l, h = b - t;
		float s = Math.max(w / bm.getWidth(), h / bm.getHeight());
		float sw = w / s, sh = h / s;
		Rect src = new Rect((int) ((bm.getWidth() - sw) / 2), (int) ((bm.getHeight() - sh) / 2),
				(int) ((bm.getWidth() + sw) / 2), (int) ((bm.getHeight() + sh) / 2));
		c.drawBitmap(bm, src, new RectF(l, t, r, b), PAINT);
		return true;
	}

	/** Stretches the image over the rectangle. */
	public boolean stretch(Canvas c, String name, float l, float t, float r, float b) {
		Bitmap bm = bmp(name);
		if (bm == null) return false;
		c.drawBitmap(bm, null, new RectF(l, t, r, b), PAINT);
		return true;
	}
}
