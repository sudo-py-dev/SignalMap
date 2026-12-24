<div align="center">

<img src="artwork/signalmap.svg" width="96" height="96" alt="SignalMap app icon">

# SignalMap

**Log how a radio check went and see where it happened.**

SignalMap is an Android app written in Kotlin with Jetpack Compose, Material 3, and offline OpenStreetMap.

[Download APK](https://github.com/sudo-py-dev/SignalMap/releases) · [Log your first check](#log-your-first-check) · [Build and verify](#build-and-verify)

[![Android CI](https://github.com/sudo-py-dev/SignalMap/actions/workflows/ci.yml/badge.svg)](https://github.com/sudo-py-dev/SignalMap/actions/workflows/ci.yml)
[![CodeQL](https://img.shields.io/github/actions/workflow/status/sudo-py-dev/SignalMap/codeql.yml?branch=main&label=CodeQL&logo=github)](https://github.com/sudo-py-dev/SignalMap/actions/workflows/codeql.yml)
[![Latest release](https://img.shields.io/github/v/release/sudo-py-dev/SignalMap?label=release&color=blue)](https://github.com/sudo-py-dev/SignalMap/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#install)

Free · No ads · No account

</div>

## Install

1. Open [GitHub Releases](https://github.com/sudo-py-dev/SignalMap/releases) on your phone and select the newest release.
2. Under **Assets**, download `SignalMap-v<version>.apk`. If the release includes `SHA256SUMS.txt`, you can use it to verify the download.
3. Open the APK. If Android asks, allow your browser or file manager to install apps from that source.

Later, the app tells you when a new version is on GitHub, at most once a day. Download it and install it over the old one; your checks stay. You can turn this off in **Settings → Updates**.

SignalMap needs Android 8.0 or later. The guide below describes the current source code; a released APK can lag behind it.

## Log your first check

1. Do a radio check. On the map, tap **Good**, **Medium**, **Weak**, or **No contact**. One tap saves the check. Tap **Undo** if it was a mistake.
2. To record what your radio shows, tap **Add details** before you tap a result: a station name, the raw RSSI, the SNR, or the frequency. Every field is optional. A raw RSSI is saved as entered, without conversion, in `rssi_raw`. Older readings keep their original dBm units in `rssi_dbm`.
3. The check is stored right away. With an accurate GPS fix the app then adds a pin. If it cannot get an accurate fix, the check stays without a pin. No location is guessed. Stay where you performed the check while GPS is finding a fix.
4. To log a check for another place, tap the map first. A pin shows the selected spot, and the next check goes there.

Tap the project name in the toolbar to create or switch projects. Existing checks appear in **General**. Each project has its own map pins, saved checks, and exports. Switching projects ends the current survey.

With precise location enabled, the map follows you and rotates with your direction of travel. Turn on **Driving view** for a navigation-style camera, or **Reset map to north** to keep the map north-up. Drag the map to pause following and tap **Follow my location** to resume. Tap an unsaved point again to clear it. To delete a saved check and its pin, tap the pin or open the check in **Saved checks**, then tap **Delete check**. **Undo** brings it back. Files you already exported stay unchanged.

The first check starts a survey. **More → End survey** pauses logging for the current project until you tap **Start survey**. **More → Settings** lets you choose Same as phone, Light, or Dark appearance and Same as phone, English, Hebrew, or Arabic as the app language. Hebrew and Arabic use right-to-left layout and a localized app name.

## View and export

**More → Export** has everything that leaves the app: a map image, street map pages, and a spreadsheet. You can save each one or share it with another app. The spreadsheet includes available coordinates. The map and point positions may reveal your location.

- **Offline map:** Install an OpenStreetMap area from **Settings → Offline maps** or the offline maps bar on the map, and choose Street, Dark streets, or Survey. SignalMap starts on the overview and remembers the map you select. Only published, checksum-pinned packs appear as downloads. GPS logging and saved checks still work without an installed area.
- **Spreadsheet:** Use **More → Export → Spreadsheet** to save or share the status, timestamp, available GPS details, range mode, and optional RSSI. When checks carry station, SNR, or frequency details, the export adds those columns. GPS columns may contain real coordinates. Review the file before sharing it.
- **Import spreadsheet:** Use **More → Add checks from file** to add checks from another SignalMap export to the selected project. Importing the same file again skips checks already present. Imports support current and older SignalMap exports, including files with SNR, frequency, or station columns.
- **Street map pages:** Use **More → Export → Street map pages** to review numbered close-up map views of the places with checks. Areas between groups of checks do not get their own images, and every positioned check appears on one page. Save all pages as separate PNGs and one combined PNG with the same pages stacked in order, all in one folder. Install covering offline map packs for street names; pages without a covering pack still show their dots and say the street map is unavailable. Checks without a position are counted separately.
- **Image:** Use **More → Export → Map image** to preview a plot of recorded GPS points. Choose which statuses to show and whether to include the grid, signal readings, coordinate labels, coverage areas, the route line, or weak areas. Signal and coordinate labels are off by default. Relative positions still appear. A small north compass sits in the map's corner. The image can use the installed OpenStreetMap layer with attribution. Otherwise it uses the dots and selected grid. Checks without GPS are counted separately, not placed on the plot. In **What to show → Details**, turn on **Nearby streets** to find one reliably matched unlabeled street at the center of each small weak-signal circle, or up to two for a larger circle. Streets need a **Weak** or **No contact** check in the circle and no matching **Good** check in the project. **Show approximate distances** adds straight-line distances from the center to the street, not walking or driving distance. If the full list will not fit at its normal text size, it gets a separate image preview with its own Save and Share. Both switches are off by default.

## Privacy

Checks are stored on the device. SignalMap does not upload the survey database. Android's file picker lets you choose where to save an export, including any cloud destination you select.

When you open the app, it asks GitHub at most once a day if there is a new version. Nothing about you or your checks is sent, and you can turn it off.

Read the [SignalMap Privacy Policy](https://sudo-py-dev.github.io/SignalMap/privacy.html).

## Build and verify

Use JDK 17 and the Android SDK. SignalMap supports Android 8.0 (API 26) and later.

```sh
./gradlew spotlessCheck testDebugUnitTest lintDebug assembleDebug   # The same checks CI runs
```

GitHub Actions checks Kotlin formatting (Spotless), translations, JVM tests, Android lint, and the debug build. It compiles the device test APK and runs one map recenter test on an Android emulator; the remaining device checks need a real device. R8 and resource shrinking apply to the release variant, and CI compares unsigned release APK sizes with shrinking on and off. The [device QA checklist](docs/device-qa.md) covers GPS, RTL, theme, accessibility and local exports. Neither successful CI nor a design mockup demonstrates those device behaviors.

Dependabot checks Gradle and GitHub Actions dependencies weekly. Dependency review and CodeQL check pull requests. CodeQL also runs on pushes to `main`, on a schedule and on demand.

Release candidates are built by the repository owner from `main` through a manual workflow, using an existing version tag at the same commit. It verifies the signing certificate and uploads a candidate artifact, not a public release. The workflow needs signing credentials configured before it can sign anything. Keep a recoverable copy of the Android signing key outside GitHub Actions and never commit signing material.

## How the code is organized

Each folder under `app/src/main/java/dev/sudopy/signalmap/` is one part of the app. The full list is in [AGENTS.md](AGENTS.md).

## License

[MIT](LICENSE)

## Project links

[Changelog](CHANGELOG.md) · [Security](SECURITY.md) · [Offline maps](docs/offline-maps.md) · [Device QA checklist](docs/device-qa.md) · [Google Play launch checklist](docs/google-play-launch.md)
