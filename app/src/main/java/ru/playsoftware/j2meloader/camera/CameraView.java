package ru.playsoftware.j2meloader.camera;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Camera;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.util.Fonts;

/** Keypad camera that lives inside the phone's screen: OK shoots, up/down zoom, left/right effect. */
@SuppressWarnings("deprecation")
public class CameraView extends FrameLayout implements SurfaceHolder.Callback {
	public interface Host {
		void pick(String title, String[] items, int selected, IntConsumer cb);

		void toast(String text);

		void permission(String perm, Runnable granted);

		void openGallery();
	}

	private static final String[] EFFECTS = {Camera.Parameters.EFFECT_NONE, Camera.Parameters.EFFECT_SEPIA,
			Camera.Parameters.EFFECT_MONO, Camera.Parameters.EFFECT_NEGATIVE};
	private static final String[] EFFECT_NAMES = {"Normal", "Sepia", "Greyscale", "Negative"};
	private static final String[] WB = {Camera.Parameters.WHITE_BALANCE_AUTO,
			Camera.Parameters.WHITE_BALANCE_DAYLIGHT, Camera.Parameters.WHITE_BALANCE_CLOUDY_DAYLIGHT,
			Camera.Parameters.WHITE_BALANCE_INCANDESCENT, Camera.Parameters.WHITE_BALANCE_FLUORESCENT};
	private static final String[] WB_NAMES = {"Auto", "Daylight", "Cloudy", "Tungsten", "Fluorescent"};
	private static final int[] TIMER = {0, 3, 10};
	private static final String[] QUALITY = {"VGA (0.3 MP)", "1 MP", "2 MP"};
	private static final int[] QW = {640, 1280, 1600};
	private static final int[] QH = {480, 960, 1200};

	private Host host;
	private Camera camera;
	private final SurfaceView sv;
	private final FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
	private final TextView info;
	private int effect, wb, timer, zoomStep, camId, quality = 2;
	private boolean busy, burst, sound = true, started;
	private MediaRecorder recorder;
	private File videoFile;
	private long videoStart;
	private final Handler handler = new Handler(Looper.getMainLooper());

