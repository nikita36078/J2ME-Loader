package javax.microedition.shell;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Starts the game process ahead of time so launching a game does not wait for a cold process start. */
public class PrewarmService extends Service {
	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		stopSelf(startId);
		return START_NOT_STICKY;
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}
}
