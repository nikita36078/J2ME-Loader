package ru.playsoftware.j2meloader.home;

import ru.playsoftware.j2meloader.R;

/** The main menu tree: ten folders, each holding built-in apps. Leaf ids are the MenuGridView constants. */
public final class MenuModel {
	public static final class Item {
		public final int id;
		public final String label;
		public final int icon;
		/** Series 40 theme icon name ("" = keep our own icon). */
		public final String theme;

		Item(int id, String label, int icon, String theme) {
			this.id = id;
			this.label = label;
			this.icon = icon;
			this.theme = theme;
		}
	}

	public static final class Folder {
		public final String label;
		public final int icon;
		public final String theme;
		public final int[] items;

		Folder(String label, int icon, String theme, int... items) {
			this.label = label;
			this.icon = icon;
			this.theme = theme;
			this.items = items;
		}
	}

	private static final Item[] ITEMS = new Item[MenuGridView.N];

	private static void i(int id, String label, int icon, String theme) {
		ITEMS[id] = new Item(id, label, icon, theme);
	}

	static {
		i(MenuGridView.GAMES, "Games", R.drawable.ic_menu_games, "applications");
		i(MenuGridView.APPS, "Collection", R.drawable.ic_menu_applications, "services");
		i(MenuGridView.SETTINGS, "All settings", R.drawable.ic_menu_settings, "settings");
		i(MenuGridView.PHONE, "Emulator settings", R.drawable.ic_set_perf, "callregister");
		i(MenuGridView.FILES, "All files", R.drawable.ic_menu_files, "");
		i(MenuGridView.MUSIC, "Music player", R.drawable.ic_menu_music_player, "media");
		i(MenuGridView.GALLERY, "Photos", R.drawable.ic_menu_gallery, "gallery");
		i(MenuGridView.CAMERA, "Camera", R.drawable.ic_menu_camera, "");
		i(MenuGridView.CALC, "Calculator", R.drawable.ic_menu_calculator, "");
		i(MenuGridView.ALARM, "Alarm clock", R.drawable.ic_menu_alarm_clock, "");
		i(MenuGridView.STOPWATCH, "Stopwatch", R.drawable.ic_menu_stopwatch_timer, "");
		i(MenuGridView.RECORDER, "Voice recorder", R.drawable.ic_menu_voice_recorder, "");
		i(MenuGridView.CONTACTS, "Phonebook", R.drawable.ic_menu_contacts_messages, "contacts");
		i(MenuGridView.MEMO, "Notes", R.drawable.ic_menu_memo, "");
		i(MenuGridView.CALENDAR, "Calendar", R.drawable.ic_menu_calendar, "organizer");
		i(MenuGridView.MAPS, "Maps", R.drawable.ic_menu_maps, "");
		i(MenuGridView.TODO, "To-do list", R.drawable.ic_menu_todo, "");
		i(MenuGridView.TIMER, "Countdown timer", R.drawable.ic_menu_timer, "");
		i(MenuGridView.CONVERT, "Converter", R.drawable.ic_menu_convert, "");
		i(MenuGridView.WORLD, "World clock", R.drawable.ic_menu_world, "");
		i(MenuGridView.LOG, "Game log", R.drawable.ic_menu_log, "");
		i(MenuGridView.EQ, "Equalizer", R.drawable.ic_menu_eq, "");
		i(MenuGridView.INTERNET, "Browser", R.drawable.ic_menu_internet, "");
		i(MenuGridView.RADIO, "Radio", R.drawable.ic_menu_radio, "");
		i(MenuGridView.EMAIL, "E-mail", R.drawable.ic_menu_email, "");
		i(MenuGridView.SMS, "Text messages", R.drawable.ic_menu_sms, "");
		i(MenuGridView.MMS, "Multimedia msgs", R.drawable.ic_menu_mms, "");
		i(MenuGridView.CHAT, "Chat", R.drawable.ic_menu_chat, "");
		i(MenuGridView.GROUPS, "Groups", R.drawable.ic_menu_groups, "");
		i(MenuGridView.SPEED, "Speed dials", R.drawable.ic_menu_speed, "");
		i(MenuGridView.CALLS, "Recent calls", R.drawable.ic_menu_calls, "callregister");
		i(MenuGridView.DURATION, "Call duration", R.drawable.ic_menu_duration, "");
		i(MenuGridView.DATA, "Packet data counter", R.drawable.ic_menu_data, "");
		i(MenuGridView.PROFILES, "Profiles", R.drawable.ic_menu_profiles, "");
		i(MenuGridView.THEMES, "Themes", R.drawable.ic_menu_themes, "");
		i(MenuGridView.DISPLAY, "Display", R.drawable.ic_menu_display, "");
		i(MenuGridView.TIME, "Date and time", R.drawable.ic_menu_time, "");
		i(MenuGridView.CONNECT, "Connectivity", R.drawable.ic_menu_connect, "");
		i(MenuGridView.VIDEO, "Video", R.drawable.ic_menu_video, "");
		i(MenuGridView.BOOKMARKS, "Bookmarks", R.drawable.ic_menu_bookmarks, "");
		i(MenuGridView.STORE, "Store", R.drawable.ic_menu_store, "");
		i(MenuGridView.VIDEOCLIPS, "Video clips", R.drawable.ic_menu_video, "");
		i(MenuGridView.MUSICFILES, "Music files", R.drawable.ic_menu_music_player, "");
		i(MenuGridView.TONES, "Tones", R.drawable.ic_menu_tones, "");
		i(MenuGridView.RECORDINGS, "Recordings", R.drawable.ic_menu_voice_recorder, "");
		i(MenuGridView.GRAPHICS, "Graphics", R.drawable.ic_menu_graphics, "");
		i(MenuGridView.THEMEFILES, "Theme files", R.drawable.ic_menu_themes, "");
		i(MenuGridView.PHONESET, "Phone settings", R.drawable.ic_menu_phone, "");
		i(MenuGridView.BACKUP, "Backup phone data", R.drawable.ic_setting_backup, "");
		i(MenuGridView.RESUME, "Resume game", R.drawable.ic_menu_games, "");
		i(MenuGridView.GAMEASSIST, "Game tools", R.drawable.ic_menu_game_tools, "");
		i(MenuGridView.GAMEGALLERY, "Game gallery", R.drawable.ic_menu_gallery, "");
		i(MenuGridView.PHONES, "Change phone", R.drawable.ic_menu_phone, "");
		i(MenuGridView.FACEBOOK, "Facebook", R.drawable.ic_menu_facebook, "");
		i(MenuGridView.ARCADE, "Arcade", R.drawable.ic_menu_arcade, "");
		i(MenuGridView.DLSTORE, "Game store", R.drawable.ic_menu_download, "");
	}

