package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.playsoftware.j2meloader.R;

/** Series 40 main menu: folders of apps, shown as a grid, labelled grid, list or tabs. */
public class MenuGridView extends View {
	public static final int GAMES = 0, APPS = 1, SETTINGS = 2, PHONE = 3, FILES = 4, MUSIC = 5, GALLERY = 6,
			CAMERA = 7, CALC = 8, ALARM = 9, STOPWATCH = 10, RECORDER = 11, CONTACTS = 12, MEMO = 13, CALENDAR = 14, MAPS = 15,
			TODO = 16, TIMER = 17, CONVERT = 18, WORLD = 19, LOG = 20, EQ = 21, INTERNET = 22, RADIO = 23, EMAIL = 24,
			SMS = 25, MMS = 26, CHAT = 27, GROUPS = 28, SPEED = 29, CALLS = 30, DURATION = 31, DATA = 32, PROFILES = 33,
			THEMES = 34, DISPLAY = 35, TIME = 36, CONNECT = 37, VIDEO = 38, BOOKMARKS = 39, STORE = 40, VIDEOCLIPS = 41,
			MUSICFILES = 42, TONES = 43, RECORDINGS = 44, GRAPHICS = 45, THEMEFILES = 46, FACEBOOK = 47, PHONESET = 48, PHONES = 49, GAMEASSIST = 50, GAMEGALLERY = 51, RESUME = 52, BACKUP = 53, ARCADE = 54, DLSTORE = 55;
	public static final int N = 56;
	
	public static final int MODE_ICONS = 0, MODE_GRID = 1, MODE_LIST = 2, MODE_TABS = 3;

	public interface Listener {
		void onItem(int id);
	}

	public interface OrderListener {
		void onOrder(int[] order);
	}

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private long animStart = System.currentTimeMillis();
	private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
	private final RectF rect = new RectF();
	private final android.util.SparseArray<android.graphics.Bitmap> bmps = new android.util.SparseArray<>();
	private Listener listener;
	private OrderListener orderListener;
	private int[] order = defaultOrder();
	private int mode = MODE_GRID;
	private int folder = -1;      // opened folder (non-tab modes), -1 = top level
	private int tab;              // selected tab position (tab mode)
	private boolean onTabs;
	private int focus;
	private int savedFocus;
	private float scroll;
	private float downY, lastY;
	private boolean dragged;
	private boolean moving;

	public MenuGridView(Context context) {
		this(context, null);
	}

	public MenuGridView(Context context, AttributeSet attrs) {
		super(context, attrs);
		setLayerType(LAYER_TYPE_SOFTWARE, null);
	}

	public static int[] defaultOrder() {
		int n = MenuModel.FOLDERS.length;
		int[] o = new int[n];
		int g = MenuModel.gamesFolder();
		o[0] = g;
		for (int i = 0, k = 1; i < n; i++) if (i != g) o[k++] = i;
		return o;
	}

	public static String labelOf(Context c, int id) {
		MenuModel.Item it = MenuModel.item(id);
		return it != null ? it.label : "";
	}

	public void setListener(Listener l) {
		listener = l;
	}

	public void setOrderListener(OrderListener l) {
		orderListener = l;
	}

	public void setMode(int m) {
		mode = Math.max(0, Math.min(3, m));
		folder = -1;
		onTabs = false;
		focus = 0;
		scroll = 0;
		moving = false;
		invalidate();
	}

	public int getMode() {
		return mode;
	}

	/** Applies a saved order of folders; unknown or missing entries are fixed up. */
	public void setOrder(int[] saved) {
		int n = MenuModel.FOLDERS.length;
		List<Integer> out = new ArrayList<>();
		int g = MenuModel.gamesFolder();
		boolean hadGames = false;
		if (saved != null) for (int id : saved) if (id == g) hadGames = true;
		if (!hadGames) out.add(g);
		if (saved != null) {
			for (int id : saved) if (id >= 0 && id < n && !out.contains(id)) out.add(id);
		}
		for (int i = 0; i < n; i++) if (!out.contains(i)) out.add(i);
		order = new int[n];
		for (int i = 0; i < n; i++) order[i] = out.get(i);
		invalidate();
	}

	public int[] getOrder() {
		return order.clone();
	}

