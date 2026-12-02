# ArigatoMe

**ArigatoMe** is a J2ME (Java ME) emulator for Android that turns your phone into a classic feature phone. It runs `.jar` / `.jad` games and apps, and wraps them in a complete phone-style interface: home screen, menus, keypad, themes and built-in apps.

> ArigatoMe is based on **[J2ME-Loader](https://github.com/nikita36078/J2ME-Loader)** by Nikita Shakarun (itself a fork of [J2meLoader](https://github.com/NaikSoftware/J2meLoader)), and builds on the work of [woesss](https://github.com/woesss) ([JL-Mod](https://github.com/woesss/JL-Mod)) for Mascot Capsule 3D, soundbanks and many other improvements. All credit for the emulator core goes to them. It is licensed under the Apache License 2.0, like the original.

System requirements: Android 5.0+

## Features

### Phone experience
- Full virtual phone: home screen with clock, favourites and movable widgets, a 15-item main menu you can sort and rearrange, soft keys and a keypad.
- Choose the phone chassis/skin and brand (Nokia, Sony Ericsson, Samsung), light or dark look, wallpapers and a custom wallpaper.
- Keypad styles: classic T9 keypad or gamepad (analog stick and face buttons), a full-width landscape gamepad overlay, adjustable keypad size, opacity, left/right-handed layout and a layout editor with saved layouts per game.
- Slide the keypad away for full-screen play and slide it back with a tap or swipe.

### Themes
- Built-in **Nokia Series 40 `.nth` themes** (20 included) that restyle the whole phone: wallpaper, menus, lists, highlights, soft keys, menu icons and the startup sound. They also apply to the in-game menus.
- Import your own `.nth` themes, one by one or many at once from a `.zip`.

### Games and apps
- Install `.jar` / `.jad` files, or install many `.jar` files at once from a `.zip` in the Files app.
- Game list as grid or list with icons, play statistics, back up / restore / share saves.
- Per-game settings for scaling, rotation, frame limit, battery saver and speed (slow-down and fast-forward).
- In-game 3-bar menu: screenshot, keypad type, screen layout, rotation and Game tools. Screen recording is built in.
- **HD resolution** (2x / 3x internal resolution) for 2D and Micro3D games, plus sprite upscaling filters.
- Mascot Capsule 3D, M3G, Nokia and many vendor APIs, Bluetooth stubs, multi-MIDlet suites.
- Runs everything in a single process; closing a game only closes that game, and crashes are contained.

### Built-in apps
Camera (photo, burst, timer, effects, video), gallery with pinch-zoom, music player, files, calculator, alarm, stopwatch and timer, voice recorder, contacts and SMS, memo and calendar.

## Building
The project builds with Gradle (`./gradlew assembleOpenRelease`) and through the included GitHub Actions workflow.

## Compatibility and tips
 - Enabling filtering in some cases can greatly reduce performance. Disable this option if a game is too slow.
 - Image flickering can be fixed by enabling the "Immediate processing mode" option.
 - HD resolution is not supported for M3G / Nokia 3D / OpenGL games; leave it Off for those.
 - Lists of tested games are kept by the original project: [touchscreen](https://github.com/nikita36078/J2ME-Loader/wiki/List-of-Tested-Java-Games-(Touchscreen)), [non-touchscreen](https://github.com/nikita36078/J2ME-Loader/wiki/List-of-Tested-Java-Games-(Non-Touchscreen)), [games with bugs](https://github.com/nikita36078/J2ME-Loader/wiki/List-of-Java-Games-with-Bugs).

## Screenshots

<img src="/screenshots/screen.jpg" width="288" height="512"> <img src="/screenshots/screen2.jpg" width="288" height="512">
<img src="/screenshots/screen3.jpg" width="288" height="512"> <img src="/screenshots/screen4.jpg" width="288" height="512">

## License
> Based on J2ME-Loader. Copyright 2017-2026 Nikita Shakarun and contributors.
> Licensed under the [Apache License, Version 2.0.](http://www.apache.org/licenses/LICENSE-2.0)  
> (See the [LICENSE](LICENSE) file for the whole license text.)
