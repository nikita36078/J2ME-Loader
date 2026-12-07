/*
 *  Copyright 2018 Nikita Shakarun
 *  Copyright 2021 Yury Kharchenko
 *  Copyright 2023 Cansor
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package javax.microedition.lcdui.keyboard;

import android.util.SparseIntArray;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.collection.SparseArrayCompat;

import ru.playsoftware.j2meloader.config.ProfileModel;

import static javax.microedition.lcdui.Canvas.*;

public class KeyMapper {
	public static final int KEY_OPTIONS_MENU = 0;
	public static final int SE_KEY_SPECIAL_GAMING_A = -13;
	public static final int SE_KEY_SPECIAL_GAMING_B = -14;

	public static final int AXIS_RIGHT_STICK_UP = -101;
	public static final int AXIS_RIGHT_STICK_DOWN = -102;
	public static final int AXIS_RIGHT_STICK_LEFT = -103;
	public static final int AXIS_RIGHT_STICK_RIGHT = -104;
	public static final int AXIS_LEFT_TRIGGER = -105;
	public static final int AXIS_RIGHT_TRIGGER = -106;
	public static final int AXIS_LEFT_STICK_UP = -107;
	public static final int AXIS_LEFT_STICK_DOWN = -108;
	public static final int AXIS_LEFT_STICK_LEFT = -109;
	public static final int AXIS_LEFT_STICK_RIGHT = -110;

	public static final int STICK_UP = 1;
	public static final int STICK_DOWN = 2;
	public static final int STICK_LEFT = 4;
	public static final int STICK_RIGHT = 8;
	public static final int TRIGGER_LEFT = 16;
	public static final int TRIGGER_RIGHT = 32;
	public static final int LEFT_STICK_UP = 64;
	public static final int LEFT_STICK_DOWN = 128;
	public static final int LEFT_STICK_LEFT = 256;
	public static final int LEFT_STICK_RIGHT = 512;

	private static final int[] AXIS_KEY_CODES = {
			AXIS_RIGHT_STICK_UP, AXIS_RIGHT_STICK_DOWN,
			AXIS_RIGHT_STICK_LEFT, AXIS_RIGHT_STICK_RIGHT,
			AXIS_LEFT_TRIGGER, AXIS_RIGHT_TRIGGER,
			AXIS_LEFT_STICK_UP, AXIS_LEFT_STICK_DOWN,
			AXIS_LEFT_STICK_LEFT, AXIS_LEFT_STICK_RIGHT
	};

	private static final float STICK_THRESHOLD = 0.5f;
	private static final float TRIGGER_THRESHOLD = 0.5f;

	private static final int DEFAULT_LAYOUT = 0;
	private static final int SIEMENS_LAYOUT = 1;
	private static final int MOTOROLA_LAYOUT = 2;
	public static final int CUSTOM_LAYOUT = 3;
	private static final int NOKIA_E62_LAYOUT = 4;

	private static final int SIEMENS_KEY_UP = -59;
	private static final int SIEMENS_KEY_DOWN = -60;
	private static final int SIEMENS_KEY_LEFT = -61;
	private static final int SIEMENS_KEY_RIGHT = -62;
	private static final int SIEMENS_KEY_SOFT_LEFT = -1;
	private static final int SIEMENS_KEY_SOFT_RIGHT = -4;
	private static final int MOTOROLA_KEY_UP = -1;
	private static final int MOTOROLA_KEY_DOWN = -6;
	private static final int MOTOROLA_KEY_LEFT = -2;
	private static final int MOTOROLA_KEY_RIGHT = -5;
	private static final int MOTOROLA_KEY_FIRE = -20;
	private static final int MOTOROLA_KEY_SOFT_LEFT = -21;
	private static final int MOTOROLA_KEY_SOFT_RIGHT = -22;
	private static final int NOKIA_E62_KEY_NUM0 = 109;
	private static final int NOKIA_E62_KEY_NUM1 = 114;
	private static final int NOKIA_E62_KEY_NUM2 = 116;
	private static final int NOKIA_E62_KEY_NUM3 = 121;
	private static final int NOKIA_E62_KEY_NUM4 = 102;
	private static final int NOKIA_E62_KEY_NUM5 = 103;
	private static final int NOKIA_E62_KEY_NUM6 = 104;
	private static final int NOKIA_E62_KEY_NUM7 = 118;
	private static final int NOKIA_E62_KEY_NUM8 = 98;
	private static final int NOKIA_E62_KEY_NUM9 = 110;
	private static final int NOKIA_E62_KEY_STAR = 117;
	private static final int NOKIA_E62_KEY_POUND = 106;

	private static final SparseArrayCompat<String> keyCodeToKeyName = new SparseArrayCompat<>();
	private static final SparseIntArray keyCodeToCustom = new SparseIntArray();
	private static final SparseIntArray keyCodeToGameAction = new SparseIntArray();
	private static final SparseIntArray gameActionToKeyCode = new SparseIntArray();
	private static SparseIntArray androidToMIDP;
	private static int layoutType;
	private static boolean keyphoneMode;

	static {
		keyCodeToGameAction.put(KEY_NUM0, 0);
		keyCodeToGameAction.put(KEY_NUM1, 0);
		keyCodeToGameAction.put(KEY_NUM2, UP);
		keyCodeToGameAction.put(KEY_NUM3, 0);
		keyCodeToGameAction.put(KEY_NUM4, LEFT);
		keyCodeToGameAction.put(KEY_NUM5, FIRE);
		keyCodeToGameAction.put(KEY_NUM6, RIGHT);
		keyCodeToGameAction.put(KEY_NUM7, GAME_A);
		keyCodeToGameAction.put(KEY_NUM8, DOWN);
		keyCodeToGameAction.put(KEY_NUM9, GAME_B);
		keyCodeToGameAction.put(KEY_STAR, GAME_C);
		keyCodeToGameAction.put(KEY_POUND, GAME_D);
		mapKeyCode(KEY_UP, UP, "UP");
		mapKeyCode(KEY_DOWN, DOWN, "DOWN");
		mapKeyCode(KEY_LEFT, LEFT, "LEFT");
		mapKeyCode(KEY_RIGHT, RIGHT, "RIGHT");
		mapKeyCode(KEY_FIRE, FIRE, "SELECT");
		mapKeyCode(KEY_SOFT_LEFT, 0, "SOFT1");
		mapKeyCode(KEY_SOFT_RIGHT, 0, "SOFT2");
		mapKeyCode(KEY_CLEAR, 0, "CLEAR");
		mapKeyCode(KEY_SEND, 0, "SEND");
		mapKeyCode(KEY_END, 0, "END");

		mapGameAction(UP, KEY_UP);
		mapGameAction(LEFT, KEY_LEFT);
		mapGameAction(RIGHT, KEY_RIGHT);
		mapGameAction(DOWN, KEY_DOWN);
		mapGameAction(FIRE, KEY_FIRE);
		mapGameAction(GAME_A, KEY_NUM7);
		mapGameAction(GAME_B, KEY_NUM9);
		mapGameAction(GAME_C, KEY_STAR);
		mapGameAction(GAME_D, KEY_POUND);
	}

	private static void remapKeys(ProfileModel params) {
		keyCodeToCustom.clear();
		if (layoutType == SIEMENS_LAYOUT) {
			keyCodeToCustom.put(KEY_LEFT, SIEMENS_KEY_LEFT);
			keyCodeToCustom.put(KEY_RIGHT, SIEMENS_KEY_RIGHT);
			keyCodeToCustom.put(KEY_UP, SIEMENS_KEY_UP);
			keyCodeToCustom.put(KEY_DOWN, SIEMENS_KEY_DOWN);
			keyCodeToCustom.put(KEY_SOFT_LEFT, SIEMENS_KEY_SOFT_LEFT);
			keyCodeToCustom.put(KEY_SOFT_RIGHT, SIEMENS_KEY_SOFT_RIGHT);

			mapGameAction(LEFT, SIEMENS_KEY_LEFT);
			mapGameAction(RIGHT, SIEMENS_KEY_RIGHT);
			mapGameAction(UP, SIEMENS_KEY_UP);
			mapGameAction(DOWN, SIEMENS_KEY_DOWN);

			mapKeyCode(SIEMENS_KEY_UP, UP, "UP");
			mapKeyCode(SIEMENS_KEY_DOWN, DOWN, "DOWN");
			mapKeyCode(SIEMENS_KEY_LEFT, LEFT, "LEFT");
			mapKeyCode(SIEMENS_KEY_RIGHT, RIGHT, "RIGHT");
			mapKeyCode(SIEMENS_KEY_SOFT_LEFT, 0, "SOFT1");
			mapKeyCode(SIEMENS_KEY_SOFT_RIGHT, 0, "SOFT2");
		} else if (layoutType == MOTOROLA_LAYOUT) {
			keyCodeToCustom.put(KEY_UP, MOTOROLA_KEY_UP);
			keyCodeToCustom.put(KEY_DOWN, MOTOROLA_KEY_DOWN);
			keyCodeToCustom.put(KEY_LEFT, MOTOROLA_KEY_LEFT);
			keyCodeToCustom.put(KEY_RIGHT, MOTOROLA_KEY_RIGHT);
			keyCodeToCustom.put(KEY_FIRE, MOTOROLA_KEY_FIRE);
			keyCodeToCustom.put(KEY_SOFT_LEFT, MOTOROLA_KEY_SOFT_LEFT);
			keyCodeToCustom.put(KEY_SOFT_RIGHT, MOTOROLA_KEY_SOFT_RIGHT);

			mapGameAction(LEFT, MOTOROLA_KEY_LEFT);
			mapGameAction(RIGHT, MOTOROLA_KEY_RIGHT);
			mapGameAction(UP, MOTOROLA_KEY_UP);
			mapGameAction(DOWN, MOTOROLA_KEY_DOWN);
			mapGameAction(FIRE, MOTOROLA_KEY_FIRE);

			mapKeyCode(MOTOROLA_KEY_UP, UP, "UP");
			mapKeyCode(MOTOROLA_KEY_DOWN, DOWN, "DOWN");
			mapKeyCode(MOTOROLA_KEY_LEFT, LEFT, "LEFT");
			mapKeyCode(MOTOROLA_KEY_RIGHT, RIGHT, "RIGHT");
			mapKeyCode(MOTOROLA_KEY_FIRE, FIRE, "SELECT");
			mapKeyCode(MOTOROLA_KEY_SOFT_LEFT, 0, "SOFT1");
			mapKeyCode(MOTOROLA_KEY_SOFT_RIGHT, 0, "SOFT2");
		} else if (layoutType == NOKIA_E62_LAYOUT) {
			keyCodeToCustom.put(KEY_NUM0, NOKIA_E62_KEY_NUM0);
			keyCodeToCustom.put(KEY_NUM1, NOKIA_E62_KEY_NUM1);
			keyCodeToCustom.put(KEY_NUM2, NOKIA_E62_KEY_NUM2);
			keyCodeToCustom.put(KEY_NUM3, NOKIA_E62_KEY_NUM3);
			keyCodeToCustom.put(KEY_NUM4, NOKIA_E62_KEY_NUM4);
			keyCodeToCustom.put(KEY_NUM5, NOKIA_E62_KEY_NUM5);
			keyCodeToCustom.put(KEY_NUM6, NOKIA_E62_KEY_NUM6);
			keyCodeToCustom.put(KEY_NUM7, NOKIA_E62_KEY_NUM7);
			keyCodeToCustom.put(KEY_NUM8, NOKIA_E62_KEY_NUM8);
			keyCodeToCustom.put(KEY_NUM9, NOKIA_E62_KEY_NUM9);
			keyCodeToCustom.put(KEY_STAR, NOKIA_E62_KEY_STAR);
			keyCodeToCustom.put(KEY_POUND, NOKIA_E62_KEY_POUND);
		} else if (layoutType == CUSTOM_LAYOUT) {
			SparseIntArray customKeys = params.keyCodeMap;
			if (customKeys == null) {
				return;
			}
			for (int i = 0, size = customKeys.size(); i < size; i++) {
				int defaultKeyCode = customKeys.keyAt(i);
				int keyCode = customKeys.valueAt(i);
				if (defaultKeyCode == keyCode) {
					continue;
				}
				keyCodeToCustom.put(defaultKeyCode, keyCode);
				String name = getKeyName(defaultKeyCode);
				if (name != null) {
					keyCodeToKeyName.put(keyCode, name);
				}
				int gameAction = keyCodeToGameAction.get(defaultKeyCode, 0);
				if (gameAction != 0) {
					keyCodeToGameAction.put(keyCode, gameAction);
					if (gameActionToKeyCode.get(gameAction, 0) == defaultKeyCode) {
						gameActionToKeyCode.put(gameAction, keyCode);
					}
				}
			}
		}
	}

	private static void mapKeyCode(int midpKeyCode, int gameAction, String keyName) {
		keyCodeToGameAction.put(midpKeyCode, gameAction);
		keyCodeToKeyName.put(midpKeyCode, keyName);
	}

	private static void mapGameAction(int gameAction, int keyCode) {
		gameActionToKeyCode.put(gameAction, keyCode);
	}

	public static int convertAndroidKeyCode(int keyCode, KeyEvent event) {
		if (!event.isShiftPressed()) {
			int map = androidToMIDP.get(keyCode, 0);
			if (map != 0) {
				return map;
			}
		}
		// TODO: 27.06.2021 ignored ascent char combination
		return event.getUnicodeChar() & KeyCharacterMap.COMBINING_ACCENT_MASK;
	}

	public static int convertAndroidKeyCode(int keyCode) {
		return androidToMIDP.get(keyCode, 0);
	}

	public static boolean isGamepadEvent(MotionEvent event) {
		return event.isFromSource(InputDevice.SOURCE_JOYSTICK);
	}

	public static int getRightStickMask(MotionEvent event) {
		InputDevice device = event.getDevice();
		int source = event.getSource();
		int axisX = MotionEvent.AXIS_RX;
		int axisY = MotionEvent.AXIS_RY;
		if (device != null && !hasMotionRange(device, source, axisX)) {
			// Some controllers report the right stick as Z/RZ
			axisX = MotionEvent.AXIS_Z;
			axisY = MotionEvent.AXIS_RZ;
		}
		return makeDirectionMask(event.getAxisValue(axisX), event.getAxisValue(axisY),
				STICK_UP, STICK_DOWN, STICK_LEFT, STICK_RIGHT);
	}

	public static int getLeftStickMask(MotionEvent event) {
		return makeDirectionMask(event.getAxisValue(MotionEvent.AXIS_X),
				event.getAxisValue(MotionEvent.AXIS_Y),
				LEFT_STICK_UP, LEFT_STICK_DOWN, LEFT_STICK_LEFT, LEFT_STICK_RIGHT);
	}
	public static int getRightStickDirection(MotionEvent event) {
		return getDirection(getRightStickMask(event));
	}

	public static int getLeftStickDirection(MotionEvent event) {
		return getDirection(getLeftStickMask(event));
	}

	public static int getTriggerMask(MotionEvent event) {
		int mask = 0;
		if (isTriggerPressed(event, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE)) {
			mask |= TRIGGER_LEFT;
		}
		if (isTriggerPressed(event, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)) {
			mask |= TRIGGER_RIGHT;
		}
		return mask;
	}

	public static int getTriggerDirection(MotionEvent event) {
		return getDirection(getTriggerMask(event));
	}

	public static int getDirection(int mask) {
		if (mask == 0) {
			return 0;
		}
		int index = Integer.numberOfTrailingZeros(Integer.lowestOneBit(mask));
		return index < AXIS_KEY_CODES.length ? AXIS_KEY_CODES[index] : 0;
	}

	public static int getAxisKeyCount() {
		return AXIS_KEY_CODES.length;
	}

	public static int getAxisKeyCode(int index) {
		return AXIS_KEY_CODES[index];
	}

	private static boolean isTriggerPressed(MotionEvent event, int primaryAxis, int fallbackAxis) {
		int axis = hasMotionRange(event, primaryAxis) ? primaryAxis : fallbackAxis;
		return hasMotionRange(event, axis)
				&& event.getAxisValue(axis) >= TRIGGER_THRESHOLD;
	}

	private static boolean hasMotionRange(MotionEvent event, int axis) {
		InputDevice device = event.getDevice();
		if (device == null) {
			return false;
		}
		int source = event.getSource();
		InputDevice.MotionRange range = device.getMotionRange(axis, source);
		if (range == null) {
			range = device.getMotionRange(axis);
		}
		return range != null && range.getMax() > range.getMin();
	}

	private static boolean hasMotionRange(InputDevice device, int source, int axis) {
		InputDevice.MotionRange range = device.getMotionRange(axis, source);
		if (range == null) {
			range = device.getMotionRange(axis);
		}
		return range != null && range.getMax() > range.getMin();
	}

	private static int makeDirectionMask(float x, float y, int up, int down, int left, int right) {
		int mask = 0;
		if (y <= -STICK_THRESHOLD) {
			mask |= up;
		} else if (y >= STICK_THRESHOLD) {
			mask |= down;
		}
		if (x <= -STICK_THRESHOLD) {
			mask |= left;
		} else if (x >= STICK_THRESHOLD) {
			mask |= right;
		}
		return mask;
	}

	public static int convertKeyCode(int keyCode) {
		if (layoutType == DEFAULT_LAYOUT) {
			return keyCode;
		}
		return keyCodeToCustom.get(keyCode, keyCode);
	}

	public static void setKeyphoneMode(boolean enabled) {
		keyphoneMode = enabled;
	}

	public static void setKeyMapping(ProfileModel params) {
		layoutType = params.keyCodesLayout;
		SparseIntArray map = getDefaultKeyMap();
		SparseIntArray customKeyMap = params.keyMappings;

		// Temporary mapping for left stick
		map.put(AXIS_LEFT_STICK_LEFT, KEY_LEFT);
		map.put(AXIS_LEFT_STICK_RIGHT, KEY_RIGHT);
		map.put(AXIS_LEFT_STICK_UP, KEY_UP);
		map.put(AXIS_LEFT_STICK_DOWN, KEY_DOWN);
		if (customKeyMap != null) {
			for (int i = 0, size = customKeyMap.size(); i < size; i++) {
				map.put(customKeyMap.keyAt(i), customKeyMap.valueAt(i));
			}
		}
		if (keyphoneMode) {
			if (map.get(KeyEvent.KEYCODE_DPAD_CENTER, 0) == 0) {
				map.put(KeyEvent.KEYCODE_DPAD_CENTER, KEY_FIRE);
			}
		}
		androidToMIDP = map;
		remapKeys(params);
	}

	public static int getKeyCode(int gameAction) {
		return gameActionToKeyCode.get(gameAction, Integer.MAX_VALUE);
	}

	public static int getGameAction(int keyCode) {
		return keyCodeToGameAction.get(keyCode, 0);
	}

	public static String getKeyName(int keyCode) {
		String name = keyCodeToKeyName.get(keyCode);
		if (name == null) {
			if (Character.isValidCodePoint(keyCode)) {
				name = new String(Character.toChars(keyCode));
			}
		}
		return name;
	}

	public static SparseIntArray getDefaultKeyMap() {
		SparseIntArray map = new SparseIntArray();
		map.append(KeyEvent.KEYCODE_SOFT_LEFT, KEY_SOFT_LEFT);
		map.append(KeyEvent.KEYCODE_SOFT_RIGHT, KEY_SOFT_RIGHT);
		map.append(KeyEvent.KEYCODE_BACK, KEY_OPTIONS_MENU);
		map.append(KeyEvent.KEYCODE_CALL, KEY_SEND);
		map.append(KeyEvent.KEYCODE_ENDCALL, KEY_END);
		map.append(KeyEvent.KEYCODE_0, KEY_NUM0);
		map.append(KeyEvent.KEYCODE_1, KEY_NUM1);
		map.append(KeyEvent.KEYCODE_2, KEY_NUM2);
		map.append(KeyEvent.KEYCODE_3, KEY_NUM3);
		map.append(KeyEvent.KEYCODE_4, KEY_NUM4);
		map.append(KeyEvent.KEYCODE_5, KEY_NUM5);
		map.append(KeyEvent.KEYCODE_6, KEY_NUM6);
		map.append(KeyEvent.KEYCODE_7, KEY_NUM7);
		map.append(KeyEvent.KEYCODE_8, KEY_NUM8);
		map.append(KeyEvent.KEYCODE_9, KEY_NUM9);
		map.append(KeyEvent.KEYCODE_STAR, KEY_STAR);
		map.append(KeyEvent.KEYCODE_POUND, KEY_POUND);
		map.append(KeyEvent.KEYCODE_DPAD_UP, KEY_UP);
		map.append(KeyEvent.KEYCODE_DPAD_DOWN, KEY_DOWN);
		map.append(KeyEvent.KEYCODE_DPAD_LEFT, KEY_LEFT);
		map.append(KeyEvent.KEYCODE_DPAD_RIGHT, KEY_RIGHT);
		map.append(KeyEvent.KEYCODE_ENTER, KEY_FIRE);
		map.append(KeyEvent.KEYCODE_DEL, KEY_CLEAR);
		return map;
	}
}
