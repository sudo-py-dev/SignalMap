# SignalMap

Log how a radio check went and see where it happened. SignalMap is an Android app written in Kotlin with Jetpack Compose, Material 3, and offline OpenStreetMap.

## Log a check

1. Do a radio check. Tap **Log check** and select **Good**, **Weak**, or **No contact**.
2. For a long-range check, turn on **Long-range check** and optionally enter the raw RSSI shown by your radio as a whole number. SignalMap saves it without conversion in `rssi_raw`. Older readings keep their original dBm units in `rssi_dbm`.
3. With an accurate GPS fix, the app drops a pin. If it cannot get an accurate fix, the check is saved without a pin. No location is guessed. Stay where you performed the check while GPS is finding a fix.

Tap the project name in the toolbar to create or switch projects. Existing checks appear in **General**. Each project has its own map pins, saved checks, and exports. Switching projects closes the current survey.

With precise location enabled, the map follows you and rotates with your direction of travel. Drag the map to pause following and tap the recenter button to resume. Tap an unsaved point again to clear it. To permanently remove a saved check and its pin, tap the pin or use the trash button in **Saved checks**, review the details and confirm. Files you already exported stay unchanged.

The first check starts a survey. **More → End survey** pauses logging for the current project until you tap **Start survey**. **More → Settings** lets you choose System, Light, or Dark appearance and English, Hebrew, Arabic, or the device language. Hebrew and Arabic use right-to-left layout.

## View and export

Use **More → Share CSV** or **Share PNG** to open Android’s share sheet without saving a file first. The CSV includes available coordinates. The quick PNG uses the default layers with RSSI and coordinate labels off. To customize it, open **Export survey image**, adjust **Image layers**, then tap the share icon in the preview. The map and point positions may reveal your location.

- **Offline map:** Install an OpenStreetMap area and choose Street, Dark streets, or Survey. GPS logging and saved checks still work without an installed area.
- **CSV:** Use **More → Export CSV** to export the status, timestamp, available GPS details, range mode, and optional RSSI. GPS columns may contain real coordinates. Review the file before sharing it.
- **Import CSV:** Use **More → Import CSV** to add checks from another SignalMap export to the selected project. Importing the same file again skips checks already present. Imports support current and older SignalMap CSV exports; files containing SNR, frequency, or station values from experimental builds are rejected rather than losing those fields.
- **PNG:** Use **More → Export survey image** to preview a plot of recorded GPS points. Choose which statuses to show and whether to include the grid, RSSI labels, or coordinate labels. RSSI and coordinate labels are off by default. Relative positions still appear. The PNG can use the installed OpenStreetMap layer with attribution. Otherwise it uses the dots and selected grid. No coverage is inferred. Checks without GPS are counted separately, not placed on the plot.

Checks are stored on the device. SignalMap does not upload the survey database. Android's file picker lets you choose where to save an export, including any cloud destination you select.

## Offline maps and device checks

Use **Download map area** to choose a published map pack, or import the verified Northern Israel file. Only published, checksum-pinned packs appear as downloads. See [offline map details](docs/offline-map-migration.md) and [device QA](docs/device-qa.md).

## Builds and verification

GitHub Actions checks Kotlin formatting, translations, JVM tests, Android lint, and the debug build. It compiles the device test APK; compilation does not run tests on a device. R8 and resource shrinking apply to the release variant, and CI compares unsigned release APK sizes with shrinking on and off. The [device QA checklist](docs/device-qa.md) covers GPS, RTL, theme, accessibility and local exports. Neither successful CI nor a design mockup demonstrates those device behaviors.

Dependabot checks Gradle and GitHub Actions dependencies weekly. Dependency review and CodeQL check pull requests. CodeQL also runs on pushes to `main`, on a schedule and on demand.

Release candidates are built by the repository owner from `main` through a manual workflow, using an existing version tag at the same commit. It verifies the signing certificate and uploads a candidate artifact, not a public release. The workflow needs signing credentials configured before it can sign anything. Keep a recoverable copy of the Android signing key outside GitHub Actions and never commit signing material.
