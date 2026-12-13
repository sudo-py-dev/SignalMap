# SignalMap

Log how a radio check went and see where it happened. SignalMap is an Android app written in Kotlin with Jetpack Compose, Material 3, and optional Google Maps.

## Log a check

1. Do a radio check. Tap **Log check** and select **Good**, **Weak**, or **No contact**.
2. For a long-range check, turn on **Long-range check** and optionally enter the RSSI in dBm shown by your radio. SignalMap does not measure the signal itself or connect to the radio.
3. With an accurate GPS fix, the app drops a pin. If it cannot get an accurate fix, the check is saved without a pin. No location is guessed. Stay where you performed the check while GPS is finding a fix.

Tap the project name in the toolbar to create or switch projects. Existing checks appear in **General**. Each project has its own map pins, saved checks, and exports. Switching projects closes the current survey.

The first check starts a survey. **More → End survey** pauses logging for the current project until you tap **Start survey**. **More → Settings** lets you choose System, Light, or Dark appearance and English, Hebrew, Arabic, or the device language. Hebrew and Arabic use right-to-left layout.

## View and export

- **Google map:** See real check pins and recenter on your separate blue dot after enabling foreground location. If Google Maps is not configured or cannot load, GPS logging and the saved-checks list still work. SignalMap never shows sample pins.
- **CSV:** Use **More → Export CSV** to export the status, timestamp, available GPS details, range mode, and optional RSSI. GPS columns may contain real coordinates. Review the file before sharing it.
- **PNG:** Use **More → Export survey image** to preview a plot of recorded GPS points. Choose which statuses to show and whether to include the grid, RSSI labels, or coordinate labels. RSSI and coordinate labels are off by default. Relative positions still appear. The PNG contains no Google tiles or inferred coverage. Checks without GPS are counted separately, not placed on the plot.

Checks are stored on the device. SignalMap does not upload the survey database. Android's file picker lets you choose where to save an export, including any cloud destination you select.

## Optional Google Maps setup

No key is needed to log real checks or open the saved-checks list. To enable Google tiles, use a Google Cloud project with Maps SDK for Android and active billing. Create a key restricted to **Maps SDK for Android** and the Android app `dev.sudopy.signalmap` plus the SHA-1 of the signing certificate for that build. Debug and release credentials may need different restrictions. Android keys are embedded in the APK and extractable, so restrictions matter.

Set `MAPS_API_KEY` in the ignored `local.properties` file or an authorized build environment. Do not commit the key. SignalMap uses neither a Map ID nor Street View. See [Maps SDK setup](https://developers.google.com/maps/documentation/android-sdk/get-api-key) and [billing details](https://developers.google.com/maps/documentation/android-sdk/usage-and-billing).

## Builds and verification

GitHub Actions checks Kotlin formatting, translations, JVM tests, Android lint, and the map-free debug build. It compiles the device test APK; compilation does not run tests on a device. R8 and resource shrinking apply to the release variant, and CI compares unsigned release APK sizes with shrinking on and off. The [device QA checklist](docs/device-qa.md) covers GPS, RTL, theme, accessibility and local exports. Neither successful CI nor a design mockup demonstrates those device behaviors.

Dependabot checks Gradle and GitHub Actions dependencies weekly. Dependency review and CodeQL check pull requests. CodeQL also runs on pushes to `main`, on a schedule and on demand.

Release candidates are built by the repository owner from `main` through a manual workflow, using an existing version tag at the same commit. It verifies the signing certificate and uploads a candidate artifact, not a public release. The workflow needs signing credentials configured before it can sign anything. Keep a recoverable copy of the Android signing key outside GitHub Actions and never commit signing material.
