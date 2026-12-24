# SignalMap

## Lessons

- Review the actual phone across map states before changing the home layout. Missing maps, GPS feedback, and a selected point can each add controls that a normal-state screenshot misses. Keep the primary action in one place, group related map tools, replace obsolete feedback, and distinguish selected points from GPS by shape. Follow the [device layout checks](docs/device-qa.md).

## Code tree

One Gradle module. Everything is under `app/src/main/java/dev/sudopy/signalmap/`. A screen talks to `SurveyModel`, and `SurveyModel` talks to `data/`.

| Place | What is there |
| --- | --- |
| `MainActivity.kt`, `App.kt`, `AppScreens.kt` | Start, theme, and which screen or sheet is open |
| `home/` | The map screen: top bar, map tools, the result buttons |
| `check/` | Logging, saved checks, one check, radio details, `SurveyModel` |
| `project/` | Projects and which one is open |
| `export/` | Map image, street pages, spreadsheet |
| `offline/` | Map packs and their download |
| `settings/` | Settings, About, license |
| `update/` | Tells about a new version on GitHub |
| `map/` | The live map and its layers |
| `location/` | GPS and the location permission |
| `data/` | Database, saved choices, the CSV format |
| `ui/` | Tokens, theme, and shared glass parts |

- Tests that need no real map are in `app/src/sharedTest` and run on a computer and on a device. `app/src/androidTest` needs a device.
- Keep files under 200 lines where possible, never over 300. Sizes, colors and times live in `ui/`.
- Every text needs English, Hebrew and Arabic: `python3 scripts/check-translations.py`.
- Before a commit: `./gradlew spotlessCheck testDebugUnitTest lintDebug`. A new lint warning stops the build.
- Versions are in `gradle/libs.versions.toml`.
- Never lose a check: store it first, ask GPS after. Keep the database upgrades and old CSV files working.
