package ru.playsoftware.j2meloader.home;

/** A screen that can show Nokia-style menus inside the phone display instead of Android popups. */
public interface ScreenHost {
	void screenMenu(String title, String[] items, int selected, java.util.function.IntConsumer onPick);

	/** Left soft key of the list just shown becomes an action on the highlighted row (e.g. Options). */
	default void screenLeftAction(String label, java.util.function.IntConsumer act) {
	}

	void screenConfirm(String title, String message, Runnable onYes);

	void screenMessage(String title, String message);

	/** Shows a short notice inside the phone screen; false if this host cannot. */
	default boolean toast(CharSequence text) {
		return false;
	}
}
