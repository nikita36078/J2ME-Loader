# J2ME Loader

A native Android J2ME MIDlet suite manager, configuration studio, virtual keypad layout editor, and interactive MIDP 2.0 Canvas runner built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

## Features
- **MIDlet Installer & Library**: Install `.jar`, `.jad`, and `.kjx` packages individually, in batch, or from remote JAD URLs, with version detection, search, sorting, Grid/List toggle, renaming, reinstalling, pinned shortcuts, and RMS data management.
- **Per-App & Profile Configuration**: Configure virtual screen dimensions, aspect-ratio lock, custom resolution presets, orientation, scaling, gravity, background color, shaders, soundbanks, MIDP fonts, system properties, and reusable device profiles.
- **Virtual & Hardware Input**: Customize 21 MIDP key codes, bind hardware keyboard/gamepad controls, and visually drag-to-snap or scale-group virtual keypad layouts across 7 built-in presets (`VirtualKeyboardLayout` v3 binary format).
- **Backup & Restore**: Export and import full portable ZIP archives containing installed MIDlets, RMS data, configurations, profiles, shaders, and soundbanks.
- **Interactive MIDP Canvas Runner**: Displays scaled virtual screen bounds, inspects package resources and sprites, dispatches virtual/hardware keypad and touch events, supports FPS counter/limiting, and saves screenshots.
