package ru.playsoftware.j2meloader.util;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.util.Properties;

import ru.playsoftware.j2meloader.R;

/** Tells the player when the weekly playtime goal is reached (once a week). */
public final class GoalNotifier {
	private GoalNotifier() {
	}

	public static void check(Context c) {
		try {
			int goal = Integer.parseInt(GameStats.option(c, "wgoal").isEmpty() ? "0" : GameStats.option(c, "wgoal"));
			if (goal <= 0) return;
			Properties p = GameStats.snapshot(c);
			if (GameStats.weekTotal(p) < goal * 60000L) return;
			String wk = GameStats.weekKey();
			if (wk.equals(GameStats.option(c, "wgoal_done"))) return;
			GameStats.setOption(c, "wgoal_done", wk);
			NotificationManagerCompat nm = NotificationManagerCompat.from(c);
			if (!nm.areNotificationsEnabled()) return;
			if (Build.VERSION.SDK_INT >= 26) {
				((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(
						new NotificationChannel("goal", "Playtime goals", NotificationManager.IMPORTANCE_DEFAULT));
			}
			nm.notify(4711, new NotificationCompat.Builder(c, "goal")
					.setSmallIcon(R.drawable.ic_game_tools)
					.setContentTitle("Weekly goal reached")
					.setContentText("You played " + GameStats.format(GameStats.weekTotal(p)) + " this week. Nice!")
					.setAutoCancel(true).build());
		} catch (Throwable ignored) {
		}
	}
}
