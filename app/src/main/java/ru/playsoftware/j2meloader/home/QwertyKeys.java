package ru.playsoftware.j2meloader.home;

import android.app.Activity;
import android.os.SystemClock;
import android.view.KeyEvent;

/** Text-key codes of the QWERTY phone and their translation to J2ME game keys / Android keys. */
public final class QwertyKeys {
	/** 1000 + char = a typed character; 2000 + char = the same with Ctrl held. */
	public static final int CHAR = 1000, CTRL = 2000;
	public static final int KEY_CONTACTS = 30, KEY_MESSAGES = 31;

	private QwertyKeys() {}

	public static boolean isChar(int key) {
		return key >= CHAR;
	}

	public static char ch(int key) {
		return (char) (key >= CTRL ? key - CTRL : key - CHAR);
	}

	public static boolean ctrl(int key) {
		return key >= CTRL;
	}

	/** Dual mode: R T Y F G H V B N U J M are the game's 1-9 * # 0. Everything else is its ASCII code. */
	public static int gameCode(char c) {
		switch (Character.toLowerCase(c)) {
			case 'r': return '1';
			case 't': return '2';
			case 'y': return '3';
			case 'f': return '4';
			case 'g': return '5';
			case 'h': return '6';
			case 'v': return '7';
			case 'b': return '8';
			case 'n': return '9';
			case 'u': return '*';
			case 'j': return '#';
			case 'm': return '0';
			case '\n': return -5; // fire
			case '\b': return -8; // clear
			default: return c;
		}
	}

	/** Sends the character to the focused Android view as a normal key press. */
	public static void dispatch(Activity a, int key, int action) {
		MultiTap.ensureFocus(a);
		char c = ch(key);
		int code = 0, meta = ctrl(key) ? KeyEvent.META_CTRL_ON : 0;
		final int SH = KeyEvent.META_SHIFT_ON;
		if (c >= 'a' && c <= 'z') code = KeyEvent.KEYCODE_A + (c - 'a');
		else if (c >= 'A' && c <= 'Z') { code = KeyEvent.KEYCODE_A + (c - 'A'); meta |= SH; }
		else if (c >= '0' && c <= '9') code = KeyEvent.KEYCODE_0 + (c - '0');
		else {
			switch (c) {
				case ' ': code = KeyEvent.KEYCODE_SPACE; break;
				case '\n': code = KeyEvent.KEYCODE_ENTER; break;
				case '\b': code = KeyEvent.KEYCODE_DEL; break;
				case ',': code = KeyEvent.KEYCODE_COMMA; break;
				case '.': code = KeyEvent.KEYCODE_PERIOD; break;
				case '@': code = KeyEvent.KEYCODE_AT; break;
				case '/': code = KeyEvent.KEYCODE_SLASH; break;
				case '?': code = KeyEvent.KEYCODE_SLASH; meta |= SH; break;
				case '!': code = KeyEvent.KEYCODE_1; meta |= SH; break;
				case ';': code = KeyEvent.KEYCODE_SEMICOLON; break;
				case ':': code = KeyEvent.KEYCODE_SEMICOLON; meta |= SH; break;
				case '(': code = KeyEvent.KEYCODE_9; meta |= SH; break;
				case ')': code = KeyEvent.KEYCODE_0; meta |= SH; break;
				case '"': code = KeyEvent.KEYCODE_APOSTROPHE; meta |= SH; break;
				case '+': code = KeyEvent.KEYCODE_PLUS; break;
				case '=': code = KeyEvent.KEYCODE_EQUALS; break;
				case '*': code = KeyEvent.KEYCODE_STAR; break;
				case '#': code = KeyEvent.KEYCODE_POUND; break;
				default: return;
			}
		}
		long now = SystemClock.uptimeMillis();
		int act = action == PhoneKeypadView.ACTION_UP ? KeyEvent.ACTION_UP : KeyEvent.ACTION_DOWN;
		int rep = action == PhoneKeypadView.ACTION_REPEAT ? 1 : 0;
		a.dispatchKeyEvent(new KeyEvent(now, now, act, code, rep, meta));
		if (action == PhoneKeypadView.ACTION_DOWN) MultiTap.hideIme(a);
	}
}
