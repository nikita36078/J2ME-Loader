/*
 * Copyright 2012 Kulikov Dmitriy
 * Copyright 2017-2020 Nikita Shakarun
 * Copyright 2021-2023 Yury Kharchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package javax.microedition.media;

import android.Manifest;
import android.webkit.MimeTypeMap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import javax.microedition.io.Connector;
import javax.microedition.media.protocol.DataSource;
import javax.microedition.media.protocol.SourceStream;
import javax.microedition.media.tone.ToneManager;
import javax.microedition.util.ContextHolder;

import ru.woesss.j2me.mmapi.Plugin;
import ru.woesss.j2me.mmapi.synth.SynthPluginFactory;

public class Manager {
	public static final String TONE_DEVICE_LOCATOR = "device://tone";
	public static final String MIDI_DEVICE_LOCATOR = "device://midi";

	private static final String RESOURCE_LOCATOR = "resource://";
	private static final String FILE_LOCATOR = "file://";
	private static final String CAPTURE_AUDIO_LOCATOR = "capture://audio";
	private static final String CAPTURE_VIDEO_LOCATOR = "capture://video";
	private static final String CAPTURE_IMAGE_LOCATOR = "capture://image"; // Nokia-specific
	private static final TimeBase DEFAULT_TIMEBASE = () -> System.nanoTime() / 1000L;
	private static final List<Plugin> PLUGINS = new ArrayList<>();

	private static final String[] PLAYBACK_CONTENT_TYPES = {"audio/wav", "audio/x-wav",
			"audio/midi", "audio/x-midi", "audio/mpeg", "audio/aac", "audio/amr",
			"audio/amr-wb", "audio/mp3", "audio/mp4", "audio/mmf", "audio/x-tone-seq"};
	private static final String[] MIDI_CONTENT_TYPES = {"audio/midi"};
	private static final String[] TONE_CONTENT_TYPES = {"audio/x-tone-seq"};
	private static final String[] CAPTURE_AUDIO_CONTENT_TYPES = {"audio/amr", "audio/amr-wb"};
	private static final String[] CAPTURE_VIDEO_CONTENT_TYPES = {"video/mp4"};
	private static final String[] DEVICE_PROTOCOLS = {"device"};
	private static final String[] FILE_PROTOCOLS = {"file", "http", "resource"};
	private static final String[] CAPTURE_PROTOCOLS = {"capture"};
	private static final String[] PROTOCOLS = merge(DEVICE_PROTOCOLS, FILE_PROTOCOLS, CAPTURE_PROTOCOLS);

	public static Player createPlayer(String locator) throws IOException, MediaException {
		if (locator == null) {
			throw new IllegalArgumentException();
		}
		if (MIDI_DEVICE_LOCATOR.equals(locator) || TONE_DEVICE_LOCATOR.equals(locator)) {
			for (Plugin plugin : PLUGINS) {
				Player player = plugin.createPlayer(locator);
				if (player != null) {
					return player;
				}
			}
			return new MicroPlayer(locator);
		} else if (locator.startsWith(FILE_LOCATOR) || locator.startsWith(RESOURCE_LOCATOR)) {
			InputStream stream = Connector.openInputStream(locator);
			String extension = locator.substring(locator.lastIndexOf('.') + 1);
			String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
			return createPlayer(stream, type);
		} else if (locator.startsWith(CAPTURE_AUDIO_LOCATOR) &&
				ContextHolder.requestPermission(Manifest.permission.RECORD_AUDIO)) {
			return new RecordPlayer(locator);
		} else if ((locator.startsWith(CAPTURE_IMAGE_LOCATOR) || locator.startsWith(CAPTURE_VIDEO_LOCATOR)) &&
				ContextHolder.requestPermission(Manifest.permission.CAMERA)) {
			return new CameraPlayer();
		} else {
			return new BasePlayer();
		}
	}

	public static Player createPlayer(DataSource source) throws IOException, MediaException {
		if (source == null) {
			throw new IllegalArgumentException();
		}
		String type = source.getContentType();
		String[] supportedTypes = PLAYBACK_CONTENT_TYPES;
		if (type != null && Arrays.asList(supportedTypes).contains(type.toLowerCase(Locale.ROOT))) {
			source.connect();
			SourceStream[] sourceStreams = source.getStreams();
			if (sourceStreams == null || sourceStreams.length == 0) {
				throw new MediaException();
			}
			SourceStream sourceStream = sourceStreams[0];
			InputStream stream = new InternalSourceStream(sourceStream);
			InternalDataSource datasource = new InternalDataSource(stream, type);
			return new MicroPlayer(datasource);
		} else {
			return new BasePlayer();
		}
	}

	public static Player createPlayer(final InputStream stream, String type)
			throws IOException, MediaException {
		if (stream == null) {
			throw new IllegalArgumentException();
		}
		InternalDataSource datasource = new InternalDataSource(stream, type);
		for (Plugin plugin : PLUGINS) {
			Player player = plugin.createPlayer(datasource);
			if (player != null) {
				return player;
			}
		}
		String[] supportedTypes = PLAYBACK_CONTENT_TYPES;
		if (type != null && Arrays.asList(supportedTypes).contains(type.toLowerCase(Locale.ROOT))) {
			return new MicroPlayer(datasource);
		} else {
			return new BasePlayer();
		}
	}

	public static String[] getSupportedContentTypes(String protocol) {
		if (protocol == null) {
			return merge(PLAYBACK_CONTENT_TYPES,
					CAPTURE_AUDIO_CONTENT_TYPES, CAPTURE_VIDEO_CONTENT_TYPES);
		}
		if (protocol.equalsIgnoreCase("device")) {
			return merge(MIDI_CONTENT_TYPES, TONE_CONTENT_TYPES);
		}
		if (protocol.equalsIgnoreCase("capture")) {
			return merge(CAPTURE_AUDIO_CONTENT_TYPES, CAPTURE_VIDEO_CONTENT_TYPES);
		}
		for (String supportedProtocol : FILE_PROTOCOLS) {
			if (protocol.equalsIgnoreCase(supportedProtocol)) {
				return PLAYBACK_CONTENT_TYPES.clone();
			}
		}
		return new String[0];
	}

	public static String[] getSupportedProtocols(String contentType) {
		if (contentType == null) {
			return PROTOCOLS.clone();
		}
		boolean playback = contains(PLAYBACK_CONTENT_TYPES, contentType);
		if (contains(MIDI_CONTENT_TYPES, contentType) || contains(TONE_CONTENT_TYPES, contentType)) {
			return merge(DEVICE_PROTOCOLS, FILE_PROTOCOLS);
		}
		if (contains(CAPTURE_AUDIO_CONTENT_TYPES, contentType)
				|| contains(CAPTURE_VIDEO_CONTENT_TYPES, contentType)) {
			return playback ? merge(FILE_PROTOCOLS, CAPTURE_PROTOCOLS) : CAPTURE_PROTOCOLS.clone();
		}
		if (playback) {
			return FILE_PROTOCOLS.clone();
		}
		return new String[0];
	}

	private static boolean contains(String[] values, String value) {
		for (String supportedValue : values) {
			if (supportedValue.equalsIgnoreCase(value)) {
				return true;
			}
		}
		return false;
	}

	private static String[] merge(String[]... groups) {
		LinkedHashSet<String> values = new LinkedHashSet<>();
		for (String[] group : groups) {
			values.addAll(Arrays.asList(group));
		}
		return values.toArray(new String[0]);
	}

	public static TimeBase getSystemTimeBase() {
		return DEFAULT_TIMEBASE;
	}

	public synchronized static void playTone(int note, int duration, int volume)
			throws MediaException {
		ToneManager.getInstance().playTone(note, duration, volume);
	}

	static {
		SynthPluginFactory.loadPlugins(PLUGINS);
	}
}
