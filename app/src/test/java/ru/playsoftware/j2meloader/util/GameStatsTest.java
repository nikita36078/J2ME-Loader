package ru.playsoftware.j2meloader.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.Properties;

public class GameStatsTest {
	private static String day(int back) {
		Calendar c = Calendar.getInstance();
		c.add(Calendar.DAY_OF_YEAR, -back);
		return GameStats.dayKey(c.getTimeInMillis());
	}

	private static void play(Properties p, String game, int back, long ms) {
		p.setProperty("gday_" + game + "_" + day(back), String.valueOf(ms));
		String dk = "day_" + day(back);
		long old = p.getProperty(dk) == null ? 0 : Long.parseLong(p.getProperty(dk));
		p.setProperty(dk, String.valueOf(old + ms));
	}

	private static void open(Properties p, String game, int back) {
		GameStats.markOpened(p, game, day(back));
	}

	@Test
	public void consecutiveDaysCount() {
		Properties p = new Properties();
		for (int i = 0; i < 4; i++) open(p, "a.jar", i);
		assertEquals(4, GameStats.streak(p, "a.jar"));
		assertTrue(GameStats.activeToday(p, "a.jar"));
	}

	@Test
	public void justOpeningTheGameCounts() {
		Properties p = new Properties();
		open(p, "a.jar", 0);
		assertEquals(1, GameStats.streak(p, "a.jar"));
		assertTrue(GameStats.activeToday(p, "a.jar"));
	}

	@Test
	public void notOpenedMeansNoDay() {
		Properties p = new Properties();
		assertFalse(GameStats.activeToday(p, "a.jar"));
		assertEquals(0, GameStats.streak(p, "a.jar"));
	}

	@Test
	public void todayMayBeEmpty() {
		Properties p = new Properties();
		for (int i = 1; i <= 3; i++) open(p, "a.jar", i);
		assertEquals(3, GameStats.streak(p, "a.jar"));
		assertFalse(GameStats.activeToday(p, "a.jar"));
	}

	@Test
	public void oneMissedDayIsForgiven() {
		Properties p = new Properties();
		open(p, "a.jar", 0);
		open(p, "a.jar", 2);
		open(p, "a.jar", 3);
		assertEquals(3, GameStats.streak(p, "a.jar"));
	}

	@Test
	public void twoMissedDaysBreakIt() {
		Properties p = new Properties();
		open(p, "a.jar", 0);
		open(p, "a.jar", 3);
		assertEquals(1, GameStats.streak(p, "a.jar"));
	}

	@Test
	public void noPlayMeansNoStreak() {
		assertEquals(0, GameStats.streak(new Properties(), "a.jar"));
	}

	@Test
	public void overallStreakUsesAllGames() {
		Properties p = new Properties();
		open(p, "a.jar", 0);
		open(p, "b.jar", 0);
		open(p, "a.jar", 1);
		assertEquals(2, GameStats.streak(p, null));
		assertEquals(1, GameStats.streak(p, "b.jar"));
	}

	@Test
	public void restoredDaysCountForOverall() {
		Properties p = new Properties();
		open(p, "a.jar", 0);
		open(p, "a.jar", 3);
		p.setProperty("opt_rest_" + day(1), "1");
		p.setProperty("opt_rest_" + day(2), "1");
		assertEquals(4, GameStats.streak(p, null));
	}

	@Test
	public void weekTotalSumsThisWeekOnly() {
		Properties p = new Properties();
		play(p, "a.jar", 0, 1000);
		assertTrue(GameStats.weekTotal(p) >= 1000);
	}
}
