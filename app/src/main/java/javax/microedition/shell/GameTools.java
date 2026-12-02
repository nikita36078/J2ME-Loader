package javax.microedition.shell;

import javax.microedition.lcdui.Canvas;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.home.PadPrefs;

/** The Game tools lists of the game menu (display, speed, capture and states), split out of MicroActivity. */
final class GameTools {
	private final MicroActivity act;

	GameTools(MicroActivity activity) {
		act = activity;
	}

	/** Game tools: four groups, each opening its own short list (A-Z order is optional). */
	void show() {
		final String[] groups = {act.getString(R.string.tools_group_display),
				act.getString(R.string.tools_group_speed), "Layout & phones", "Saves & sound", "Capture"};
		final android.content.SharedPreferences pp = PadPrefs.get(act);
		final boolean az = pp.getBoolean("tools_sort_az", false);
		final String[] all = new String[groups.length + 1];
		System.arraycopy(groups, 0, all, 0, groups.length);
		all[groups.length] = az ? act.getString(R.string.tools_order_az) : act.getString(R.string.tools_order_default);
		act.screenMenu.setIcons(new int[]{R.drawable.ic_game_screen_scale,
				R.drawable.ic_game_speed, R.drawable.ic_bar_edit_layout, R.drawable.ic_app_music, R.drawable.ic_cam_record_video,
				R.drawable.ic_opt_sort_az});
		act.screenMenu(act.getString(R.string.bar_tools), all, 0, which -> {
			if (which == groups.length) {
				pp.edit().putBoolean("tools_sort_az", !az).apply();
				show();
				return;
			}
			showToolGroup(which, groups[which], az);
		});
		// Back from the tools list returns to the game bar it was opened from
		act.screenMenu.backAction = () -> {
			act.screenMenu.hide();
			act.gameBarPanel.setVisibility(android.view.View.VISIBLE);
			act.gameMenuButton.setVisibility(android.view.View.GONE);
		};
	}

