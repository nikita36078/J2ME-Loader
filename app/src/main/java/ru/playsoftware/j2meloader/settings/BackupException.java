package ru.playsoftware.j2meloader.settings;

import java.io.IOException;

public class BackupException extends IOException {
	public BackupException(String message, Throwable cause) {
		super(message, cause);
	}

	public BackupException(String message) {
		super(message);
	}
}

class BackupCorruptedException extends BackupException {
	public BackupCorruptedException(String message) {
		super(message);
	}

	public BackupCorruptedException(String message, Throwable cause) {
		super(message, cause);
	}
}

class BackupUnsupportedException extends BackupException {
	public BackupUnsupportedException(String message) {
		super(message);
	}
}
