package ru.playsoftware.j2meloader.util;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Guesses the screen size a game was made for, from its descriptor or its file name. */
public final class ResolutionDetect {
	private ResolutionDetect() {
	}

	private static final Pattern WH = Pattern.compile("(?<![0-9])(\\d{2,4})\\s*[xX*×]\\s*(\\d{2,4})(?![0-9])");

	/** Returns {w, h}, or null when nothing believable was found (the phone's own size is then used). */
	public static int[] detect(Map<String, String> attrs, String... names) {
		if (attrs != null) {
			for (Map.Entry<String, String> e : attrs.entrySet()) {
				String k = e.getKey() == null ? "" : e.getKey().toLowerCase();
				if (k.contains("screen") || k.contains("resolution") || k.contains("display") || k.contains("canvas")) {
					int[] r = parse(e.getValue());
					if (r != null) return r;
				}
			}
		}
		if (names != null) {
			for (String n : names) {
				int[] r = parse(n);
				if (r != null) return r;
			}
		}
		return null;
	}

	private static int[] parse(String s) {
		if (s == null) return null;
		Matcher m = WH.matcher(s);
		while (m.find()) {
			int w = Integer.parseInt(m.group(1)), h = Integer.parseInt(m.group(2));
			if (w >= 96 && h >= 96 && w <= 1280 && h <= 1280) return new int[]{w, h};
		}
		return null;
	}
}
