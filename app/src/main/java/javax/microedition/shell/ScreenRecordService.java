package javax.microedition.shell;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import ru.playsoftware.j2meloader.config.Config;

/** Records the device screen to an MP4 in the screenshots folder while a game is played. */
public class ScreenRecordService extends Service {
	public static final String EXTRA_CODE = "code";
	public static final String EXTRA_DATA = "data";
	private static boolean running;
	private MediaProjection projection;
	private MediaRecorder recorder;
	private VirtualDisplay display;
	private File out;

	public static boolean isRunning() {
		return running;
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		if (intent != null && intent.getBooleanExtra("stop", false)) {
			finish();
			stopSelf();
			return START_NOT_STICKY;
		}
		if (running || intent == null) return START_NOT_STICKY;
		startForeground(4242, notification());
		try {
			MediaProjectionManager pm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
			projection = pm.getMediaProjection(intent.getIntExtra(EXTRA_CODE, 0), intent.getParcelableExtra(EXTRA_DATA));
			DisplayMetrics dm = getResources().getDisplayMetrics();
			int w = dm.widthPixels & ~1, h = dm.heightPixels & ~1;
			File dir = ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.VIDEOS);
			out = new File(dir, "REC_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4");
			recorder = new MediaRecorder();
			recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
			recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
			recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
			recorder.setVideoSize(w, h);
			recorder.setVideoFrameRate(30);
			recorder.setVideoEncodingBitRate(6_000_000);
			recorder.setOutputFile(out.getAbsolutePath());
			recorder.prepare();
			projection.registerCallback(new MediaProjection.Callback() {
				@Override
				public void onStop() {
					finish();
				}
			}, null);
			display = projection.createVirtualDisplay("rec", w, h, dm.densityDpi,
					DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
			recorder.start();
			running = true;
		} catch (Exception e) {
			finish();
			stopSelf();
		}
		return START_NOT_STICKY;
	}

	private Notification notification() {
		NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
		Notification.Builder b;
		if (Build.VERSION.SDK_INT >= 26) {
			nm.createNotificationChannel(new NotificationChannel("rec", "Screen recording", NotificationManager.IMPORTANCE_LOW));
			b = new Notification.Builder(this, "rec");
		} else {
			b = new Notification.Builder(this);
		}
		return b.setContentTitle("Recording screen").setSmallIcon(android.R.drawable.presence_video_online).build();
	}

	private void finish() {
		boolean was = running;
		running = false;
		try {
			if (recorder != null) recorder.stop();
		} catch (Exception ignored) {
		}
		if (recorder != null) recorder.release();
		recorder = null;
		if (display != null) display.release();
		display = null;
		if (projection != null) projection.stop();
		projection = null;
		if (was && out != null) {
			MediaScannerConnection.scanFile(this, new String[]{out.getAbsolutePath()}, null, null);
		}
		stopForeground(true);
	}

	@Override
	public void onDestroy() {
		finish();
		super.onDestroy();
	}
}
