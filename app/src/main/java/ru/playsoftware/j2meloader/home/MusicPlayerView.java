package ru.playsoftware.j2meloader.home;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.playsoftware.j2meloader.config.Config;

/** Built-in music player drawn inside the phone screen: tracks, time, visualizer, Stop. */
public class MusicPlayerView extends View {
	public interface Host {
		void addSongs();

		void confirmDelete(String name, Runnable yes);
	}

	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final List<File> songs = new ArrayList<>();
	private final float[] bars = new float[16];
	private final java.util.Random rnd = new java.util.Random();
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			if (player != null && playing != null) {
				boolean on = false;
				try {
					on = player.isPlaying();
				} catch (Exception ignored) {
				}
				for (int i = 0; i < bars.length; i++) {
					float target = on ? 0.15f + rnd.nextFloat() * 0.85f : 0f;
					bars[i] += (target - bars[i]) * 0.5f;
				}
				invalidate();
			}
			handler.postDelayed(this, 90);
		}
	};
	private MediaPlayer player;
	private File playing;
	private int sel;
	private Host host;
	private Runnable stateListener;

	public void setStateListener(Runnable r) {
		stateListener = r;
	}

	/** Name of the track that is playing right now, or null when paused or stopped. */
	public String nowPlaying() {
		if (playing == null || !isPlaying()) return null;
		String n = playing.getName();
		int dot = n.lastIndexOf('.');
		return dot > 0 ? n.substring(0, dot) : n;
	}

	private void changed() {
		if (stateListener != null) stateListener.run();
	}

	public MusicPlayerView(Context context) {
		this(context, null);
	}

	public MusicPlayerView(Context context, AttributeSet attrs) {
		super(context, attrs);
		current = this;
	}

	/** The player of this process, for the in-game pull-down shade. */
	public static MusicPlayerView current;

	/** Track name even while paused, or null when stopped. */
	public String trackName() {
		if (playing == null || player == null) return null;
		String n = playing.getName();
		int dot = n.lastIndexOf('.');
		return dot > 0 ? n.substring(0, dot) : n;
	}

	public void setHost(Host h) {
		host = h;
	}

	private File dir() {
		return ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.MUSIC);
	}

	public void reload() {
		songs.clear();
		File[] files = dir().listFiles();
		if (files != null) {
			Arrays.sort(files);
			for (File f : files) if (f.isFile() && ru.playsoftware.j2meloader.util.PhoneStore.isAudio(f.getName())) songs.add(f);
		}
		sel = Math.max(0, Math.min(songs.size() - 1, sel));
		invalidate();
	}

	public void addUris(final List<Uri> uris) {
		if (uris == null) return;
		new Thread(() -> {
			ru.playsoftware.j2meloader.util.PhoneStore.importAll(getContext(), uris,
					ru.playsoftware.j2meloader.util.PhoneStore.MUSIC);
			post(this::reload);
		}, "MusicImport").start();
	}

	/** Selects a track by file and plays it. */
	public void playFile(File f) {
		reload();
		int i = songs.indexOf(f);
		if (i < 0) return;
		sel = i;
		if (!f.equals(playing)) playPause();
		invalidate();
	}

	public void move(int d) {
		if (songs.isEmpty()) return;
		sel = Math.max(0, Math.min(songs.size() - 1, sel + d));
		invalidate();
	}

	/** Play the selected track, or pause/resume when it is already playing. */
	public void playPause() {
		if (songs.isEmpty()) {
			if (host != null) host.addSongs();
			return;
		}
		File f = songs.get(sel);
		if (f.equals(playing) && player != null) {
			try {
				if (player.isPlaying()) player.pause();
				else player.start();
			} catch (Exception ignored) {
			}
			invalidate();
			changed();
			return;
		}
		start(f);
	}

	private void start(File f) {
		stop();
		try {
			player = new MediaPlayer();
			player.setDataSource(f.getPath());
			try {
				MoreApps.EqApp.attach(getContext(), player.getAudioSessionId());
			} catch (Throwable ignored) {
			}
			player.setOnCompletionListener(mp -> {
				if (repeat == 1) start(f);
				else if (repeat == 2 || sel < songs.size() - 1 || shuffle) next();
				else stop();
			});
			player.prepare();
			player.start();
			playing = f;
		} catch (Exception e) {
			stop();
		}
		invalidate();
		changed();
	}

	private boolean shuffle;
	/** 0 = off, 1 = repeat one song, 2 = repeat all (stops at the end when off). */
	private int repeat = 2;

	public int repeatMode() {
		return repeat;
	}

	public void cycleRepeat() {
		repeat = (repeat + 1) % 3;
	}

	public boolean isShuffle() {
		return shuffle;
	}

	public void toggleShuffle() {
		shuffle = !shuffle;
	}

	public void next() {
		if (songs.isEmpty()) return;
		if (shuffle && songs.size() > 1) {
			int n;
			do {
				n = rnd.nextInt(songs.size());
			} while (n == sel);
			sel = n;
		} else {
			sel = (sel + 1) % songs.size();
		}
		start(songs.get(sel));
	}

	public void prev() {
		if (songs.isEmpty()) return;
		sel = (sel - 1 + songs.size()) % songs.size();
		start(songs.get(sel));
	}

	/** The dedicated Stop: ends playback. */
	public void stop() {
		if (player != null) {
			try {
				player.release();
			} catch (Exception ignored) {
			}
			player = null;
		}
		playing = null;
		java.util.Arrays.fill(bars, 0f);
		invalidate();
		changed();
	}

	public boolean isPlaying() {
		try {
			return player != null && player.isPlaying();
		} catch (Exception e) {
			return false;
		}
	}

	public void deleteSelected() {
		if (songs.isEmpty() || host == null) return;
		final File f = songs.get(sel);
		host.confirmDelete(f.getName(), () -> {
			if (f.equals(playing)) stop();
			//noinspection ResultOfMethodCallIgnored
			f.delete();
			reload();
		});
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		handler.post(tick);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		handler.removeCallbacks(tick);
		// a re-layout detaches and re-attaches the view: only stop if it really stays away
		handler.postDelayed(() -> {
			if (!isAttachedToWindow()) stop();
			else handler.post(tick);
		}, 500);
	}

	private static String fmt(int ms) {
		int s = Math.max(0, ms / 1000);
		return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60);
	}

	private RectF stopRect() {
		float w = getWidth(), h = getHeight();
		return new RectF(w * 0.55f, h * 0.86f, w * 0.95f, h * 0.97f);
	}

	private RectF playRect() {
		float w = getWidth(), h = getHeight();
		return new RectF(w * 0.05f, h * 0.86f, w * 0.45f, h * 0.97f);
	}

	@Override
	protected void onDraw(Canvas c) {
		float w = getWidth(), h = getHeight();
		paint.setStyle(Paint.Style.FILL);
		Brand.paintBg(c, w, h);
		float th = h * 0.1f;
		paint.setColor(Brand.cur().title);
		c.drawRect(0, 0, w, th, paint);
		paint.setColor(Brand.titleFg());
		ru.playsoftware.j2meloader.util.Fonts.plain(paint, getContext(), true);
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 1.1f);
		paint.setTextAlign(Paint.Align.LEFT);
		ru.playsoftware.j2meloader.util.Fonts.text(c, "🎵 Music Player", w * 0.04f, th * 0.72f, paint);
		ru.playsoftware.j2meloader.util.Fonts.plain(paint, getContext(), false);
		// track list (4 rows)
		float rh = Math.max(h * 0.085f, ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 2.3f);
		int rows = 4;
		int first = Math.max(0, Math.min(sel - rows + 1, songs.size() - rows));
		first = Math.max(0, Math.max(first, sel - rows + 1));
		if (songs.isEmpty()) {
			paint.setColor(Brand.fg());
			paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
			ru.playsoftware.j2meloader.util.Fonts.text(c, "No songs. Press * to add.", w * 0.04f, th + rh, paint);
		}
		for (int r = 0; r < rows; r++) {
			int i = first + r;
			if (i >= songs.size()) break;
			float top = th + r * rh;
			if (i == sel) {
				paint.setColor(Brand.cur().hi);
				c.drawRect(0, top, w, top + rh, paint);
			}
			paint.setColor(i == sel ? 0xFFFFFFFF : Brand.fg());
			paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
			String s = (songs.get(i).equals(playing) ? "▶ " : "♪ ") + songs.get(i).getName();
			while (s.length() > 1 && paint.measureText(s) > w * 0.92f) s = s.substring(0, s.length() - 1);
			ru.playsoftware.j2meloader.util.Fonts.text(c, s, w * 0.04f, top + rh * 0.68f, paint);
		}
		// now playing
		float ny = th + rows * rh + h * 0.04f;
		paint.setColor(Brand.fg2());
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 0.85f);
		ru.playsoftware.j2meloader.util.Fonts.text(c, playing == null ? "Stopped" : "Now playing", w * 0.04f, ny, paint);
		paint.setColor(Brand.fg());
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
		String name = playing == null ? "-" : playing.getName();
		while (name.length() > 1 && paint.measureText(name) > w * 0.92f) name = name.substring(0, name.length() - 1);
		ru.playsoftware.j2meloader.util.Fonts.text(c, name, w * 0.04f, ny + h * 0.06f, paint);
		int pos = 0, dur = 0;
		try {
			if (player != null) {
				pos = player.getCurrentPosition();
				dur = player.getDuration();
			}
		} catch (Exception ignored) {
		}
		paint.setColor(Brand.fg());
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()) * 0.9f);
		ru.playsoftware.j2meloader.util.Fonts.text(c, fmt(pos) + " / " + fmt(dur), w * 0.04f, ny + h * 0.12f, paint);
		// progress
		float py = ny + h * 0.145f;
		paint.setColor(0x55FFFFFF);
		c.drawRect(w * 0.04f, py, w * 0.96f, py + h * 0.012f, paint);
		paint.setColor(Brand.cur().hi);
		if (dur > 0) c.drawRect(w * 0.04f, py, w * 0.04f + w * 0.92f * pos / dur, py + h * 0.012f, paint);
		// visualizer
		float vTop = py + h * 0.03f;
		float vBottom = h * 0.84f;
		float bw = w * 0.92f / bars.length;
		paint.setColor(0xFF5CE08A);
		for (int i = 0; i < bars.length; i++) {
			float bh = (vBottom - vTop) * Math.max(0.03f, bars[i]);
			c.drawRect(w * 0.04f + i * bw + 2, vBottom - bh, w * 0.04f + (i + 1) * bw - 2, vBottom, paint);
		}
		// buttons
		RectF pr = playRect();
		paint.setColor(Brand.cur().title);
		c.drawRoundRect(pr, 12, 12, paint);
		RectF sr = stopRect();
		paint.setColor(0xFFC0392B);
		c.drawRoundRect(sr, 12, 12, paint);
		paint.setColor(0xFFFFFFFF);
		paint.setTextAlign(Paint.Align.CENTER);
		paint.setTextSize(ru.playsoftware.j2meloader.util.Fonts.px(getContext()));
		ru.playsoftware.j2meloader.util.Fonts.text(c, isPlaying() ? "⏸ Pause" : "▶ Play", pr.centerX(), pr.centerY() + h * 0.018f, paint);
		ru.playsoftware.j2meloader.util.Fonts.text(c, "■ Stop", sr.centerX(), sr.centerY() + h * 0.018f, paint);
		paint.setTextAlign(Paint.Align.LEFT);
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
		float x = e.getX(), y = e.getY();
		if (stopRect().contains(x, y)) {
			stop();
		} else if (playRect().contains(x, y)) {
			playPause();
		} else {
			float th = getHeight() * 0.1f, rh = getHeight() * 0.085f;
			if (y > th && y < th + 4 * rh) {
				int first = Math.max(0, Math.min(sel - 3, songs.size() - 4));
				first = Math.max(0, Math.max(first, sel - 3));
				int i = first + (int) ((y - th) / rh);
				if (i < songs.size()) {
					sel = i;
					playPause();
				}
			}
		}
		invalidate();
		return true;
	}
}
