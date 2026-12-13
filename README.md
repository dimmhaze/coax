<div align="center">

<br/>

<img src="https://raw.githubusercontent.com/stillrever/daze/main/app/shared/android/src/main/assets/Logo.svg" alt="Daze app icon" width="144" />

# Daze

### A YouTube Music client for Android, Android TV, Windows, macOS and Linux.

<br/>

[![Downloads](https://img.shields.io/github/downloads/stillrever/daze/total?style=for-the-badge&label=downloads&logo=github&logoColor=white&labelColor=211E30&color=303241)](https://github.com/stillrever/daze/releases)
[![Stars](https://img.shields.io/github/stars/stillrever/daze?style=for-the-badge&label=stars&logo=github&logoColor=white&labelColor=211E30&color=303241)](https://github.com/stillrever/daze/stargazers)
[![Forks](https://img.shields.io/github/forks/stillrever/daze?style=for-the-badge&label=forks&logo=git&logoColor=white&labelColor=211E30&color=303241)](https://github.com/stillrever/daze/network/members)
[![Release](https://img.shields.io/github/v/release/stillrever/daze?style=for-the-badge&label=release&logo=github&logoColor=white&labelColor=211E30&color=303241)](https://github.com/stillrever/daze/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-303241?style=for-the-badge&logo=android&logoColor=white&labelColor=211E30)](https://github.com/stillrever/daze/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/stillrever/daze/ci.yml?branch=main&style=for-the-badge&label=build&labelColor=211E30&color=303241)](https://github.com/stillrever/daze/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/stillrever/daze?style=for-the-badge&label=license&labelColor=211E30&color=303241)](LICENSE)

<br/>

[![Website](https://img.shields.io/badge/online-visit%20daze.icu-303241?style=for-the-badge&logo=googlechrome&logoColor=white&labelColor=211E30)](https://daze.icu/)
[![Android](https://img.shields.io/badge/Android-download%20APK-303241?style=for-the-badge&logo=android&logoColor=white&labelColor=211E30)](https://github.com/stillrever/daze/releases/latest)
[![Android TV](https://img.shields.io/badge/Android%20TV-download%20APK-303241?style=for-the-badge&logo=android&logoColor=white&labelColor=211E30)](https://github.com/stillrever/daze/releases/latest)
[![Desktop](https://img.shields.io/badge/Desktop-download%20builds-303241?style=for-the-badge&logo=windows&logoColor=white&labelColor=211E30)](https://github.com/stillrever/daze/releases/latest)
[![Issues](https://img.shields.io/badge/feedback-view%20issues-303241?style=for-the-badge&logo=github&logoColor=white&labelColor=211E30)](https://github.com/stillrever/daze/issues)

<br/>

[**Features**](#features) · [**Platforms**](#platforms) · [**Build**](#building) · [**Contributing**](#contributing) · [**License**](#license)

</div>

---

## Features

<table>
  <tr>
    <td width="50%" valign="top">

### Music

- **YouTube Music** — browse, search, explore your library and sign in to your account.
- **Downloads** — save tracks with embedded tags and cover art.
- **Device sync** — sync downloads between paired devices on the same network.
- **Lossless and Dolby Atmos** — playback options where the source and device support them.

    </td>
    <td width="50%" valign="top">

### Listening together

- **Synced lyrics** — including word-by-word highlighting.
- **Automix** — transitions between tracks.
- **Listen Together** — start listening parties and remotely control paired devices.
- **Cross-network pairing** — connect devices outside your local network through the Daze relay.

    </td>
  </tr>
  <tr>
    <td colspan="2">

### Links that open in Daze

Shareable `daze.icu/open/…` links can open songs, albums, artists and playlists in the app.

    </td>
  </tr>
</table>

## Platforms

| Client | Status | Details |
|---|---|---|
| Android phones and tablets | Supported | Android 8.0+ |
| Android TV / Google TV | Supported | Android 8.0+ |
| Windows | Supported | Desktop app with its own audio engine |
| macOS | Supported | Apple Silicon and Intel packages |
| Linux | Supported | Debian, RPM and AppImage package formats are built by CI |

## Download

Choose a client above or open the **[latest release](https://github.com/stillrever/daze/releases/latest)** to see the files available for that version.

- **Android:** download the APK for your device. The universal APK is available alongside ABI-specific builds when published.
- **Android TV:** use the TV APK from the same release.
- **Desktop:** choose the Windows, macOS or Linux package that matches your system.

Android sideloading may require enabling **Install unknown apps** for the app used to open the downloaded APK. Only install builds you trust.

## Building

### Requirements

- JDK 17 or newer. CI currently builds with JDK 21.
- Android builds: Android SDK, NDK 28.2 and CMake 3.22.1.
- Relay development: Node.js 22.

Run Gradle commands from the repository root:

```bash
# Android phone / tablet
core/gradlew :mobile:assembleDevDebug

# Android TV
core/gradlew :tv:assembleDevDebug

# Desktop
core/gradlew :app:desktop:run

# Package desktop for the current operating system
core/gradlew :app:desktop:packageReleaseDistributionForCurrentOS
```

### Tests

```bash
core/gradlew :sharedAndroid:testDebugUnitTest :tv:testDevDebugUnitTest :shared:jvmTest :sharedUi:jvmTest :app:desktop:test
```

Release builds read signing details from `keystore.properties`. Start from [keystore.properties.example](keystore.properties.example). Without an Android SDK, Gradle configures the desktop targets only.

### Relay

The relay lives in `core/relay`:

```bash
cd core/relay
npm ci
npm run check
npm run deploy
```

### Desktop packaging

Desktop packages are built on the operating system they target and bundle their own Java runtime. The release workflow runs when started manually or when a version tag is pushed. See [the CI workflow](.github/workflows/ci.yml) for the package matrix and build steps.

## Repository layout

```text
app/
  shared/          Kotlin Multiplatform models, networking, lyrics and playback logic
    ui/            Shared Compose UI, theme, player, icons and resources
    android/       Android playback, downloads, screens and native code
  android/
    mobile/        Phone and tablet app
    tv/            Android TV app
  desktop/         Windows, macOS and Linux desktop client
    src/           Desktop Kotlin code and tests
    native/        CMake sources for native desktop features
    windows/       Windows-specific integrations
    macos/         macOS-specific integrations
    linux/         Linux-specific integrations
core/
  relay/           Cloudflare Worker for cross-network device pairing
  native/          C++ audio analysis, mixing and native build scripts
  gradlew          Gradle wrapper
third-party-licenses/  Third-party notices and license texts
```

## Contributing

Bug reports and feature requests are welcome in [GitHub Issues](https://github.com/stillrever/daze/issues). Pull requests are welcome too; please include a short description of the change and the checks you ran.

## Credits

The desktop app is based on Vyon by bxane. Upstream projects, bundled code, models, fonts and libraries are listed in [third-party-licenses](third-party-licenses/NOTICE.txt).

## License

Daze is licensed under the [GNU General Public License v3.0](LICENSE).
