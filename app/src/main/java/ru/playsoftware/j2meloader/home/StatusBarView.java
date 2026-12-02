package ru.playsoftware.j2meloader.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.telephony.PhoneStateListener;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.util.AttributeSet;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import ru.playsoftware.j2meloader.util.Fonts;
import ru.playsoftware.j2meloader.util.Theme;

/** Slim persistent notification bar: time on the left, signal bars and battery on the right. */
public class StatusBarView extends View {
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final RectF rect = new RectF();
	private final Handler handler = new Handler(Looper.getMainLooper());
	private int battery = 100;
	private boolean charging;
	private int signal = -1; // 0..4, -1 unknown
	private boolean playing;
	private boolean headset;
	private final BroadcastReceiver hsReceiver = new BroadcastReceiver() {
		@Override
		public void onReceive(Context context, Intent i) {
			headset = i.getIntExtra("state", 0) == 1;
			postInvalidate();
		}
	};

	public void refreshState() {
		postInvalidate();
	}

	public void setPlaying(boolean p) {
		playing = p;
		postInvalidate();
	}
	private TelephonyManager tm;
	private PhoneStateListener listener;
	private Object callback;
	private final BroadcastReceiver receiver = new BroadcastReceiver() {
		@Override
		public void onReceive(Context context, Intent i) {
			read(i);
			invalidate();
		}
	};
	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			Weather.refresh(getContext(), StatusBarView.this::postInvalidate);
			invalidate();
			handler.postDelayed(this, 20000);
		}
	};

	public StatusBarView(Context context) {
		this(context, null);
	}

	public StatusBarView(Context context, AttributeSet attrs) {
		super(context, attrs);
	}

	private void read(Intent i) {
		if (i == null) return;
		int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
		int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
		if (level >= 0 && scale > 0) battery = level * 100 / scale;
		int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
		charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
	}

	@Override
	protected void onMeasure(int w, int h) {
		int hh = Math.round(Fonts.px(getContext()) * 1.9f);
		setMeasuredDimension(MeasureSpec.getSize(w), hh);
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		try {
			read(getContext().registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
		} catch (Exception ignored) {
		}
		try {
			Intent hs = getContext().registerReceiver(hsReceiver, new IntentFilter(Intent.ACTION_HEADSET_PLUG));
			if (hs != null) headset = hs.getIntExtra("state", 0) == 1;
		} catch (Exception ignored) {
		}
		try {
			tm = (TelephonyManager) getContext().getSystemService(Context.TELEPHONY_SERVICE);
			if (tm != null) {
				if (android.os.Build.VERSION.SDK_INT >= 31) {
					final android.telephony.TelephonyCallback.SignalStrengthsListener cb =
							new SigCb();
					callback = cb;
					tm.registerTelephonyCallback(getContext().getMainExecutor(), (android.telephony.TelephonyCallback) cb);
				} else {
					listener = new PhoneStateListener() {
						@Override
						public void onSignalStrengthsChanged(SignalStrength s) {
							setSignal(s);
						}
					};
					tm.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS);
				}
				if (android.os.Build.VERSION.SDK_INT >= 28) {
					try {
						setSignal(tm.getSignalStrength());
					} catch (Exception ignored) {
					}
				}
			}
		} catch (Throwable ignored) {
		}
		handler.post(tick);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		handler.removeCallbacks(tick);
		try {
			getContext().unregisterReceiver(receiver);
		} catch (Exception ignored) {
		}
		try {
			getContext().unregisterReceiver(hsReceiver);
		} catch (Exception ignored) {
		}
		try {
			if (tm != null) {
				if (listener != null) tm.listen(listener, PhoneStateListener.LISTEN_NONE);
				if (callback != null && android.os.Build.VERSION.SDK_INT >= 31) {
					tm.unregisterTelephonyCallback((android.telephony.TelephonyCallback) callback);
				}
			}
		} catch (Throwable ignored) {
		}
		listener = null;
		callback = null;
	}

	@android.annotation.TargetApi(31)
	private class SigCb extends android.telephony.TelephonyCallback
			implements android.telephony.TelephonyCallback.SignalStrengthsListener {
		@Override
		public void onSignalStrengthsChanged(SignalStrength s) {
			setSignal(s);
		}
	}

	private void setSignal(SignalStrength s) {
		if (s == null) return;
		int lv = s.getLevel();
		signal = Math.max(0, Math.min(4, lv));
		postInvalidate();
	}

	private static int idle() {
		Theme t = Theme.cur;
		if (t != null && t.statusFont != 0) return t.statusFont;
		if (t != null && t.idleFont != 0) return t.idleFont;
		return 0xFFFFFFFF;
	}

	@Override
	protected void onDraw(Canvas c) {
		float w = getWidth(), h = getHeight();
		Theme th = Theme.cur;
		int base0 = th != null ? th.accentDark() : 0xFF1B2A44;
		android.graphics.Bitmap sb = th == null ? null : th.bmp(th.statusBar);
		if (sb != null) {
			c.drawBitmap(sb, null, new RectF(0, 0, w, h), paint);
		} else {
			paint.setStyle(Paint.Style.FILL);
			paint.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
					Theme.mix(base0 | 0xFF000000, 0xFFFFFFFF, 0.18f), Theme.mix(base0 | 0xFF000000, 0xFF000000, 0.25f),
					android.graphics.Shader.TileMode.CLAMP));
			c.drawRect(0, 0, w, h, paint);
			paint.setShader(null);
		}
		paint.setColor(0x55000000);
		c.drawRect(0, h - 1.5f, w, h, paint);
		paint.setColor(0x22FFFFFF);
		c.drawRect(0, 0, w, 1f, paint);
		int bgc = sb != null ? sb.getPixel(sb.getWidth() / 2, sb.getHeight() / 2) : base0 | 0xFF000000;
		int fg = th != null && th.statusFont != 0 ? th.statusFont : 0xFFFFFFFF;
		if (Math.abs(Theme.lum(bgc) - Theme.lum(fg)) < 70) fg = Theme.lum(bgc) > 140 ? 0xFF000000 : 0xFFFFFFFF;
		float pad = h * 0.3f;
		Fonts.plain(paint, getContext(), true);
		paint.setStyle(Paint.Style.FILL);
		paint.setColor(fg);
		paint.setTextSize(h * 0.6f);
		paint.setTextAlign(Paint.Align.LEFT);
		float base = h * 0.5f + paint.getTextSize() * 0.36f;
		Fonts.text(c, PhoneClock.time(getContext(), PhoneClock.now(getContext())), pad, base, paint);
		float x = w - pad;
		// battery (old-phone cell with green fill) and percent
		float bh = h * 0.5f, bw = bh * 1.9f, top = (h - bh) / 2f;
		float bx = x - bw - h * 0.08f;
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(Math.max(1.5f, h * 0.07f));
		paint.setColor(Fonts.outlineFor(fg));
		rect.set(bx, top, bx + bw, top + bh);
		c.drawRoundRect(rect, bh * 0.15f, bh * 0.15f, paint);
		paint.setStrokeWidth(Math.max(1f, h * 0.045f));
		paint.setColor(fg);
		c.drawRoundRect(rect, bh * 0.15f, bh * 0.15f, paint);
		paint.setStyle(Paint.Style.FILL);
		c.drawRect(bx + bw, top + bh * 0.3f, bx + bw + h * 0.07f, top + bh * 0.7f, paint);
		int fc = battery <= 15 && !charging ? 0xFFE53935 : 0xFF3CC24A;
		float fw = (bw - 5) * Math.max(0, Math.min(100, battery)) / 100f;
		paint.setShader(new android.graphics.LinearGradient(0, top, 0, top + bh,
				Theme.mix(fc, 0xFFFFFFFF, 0.45f), fc, android.graphics.Shader.TileMode.CLAMP));
		c.drawRect(bx + 2.5f, top + 2.5f, bx + 2.5f + fw, top + bh - 2.5f, paint);
		paint.setShader(null);
		x = bx - h * 0.14f;
		paint.setColor(fg);
		paint.setTextAlign(Paint.Align.RIGHT);
		paint.setTextSize(h * 0.46f);
		String pct = battery + "%";
		Fonts.text(c, pct, x, base - h * 0.02f, paint);
		x -= paint.measureText(pct) + h * 0.3f;
		// signal: antenna plus four bars
		float bars = h * 0.12f, gap = h * 0.05f;
		float sw = 4 * bars + 3 * gap;
		float sx = x - sw;
		float bottom = h * 0.78f;
		int lv = signal < 0 ? 0 : signal;
		for (int i = 0; i < 4; i++) {
			float bhh = h * (0.18f + 0.12f * i);
			paint.setColor(i < lv ? fg : (fg & 0x00FFFFFF) | 0x55000000);
			c.drawRect(sx + i * (bars + gap), bottom - bhh, sx + i * (bars + gap) + bars, bottom, paint);
		}
		paint.setColor(fg);
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeWidth(Math.max(1.5f, h * 0.06f));
		float ax = sx - h * 0.22f;
		c.drawLine(ax, bottom - h * 0.3f, ax, bottom, paint);
		c.drawLine(ax - h * 0.14f, bottom - h * 0.5f, ax, bottom - h * 0.3f, paint);
		c.drawLine(ax + h * 0.14f, bottom - h * 0.5f, ax, bottom - h * 0.3f, paint);
		paint.setStyle(Paint.Style.FILL);
		x = ax - h * 0.3f;
		paint.setTextAlign(Paint.Align.RIGHT);
		if (playing) {
			paint.setTextSize(h * 0.6f);
			Fonts.text(c, "\u266B", x, base, paint);
			x -= paint.measureText("\u266B") + h * 0.25f;
		}
		float ic = h * 0.5f;
		if (headset) {
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(Math.max(1.5f, h * 0.06f));
			paint.setColor(fg);
			rect.set(x - ic, (h - ic) / 2f, x, (h - ic) / 2f + ic);
			c.drawArc(rect, 180, 180, false, paint);
			paint.setStyle(Paint.Style.FILL);
			c.drawRect(x - ic - 1, h / 2f, x - ic + ic * 0.25f, h / 2f + ic * 0.4f, paint);
			c.drawRect(x - ic * 0.25f, h / 2f, x + 1, h / 2f + ic * 0.4f, paint);
			x -= ic + h * 0.25f;
		}
		if (PhoneState.quiet(getContext())) {
			paint.setStyle(Paint.Style.FILL);
			paint.setColor(fg);
			float cx = x - ic * 0.5f, cy = h / 2f;
			c.drawRect(cx - ic * 0.4f, cy - ic * 0.15f, cx - ic * 0.1f, cy + ic * 0.15f, paint);
			android.graphics.Path pp = new android.graphics.Path();
			pp.moveTo(cx - ic * 0.1f, cy - ic * 0.15f);
			pp.lineTo(cx + ic * 0.25f, cy - ic * 0.4f);
			pp.lineTo(cx + ic * 0.25f, cy + ic * 0.4f);
			pp.lineTo(cx - ic * 0.1f, cy + ic * 0.15f);
			pp.close();
			c.drawPath(pp, paint);
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeWidth(Math.max(1.5f, h * 0.07f));
			paint.setColor(0xFFE53935);
			c.drawLine(cx - ic * 0.5f, cy + ic * 0.5f, cx + ic * 0.4f, cy - ic * 0.5f, paint);
			paint.setStyle(Paint.Style.FILL);
			x -= ic + h * 0.25f;
		}
		String wx = Weather.text(getContext());
		if (!wx.isEmpty()) {
			paint.setTextSize(h * 0.5f);
			Fonts.text(c, wx, x, base - h * 0.02f, paint);
		}
		paint.setTextAlign(Paint.Align.LEFT);
	}
}
