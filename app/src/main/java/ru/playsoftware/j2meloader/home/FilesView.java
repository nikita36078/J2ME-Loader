package ru.playsoftware.j2meloader.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import ru.playsoftware.j2meloader.util.PhoneStore;

/**
 * The phone's file manager: eight folders (Images, Videos, Music, Recordings, Tones, Themes, Received files,
 * Games) with the files inside. Keypad and touch.
 */
public class FilesView extends View {
	public interface Listener {
		/** A file was opened; folder is the top-level folder it lives in. */
		void onOpen(File file, String folder);

		/** The title/subtitle changed (for the soft keys). */
		default void onChanged() {
		}
	}

	private static final class Entry {
		File file;
		String label, sub;
		boolean dir;
	}

	private static final String[] ICON = {"🖼", "🎬", "🎵", "🎙", "🔔",
			"🎨", "📥", "🎮"};

	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final android.graphics.RectF rect = new android.graphics.RectF();

	private static String glyph(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.endsWith(".jar") || n.endsWith(".jad")) return "\uD83C\uDFAE";
		if (n.endsWith(".nth")) return "\uD83C\uDFA8";
		if (PhoneStore.isAudio(n)) return "\uD83C\uDFB5";
		if (PhoneStore.accepts(PhoneStore.VIDEOS, n)) return "\uD83C\uDFAC";
		if (PhoneStore.accepts(PhoneStore.IMAGES, n)) return "\uD83D\uDDBC";
		return "\uD83D\uDCC4";
	}
	private final List<Entry> items = new ArrayList<>();
	private final Handler ui = new Handler(Looper.getMainLooper());
	private Listener listener;
	private File cur; // null = list of the eight folders
	private String folder; // top-level folder name
	private final List<Integer> selStack = new ArrayList<>();
	private int sel, top;

	public FilesView(Context c) {
		this(c, null);
	}

	public FilesView(Context c, AttributeSet a) {
		super(c, a);
	}

	public void setListener(Listener l) {
		listener = l;
	}

	/** Shows the folder list. */
	public void showRoot() {
		cur = null;
		folder = null;
		selStack.clear();
		load();
	}

	public void openFolder(String name) {
		folder = name;
		cur = PhoneStore.dir(name);
		selStack.clear();
		sel = 0;
		top = 0;
		load();
	}

	public void refresh() {
		load();
	}

	/** Top-level folder name now shown (null at the folder list). */
	public String folder() {
		return folder;
	}

	private void load() {
		items.clear();
		final File c = cur;
		if (c == null) {
			for (int i = 0; i < PhoneStore.FOLDERS.length; i++) {
				Entry e = new Entry();
				String n = PhoneStore.FOLDERS[i];
				e.file = PhoneStore.dir(n);
				e.dir = true;
				File[] k = e.file.listFiles();
				int cnt = 0;
				if (k != null) for (File f : k) if (!f.getName().startsWith(".")) cnt++;
				e.label = ICON[i] + " " + n;
				e.sub = String.valueOf(cnt);
				items.add(e);
			}
		} else {
			for (File f : PhoneStore.list(c, c.equals(folder == null ? null : PhoneStore.dir(folder)) ? folder : null)) {
				Entry e = new Entry();
				e.file = f;
				e.dir = f.isDirectory();
				e.label = (e.dir ? "📁 " : "") + f.getName();
				e.sub = e.dir ? "" : size(f.length());
				items.add(e);
			}
		}
		sel = Math.max(0, Math.min(items.size() - 1, sel));
		top = Math.min(top, Math.max(0, items.size() - rows()));
		invalidate();
		if (listener != null) listener.onChanged();
	}

	private static String size(long b) {
		if (b < 1024) return b + " B";
		if (b < 1024 * 1024) return (b / 1024) + " kB";
		return String.format(Locale.US, "%.1f MB", b / 1048576f);
	}

	/** One level up. Returns false when already at the folder list. */
	/** True when showing the top of a folder that was opened directly (Videos, Themes...). */
	public boolean atFolderRoot() {
		return cur != null && folder != null && cur.equals(PhoneStore.dir(folder));
	}

	public boolean back() {
		if (cur == null) return false;
		File root = PhoneStore.dir(folder);
		if (cur.equals(root)) {
			showRoot();
			if (!selStack.isEmpty()) sel = selStack.remove(selStack.size() - 1);
			load();
			return true;
		}
		cur = cur.getParentFile();
		sel = 0;
		top = 0;
		load();
		return true;
	}

	public void move(int d) {
		int n = items.size();
		if (n == 0) return;
		sel = Math.max(0, Math.min(n - 1, sel + d));
		int rows = rows();
		if (sel < top) top = sel;
		if (sel >= top + rows) top = sel - rows + 1;
		invalidate();
	}

	public void activate() {
		if (sel < 0 || sel >= items.size()) return;
		Entry e = items.get(sel);
		if (e.dir) {
			if (cur == null) {
				selStack.add(sel);
				folder = PhoneStore.FOLDERS[sel];
			}
			cur = e.file;
			sel = 0;
			top = 0;
			load();
		} else if (listener != null) {
			listener.onOpen(e.file, folder == null ? PhoneStore.RECEIVED : folder);
		}
	}

	public File currentFile() {
		return sel >= 0 && sel < items.size() && !items.get(sel).dir ? items.get(sel).file : null;
	}

	public File currentEntry() {
		return sel >= 0 && sel < items.size() ? items.get(sel).file : null;
	}

	/** Folder that new files should go to: the one being viewed, or null at the folder list. */
	public String importTarget() {
		return folder;
	}

	public String title() {
		return folder == null ? "Files" : folder;
	}

	public boolean renameCurrent(String name) {
		File f = currentEntry();
		if (f == null || folder == null || name == null || name.trim().isEmpty()) return false;
		boolean ok = f.renameTo(new File(f.getParentFile(), name.trim().replace('/', '_')));
		load();
		return ok;
	}

	public boolean deleteCurrent() {
		File f = currentEntry();
		if (f == null || folder == null) return false;
		boolean ok = deleteRec(f);
		load();
		return ok;
	}

	private static boolean deleteRec(File f) {
		File[] k = f.listFiles();
		if (k != null) for (File c : k) deleteRec(c);
		return f.delete();
	}

	private float rowH() {
		return Math.max(Math.max(getResources().getDisplayMetrics().density * 40f, getHeight() / 9f),
				ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 2.5f);
	}

	private int rows() {
		return Math.max(1, (int) ((getHeight() - rowH()) / rowH()));
	}

	@Override
	protected void onDraw(Canvas c) {
		ru.playsoftware.j2meloader.util.Fonts.plain(p, getContext(), false);
		Brand.paintBg(c, getWidth(), getHeight());
		float w = getWidth(), rh = rowH();
		float fs = ru.playsoftware.j2meloader.util.Fonts.px(getContext());
		p.setStyle(Paint.Style.FILL);
		p.setColor(Brand.cur().title);
		c.drawRect(0, 0, w, rh, p);
		p.setColor(Brand.titleFg());
		p.setTextSize(fs * 1.1f);
		p.setTextAlign(Paint.Align.LEFT);
		float tx = rh * 0.3f;
		ru.playsoftware.j2meloader.util.Fonts.text(c, title(), tx, rh * 0.68f, p);
		if (items.isEmpty()) {
			p.setColor(Brand.fg2());
			p.setTextSize(fs);
			ru.playsoftware.j2meloader.util.Fonts.text(c, "Empty", tx, rh * 2f, p);
			ru.playsoftware.j2meloader.util.Fonts.text(c, "Options > Import files", tx, rh * 3f, p);
			return;
		}
		int rows = rows();
		for (int i = 0; i < rows && top + i < items.size(); i++) {
			Entry e = items.get(top + i);
			float y = rh + i * rh;
			boolean on = top + i == sel;
			if (on) {
				p.setColor(Brand.cur().hi);
				c.drawRect(0, y, w, y + rh, p);
			}
			p.setColor(on ? Brand.selFg() : Brand.fg());
			p.setTextSize(fs);
			p.setTextAlign(Paint.Align.RIGHT);
			float subW = 0;
			if (e.sub != null && !e.sub.isEmpty()) {
				p.setTextSize(fs * 0.8f);
				subW = p.measureText(e.sub) + tx;
				ru.playsoftware.j2meloader.util.Fonts.text(c, e.sub, w - tx * 0.6f, y + rh * 0.66f, p);
			}
			p.setTextAlign(Paint.Align.LEFT);
			p.setTextSize(fs);
			float lx = tx;
			if (!e.dir && folder != null) {
				float ts = rh * 0.78f, ty = y + (rh - ts) / 2f;
				rect.set(tx, ty, tx + ts, ty + ts);
				android.graphics.Bitmap tb = Thumbs.can(e.file) ? Thumbs.get(e.file, this::postInvalidate) : null;
				if (tb != null) {
					float sc = Math.min(ts / tb.getWidth(), ts / tb.getHeight());
					float bw = tb.getWidth() * sc, bh = tb.getHeight() * sc;
					rect.set(tx + (ts - bw) / 2f, ty + (ts - bh) / 2f, tx + (ts + bw) / 2f, ty + (ts + bh) / 2f);
					c.drawBitmap(tb, null, rect, null);
				} else {
					p.setTextAlign(Paint.Align.CENTER);
					p.setTextSize(ts * 0.6f);
					ru.playsoftware.j2meloader.util.Fonts.text(c, glyph(e.file.getName()), tx + ts / 2f, ty + ts * 0.7f, p);
					p.setTextAlign(Paint.Align.LEFT);
					p.setTextSize(fs);
				}
				lx = tx + ts + tx * 0.5f;
			}
			String label = e.label;
			while (label.length() > 3 && p.measureText(label) > w - lx - tx - subW) {
				label = label.substring(0, label.length() - 2);
			}
			ru.playsoftware.j2meloader.util.Fonts.text(c, label, lx, y + rh * 0.66f, p);
		}
	}

	private float dragY;
	private boolean dragged;
	private android.view.VelocityTracker vt;

	private void fling(float vy) {
		final int rows = (int) (-vy / (rowH() * 6f));
		if (rows == 0) return;
		final int dir = rows > 0 ? 1 : -1;
		final int[] left = {Math.abs(rows)};
		post(new Runnable() {
			@Override
			public void run() {
				int max = Math.max(0, items.size() - rows());
				int nt = Math.max(0, Math.min(max, top + dir));
				if (left[0]-- <= 0 || nt == top) return;
				top = nt;
				invalidate();
				postDelayed(this, 35);
			}
		});
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		int act = e.getActionMasked();
		if (act == MotionEvent.ACTION_DOWN) {
			dragY = e.getY();
			dragged = false;
			vt = android.view.VelocityTracker.obtain();
			vt.addMovement(e);
			return true;
		}
		if (vt != null) vt.addMovement(e);
		if (act == MotionEvent.ACTION_MOVE) {
			float dy = e.getY() - dragY;
			if (Math.abs(dy) > rowH() * 0.5f) {
				dragged = true;
				int step = (int) (-dy / rowH());
				if (step != 0) {
					top = Math.max(0, Math.min(Math.max(0, items.size() - rows()), top + step));
					dragY += -step * rowH();
					invalidate();
				}
			}
			return true;
		}
		if (act == MotionEvent.ACTION_UP && dragged) {
			dragged = false;
			if (vt != null) {
				vt.computeCurrentVelocity(1000);
				fling(vt.getYVelocity());
				vt.recycle();
			}
			vt = null;
			return true;
		}
		if (act == MotionEvent.ACTION_UP) {
			int row = (int) ((e.getY() - rowH()) / rowH());
			int idx = top + row;
			if (row >= 0 && idx < items.size()) {
				sel = idx;
				invalidate();
				activate();
			}
		}
		return true;
	}
}
