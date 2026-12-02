package ru.playsoftware.j2meloader.config;

/** Colour sets for the on-screen keypad (shared by the game menu and the in-game keypad). */
public final class VkThemes {
	public static final String PREF = "pref_keypad_theme";

	// {background, foreground, background (pressed), foreground (pressed), outline}
	private static final int[][] COLORS = {
			{0xFFFFFF, 0x111827, 0x7FCBFF, 0x111827, 0xCFE0F5}, // Classic
			{0x2B2F4A, 0xE8ECFF, 0x6C5CE7, 0xFFFFFF, 0x8A93C8}, // Midnight
			{0xCFF5E7, 0x0B5E4A, 0x0B5E4A, 0xFFFFFF, 0xFFFFFF}, // Mint
			{0xFFD9C9, 0x7A2E12, 0xD9552B, 0xFFFFFF, 0xFFFFFF}, // Sunset
			{0xF2F2F2, 0x111111, 0x111111, 0xF2F2F2, 0xBBBBBB}, // Mono
	};

	private static final int[] PANELS = {0xEAF2FC, 0x181B30, 0xE3FAF2, 0xFFEFE6, 0xE0E0E0};

	private VkThemes() {}

	public static int panel(int index) {
		if (index < 0 || index >= PANELS.length) {
			index = 0;
		}
		return PANELS[index];
	}

	public static int[] colors(int index) {
		if (index < 0 || index >= COLORS.length) {
			index = 0;
		}
		return COLORS[index];
	}

	public static void apply(int index, ProfileModel m) {
		int[] c = colors(index);
		m.vkBgColor = c[0];
		m.vkFgColor = c[1];
		m.vkBgColorSelected = c[2];
		m.vkFgColorSelected = c[3];
		m.vkOutlineColor = c[4];
	}
}
