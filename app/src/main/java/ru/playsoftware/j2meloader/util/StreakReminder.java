package ru.playsoftware.j2meloader.util;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.preference.PreferenceManager;

import java.util.Calendar;
import java.util.Properties;

import ru.playsoftware.j2meloader.R;

/** Every evening at 7 pm: if a streak is running and no game was opened today, a notification says so. */
public class StreakReminder extends BroadcastReceiver {
	private static final String ACTION = "ru.playsoftware.j2meloader.STREAK_REMIND";
	public static final String PREF = "streak_reminder";

	public static boolean enabled(Context c) {
		return PreferenceManager.getDefaultSharedPreferences(c).getBoolean(PREF, true);
	}

	/** Sets the daily alarm (or removes it when the reminder is off). Safe to call often. */
	public static void schedule(Context c) {
		try {
			AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
			PendingIntent pi = PendingIntent.getBroadcast(c, 4712, new Intent(c, StreakReminder.class).setAction(ACTION),
					PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
			if (am == null) return;
			if (!enabled(c)) {
				am.cancel(pi);
				return;
			}
			Calendar t = Calendar.getInstance();
			t.set(Calendar.HOUR_OF_DAY, 19);
			t.set(Calendar.MINUTE, 0);
			t.set(Calendar.SECOND, 0);
			if (t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DAY_OF_YEAR, 1);
			am.setInexactRepeating(AlarmManager.RTC, t.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
		} catch (Throwable ignored) {
		}
	}

	@Override
	public void onReceive(Context c, Intent in) {
		try {
			if (Intent.ACTION_BOOT_COMPLETED.equals(in.getAction())) {
				schedule(c);
				return;
			}
			if (!enabled(c)) return;
			Properties p = GameStats.snapshot(c);
			int days = GameStats.streak(p, null);
			if (days <= 0 || GameStats.activeToday(p, null)) return;
			NotificationManagerCompat nm = NotificationManagerCompat.from(c);
			if (!nm.areNotificationsEnabled()) return;
			if (Build.VERSION.SDK_INT >= 26) {
				((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(
						new NotificationChannel("streak", "Streak reminder", NotificationManager.IMPORTANCE_DEFAULT));
			}
			Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
			PendingIntent pi = open == null ? null : PendingIntent.getActivity(c, 0, open,
					PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
			nm.notify(4712, new NotificationCompat.Builder(c, "streak")
					.setSmallIcon(R.drawable.ic_game_tools)
					.setContentTitle("🔥 Your " + days + "-day streak is at risk")
					.setContentText("Open a game today to keep it going.")
					.setContentIntent(pi)
					.setAutoCancel(true).build());
		} catch (Throwable ignored) {
		}
	}
}
