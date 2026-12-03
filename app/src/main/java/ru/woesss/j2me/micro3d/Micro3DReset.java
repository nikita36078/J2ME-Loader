package ru.woesss.j2me.micro3d;

/** Drops the GL programs of a finished game; its GL context is gone, so a new game must rebuild them. */
public final class Micro3DReset {
	private Micro3DReset() {
	}

	public static void run() {
		Program.invalidate();
	}
}
