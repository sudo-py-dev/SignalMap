# SignalMap

Log how a radio check went and drop a pin at your location. SignalMap does not read RF signal strength or connect to a radio.

1. Do a radio check.
2. Tap **Log check**, then **Good**, **Weak**, or **No contact**.
3. With precise GPS available, SignalMap adds a pin. If there is no recent accurate fix, it saves the result as **No GPS pin** instead of guessing a location. Stay at the check location while GPS is finding a fix.

The first check starts a survey. Use **More → End survey** to start a fresh group next time, or **More → Export CSV** to save your checks using Android's file picker. Checks stay on the device unless you export them. The map shows individual observations from your device, not a measured coverage boundary.

## Google Maps and map-free mode

Without a key, you can still record actual GPS checks and see them in a list. **View demo** uses synthetic entries and never changes or exports real checks.

For Google tiles, enable Maps SDK for Android in your own billing-enabled Google Cloud project. Create a key restricted to Maps SDK for Android, the package `dev.sudopy.signalmap`, and the SHA-1 certificate of the APK that will use it. Set `MAPS_API_KEY` in an ignored local Gradle properties file (`local.properties`) or an authorized build environment. Do not put the key in version control. API keys embedded in APKs can be extracted, which is why restrictions are necessary. SignalMap does not use a Map ID or Street View.

## Build verification

GitHub Actions runs the JVM tests, Android lint and the debug build. The default artifact is `signalmap-map-free-debug`; it does not need a Maps key. A CI artifact is not proof that device GPS or a keyed Google Map was tested.

The release build uses R8 and resource shrinking. The normal debug build is unchanged. CI compares unsigned release APKs from the same source and configuration with shrinking enabled and disabled, without a Maps key. Neither release APK is signed, uploaded or published by that comparison. A smaller build is only verified after the CI size report and functional testing of the minified variant.
