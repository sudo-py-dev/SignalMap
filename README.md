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

## Google Maps setup and device test

SignalMap can log and export checks without a Maps key. For live tiles, enable Maps SDK for Android and billing in Google Cloud. Use an **Android apps** application restriction and allow only **Maps SDK for Android**. The application restriction must include both the application ID and the SHA-1 of the certificate that signs that APK. The API key is embedded in the APK, so use a restricted key.

1. Run `./gradlew :app:signingReport` and copy the **debug** SHA-1 for local testing. In Google Cloud, add `dev.sudopy.signalmap.glassqa` and that SHA-1 to the key's allowed Android apps. The isolated debug build can be installed beside the regular app.
2. In the root of the checkout, add this entry to the ignored `local.properties` file and replace the placeholder locally:

   ```properties
   MAPS_API_KEY=REPLACE_WITH_YOUR_RESTRICTED_ANDROID_KEY
   ```

   An exported `MAPS_API_KEY` environment variable takes precedence. An empty environment value explicitly selects the map-free build. Keep the key out of commits and build logs.
3. Connect the QA phone or start an emulator, then run the live tile test:

   ```bash
   ./gradlew -PsignalMapIsolatedQa=true -PsignalMapRequireMapsKey=true \
     -Pandroid.testInstrumentationRunnerArguments.signalMapVerifyLiveMap=true \
     -Pandroid.testInstrumentationRunnerArguments.class=dev.sudopy.signalmap.MapsIntegrationTest \
     :app:connectedDebugAndroidTest
   ```

   The test waits for the SDK to report that the map rendered. If it times out, check the device connection, Maps SDK and billing status, and the QA package and debug SHA-1 restrictions. The build flag fails early if the key is missing.

For release, restrict a separate key to `dev.sudopy.signalmap` and the release signer's SHA-1. The [signed candidate workflow](docs/signed-maps-candidate.md) uses a GitHub Actions secret named `MAPS_API_KEY`. [Google Maps setup](https://developers.google.com/maps/documentation/android-sdk/get-api-key) · [Billing details](https://developers.google.com/maps/documentation/android-sdk/usage-and-billing)

## Builds and verification

GitHub Actions checks Kotlin formatting, translations, JVM tests, Android lint, and the map-free debug build. It compiles the device test APK; compilation does not run tests on a device. R8 and resource shrinking apply to the release variant, and CI compares unsigned release APK sizes with shrinking on and off. The [device QA checklist](docs/device-qa.md) covers GPS, RTL, theme, accessibility and local exports. Neither successful CI nor a design mockup demonstrates those device behaviors.

Dependabot checks Gradle and GitHub Actions dependencies weekly. Dependency review and CodeQL check pull requests. CodeQL also runs on pushes to `main`, on a schedule and on demand.

Release candidates are built by the repository owner from `main` through a manual workflow, using an existing version tag at the same commit. It verifies the signing certificate and uploads a candidate artifact, not a public release. The workflow needs signing credentials configured before it can sign anything. Keep a recoverable copy of the Android signing key outside GitHub Actions and never commit signing material.
