# Mokia Nostalgia (Series 40 Edition)

A nostalgic **Mokia Series 40** handheld interface for inspecting, configuring, and organizing J2ME `.JAR` / `.JAD` MIDlets in Kotlin, Jetpack Compose, Room, and DataStore (`com.mokianostalgia.s40`, separate from the original J2ME Loader).

## Features

- **Mokia S40 Shell & Physical Keypad**: Glossy Black / Cyan Blue candybar body, S40 status bar, wave wallpaper, haptic-feedback T9 & 8-way sliding D-Pad, optional CRT simulation, and bilingual Vietnamese / English UI.
- **MIDlet Library**: Import `.JAR`, `.JAD`, and `.KJX` packages via Android's zero-permission Storage Access Framework (`OpenMultipleDocuments`) with real `META-INF/MANIFEST.MF` / JAD parsing, icon extraction, and archive asset inspection.
- **Organization**: S40 3×3 Grid & List layout toggle, folders (create, rename, delete, move apps), live search, sorting, and multi-select bulk actions.
- **Per-App Configuration & Profiles**: Fully controllable via physical D-Pad and numeric keys (`1–5` section jumps, `◀ ▶` tuning, `Call` to Save & Start) — resolution, scaling, gravity, orientation, background color, FPS limit, fonts, charset encoding, `system.props`, and device key-code mappings.
- **ZIP Backup/Restore & GitHub Actions APK**: Export/import complete backups as ZIP archives, and build signed `debug` / `release` APKs via `.github/workflows/build-apk.yml`.

## Architecture & Build

- Kotlin + Jetpack Compose + Material 3
- Room database (`apps`, `folders`) & DataStore Preferences
- Gradle Kotlin DSL (`compileSdk = 36`, `minSdk = 24`, JDK 21)

## Limitations

- The external `:dexlib` bytecode converter submodule and native C++ NDK libraries (`libm3g`, `libsonivox`, `libtsf`) were not included in the imported repository, so executing compiled MIDlet bytecode/3D/MIDI audio is omitted; the runner currently operates in **Inspector & Interactive Keypad Mode** using real JAR metadata, assets, scaling, FPS overlay, and MIDP key mapping.
- Legacy storage permissions (`WRITE_EXTERNAL_STORAGE`), camera, audio recording, location, Bluetooth, and document provider stubs were omitted in favor of app-private storage and zero-permission SAF file pickers.

## License

Licensed under the Apache License, Version 2.0. See `LICENSE` for details.