	public void sortAlphabetically() {
		Integer[] ids = new Integer[order.length];
		for (int i = 0; i < ids.length; i++) ids[i] = order[i];
		Arrays.sort(ids, (a, b) -> MenuModel.FOLDERS[a].label.compareToIgnoreCase(MenuModel.FOLDERS[b].label));
		for (int i = 0; i < ids.length; i++) order[i] = ids[i];
		focus = 0;
		invalidate();
		if (orderListener != null) orderListener.onOrder(order.clone());
	}

	public boolean canArrange() {
		return folder < 0 && mode != MODE_TABS;
	}

	public void setMoving(boolean m) {
		moving = m && canArrange();
		invalidate();
	}

	public boolean isMoving() {
		return moving;
	}

	public void finishMoving() {
		if (moving) {
			moving = false;
			invalidate();
			if (orderListener != null) orderListener.onOrder(order.clone());
		}
	}

	/** Back inside the menu: closes an open folder. Returns false at the top level. */
	public boolean back() {
		if (folder >= 0) {
			folder = -1;
			focus = savedFocus;
			scroll = 0;
			ensureVisible();
			invalidate();
			return true;
		}
		return false;
	}

	public void reset() {
		folder = -1;
		focus = 0;
		scroll = 0;
		onTabs = false;
		invalidate();
	}

	public String title() {
		int f = leafFolder();
		return f >= 0 ? MenuModel.FOLDERS[f].label : "Menu";
	}

	/** Folder whose apps are listed now, or -1 for the folder list. */
	private int leafFolder() {
		if (mode == MODE_TABS) return order[Math.max(0, Math.min(order.length - 1, tab))];
		return folder;
	}

	private int[] items() {
		int f = leafFolder();
		return f >= 0 ? MenuModel.FOLDERS[f].items : order;
	}

	/** Icon size in device pixels: fixed in virtual-screen pixels (40 at 240 wide ... 88 at 480 wide). */
	private float iconPx() {
		float k = ru.playsoftware.j2meloader.util.Fonts.virtual();
		if (k <= 0) k = getWidth() / 360f;
		float vw = getWidth() / k;
		float v = Math.max(36f, Math.min(96f, 40f + (vw - 240f) * 0.2f));
		return v * k;
	}

	private int cols() {
		if (mode == MODE_LIST) return 1;
		float cell = iconPx() * (mode == MODE_ICONS ? 1.3f : 1.7f);
		return Math.max(mode == MODE_ICONS ? 4 : 3, (int) (getWidth() / Math.max(1f, cell)));
	}

	private float tabH() {
		return mode == MODE_TABS ? Math.min(getHeight() * 0.2f, iconPx() * 1.5f) : 0;
	}

	private float cellH() {
		float cw = getWidth() / (float) cols();
		float ip = iconPx();
		float px = ru.playsoftware.j2meloader.util.Fonts.px(getContext());
		if (mode == MODE_LIST) return Math.max(px * 2.4f, ip * 1.15f);
		return mode == MODE_ICONS ? Math.max(cw, ip * 1.2f) : Math.max(cw * 0.95f, ip + px * 2.4f);
	}

	private float maxScroll() {
		int rows = (items().length + cols() - 1) / cols();
		return Math.max(0, rows * cellH() - (getHeight() - tabH()));
	}

	private void ensureVisible() {
		if (getHeight() == 0) return;
		int row = focus / cols();
		float ch = cellH(), view = getHeight() - tabH();
		if (row * ch < scroll) scroll = row * ch;
		else if ((row + 1) * ch > scroll + view) scroll = (row + 1) * ch - view;
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
	}

	private final RectF hl = new RectF();
	private final RectF cellR = new RectF(), dR = new RectF(), icR = new RectF();

	public void moveFocus(int dRow, int dCol) {
		if (mode == MODE_TABS && onTabs) {
			if (dCol != 0) {
				tab = (tab + dCol + order.length) % order.length;
				focus = 0;
				scroll = 0;
			}
			if (dRow > 0) onTabs = false;
			invalidate();
			return;
		}
		int[] it = items();
		int cols = cols();
		int row = focus / cols, col = focus % cols;
		int rows = (it.length + cols - 1) / cols;
		if (mode == MODE_TABS && dRow < 0 && row == 0) {
			onTabs = true;
			invalidate();
			return;
		}
		if (mode == MODE_LIST) dCol = 0;
		int nr = Math.max(0, Math.min(rows - 1, row + dRow));
		int nc = Math.max(0, Math.min(cols - 1, col + dCol));
		int next = Math.min(it.length - 1, nr * cols + nc);
		if (moving && next != focus && canArrange()) {
			int t = order[focus];
			order[focus] = order[next];
			order[next] = t;
		}
		if (next != focus) performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
		focus = next;
		ensureVisible();
		invalidate();
	}

