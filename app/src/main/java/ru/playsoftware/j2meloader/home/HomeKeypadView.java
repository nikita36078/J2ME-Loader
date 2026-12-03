package ru.playsoftware.j2meloader.home;

/** Maps shared phone keypad keys to game-menu actions. */
public final class HomeKeypadView {

	public interface Listener {
		void onMove(int dRow, int dCol);

		void onOk();

		void onNumber(int number);

		void onSoftLeft();

		void onSoftRight();

		default void onTab(int dir) {
		}

		default void onEnd() {
		}
	}

	private HomeKeypadView() {
	}

	public static PhoneKeypadView.KeyListener wrap(final Listener l) {
		return (key, action) -> {
			if (action == PhoneKeypadView.ACTION_UP) {
				return;
			}
			switch (key) {
				case PhoneKeypadView.UP:
					l.onMove(-1, 0);
					return;
				case PhoneKeypadView.DOWN:
					l.onMove(1, 0);
					return;
				case PhoneKeypadView.LEFT:
					l.onMove(0, -1);
					return;
				case PhoneKeypadView.RIGHT:
					l.onMove(0, 1);
					return;
				default:
					break;
			}
			if (action != PhoneKeypadView.ACTION_DOWN) {
				return;
			}
			if (key == PhoneKeypadView.FIRE || key == PhoneKeypadView.SEND) {
				l.onOk();
			} else if (key == PhoneKeypadView.SOFT_LEFT) {
				l.onSoftLeft();
			} else if (key == PhoneKeypadView.SOFT_RIGHT) {
				l.onSoftRight();
			} else if (key == PhoneKeypadView.END) {
				l.onEnd();
			} else if (key == PhoneKeypadView.STAR) {
				l.onTab(-1);
			} else if (key == PhoneKeypadView.POUND) {
				l.onTab(1);
			} else if (key >= PhoneKeypadView.NUM0 + 1 && key <= PhoneKeypadView.NUM0 + 9) {
				l.onNumber(key - PhoneKeypadView.NUM0);
			}
		};
	}
}
