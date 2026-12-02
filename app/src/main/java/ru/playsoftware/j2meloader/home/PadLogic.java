package ru.playsoftware.j2meloader.home;

/**
 * Pure input decisions of the keypad (no Android types): which direction a D-pad touch means and which
 * directions a sliding thumb holds. Kept separate so it can be unit-tested and reused by other front-ends.
 */
public final class PadLogic {
	public static final int NONE = 0, UP = 1, DOWN = 2, LEFT = 3, RIGHT = 4, FIRE = 5;

	private PadLogic() {
	}

	/**
	 * D-pad touch: dx, dy are the touch offset from the pad centre, scaled so the pad edge is 1.
	 * Inside the centre zone (dead) the touch is FIRE; otherwise the stronger axis wins.
	 */
	public static int dpadCode(float dx, float dy, float dead) {
		if (Math.abs(dx) < dead && Math.abs(dy) < dead) return FIRE;
		if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? LEFT : RIGHT;
		return dy < 0 ? UP : DOWN;
	}

	/**
	 * Thumb-follow: finger moved (dx, dy) pixels from where it landed. Returns {horizontal, vertical}
	 * direction codes (0 = none). Nothing is held until the move passes th; a diagonal holds both axes.
	 */
	public static int[] followDirs(float dx, float dy, float th) {
		float ax = Math.abs(dx), ay = Math.abs(dy), mx = Math.max(ax, ay);
		int h = 0, v = 0;
		if (mx >= th) {
			if (ax >= mx * 0.45f && ax >= th * 0.7f) h = dx < 0 ? LEFT : RIGHT;
			if (ay >= mx * 0.45f && ay >= th * 0.7f) v = dy < 0 ? UP : DOWN;
		}
		return new int[]{h, v};
	}

	/** Size of a touch area: never smaller than min, grown evenly around the drawn key. */
	public static float hitSize(float drawn, float min) {
		return Math.max(drawn, min);
	}
}
