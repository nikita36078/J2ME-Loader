package ru.playsoftware.j2meloader.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Small file helpers for save-state snapshots. */
public final class StateUtil {
	private StateUtil() {
	}

	public static void deleteDir(File f) {
		if (f == null || !f.exists()) return;
		File[] kids = f.listFiles();
		if (kids != null) {
			for (File k : kids) deleteDir(k);
		}
		//noinspection ResultOfMethodCallIgnored
		f.delete();
	}

	public static void copyDir(File src, File dst) throws IOException {
		if (src.isDirectory()) {
			if (!dst.isDirectory() && !dst.mkdirs()) throw new IOException("mkdir " + dst);
			File[] kids = src.listFiles();
			if (kids != null) {
				for (File k : kids) copyDir(k, new File(dst, k.getName()));
			}
		} else {
			File parent = dst.getParentFile();
			if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("mkdir " + parent);
			try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
				byte[] buf = new byte[16384];
				int n;
				while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
			}
		}
	}
}
