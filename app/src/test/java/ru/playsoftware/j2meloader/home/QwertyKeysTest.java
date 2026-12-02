package ru.playsoftware.j2meloader.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class QwertyKeysTest {
	@Test
	public void dualModeGameKeys() {
		String from = "rtyfghvbnujm";
		String to = "123456789*#0";
		for (int i = 0; i < from.length(); i++) {
			assertEquals(to.charAt(i), QwertyKeys.gameCode(from.charAt(i)));
			assertEquals(to.charAt(i), QwertyKeys.gameCode(Character.toUpperCase(from.charAt(i))));
		}
	}

	@Test
	public void otherKeysKeepAscii() {
		assertEquals('q', QwertyKeys.gameCode('q'));
		assertEquals(' ', QwertyKeys.gameCode(' '));
		assertEquals(-8, QwertyKeys.gameCode('\b'));
		assertEquals(-5, QwertyKeys.gameCode('\n'));
	}

	@Test
	public void charCodesRoundTrip() {
		int k = QwertyKeys.CHAR + 'a';
		assertTrue(QwertyKeys.isChar(k));
		assertEquals('a', QwertyKeys.ch(k));
		assertFalse(QwertyKeys.ctrl(k));
		int c = QwertyKeys.CTRL + 'c';
		assertTrue(QwertyKeys.ctrl(c));
		assertEquals('c', QwertyKeys.ch(c));
		assertFalse(QwertyKeys.isChar(PhoneKeypadView.POUND));
	}
}
