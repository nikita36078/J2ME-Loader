package ru.playsoftware.j2meloader.home;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/** Plays a short sequence of tones for the start-up and shut-down screens. */
public final class Jingle {
	private Jingle() {
	}

	public static void play(int[][] notes, boolean reverse) {
		final int rate = 22050;
		int total = 0;
		for (int[] n : notes) total += rate * n[1] / 1000;
		final short[] pcm = new short[total];
		int pos = 0;
		for (int k = 0; k < notes.length; k++) {
			int[] n = notes[reverse ? notes.length - 1 - k : k];
			int len = rate * n[1] / 1000;
			for (int i = 0; i < len && pos + i < total; i++) {
				double env = Math.min(1.0, Math.min(i / 200.0, (len - i) / 1500.0)) * Math.exp(-2.2 * i / len);
				double ph = 2 * Math.PI * n[0] * i / rate;
				pcm[pos + i] = (short) ((Math.sin(ph) + 0.35 * Math.sin(2 * ph)) * 8500 * env);
			}
			pos += len;
		}
		try {
			final AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
					AudioFormat.ENCODING_PCM_16BIT, pcm.length * 2, AudioTrack.MODE_STATIC);
			track.write(pcm, 0, pcm.length);
			track.play();
			new Handler(Looper.getMainLooper()).postDelayed(() -> {
				try {
					track.release();
				} catch (Exception ignored) {
				}
			}, total * 1000L / rate + 500);
		} catch (Exception ignored) {
		}
	}
}