	/** Opens the focused folder or returns the focused app's id (-1 when a folder was opened). */
	public int activate() {
		if (mode == MODE_TABS && onTabs) {
			onTabs = false;
			invalidate();
			return -1;
		}
		return open(focus);
	}

	private int open(int pos) {
		int[] it = items();
		if (pos < 0 || pos >= it.length) return -1;
		if (leafFolder() >= 0) return it[pos];
		if (MenuModel.FOLDERS[it[pos]].items.length == 1) return MenuModel.FOLDERS[it[pos]].items[0];
		savedFocus = pos;
		folder = it[pos];
		focus = 0;
		scroll = 0;
		invalidate();
		return -1;
	}

	/** Keypad shortcut: 1-based position. Returns an app id, or -1 (folder opened / none). */
	public int pressNumber(int number) {
		int[] it = items();
		if (number < 1 || number > it.length) return -1;
		onTabs = false;
		focus = number - 1;
		ensureVisible();
		invalidate();
		return open(focus);
	}

	// ---- drawing ----

	private void cellRect(int i, RectF out) {
		int cols = cols();
		float cw = getWidth() / (float) cols, ch = cellH();
		out.set((i % cols) * cw, tabH() + (i / cols) * ch - scroll, (i % cols) * cw + cw, tabH() + (i / cols) * ch - scroll + ch);
	}

	private android.graphics.Bitmap own(int res) {
		android.graphics.Bitmap b = bmps.get(res);
		if (b == null) {
			b = android.graphics.BitmapFactory.decodeResource(getResources(), res);
			bmps.put(res, b);
		}
		return b;
	}

