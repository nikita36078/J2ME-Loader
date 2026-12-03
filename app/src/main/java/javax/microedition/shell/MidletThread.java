/*
 *  Copyright 2020 Yury Kharchenko
 *  Copyright 2022-2023 Arman Jussupgaliyev
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package javax.microedition.shell;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Message;
import android.util.Log;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;
import javax.microedition.midlet.MIDletStateChangeException;
import javax.microedition.util.ContextHolder;

import androidx.annotation.NonNull;

import ru.playsoftware.j2meloader.config.Config;

public class MidletThread extends HandlerThread implements Handler.Callback {
	private static final String TAG = MidletThread.class.getName();
	private static final UncaughtExceptionHandler uncaughtExceptionHandler = (t, e) ->
			Log.e(TAG, "Error in thread: \"" + t + "\" after destroy app called", e);

	private static final int INIT = 0;
	private static final int START = 1;
	private static final int PAUSE = 2;
	private static final int DESTROY = 3;
	private static final int UNINITIALIZED = 0;
	private static final int STARTED = 1;
	private static final int PAUSED = 2;
	private static final int DESTROYED = 3;
	public static String[] startAfterDestroy;
	private static MidletThread instance;
	private static boolean cleaned = true;
	private static long endedAt;

	/** True for a few seconds after a game closed: late callbacks of that game must not crash the emulator. */
	public static boolean recentlyEnded() {
		return cleaned && System.currentTimeMillis() - endedAt < 15000;
	}
	private static java.util.Set<Thread> baseline = new java.util.HashSet<>();
	private static Thread.UncaughtExceptionHandler appHandler;
	private final MicroLoader microLoader;
	private final String mainClass;
	private MIDlet midlet;
	private final Handler handler;
	private int state;

	private MidletThread(MicroLoader microLoader, String mainClass) {
		super("MidletMain");
		this.microLoader = microLoader;
		this.mainClass = mainClass;
		start();
		handler = new Handler(getLooper(), this);
		handler.obtainMessage(INIT).sendToTarget();
	}

	static void create(MicroLoader microLoader, String mainClass) {
		synchronized (MidletThread.class) {
			cleaned = false;
			baseline = new java.util.HashSet<>(Thread.getAllStackTraces().keySet());
			if (appHandler == null) {
				appHandler = Thread.getDefaultUncaughtExceptionHandler();
			}
			final Thread.UncaughtExceptionHandler app = appHandler;
			// a crash in a game thread ends only that game, never the emulator
			Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
				if (cleaned) {
					Log.w(TAG, "Late error of a closed game in " + t, e);
					return;
				}
				if (t == android.os.Looper.getMainLooper().getThread() && app != null) {
					app.uncaughtException(t, e);
					return;
				}
				Log.e(TAG, "Game crashed in " + t, e);
				MicroActivity a = ContextHolder.getActivity();
				if (a != null) {
					a.runOnUiThread(() -> a.showErrorDialog(String.valueOf(e)));
				} else {
					cleanup();
				}
			});
		}
		instance = new MidletThread(microLoader, mainClass);
	}

	/** Frees everything the finished game left behind so the next game starts clean in the same process. */
	static synchronized void cleanup() {
		if (cleaned) {
			return;
		}
		cleaned = true;
		endedAt = System.currentTimeMillis();
		if (appHandler != null) {
			Thread.setDefaultUncaughtExceptionHandler(appHandler);
		}
		MidletThread t = instance;
		instance = null;
		if (t != null) {
			t.handler.removeCallbacksAndMessages(null);
			t.quit();
		}
		try {
			javax.microedition.media.PlayerRegistry.closeAll();
		} catch (Throwable ignored) {
		}
		try {
			javax.microedition.m3g.Graphics3D.resetForNewGame();
		} catch (Throwable ignored) {
		}
		try {
			ru.woesss.j2me.micro3d.Micro3DReset.run();
		} catch (Throwable ignored) {
		}
		try {
			javax.microedition.lcdui.Display.resetForNewGame();
		} catch (Throwable ignored) {
		}
		try {
			com.nokia.mid.ui.SoftNotificationImpl.resetForNewGame();
		} catch (Throwable ignored) {
		}
		// stop threads the game started: interrupt them, and lower the priority of any that ignore it
		for (Thread th : Thread.getAllStackTraces().keySet()) {
			if (th == Thread.currentThread() || baseline.contains(th) || !th.isAlive()) {
				continue;
			}
			boolean game = false;
			for (StackTraceElement el : th.getStackTrace()) {
				String c = el.getClassName();
				if (!(c.startsWith("java.") || c.startsWith("android.") || c.startsWith("javax.microedition.")
						|| c.startsWith("ru.") || c.startsWith("com.android.") || c.startsWith("dalvik.")
						|| c.startsWith("libcore.") || c.startsWith("jdk.") || c.startsWith("kotlin")
						|| c.startsWith("com.nokia.") || c.startsWith("com.siemens.") || c.startsWith("com.mot")
						|| c.startsWith("org.") || c.startsWith("okhttp"))) {
					game = true;
					break;
				}
			}
			if (game) {
				try {
					th.interrupt();
					th.setPriority(Thread.MIN_PRIORITY);
				} catch (Throwable ignored) {
				}
			}
		}
		ContextHolder.resetForNewGame();
		System.gc();
	}

	public static void notifyDestroyed() {
		if (instance != null) {
			instance.state = DESTROYED;
		}
		MicroActivity activity = ContextHolder.getActivity();
		if (activity != null) {
			activity.finish();
		}
		String[] next = startAfterDestroy;
		startAfterDestroy = null;
		cleanup();
		if (next != null && activity != null) {
			Config.startApp(activity, next[0], next[1], false, next[2]);
		}
	}

	public static void notifyPaused() {
		if (instance != null) instance.state = PAUSED;
	}

	static void pauseApp() {
		if (instance != null)
			instance.handler.obtainMessage(PAUSE).sendToTarget();
	}

	public static void resumeApp() {
		MicroActivity activity = ContextHolder.getActivity();
		if (instance != null && activity != null && activity.isVisible())
			instance.handler.obtainMessage(START).sendToTarget();
	}

	static void destroyApp() {
		if (cleaned) {
			return;
		}
		new Thread(() -> {
			try {
				Thread.sleep(1500);
			} catch (InterruptedException e) {
				e.printStackTrace();
			}
			if (!cleaned) {
				// the game did not exit by itself: close it anyway
				MicroActivity a = ContextHolder.getActivity();
				if (a != null) {
					a.finish();
				}
				cleanup();
			}
		}, "ForceDestroyTimer").start();
		MicroActivity activity = ContextHolder.getActivity();
		if (activity != null) {
			Displayable current = activity.getCurrent();
			if (current instanceof Canvas) {
				Canvas canvas = (Canvas) current;
				canvas.postKeyPressed(Canvas.KEY_END);
				canvas.postKeyReleased(Canvas.KEY_END);
			}
		}
		if (instance != null) {
			instance.handler.obtainMessage(DESTROY).sendToTarget();
		}
	}

	@Override
	public boolean handleMessage(@NonNull Message msg) {
		switch (msg.what) {
			case INIT:
				if (state != UNINITIALIZED) {
					break;
				}
				try {
					midlet = microLoader.loadMIDlet(this.mainClass);
					state = PAUSED;
				} catch (Throwable t) {
					throw new RuntimeException("Init midlet failed", t);
				}
				break;
			case START:
				if (state != PAUSED) {
					break;
				}
				try {
					state = STARTED;
					midlet.startApp();
				} catch (MIDletStateChangeException e) {
					state = PAUSED;
					Log.w(TAG, "Midlet doesn't want to start!", e);
				} catch (Throwable t) {
					state = DESTROYED;
					throw new RuntimeException("Failed startApp", t);
				}
				break;
			case PAUSE:
				if (state != STARTED) {
					break;
				}
				try {
					midlet.pauseApp();
					state = PAUSED;
				} catch (Throwable t) {
					state = DESTROYED;
					try {
						midlet.destroyApp(true);
					} catch (MIDletStateChangeException ignored) {}
					throw new RuntimeException("Filed pauseApp", t);
				}
				break;
			case DESTROY:
				if (state == DESTROYED) {
					notifyDestroyed();
					break;
				}
				state = DESTROYED;
				try {
					midlet.destroyApp(true);
				} catch (MIDletStateChangeException e) {
					Log.w(TAG, "Midlet didn't want to die!", e);
				} catch (Throwable t) {
					Log.e(TAG, "Filed destroyApp:", t);
				}
				notifyDestroyed();
				break;
		}
		return true;
	}
}
