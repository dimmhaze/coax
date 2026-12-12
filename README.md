# Daze

A music player for YouTube Music with an Apple Music–style interface, offline downloads, lyrics, Listen Together parties and device-to-device control. Daze is a fork of [BitChord](https://github.com/kushagrasinghx/BitChord).

## Features

- YouTube Music browsing, search, library and account sign-in
- Downloads with tagged files and cover art, synced between paired devices on the same network
- Synced and word-by-word lyrics, Automix transitions, Dolby Atmos and lossless playback where available
- Listen Together parties and remote control of paired devices, also across networks through the `daze.icu` relay
- `daze.icu/open/…` links that open songs, albums, artists and playlists in the app

## Platforms

| Platform | Status |
|---|---|
| Android phones and tablets | Supported |
| Android TV / Google TV | Supported |
| Windows, macOS, Linux | Early foundation: a Compose Desktop window built on the shared UI module, packaging configured. No playback yet. |

## Repository

```
app/
  shared/          Kotlin Multiplatform code for Android and desktop (models, networking, lyrics, playback logic)
    ui/            Shared Compose UI: components, theme, player, icons, resources
    android/       Android library with everything the phone and TV apps share (playback, downloads, screens, native code)
    desktop/       Desktop app code, one module for all three systems
  android/
    mobile/        Phone and tablet app shell
    tv/            TV app: TV screens on top of the shared Android library
  desktop/
    macos/ windows/ linux/   Per-system packaging resources
core/
  relay/           Cloudflare Worker that relays device-to-device calls (link.daze.icu)
  native/          C++ audio analysis, loop mixing, FFmpeg and ONNX Runtime build scripts
  gradlew          Gradle wrapper (run from the repository root)
third-party-licenses/   Upstream attribution and license texts
```

## Building

Requirements: JDK 17 or newer, the Android SDK with NDK 28.2 and CMake 3.22.1 (Android only), Node.js 22 (relay only).

Run Gradle from the repository root:

```
core/gradlew :mobile:assembleDevDebug
core/gradlew :tv:assembleDevDebug
core/gradlew :desktop:run
core/gradlew :desktop:packageDistributionForCurrentOS
```

Tests:

```
core/gradlew :sharedAndroid:testDebugUnitTest :tv:testDevDebugUnitTest :shared:jvmTest :sharedUi:jvmTest
```

Release builds read signing details from `keystore.properties` (see `keystore.properties.example`). Without an Android SDK only the desktop module is configured.

Relay:

```
cd core/relay
npm ci
npm run check
npm run deploy
```

Desktop packages are built on the system they target; macOS Apple Silicon and Intel packages come from the matching runner (see `.github/workflows/ci.yml`).

## Credits and licenses

Daze is built on BitChord by Kushagra Singh and its contributors, licensed under the GNU GPL v3.0. Bundled code, models, fonts and libraries are listed with their licenses in [`third-party-licenses/`](third-party-licenses/NOTICE.txt).

Daze is licensed under the [GNU General Public License v3.0](LICENSE). Maintained by [night](https://github.com/syrrnight).
