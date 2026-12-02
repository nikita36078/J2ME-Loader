package ru.playsoftware.j2meloader.home;

import ru.playsoftware.j2meloader.util.Fonts;

/** One design language for every built-in screen: 4 spacing steps, 3 text sizes, one corner radius. */
public final class Ui {
	private Ui() {
	}

	public static final float TEXT_SMALL = 0.75f, TEXT_BODY = 1f, TEXT_TITLE = 1.2f;

	/** Spacing steps in virtual-screen pixels. */
	public static int s() {
		return Fonts.f(4);
	}

	public static int m() {
		return Fonts.f(8);
	}

	public static int l() {
		return Fonts.f(12);
	}

	public static int xl() {
		return Fonts.f(16);
	}

	public static float radius() {
		return Fonts.f(12);
	}

	/** Smallest size of anything you tap (48 dp on the device, scaled with the phone). */
	public static int touch() {
		return Fonts.f(40);
	}
}
