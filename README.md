# J2ME Loader (Kotlin & Jetpack Compose)

A modern Android rewrite of **J2ME-Loader** built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore Preferences.

## Features

- **MIDlet Library**: Import `.JAR`, `.JAD`, and `.KJX` packages via Android's zero-permission Storage Access Framework (`OpenMultipleDocuments`) with real `META-INF/MANIFEST.MF` / JAD parsing, icon extraction, and archive asset inspection.
- **Organization**: Grid/List layout toggle, folders (create, rename, delete, move apps), live search, sorting (name, vendor, install order, ascending/descending), and multi-select bulk actions.
- **Per-App Configuration & Profiles**: Configure screen resolution with presets and aspect swap, scaling mode, gravity, orientation, background color, FPS limit, graphics mode, font sizes, charset encoding, `system.props`, virtual keypad layout/shape/opacity/colors, and device key-code mappings (Default, Siemens, Motorola, Nokia E62, Custom). Save and apply reusable profiles.
- **Interactive Runner & Keypad Stage**: Displays the scaled virtual screen stage with a live FPS counter, parsed descriptor/JAR inspection summary, customizable on-screen MIDP keypad overlay with haptic feedback, and live translated MIDP key-event log.
- **Settings & Backup/Restore**: Theme switcher (System, Light, Dark) with optional OLED pure-black mode, runner/control preferences, open-source licenses viewer, and full ZIP backup export/import of installed files, configs, profiles, and Room database records.

## Architecture & Build

- Kotlin + Jetpack Compose + Material 3
- Room database (`apps`, `folders`) & DataStore Preferences
- Gradle Kotlin DSL (`compileSdk = 36`, `minSdk = 24`, JDK 21)

## Limitations

- The external `:dexlib` bytecode converter submodule and native C++ NDK libraries (`libm3g`, `libsonivox`, `libtsf`) were not included in the imported repository, so executing compiled MIDlet bytecode/3D/MIDI audio is omitted; the runner currently operates in **Inspector & Interactive Keypad Mode** using real JAR metadata, assets, scaling, FPS overlay, and MIDP key mapping.
- Legacy storage permissions (`WRITE_EXTERNAL_STORAGE`), camera, audio recording, location, Bluetooth, and document provider stubs were omitted in favor of app-private storage and zero-permission SAF file pickers.

## License

Licensed under the Apache License, Version 2.0. See `LICENSE` for details.
