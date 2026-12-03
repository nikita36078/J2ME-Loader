package ru.playsoftware.j2meloader.home;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.HashMap;
import java.util.Map;

/** Small synthesised key-click sound packs (no audio files needed). */
final class KeyClicks {
	private KeyClicks() {
	}

	static final String[] IDS = {"soft", "mech", "bubble", "wood"};
	private static final int RATE = 22050;
	private static final Map<String, AudioTrack> CACHE = new HashMap<>();

	static boolean known(String id) {
		for (String s : IDS) {
			if (s.equals(id)) return true;
		}
		return false;
	}

	/** Plays the click; returns false when the id is not a pack or audio could not start. */
	static synchronized boolean play(String id) {
		if (!known(id)) return false;
		try {
			AudioTrack t = CACHE.get(id);
			if (t == null) {
				short[] pcm = gen(id);
				t = new AudioTrack.Builder()
						.setAudioAttributes(new AudioAttributes.Builder()
								.setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
								.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
						.setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
								.setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
						.setBufferSizeInBytes(pcm.length * 2)
						.setTransferMode(AudioTrack.MODE_STATIC).build();
				t.write(pcm, 0, pcm.length);
				CACHE.put(id, t);
			} else {
				t.stop();
				t.setPlaybackHeadPosition(0);
			}
			t.play();
			return true;
		} catch (RuntimeException e) {
			CACHE.remove(id);
			return false;
		}
	}

	static synchronized void release() {
		for (AudioTrack t : CACHE.values()) {
			try {
				t.release();
			} catch (RuntimeException ignored) {
			}
		}
		CACHE.clear();
	}

	private static short[] gen(String id) {
		int ms = "bubble".equals(id) ? 70 : "soft".equals(id) ? 40 : 30;
		int n = RATE * ms / 1000;
		short[] out = new short[n];
		java.util.Random rnd = new java.util.Random(7);
		double ph = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) n;
			double env = Math.exp(-t * ("bubble".equals(id) ? 4.0 : 6.5));
			double v;
			switch (id) {
				case "mech":
					v = (rnd.nextDouble() * 2 - 1) * 0.55 * Math.exp(-t * 14) + Math.sin(2 * Math.PI * 2200 * i / RATE) * 0.45;
					break;
				case "bubble":
					ph += 2 * Math.PI * (380 + 520 * t) / RATE;
					v = Math.sin(ph);
					break;
				case "wood":
					v = Math.sin(2 * Math.PI * 520 * i / RATE) * 0.7 + Math.sin(2 * Math.PI * 1170 * i / RATE) * 0.3;
					break;
				default:
					v = Math.sin(2 * Math.PI * 900 * i / RATE);
					break;
			}
			double a = Math.min(1.0, i / 40.0); // 2 ms fade-in avoids a pop
			out[i] = (short) Math.round(v * env * a * 9000);
		}
		return out;
	}
}
