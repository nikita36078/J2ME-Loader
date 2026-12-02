# arigatoMe

A fork of J2ME Loader (GPL-3.0 / Apache-2.0 parts, see LICENSE) that plays J2ME .jar games on Android.

Changes from upstream:
- Renamed to arigatoMe, new package id `com.arigatome.app`, new original icon/colors
- Fully offline: INTERNET permission removed, cleartext traffic off, crash upload disabled, http(s) JAD links removed
- Settings grouped into Appearance / Display / Behavior / Phones & storage
- GitHub Actions workflow builds an installable APK

Because this is a fork, the source must stay available under the same license, and the original copyright notices must be kept.

## Build the APK
1. Create a new GitHub repository and push this folder to it.
2. Open the Actions tab, run "Build arigatoMe APK".
3. Download the `arigatoMe-apk` artifact when it finishes.
(Or open the folder in Android Studio and build the `openRelease` variant.)