	private static Folder leaf(int id) {
		Item it = ITEMS[id];
		return new Folder(it.label, it.icon, it.theme, id);
	}

	/** Every app sits on the main menu; only the web apps share a folder. */
	public static final Folder[] FOLDERS = {
			leaf(MenuGridView.GAMES), leaf(MenuGridView.CAMERA), leaf(MenuGridView.VIDEO), leaf(MenuGridView.MUSIC),
			leaf(MenuGridView.RADIO), leaf(MenuGridView.GALLERY), leaf(MenuGridView.FILES), leaf(MenuGridView.THEMES),
			leaf(MenuGridView.PHONESET), leaf(MenuGridView.PHONE), leaf(MenuGridView.TIME), leaf(MenuGridView.BACKUP),
			leaf(MenuGridView.ARCADE), leaf(MenuGridView.DLSTORE),
			new Folder("Web", R.drawable.ic_menu_folder_web, "",
					MenuGridView.INTERNET, MenuGridView.BOOKMARKS, MenuGridView.MAPS)};

	public static int gamesFolder() {
		for (int i = 0; i < FOLDERS.length; i++) if ("Games".equals(FOLDERS[i].label)) return i;
		return 0;
	}

	private MenuModel() {
	}

	public static Item item(int id) {
		return id >= 0 && id < ITEMS.length ? ITEMS[id] : null;
	}
}
