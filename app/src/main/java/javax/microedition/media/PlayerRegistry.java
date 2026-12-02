package javax.microedition.media;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Tracks every player a game creates so they can all be stopped when the game exits (the process is no longer killed). */
public final class PlayerRegistry {
	private static final Set<Object> ALL = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

	private PlayerRegistry() {
	}

	static void add(Object p) {
		synchronized (ALL) {
			ALL.add(p);
		}
	}

	/** Silences (or restores) every sound of this process without stopping the game. */
	public static void setMuted(boolean muted) {
		AndroidPlayer.muted = muted;
		ArrayList<Object> list;
		synchronized (ALL) {
			list = new ArrayList<>(ALL);
		}
		for (Object p : list) if (p instanceof AndroidPlayer) ((AndroidPlayer) p).refreshVolume();
	}

	public static void closeAll() {
		ArrayList<Object> list;
		synchronized (ALL) {
			list = new ArrayList<>(ALL);
			ALL.clear();
		}
		for (Object p : list) {
			try {
				if (p instanceof Player) {
					((Player) p).close();
				} else if (p instanceof android.media.MediaPlayer) {
					android.media.MediaPlayer mp = (android.media.MediaPlayer) p;
					try {
						mp.stop();
					} catch (Throwable ignored) {
					}
					mp.release();
				}
			} catch (Throwable ignored) {
			}
		}
	}
}
