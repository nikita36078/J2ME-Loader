package ru.playsoftware.j2meloader.util;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

/** Quick check before a game starts: missing files and APIs this phone does not emulate. */
public final class Preflight {
	private Preflight() {
	}

	private static final String[][] UNSUPPORTED = {
			{"javax/bluetooth", "Bluetooth"}, {"javax/obex", "Bluetooth"},
			{"javax/wireless/messaging", "SMS"}, {"javax/microedition/location", "GPS"},
			{"javax/microedition/sip", "SIP calls"}, {"javax/microedition/pim", "Contacts (PIM)"}};

	/** Returns a short warning, or null when nothing looks wrong. */
	public static String check(File appDir) {
		if (appDir == null || !appDir.isDirectory()) return "Game files are missing. Reinstall it.";
		File dex = new File(appDir, "converted.dex");
		if (!dex.isFile()) return "Game files are missing. Reinstall it.";
		if (!new File(appDir, "res.jar").isFile()) return "Game resources are missing. Reinstall it.";
		try {
			int len = (int) Math.min(dex.length(), 12L * 1024 * 1024);
			byte[] b = new byte[len];
			try (FileInputStream in = new FileInputStream(dex)) {
				int off = 0, n;
				while (off < len && (n = in.read(b, off, len - off)) > 0) off += n;
			}
			String s = new String(b, StandardCharsets.ISO_8859_1);
			StringBuilder found = new StringBuilder();
			for (String[] u : UNSUPPORTED) {
				if (s.contains(u[0]) && found.indexOf(u[1]) < 0) {
					if (found.length() > 0) found.append(", ");
					found.append(u[1]);
				}
			}
			if (found.length() > 0) return "Uses " + found + ", which this phone can't do. Some parts may not work.";
		} catch (Exception ignored) {
		}
		return null;
	}
}