	/** Lists the saved copies of this game's save data; picking one replaces the current saves and restarts the game. */
	private void restoreMenu() {
		final java.util.List<java.io.File> zips = ru.playsoftware.j2meloader.util.SaveBackup.list(act.gameKey);
		if (zips.isEmpty()) {
			act.toast("No backups yet. They are made automatically when you close the game.");
			return;
		}
		String[] labels = new String[zips.size()];
		for (int i = 0; i < labels.length; i++) labels[i] = ru.playsoftware.j2meloader.util.SaveBackup.label(zips.get(i));
		act.screenMenu("Restore saves", labels, 0, i -> act.screenConfirm("Restore saves",
				"Replace the current saves with the copy from " + labels[i] + "? The game restarts.", () -> {
					final android.content.Context app = act.getApplicationContext();
					final String p = act.appPath, n = act.gameKey;
					final java.io.File zip = zips.get(i), data = act.dataDir();
					MidletThread.destroyApp();
					new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
						ru.playsoftware.j2meloader.util.SaveBackup.restore(zip, data);
						ru.playsoftware.j2meloader.config.Config.startApp(app, n, p, false);
					}, 1500);
				}));
		act.screenMenu.backAction = () -> showToolGroup(3, "Saves & sound", false);
	}

	/** Picks a MIDI soundfont for just this game (applies after the game restarts). */
	private void soundfontMenu() {
		final java.util.List<String> banks = new java.util.ArrayList<>();
		banks.add("");
		java.io.File[] fs = new java.io.File(ru.playsoftware.j2meloader.config.Config.getSoundbanksDir()).listFiles();
		if (fs != null) for (java.io.File f : fs) if (f.isFile()) banks.add(f.getName());
		if (banks.size() == 1) {
			act.toast("No soundfonts found. Put .sf2 files in the soundbanks folder.");
			return;
		}
		String[] names = new String[banks.size()];
		for (int i = 0; i < names.length; i++) names[i] = i == 0 ? "Phone default" : banks.get(i);
		act.screenMenu("Soundfont", names, 0, i -> {
			PadPrefs.get(act).edit().putString("sb_" + act.gameKey, banks.get(i)).apply();
			act.toast("Applies after the game restarts");
		});
		act.screenMenu.backAction = () -> showToolGroup(3, "Saves & sound", false);
	}

	private void showToolGroup(int group, String title, boolean az) {
		final java.util.List<String> names = new java.util.ArrayList<>();
		final java.util.List<Integer> icons = new java.util.ArrayList<>();
		final java.util.List<Runnable> acts = new java.util.ArrayList<>();
		switch (group) {
			case 0: // display
				addTool(names, icons, acts, act.getString(R.string.x_hd), R.drawable.ic_set_smooth, act::showHd);
				addTool(names, icons, acts, act.getString(R.string.x_game_scale), R.drawable.ic_game_screen_scale, act::showGameScale);
				addTool(names, icons, acts, act.getString(R.string.bar_resolution), R.drawable.ic_set_screen, act::showScreenSizeDialog);
				addTool(names, icons, acts, act.getString(R.string.x_rotation), R.drawable.ic_game_rotation_lock, act::showRotationLock);
				addTool(names, icons, acts, act.getString(R.string.x_show_fps), R.drawable.ic_game_show_fps, act::toggleFps);
				addTool(names, icons, acts, act.getString(R.string.x_battery_saver), R.drawable.ic_game_battery_saver, act::toggleSaver);
				break;
			case 1: // speed
				addTool(names, icons, acts, act.getString(R.string.x_speed), R.drawable.ic_game_speed, act::showSpeed);
				addTool(names, icons, acts, act.getString(R.string.x_fast), R.drawable.ic_game_fast_forward, act::toggleFast);
				break;
			case 2: // layout and phones
				addTool(names, icons, acts, act.getString(R.string.bar_screen_layout), R.drawable.ic_layout_bar, act::showScreenLayout);
				addTool(names, icons, acts, act.getString(R.string.bar_layout_editor), R.drawable.ic_bar_edit_layout, act::startEditControls);
				addTool(names, icons, acts, act.getString(R.string.bar_next_layout), R.drawable.ic_bar_next_layout, act::cycleLayout);
				addTool(names, icons, acts, act.getString(R.string.bar_quick_switch), R.drawable.ic_bar_switch, act::quickSwitchPhone);
				break;
			case 3: // saves and sound
				addTool(names, icons, acts, "Back up saves now", R.drawable.ic_app_music, () -> {
					java.io.File z = ru.playsoftware.j2meloader.util.SaveBackup.backup(act.dataDir(), act.gameKey, true);
					act.toast(z != null ? "Saves backed up" : "No saves to back up yet");
				});
				addTool(names, icons, acts, "Restore saves...", R.drawable.ic_rotate_bar, this::restoreMenu);
				addTool(names, icons, acts, "Soundfont for this game...", R.drawable.ic_app_music, this::soundfontMenu);
				addTool(names, icons, acts, PadPrefs.get(act).getBoolean("bg_mute", true)
						? "Sound when behind: muted" : "Sound when behind: playing", R.drawable.ic_app_music, () -> {
					boolean now = !PadPrefs.get(act).getBoolean("bg_mute", true);
					PadPrefs.get(act).edit().putBoolean("bg_mute", now).apply();
					act.toast(now ? "Phones behind another phone play silently" : "Phones behind another phone keep their sound");
					showToolGroup(3, title, az);
				});
				break;
			default: // capture
				addTool(names, icons, acts, act.getString(R.string.bar_screenshot), R.drawable.ic_game_screenshot, () -> {
					if (act.current instanceof Canvas) act.takeScreenshot();
				});
				addTool(names, icons, acts, act.getString(R.string.x_record), R.drawable.ic_cam_record_video, act::toggleRecording);
				addTool(names, icons, acts, "Restart game", R.drawable.ic_rotate_bar, () -> act.screenConfirm("Restart game",
						"Close this game and start it again?", () -> {
							final android.content.Context app = act.getApplicationContext();
							final String p = act.appPath, n = act.gameKey;
							new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
									() -> ru.playsoftware.j2meloader.config.Config.startApp(app, n, p, false), 1500);
							MidletThread.destroyApp();
						}));
				addTool(names, icons, acts, act.tiltOn ? "Tilt keys: on" : "Tilt keys: off", R.drawable.ic_game_rotation_lock, act::toggleTilt);
				break;
		}
		if (az) {
			Integer[] order = new Integer[names.size()];
			for (int i = 0; i < order.length; i++) order[i] = i;
			java.util.Arrays.sort(order, (x, y) -> names.get(x).compareToIgnoreCase(names.get(y)));
			java.util.List<String> n2 = new java.util.ArrayList<>();
			java.util.List<Integer> i2 = new java.util.ArrayList<>();
			java.util.List<Runnable> a2 = new java.util.ArrayList<>();
			for (Integer o : order) {
				n2.add(names.get(o));
				i2.add(icons.get(o));
				a2.add(acts.get(o));
			}
			names.clear();
			names.addAll(n2);
			icons.clear();
			icons.addAll(i2);
			acts.clear();
			acts.addAll(a2);
		}
		int[] ic = new int[icons.size()];
		for (int i = 0; i < ic.length; i++) ic[i] = icons.get(i);
		act.screenMenu.setIcons(ic);
		act.screenMenu(title, names.toArray(new String[0]), 0, which -> acts.get(which).run());
		// Back from a tool group returns to the Game tools list
		act.screenMenu.backAction = this::show;
	}

	private static void addTool(java.util.List<String> names, java.util.List<Integer> icons,
								java.util.List<Runnable> acts, String name, int icon, Runnable act) {
		names.add(name);
		icons.add(icon);
		acts.add(act);
	}
}
