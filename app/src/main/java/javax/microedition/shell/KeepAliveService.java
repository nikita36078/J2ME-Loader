package javax.microedition.shell;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Foreground service inside each phone's game process, so Android never freezes a phone that is running in the background. */
public class KeepAliveService extends Service {
	private static final String CHANNEL = "phone_running";

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		String name = intent != null ? intent.getStringExtra("name") : null;
		try {
			NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
			Notification.Builder b;
			if (Build.VERSION.SDK_INT >= 26) {
				if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL,
						"Phones running", NotificationManager.IMPORTANCE_MIN));
				b = new Notification.Builder(this, CHANNEL);
			} else {
				b = new Notification.Builder(this);
			}
			b.setSmallIcon(getApplicationInfo().icon)
					.setContentTitle("Phone running")
					.setContentText(name == null ? "Game is playing in the background" : name + " is playing")
					.setOngoing(true);
			if (Build.VERSION.SDK_INT >= 34) {
				startForeground(7100 + (slot() & 7), b.build(), 1 << 30); // specialUse
			} else {
				startForeground(7100 + (slot() & 7), b.build());
			}
		} catch (Throwable t) {
			stopSelf();
		}
		return START_NOT_STICKY;
	}

	/** Which phone process this is, taken from the process name suffix (":phone3" -> 3). */
	private int slot() {
		try {
			String n = Build.VERSION.SDK_INT >= 28 ? android.app.Application.getProcessName() : "";
			int i = n.lastIndexOf("phone");
			return i < 0 ? 1 : Integer.parseInt(n.substring(i + 5));
		} catch (Throwable t) {
			return 1;
		}
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}
}