	public CameraView(Context c, android.util.AttributeSet a) {
		super(c, a);
		setBackgroundColor(Color.BLACK);
		sv = new SurfaceView(c);
		addView(sv, slp);
		sv.getHolder().addCallback(this);
		info = new TextView(c);
		info.setTextColor(Color.WHITE);
		info.setShadowLayer(4, 0, 0, Color.BLACK);
		info.setTypeface(Fonts.bold(c));
		Fonts.apply(info, 0.9f);
		FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
		ilp.topMargin = 6;
		addView(info, ilp);
		addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
			int rw = r - l, rh = b - t;
			if (rw <= 0 || rh <= 0) return;
			boolean video = recorder != null;
			int w, h;
			if (video) {
				w = Math.min(rw, rh * 11 / 9);
				h = w * 9 / 11;
			} else {
				w = Math.min(rw, rh * 3 / 4);
				h = w * 4 / 3;
			}
			if (slp.width != w || slp.height != h) {
				slp.width = w;
				slp.height = h;
				sv.post(() -> sv.setLayoutParams(slp));
			}
		});
		refresh();
	}

	public void setHost(Host h) {
		host = h;
	}

	/** Called when the Camera screen is shown. */
	public void start() {
		started = true;
		if (host != null) host.permission(Manifest.permission.CAMERA, this::openCamera);
	}

	/** Called when the Camera screen is left. */
	public void stop() {
		started = false;
		stopVideo();
		closeCamera();
	}

	public boolean isRecording() {
		return recorder != null;
	}

	private void refresh() {
		if (recorder != null) {
			long s = (System.currentTimeMillis() - videoStart) / 1000;
			info.setText(String.format(Locale.US, "● REC %02d:%02d", s / 60, s % 60));
			return;
		}
		String z = String.format(Locale.US, "%.1fx", 1f + zoomStep * 0.5f);
		info.setText(QUALITY[quality] + " · " + z + (timer > 0 ? " · " + TIMER[timer] + "s" : "")
				+ (burst ? " · Burst" : "") + (effect > 0 ? " · " + EFFECT_NAMES[effect] : ""));
	}

	// ------------------------------------------------------------ keys
	public void onOk() {
		if (recorder != null) {
			stopVideo();
			return;
		}
		capture();
	}

	public void onMove(int dRow, int dCol) {
		if (recorder != null) return;
		if (dRow != 0) {
			zoomStep = Math.max(0, Math.min(6, zoomStep - dRow));
			applyParams();
		} else if (dCol != 0) {
			effect = (effect + dCol + EFFECTS.length) % EFFECTS.length;
			applyParams();
		}
	}

	public void showOptions() {
		if (host == null) return;
		final String[] items = {"Timer: " + (timer == 0 ? "off" : TIMER[timer] + "s"),
				"White balance: " + WB_NAMES[wb], "Effect: " + EFFECT_NAMES[effect],
				"Quality: " + QUALITY[quality], "Burst: " + (burst ? "on" : "off"),
				"Shutter sound: " + (sound ? "on" : "off"), "Flip camera",
				recorder != null ? "Stop video" : "Record video (176x144)", "Gallery"};
		host.pick("Camera", items, 0, which -> {
			switch (which) {
				case 0:
					timer = (timer + 1) % TIMER.length;
					break;
				case 1:
					wb = (wb + 1) % WB.length;
					break;
				case 2:
					effect = (effect + 1) % EFFECTS.length;
					break;
				case 3:
					quality = (quality + 1) % QUALITY.length;
					closeCamera();
					openCamera();
					break;
				case 4:
					burst = !burst;
					break;
				case 5:
					sound = !sound;
					break;
				case 6:
					if (Camera.getNumberOfCameras() > 1 && !busy) {
						camId = (camId + 1) % Camera.getNumberOfCameras();
						closeCamera();
						openCamera();
					}
					break;
				case 7:
					if (recorder != null) stopVideo();
					else host.permission(Manifest.permission.RECORD_AUDIO, this::startVideo);
					break;
				default:
					host.openGallery();
					return;
			}
			applyParams();
		});
	}

	// ------------------------------------------------------------ camera
	private void openCamera() {
		if (!started || camera != null || sv.getHolder().getSurface() == null || !sv.getHolder().getSurface().isValid()
				|| ContextCompat.checkSelfPermission(getContext(), Manifest.permission.CAMERA)
				!= PackageManager.PERMISSION_GRANTED) {
			return;
		}
		try {
			camera = Camera.open(camId);
			Camera.Parameters p = camera.getParameters();
			Camera.Size best = null;
			for (Camera.Size s : p.getSupportedPictureSizes()) {
				if (s.width > QW[quality] || s.height > QH[quality]) continue;
				if (s.width * 3 != s.height * 4) continue;
				if (best == null || s.width > best.width) best = s;
			}
			if (best != null) p.setPictureSize(best.width, best.height);
			Camera.Size pv = null;
			for (Camera.Size s : p.getSupportedPreviewSizes()) {
				if (s.width * 3 != s.height * 4) continue;
				if (s.width <= 1280 && (pv == null || s.width > pv.width)) pv = s;
			}
			if (pv != null) p.setPreviewSize(pv.width, pv.height);
			p.setJpegQuality(92);
			camera.setParameters(p);
			Camera.CameraInfo ci = new Camera.CameraInfo();
			Camera.getCameraInfo(camId, ci);
			camera.setDisplayOrientation(ci.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
					? (360 - ci.orientation) % 360 : ci.orientation);
			camera.setPreviewDisplay(sv.getHolder());
			camera.startPreview();
			applyParams();
		} catch (Exception e) {
			if (host != null) host.toast("Camera unavailable");
			closeCamera();
		}
	}

	private void closeCamera() {
		if (camera != null) {
			try {
				camera.stopPreview();
			} catch (Exception ignored) {
			}
			camera.release();
			camera = null;
		}
	}

	private void applyParams() {
		refresh();
		if (camera == null || recorder != null) return;
		try {
			Camera.Parameters p = camera.getParameters();
			List<String> fx = p.getSupportedColorEffects();
			if (fx != null && fx.contains(EFFECTS[effect])) p.setColorEffect(EFFECTS[effect]);
			List<String> w = p.getSupportedWhiteBalance();
			if (w != null && w.contains(WB[wb])) p.setWhiteBalance(WB[wb]);
			p.setFlashMode(Camera.Parameters.FLASH_MODE_OFF);
			if (p.isZoomSupported()) {
				List<Integer> ratios = p.getZoomRatios();
				int target = 100 + zoomStep * 50, idx = 0;
				for (int i = 0; i <= p.getMaxZoom() && i < ratios.size(); i++) {
					if (ratios.get(i) <= target) idx = i;
				}
				p.setZoom(idx);
			}
			camera.setParameters(p);
		} catch (Exception ignored) {
		}
	}

	// ------------------------------------------------------------ photo
	private void capture() {
		if (busy || camera == null) return;
		busy = true;
		if (timer == 0) shoot(burst ? 3 : 1);
		else countdown(TIMER[timer]);
	}

	private void countdown(int left) {
		if (left <= 0) {
			shoot(burst ? 3 : 1);
			return;
		}
		info.setText(String.valueOf(left));
		handler.postDelayed(() -> countdown(left - 1), 1000);
	}

	private void shoot(final int remaining) {
		if (camera == null) {
			busy = false;
			return;
		}
		try {
			camera.takePicture(sound ? () -> {
				try {
					new ToneGenerator(android.media.AudioManager.STREAM_SYSTEM, 60)
							.startTone(ToneGenerator.TONE_PROP_BEEP, 80);
				} catch (RuntimeException ignored) {
				}
			} : null, null, (data, cam) -> {
				save(data);
				try {
					cam.startPreview();
				} catch (Exception ignored) {
				}
				if (remaining > 1) {
					handler.postDelayed(() -> shoot(remaining - 1), 300);
				} else {
					busy = false;
					refresh();
				}
			});
		} catch (Exception e) {
			busy = false;
		}
	}

	private void save(byte[] data) {
		try {
			File dir = ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.IMAGES);
			File f = new File(dir, "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date()) + ".jpg");
			int rot = 90;
			try {
				Camera.CameraInfo ci = new Camera.CameraInfo();
				Camera.getCameraInfo(camId, ci);
				rot = ci.orientation;
			} catch (Exception ignored) {
			}
			android.graphics.Bitmap out = NokiaLook.process(data, rot);
			try (FileOutputStream os = new FileOutputStream(f)) {
				if (out != null) out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 72, os);
				else os.write(data);
			}
			MediaScannerConnection.scanFile(getContext(), new String[]{f.getAbsolutePath()}, null, null);
			if (host != null) host.toast("Saved " + f.getName());
		} catch (Exception e) {
			if (host != null) host.toast("Save failed");
		}
	}

	// ------------------------------------------------------------ video 176x144 @ 15 fps
	private void startVideo() {
		if (camera == null || recorder != null || busy) return;
		try {
			File dir = ru.playsoftware.j2meloader.util.PhoneStore.dir(ru.playsoftware.j2meloader.util.PhoneStore.VIDEOS);
			videoFile = new File(dir, "VID_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".3gp");
			camera.unlock();
			MediaRecorder r = new MediaRecorder();
			r.setCamera(camera);
			r.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
			r.setVideoSource(MediaRecorder.VideoSource.CAMERA);
			r.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
			r.setVideoSize(176, 144);
			r.setVideoFrameRate(15);
			r.setVideoEncodingBitRate(192_000);
			r.setVideoEncoder(MediaRecorder.VideoEncoder.H263);
			r.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
			r.setOutputFile(videoFile.getAbsolutePath());
			r.setPreviewDisplay(sv.getHolder().getSurface());
			r.setOrientationHint(90);
			r.prepare();
			r.start();
			recorder = r;
			videoStart = System.currentTimeMillis();
			requestLayout();
			handler.post(videoTick);
		} catch (Exception e) {
			recorder = null;
			try {
				camera.lock();
			} catch (Exception ignored) {
			}
			if (host != null) host.toast("Video not supported");
		}
		refresh();
	}

	private final Runnable videoTick = new Runnable() {
		@Override
		public void run() {
			if (recorder != null) {
				refresh();
				handler.postDelayed(this, 500);
			}
		}
	};

	private void stopVideo() {
		if (recorder == null) return;
		try {
			recorder.stop();
		} catch (Exception ignored) {
		}
		recorder.release();
		recorder = null;
		try {
			camera.lock();
		} catch (Exception ignored) {
		}
		if (videoFile != null) {
			MediaScannerConnection.scanFile(getContext(), new String[]{videoFile.getAbsolutePath()}, null, null);
			if (host != null) host.toast("Saved " + videoFile.getName());
		}
		refresh();
	}

	@Override
	public void surfaceCreated(SurfaceHolder h) {
		if (started) openCamera();
	}

	@Override
	public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
	}

	@Override
	public void surfaceDestroyed(SurfaceHolder h) {
		stopVideo();
		closeCamera();
	}

	@Override
	protected void onDetachedFromWindow() {
		handler.removeCallbacksAndMessages(null);
		stopVideo();
		closeCamera();
		super.onDetachedFromWindow();
	}
}
