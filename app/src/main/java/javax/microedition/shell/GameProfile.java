package javax.microedition.shell;

import ru.playsoftware.j2meloader.home.PadPrefs;

/** The per-game profile list and the edge-swipe layout switch, split out of MicroActivity. */
final class GameProfile {
	private final MicroActivity a;

	GameProfile(MicroActivity activity) {
		a = activity;
	}

	String fxVal(String name, int def) {
		return String.valueOf(PadPrefs.get(a).getInt(javax.microedition.util.GameFx.key(a.gameKey, name), def));
	}

	void setFx(String name, int v) {
		PadPrefs.get(a).edit().putInt(javax.microedition.util.GameFx.key(a.gameKey, name), v).apply();
		javax.microedition.util.GameFx.load(a, a.gameKey);
	}

	/** Everything that is set for just this game, in one list. */
	void show() {
		final String fps = fxVal("fps", 0), ptr = fxVal("ptr", 0), font = fxVal("font", 100), boost = fxVal("boost", 0);
		final String[] it = {
				"Screen filter…",
				"Frame limit: " + (fps.equals("0") ? "Off" : fps + " fps"),
				"Touch offset (finger above pointer): " + ptr + " px",
				"Font size: " + font + "% (restart needed)",
				"Volume boost: " + (boost.equals("0") ? "Off" : "+" + Integer.parseInt(boost) / 100 + " dB"),
				"Control layout: " + (a.layoutSlot == 0 ? "Default" : "Layout " + (char) ('A' + a.layoutSlot - 1)),
				"Control notes…",
				"Export profile (share as compat.json entry)",
				"Latency probe: " + (javax.microedition.util.GameFx.probe ? "On" : "Off"),
				"Key event log…",
				"Audio check",
				"Reset this game's profile"};
		a.screenMenu("Game profile", it, 0, w -> {
			switch (w) {
				case 0:
					a.showFilterDialog();
					break;
				case 1:
					a.screenMenu("Frame limit", new String[]{"Off", "15 fps", "20 fps", "30 fps", "45 fps", "60 fps"}, 0,
							i -> setFx("fps", new int[]{0, 15, 20, 30, 45, 60}[i]));
					break;
				case 2:
					a.screenMenu("Touch offset", new String[]{"0 px", "12 px", "24 px", "36 px", "48 px"}, 0,
							i -> setFx("ptr", i * 12));
					break;
				case 3:
					a.screenMenu("Font size", new String[]{"80%", "100%", "120%", "140%"}, 0, i -> {
						setFx("font", new int[]{80, 100, 120, 140}[i]);
						a.toast("Applies after the game restarts (Game tools > Restart game)");
					});
					break;
				case 4:
					a.screenMenu("Volume boost", new String[]{"Off", "+3 dB", "+6 dB", "+9 dB"}, 0,
							i -> setFx("boost", i * 300));
					break;
				case 5:
					a.showLayouts();
					break;
				case 6:
					a.askName("Control notes (shown when the game starts)", PadPrefs.get(a).getString("note_" + a.gameKey, ""), n ->
							PadPrefs.get(a).edit().putString("note_" + a.gameKey, n).apply());
					break;
				case 7: {
					String ct = a.getIntent().getStringExtra(ru.playsoftware.j2meloader.util.Constants.KEY_MIDLET_NAME);
					String f = ru.playsoftware.j2meloader.util.CompatDb.export(a, a.gameKey, ct != null ? ct : a.gameKey);
					a.toast(f != null ? "Saved " + f + " in Received files" : "Could not save");
					break;
				}
				case 8:
					javax.microedition.util.GameFx.probe = !javax.microedition.util.GameFx.probe;
					javax.microedition.util.GameFx.resetProbe();
					a.toast(javax.microedition.util.GameFx.probe ? "Probe on: numbers show on the keypad" : "Probe off");
					break;
				case 9: {
					String[] log = javax.microedition.util.GameFx.keyLog();
					if (log.length == 0) {
						a.toast("No key events yet");
						break;
					}
					String[] rev = new String[log.length];
					for (int i = 0; i < log.length; i++) rev[i] = log[log.length - 1 - i];
					a.screenMenu("Key log (newest first)", rev, 0, i -> {
					});
					break;
				}
				case 10:
					audioCheck();
					break;
				default:
					a.screenConfirm("Reset profile", "Reset frame limit, touch offset, font size, volume boost and notes for this game?", () -> {
						android.content.SharedPreferences.Editor ed = PadPrefs.get(a).edit();
						for (String k : new String[]{"fps", "ptr", "font", "boost"}) ed.remove(javax.microedition.util.GameFx.key(a.gameKey, k));
						ed.remove("note_" + a.gameKey).apply();
						javax.microedition.util.GameFx.load(a, a.gameKey);
						a.toast("Profile reset");
					});
					break;
			}
		});
	}

	/** What this phone's audio output can do (buffer size sets the minimum sound delay). */
	private void audioCheck() {
		try {
			android.media.AudioManager am = (android.media.AudioManager) a.getSystemService(android.content.Context.AUDIO_SERVICE);
			String sr = am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
			String fpb = am.getProperty(android.media.AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
			boolean low = a.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUDIO_LOW_LATENCY);
			boolean pro = a.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUDIO_PRO);
			double ms = 0;
			try {
				ms = Double.parseDouble(fpb) / Double.parseDouble(sr) * 1000.0;
			} catch (Exception ignored) {
			}
			String verdict = ms == 0 ? "unknown" : ms <= 6 ? "very good" : ms <= 12 ? "good" : "high (sound may lag)";
			a.screenMessage("Audio check", "Sample rate: " + sr + " Hz\nBuffer: " + fpb + " frames (about "
					+ Math.round(ms * 10) / 10.0 + " ms, " + verdict + ")\nLow-latency audio: " + (low ? "yes" : "no")
					+ "\nPro audio: " + (pro ? "yes" : "no")
					+ "\nThis is the phone's limit; the game's own sound path adds more.");
		} catch (Throwable t) {
			a.toast("Audio info not available");
		}
	}

	private float edgeX0, edgeY0;
	private long edgeT0;
	private boolean edgeOn;

	/** A quick swipe along either screen edge steps to the next control layout. */
	void edge(android.view.MotionEvent ev) {
		if (PadPrefs.get(a).getInt("pad_edge", 1) == 0) return;
		int ac = ev.getActionMasked();
		if (ac == android.view.MotionEvent.ACTION_DOWN) {
			float w = a.getResources().getDisplayMetrics().widthPixels;
			edgeX0 = ev.getRawX();
			edgeY0 = ev.getRawY();
			edgeT0 = System.currentTimeMillis();
			edgeOn = edgeX0 < a.dp(40) || edgeX0 > w - a.dp(40);
		} else if (ac == android.view.MotionEvent.ACTION_UP && edgeOn) {
			edgeOn = false;
			float dx = ev.getRawX() - edgeX0, dy = ev.getRawY() - edgeY0;
			if (Math.abs(dy) > a.dp(120) && Math.abs(dy) > Math.abs(dx) * 2f && System.currentTimeMillis() - edgeT0 < 700
					&& a.phoneLayout != null && (a.editBar == null || a.editBar.getVisibility() != android.view.View.VISIBLE)) {
				a.cycleLayout();
			}
		} else if (ac == android.view.MotionEvent.ACTION_CANCEL) {
			edgeOn = false;
		}
	}
}
