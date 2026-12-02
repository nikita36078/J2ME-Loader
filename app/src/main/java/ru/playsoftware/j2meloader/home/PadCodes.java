package ru.playsoftware.j2meloader.home;

/** The J2ME key codes a keypad button can send, with readable names (for remapping and the key tester). */
public final class PadCodes {
	public static final int[] CODES = {PhoneKeypadView.UP, PhoneKeypadView.DOWN, PhoneKeypadView.LEFT, PhoneKeypadView.RIGHT,
			PhoneKeypadView.FIRE, PhoneKeypadView.SOFT_LEFT, PhoneKeypadView.SOFT_RIGHT, PhoneKeypadView.SEND, PhoneKeypadView.END,
			PhoneKeypadView.NUM0, PhoneKeypadView.NUM0 + 1, PhoneKeypadView.NUM0 + 2, PhoneKeypadView.NUM0 + 3, PhoneKeypadView.NUM0 + 4,
			PhoneKeypadView.NUM0 + 5, PhoneKeypadView.NUM0 + 6, PhoneKeypadView.NUM0 + 7, PhoneKeypadView.NUM0 + 8,
			PhoneKeypadView.NUM0 + 9, PhoneKeypadView.STAR, PhoneKeypadView.POUND};
	public static final String[] NAMES = {"Up", "Down", "Left", "Right", "Fire", "Left soft key", "Right soft key",
			"Green (call)", "Red (end)", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#"};

	private PadCodes() {
	}

	public static String name(int code) {
		for (int i = 0; i < CODES.length; i++) if (CODES[i] == code) return NAMES[i];
		if (code >= QwertyKeys.CHAR) return "'" + QwertyKeys.ch(code) + "'";
		return code == 0 ? "-" : "Key " + code;
	}

	/** Short text for a button face. */
	public static String shortName(int code) {
		switch (code) {
			case PhoneKeypadView.UP: return "▲";
			case PhoneKeypadView.DOWN: return "▼";
			case PhoneKeypadView.LEFT: return "◀";
			case PhoneKeypadView.RIGHT: return "▶";
			case PhoneKeypadView.FIRE: return "OK";
			case PhoneKeypadView.SOFT_LEFT: return "L";
			case PhoneKeypadView.SOFT_RIGHT: return "R";
			case PhoneKeypadView.SEND: return "☎";
			case PhoneKeypadView.END: return "✖";
			default: break;
		}
		if (code >= PhoneKeypadView.NUM0 && code <= PhoneKeypadView.NUM0 + 9) return String.valueOf(code - PhoneKeypadView.NUM0);
		if (code == PhoneKeypadView.STAR) return "*";
		if (code == PhoneKeypadView.POUND) return "#";
		return "";
	}

	/** Names a chord such as "10+15" (digits are key codes, "s:" in front = one after another). */
	public static String comboName(String combo) {
		if (combo == null || combo.isEmpty()) return "Off";
		StringBuilder sb = new StringBuilder(combo.startsWith("s:") ? "Sequence " : "Together ");
		for (String p : combo.replace("s:", "").split("\\+")) {
			try {
				sb.append(shortOrName(Integer.parseInt(p))).append(' ');
			} catch (NumberFormatException ignored) {
			}
		}
		return sb.toString().trim();
	}

	private static String shortOrName(int c) {
		String s = shortName(c);
		return s.isEmpty() ? name(c) : s;
	}
}