	/** Draws an icon (theme icon when the theme has one, else ours) into ic; returns true if animated. */
	private boolean icon(Canvas c, String key, int res, RectF ic) {
		final ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		android.graphics.Bitmap themed = th == null || key.isEmpty() ? null : th.bmp(th.gridIcons.get(key));
		android.graphics.Movie mv = th == null || key.isEmpty() ? null : th.movie(th.animGrid.get(key));
		if (mv != null) {
			mv.setTime((int) ((System.currentTimeMillis() - animStart) % Math.max(1, mv.duration())));
			c.save();
			c.translate(ic.left, ic.top);
			c.scale(ic.width() / mv.width(), ic.height() / mv.height());
			mv.draw(c, 0, 0);
			c.restore();
			return true;
		}
		if (themed != null) {
			c.drawBitmap(themed, null, ic, bmpPaint);
			return false;
		}
		android.graphics.Bitmap b = own(res);
		// our own icons keep their colours; on a theme they sit on a tile in the theme's accent instead of being tinted
		if (th != null && !"plain".equals(androidx.preference.PreferenceManager.getDefaultSharedPreferences(getContext())
				.getString("icon_style", "tile"))) {
			Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG);
			pl.setColor((th.hi() & 0x00FFFFFF) | 0xCC000000);
			float r = ic.width() * 0.22f;
			c.drawRoundRect(ic, r, r, pl);
			pl.setColor(0x22FFFFFF);
			c.drawRoundRect(new RectF(ic.left, ic.top, ic.right, ic.centerY()), r, r, pl);
			float in = ic.width() * 0.14f;
			RectF inner = new RectF(ic.left + in, ic.top + in, ic.right - in, ic.bottom - in);
			c.drawBitmap(b, null, inner, bmpPaint);
			return false;
		}
		c.drawBitmap(b, null, ic, bmpPaint);
		return false;
	}

	private String labelAt(int[] it, int i, boolean leaf) {
		return leaf ? MenuModel.item(it[i]).label : MenuModel.FOLDERS[it[i]].label;
	}

	@Override
	protected void onDraw(Canvas c) {
		ru.playsoftware.j2meloader.util.Fonts.condensed(paint, getContext(), false);
		final ru.playsoftware.j2meloader.util.Theme th = ru.playsoftware.j2meloader.util.Theme.cur;
		boolean anim = false;
		String bgName = th == null ? null : th.gridBg != null ? th.gridBg : th.menuBg();
		android.graphics.Movie bgm = bgName != null && bgName.toLowerCase(java.util.Locale.ROOT).endsWith(".gif") ? th.movie(bgName) : null;
		ru.playsoftware.j2meloader.util.MyTheme.ensure(getContext());
		android.graphics.drawable.Drawable myMenu = ru.playsoftware.j2meloader.util.MyTheme.get(ru.playsoftware.j2meloader.util.MyTheme.MENU);
		if (myMenu != null) {
			anim = ru.playsoftware.j2meloader.util.MyTheme.cover(c, myMenu, getWidth(), getHeight(), 255);
			ru.playsoftware.j2meloader.util.MyTheme.shade(c, getWidth(), getHeight());
		} else if (bgm != null) {
			bgm.setTime((int) ((System.currentTimeMillis() - animStart) % Math.max(1, bgm.duration())));
			float sc = Math.max(getWidth() / (float) bgm.width(), getHeight() / (float) bgm.height());
			c.save();
			c.translate((getWidth() - bgm.width() * sc) / 2f, (getHeight() - bgm.height() * sc) / 2f);
			c.scale(sc, sc);
			bgm.draw(c, 0, 0);
			c.restore();
			anim = true;
		} else if (th == null || !th.fill(c, bgName, 0, 0, getWidth(), getHeight())) {
			c.drawColor(0x66000000);
		}
		int[] it = items();
		final boolean leaf = leafFolder() >= 0;
		final float px = ru.playsoftware.j2meloader.util.Fonts.px(getContext());
		int fg = th == null ? 0xFFFFFFFF : th.gridFont != 0 ? th.gridFont : th.fg();
		int selFg = th != null && th.gridSelFont != 0 ? th.gridSelFont : fg;
		c.save();
		c.clipRect(0, tabH(), getWidth(), getHeight());
		for (int i = 0; i < it.length; i++) {
			cellRect(i, rect);
			if (rect.bottom < tabH() || rect.top > getHeight()) continue;
			boolean sel = i == focus && !(mode == MODE_TABS && onTabs);
			RectF cell = cellR;
			cell.set(rect);
			float pad = Math.min(cell.width(), cell.height()) * 0.05f;
			cell.inset(pad, pad);
			if (sel) {
				// sliding highlight: ease the drawn rect toward the target cell
				if (hl.isEmpty()) hl.set(cell);
				else {
					hl.left += (cell.left - hl.left) * 0.35f;
					hl.top += (cell.top - hl.top) * 0.35f;
					hl.right += (cell.right - hl.right) * 0.35f;
					hl.bottom += (cell.bottom - hl.bottom) * 0.35f;
					if (Math.abs(cell.left - hl.left) + Math.abs(cell.top - hl.top) > 1.5f) anim = true;
					else hl.set(cell);
				}
				RectF d = dR;
				d.set(hl);
				if (!moving) {
					float k = Math.min(cell.width(), cell.height()) * 0.015f;
					d.inset(-k, -k);
				}
				if (moving || th == null || !th.stretch(c, th.gridSel, d.left, d.top, d.right, d.bottom)) {
					paint.setStyle(Paint.Style.FILL);
					paint.setColor(moving ? 0x88FFB300 : th != null ? (th.hi() & 0x00FFFFFF) | 0x99000000 : 0x553C8DFF);
					c.drawRoundRect(d, pad * 3, pad * 3, paint);
				}
			}
			String key = leaf ? MenuModel.item(it[i]).theme : MenuModel.FOLDERS[it[i]].theme;
			int res = leaf ? MenuModel.item(it[i]).icon : MenuModel.FOLDERS[it[i]].icon;
			String label = labelAt(it, i, leaf);
			paint.setStyle(Paint.Style.FILL);
			paint.setFilterBitmap(true);
			paint.setColor(sel ? selFg : fg);
			if (th == null) paint.setShadowLayer(3f, 1f, 1f, 0xFF000000);
			if (mode == MODE_LIST) {
				float s = Math.min(cell.height() * 0.85f, iconPx());
				RectF ic = icR;
				ic.set(cell.left + pad, cell.centerY() - s / 2f, cell.left + pad + s, cell.centerY() + s / 2f);
				if (icon(c, key, res, ic)) anim = true;
				paint.setTextAlign(Paint.Align.LEFT);
				paint.setTextSize(px * 1.05f);
				if (ru.playsoftware.j2meloader.util.Marquee.draw(c, paint, label, ic.right + pad * 2, cell.right - pad * 4,
						cell.centerY() + paint.getTextSize() * 0.35f, cell.top, cell.bottom)) anim = true;
				if (!leaf) {
					paint.setTextAlign(Paint.Align.RIGHT);
					c.drawText("\u203A", cell.right - pad, cell.centerY() + paint.getTextSize() * 0.35f, paint);
				}
			} else {
				boolean labels = mode != MODE_ICONS;
				float s = Math.min(iconPx(), Math.min(cell.width(), cell.height()) * 0.9f);
				float top = labels ? cell.top + (cell.height() - s - px * 1.5f) / 2f : cell.centerY() - s / 2f;
				RectF ic = icR;
				ic.set(cell.centerX() - s / 2f, top, cell.centerX() + s / 2f, top + s);
				if (icon(c, key, res, ic)) anim = true;
				if (labels) {
					paint.setTextAlign(Paint.Align.CENTER);
					paint.setTextSize(Math.min(px * 0.8f, cell.width() * 0.2f));
					if (ru.playsoftware.j2meloader.util.Marquee.draw(c, paint, label, cell.left, cell.right,
							ic.bottom + paint.getTextSize() * 1.2f, cell.top, cell.bottom + 4)) anim = true;
				}
			}
			paint.clearShadowLayer();
		}
		c.restore();
		if (mode == MODE_TABS) anim |= drawTabs(c, th, fg, selFg, px);
		if (!moving && folder >= 0 && mode != MODE_TABS) {
			// folder title ribbon
			paint.setStyle(Paint.Style.FILL);
		}
		if (anim) postInvalidateOnAnimation();
	}

	private boolean drawTabs(Canvas c, ru.playsoftware.j2meloader.util.Theme th, int fg, int selFg, float px) {
		boolean anim = false;
		float h = tabH(), w = getWidth();
		paint.setStyle(Paint.Style.FILL);
		paint.setColor(0xAA000000);
		c.drawRect(0, 0, w, h, paint);
		int n = order.length;
		float tw = w / 5f;
		float off = Math.max(0, Math.min(n * tw - w, (tab + 0.5f) * tw - w / 2f));
		float s = Math.min(h * 0.5f, iconPx());
		c.save();
		c.clipRect(0, 0, w, h);
		for (int i = 0; i < n; i++) {
			float x = i * tw - off;
			if (x + tw < 0 || x > w) continue;
			MenuModel.Folder f = MenuModel.FOLDERS[order[i]];
			if (i == tab) {
				paint.setColor(onTabs ? 0xCC3C8DFF : 0x883C8DFF);
				c.drawRoundRect(new RectF(x + 2, 3, x + tw - 2, h - 3), 10, 10, paint);
			}
			RectF ic = new RectF(x + tw / 2f - s / 2f, h * 0.1f, x + tw / 2f + s / 2f, h * 0.1f + s);
			if (icon(c, f.theme, f.icon, ic)) anim = true;
		}
		c.restore();
		paint.setColor(0xFFFFFFFF);
		paint.setTextAlign(Paint.Align.CENTER);
		paint.setTextSize(px * 0.85f);
		c.drawText(MenuModel.FOLDERS[order[tab]].label, w / 2f, h - h * 0.06f, paint);
		return anim;
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				downY = lastY = e.getY();
				dragged = false;
				return true;
			case MotionEvent.ACTION_MOVE:
				if (Math.abs(e.getY() - downY) > 24) dragged = true;
				if (dragged) {
					scroll = Math.max(0, Math.min(maxScroll(), scroll - (e.getY() - lastY)));
					lastY = e.getY();
					invalidate();
				}
				return true;
			case MotionEvent.ACTION_UP:
				if (dragged) return true;
				if (mode == MODE_TABS && e.getY() < tabH()) {
					float tw = getWidth() / 5f;
					float off = Math.max(0, Math.min(order.length * tw - getWidth(), (tab + 0.5f) * tw - getWidth() / 2f));
					int t = (int) ((e.getX() + off) / tw);
					if (t >= 0 && t < order.length) {
						tab = t;
						focus = 0;
						scroll = 0;
						onTabs = false;
						invalidate();
					}
					return true;
				}
				int[] it = items();
				for (int i = 0; i < it.length; i++) {
					cellRect(i, rect);
					if (rect.contains(e.getX(), e.getY())) {
						focus = i;
						onTabs = false;
						invalidate();
						if (moving) {
							finishMoving();
						} else {
							int id = open(i);
							if (id >= 0 && listener != null) listener.onItem(id);
						}
						return true;
					}
				}
				return true;
			default:
				return true;
		}
	}
}
