# Coax

**Coax** is a YouTube Music client for Android, Android TV, Windows, macOS and Linux.

Maintained by [haze](https://github.com/dimmhaze) · Repository: [dimmhaze/coax](https://github.com/dimmhaze/coax)

[![Downloads](https://img.shields.io/github/downloads/dimmhaze/coax/total?style=for-the-badge&label=downloads)](https://github.com/dimmhaze/coax/releases)
[![Stars](https://img.shields.io/github/stars/dimmhaze/coax?style=for-the-badge&label=stars)](https://github.com/dimmhaze/coax/stargazers)
[![Latest release](https://img.shields.io/github/v/release/dimmhaze/coax?style=for-the-badge&label=release)](https://github.com/dimmhaze/coax/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/dimmhaze/coax/ci.yml?branch=main&style=for-the-badge&label=build)](https://github.com/dimmhaze/coax/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/dimmhaze/coax?style=for-the-badge&label=license)](LICENSE)

[**Features**](#features) · [**Platforms**](#platforms) · [**Download**](#download) · [**Build**](#building) · [**Website**](#website) · [**Contributing**](#contributing) · [**License**](#license)

---

## Features

- **YouTube Music:** browse, search, explore your library and sign in to your account.
- **Downloads:** save tracks with embedded tags and cover art.
- **Device sync:** sync downloads between paired devices on the same network.
- **Lyrics:** follow synced lyrics with word-by-word highlighting.
- **Automix:** smooth transitions between tracks.
- **Listen Together:** start listening parties and remotely control paired devices.
- **Cross-network pairing:** connect devices outside your local network through the relay.
- **Audio formats:** lossless and Dolby Atmos playback options where the source and device support them.
- **Shared links:** open supported links to songs, albums, artists and playlists in Coax.

## Platforms

| Client | Support |
|---|---|
| Android phones and tablets | Android 8.0+ |
| Android TV / Google TV | Android 8.0+ |
| Windows | Desktop app |
| macOS | Desktop app |
| Linux | Desktop app; package formats vary by release |

## Download

Get Coax from the **[latest release](https://github.com/dimmhaze/coax/releases/latest)** and choose the file for your device.

- **Android:** use the universal APK when available, or choose the build for your device's processor.
- **Android TV:** use the TV APK.
- **Desktop:** choose the installer or archive for Windows, macOS or Linux. Available formats vary by release.

Android may ask you to allow installs from the app used to open the APK. Install only builds you trust.

## Website

The static Coax website and player interface preview live in [website/](website/). It is prepared for Cloudflare Workers Static Assets with a root-level [`cloudflare.config.ts`](cloudflare.config.ts), the `cf` CLI, and a [`website/_redirects`](website/_redirects) rule for `/download`.

When the site is ready to publish, connect `dimmhaze/coax` to Cloudflare Workers Builds with the repository root as the project directory, leave the build command blank, and set the deploy command to:

```sh
npm exec -- cf deploy ./website
```

If preview builds are enabled, set the preview command to `npm exec -- cf previews deploy ./website`.

The Worker name is `coax-site`. Connecting Workers Builds starts repository builds and can publish the Worker, so do not connect or deploy it until the site and hostnames are ready. No custom domain is configured in this repository.

### Planned domain move

After each new hostname has been tested, keep its existing Worker and add a Cloudflare account-level redirect from the old hostname to the new one. The host redirects are account rules, not static-site path redirects.

| Current hostname | Planned hostname | Existing Worker |
|---|---|---|
| `canvas.daze.icu` | `canvas.coax.site` | `daze-canvas` |
| `listen.daze.icu` | `listen.coax.site` | `daze` |
| `web.daze.icu` | `web.coax.site` | `daze-web` |
| `signature.daze.icu` | `signature.coax.site` | `daze-signature` |
| `flachires.daze.icu` | `flachires.coax.site` | `daze-flachires` |
| `archive.daze.icu` | `archive.coax.site` | `daze-archive` |
| `link.daze.icu` | `link.coax.site` | `daze-link` |
| `daze.icu` | `https://coax.site/` | `daze-site`; replace with a redirect after the new hosts are verified |

Keep the `coax.site` apex empty and unbound until the website is ready. At launch, use `https://coax.site/` as the website’s canonical and social URL, and use an absolute social image URL such as `https://coax.site/assets/coax-social-card.png`. No DNS records, Worker domains, or host redirects have been changed as part of this repository update.

## Building

### Requirements

- JDK 17 or newer (CI currently uses JDK 21).
- Android builds: Android SDK, NDK 28.2 and CMake 3.22.1.
- Relay development: Node.js 22.

Run Gradle commands from the repository root:

```bash
# Android phone or tablet
core/gradlew :mobile:assembleDevDebug

# Android TV
core/gradlew :tv:assembleDevDebug

# Desktop
core/gradlew :app:desktop:run

# Package desktop for the current operating system
core/gradlew :app:desktop:packageReleaseDistributionForCurrentOS
```

Run the test suites with:

```bash
core/gradlew :sharedAndroid:testDebugUnitTest :tv:testDevDebugUnitTest :shared:jvmTest :sharedUi:jvmTest :app:desktop:test
```

Android release builds read signing details from `keystore.properties`. Start with [keystore.properties.example](keystore.properties.example). Without an Android SDK, Gradle configures the desktop targets only.

### Relay

The relay is in `core/relay`:

```bash
cd core/relay
npm ci
npm run check
npm run deploy
```

### Desktop packages

Desktop packages are built on the operating system they target and include their own Java runtime. The CI workflow builds packages when started manually. See the [CI workflow](.github/workflows/ci.yml) for the build matrix and packaging steps.

## Repository layout

```text
app/
  shared/               Kotlin Multiplatform models, networking, lyrics and playback
    ui/                 Shared Compose UI, theme and resources
    android/            Android playback, downloads and native code
  android/
    mobile/             Phone and tablet app
    tv/                 Android TV app
  desktop/              Windows, macOS and Linux client
    src/                Desktop Kotlin code and tests
    native/             CMake sources for native desktop features
    windows/            Windows integrations
    macos/              macOS integrations
    linux/              Linux integrations
core/
  relay/                Cloudflare Worker for cross-network device pairing
  native/               C++ audio analysis, mixing and native build scripts
  gradlew               Gradle wrapper
third-party-licenses/   Third-party notices and license texts
```

## Contributing

Bug reports and feature requests are welcome in [GitHub Issues](https://github.com/dimmhaze/coax/issues). Pull requests are welcome; please include a short description of the change and the checks you ran.

## Credits

Coax is based on BitChord. Upstream projects, bundled code, models, fonts and libraries are listed in [third-party-licenses/NOTICE.txt](third-party-licenses/NOTICE.txt).

## License

Coax is licensed under the [GNU General Public License v3.0](LICENSE).
