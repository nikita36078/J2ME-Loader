package ru.playsoftware.j2meloader.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PadLogicTest {
	@Test
	public void centreIsFire() {
		assertEquals(PadLogic.FIRE, PadLogic.dpadCode(0.1f, -0.2f, 0.32f));
	}

	@Test
	public void strongerAxisWins() {
		assertEquals(PadLogic.RIGHT, PadLogic.dpadCode(0.8f, 0.5f, 0.32f));
		assertEquals(PadLogic.LEFT, PadLogic.dpadCode(-0.9f, 0.2f, 0.32f));
		assertEquals(PadLogic.UP, PadLogic.dpadCode(0.3f, -0.7f, 0.32f));
		assertEquals(PadLogic.DOWN, PadLogic.dpadCode(0.1f, 0.6f, 0.32f));
	}

	@Test
	public void zeroDeadZoneNeverFires() {
		assertEquals(PadLogic.RIGHT, PadLogic.dpadCode(0.01f, 0f, 0f));
	}

	@Test
	public void followHoldsNothingBelowThreshold() {
		int[] d = PadLogic.followDirs(5, -5, 16);
		assertEquals(0, d[0]);
		assertEquals(0, d[1]);
	}

	@Test
	public void followSingleAxis() {
		int[] d = PadLogic.followDirs(30, 4, 16);
		assertEquals(PadLogic.RIGHT, d[0]);
		assertEquals(0, d[1]);
		d = PadLogic.followDirs(2, -40, 16);
		assertEquals(0, d[0]);
		assertEquals(PadLogic.UP, d[1]);
	}

	@Test
	public void followDiagonalHoldsBoth() {
		int[] d = PadLogic.followDirs(-30, 28, 16);
		assertEquals(PadLogic.LEFT, d[0]);
		assertEquals(PadLogic.DOWN, d[1]);
	}

	@Test
	public void hitSizeHasMinimum() {
		assertEquals(48f, PadLogic.hitSize(30f, 48f), 0.001f);
		assertEquals(60f, PadLogic.hitSize(60f, 48f), 0.001f);
	}
}
