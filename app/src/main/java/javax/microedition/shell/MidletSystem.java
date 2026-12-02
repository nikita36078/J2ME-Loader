package javax.microedition.shell;

import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.Keep;

import java.util.HashMap;
import java.util.Map;

import javax.microedition.lcdui.Display;

/** {@link java.lang.System} Delegate for Midlet */
@Keep
public final class MidletSystem {
    private static final String TAG = MidletSystem.class.getName();
    private static final Map<String, String> PROPERTY = new HashMap<>();

    private static volatile float speed = 1f;
    private static long realBase = System.currentTimeMillis();
    private static long virtBase = realBase;
    private static long realNanoBase = System.nanoTime();
    private static long virtNanoBase = realNanoBase;

    /** Game speed (1 = normal). Games converted by this version read the clock through here. */
    public static synchronized void setSpeed(float s) {
        long nowReal = System.currentTimeMillis();
        long nowNano = System.nanoTime();
        virtBase = currentTimeMillis();
        realBase = nowReal;
        virtNanoBase = nanoTime();
        realNanoBase = nowNano;
        speed = s <= 0 ? 1f : s;
    }

    public static float getSpeed() {
        return speed;
    }

    public static long currentTimeMillis() {
        if (speed == 1f && virtBase == realBase) return System.currentTimeMillis();
        return virtBase + (long) ((System.currentTimeMillis() - realBase) * speed);
    }

    public static long nanoTime() {
        if (speed == 1f && virtNanoBase == realNanoBase) return System.nanoTime();
        return virtNanoBase + (long) ((System.nanoTime() - realNanoBase) * speed);
    }

    public static void sleep(long ms) throws InterruptedException {
        Thread.sleep(speed == 1f ? ms : Math.max(0L, (long) (ms / speed)));
    }

    static void setProperty(String key, String value) {
        PROPERTY.put(key, value);
    }

    public static String getProperty(String key) {
        String value = PROPERTY.get(key);
        if (Display.isMultiTouchSupported() && key.equals("com.nokia.pointer.number")) {
            return Display.getDisplay(null).getPointerNumber();
        }
        if (TextUtils.isEmpty(value)) value = System.getProperty(key);

        Log.d(TAG, "System.getProperty: " + key + "=" + value);
        return value;
    }
}
