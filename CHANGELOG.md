# Changelog

All notable changes to SignalMap are listed here.

## [Unreleased]

## [0.3.1] - 2026-12-24

- **Names on street map pages:** long streets are named where you see them, and roads like 90 show their number. A page with nothing to name shows a wider area.
- **A much smaller app.** Street map pages and the map image work as before.
- The **Nearby streets** list in Map image is gone. Weak areas still show the nearest street or town.
- The app is now for ARM processors, which almost all phones and tablets have. A few devices with an Intel processor may not be able to install it.

## [0.3.0] - 2026-12-24

- **Log a check in one tap:** the four results are always on the map, with Undo.
- **No lost checks:** a check is stored before GPS answers, so closing the app no longer loses it. A deleted check can be brought back with Undo.
- **One Export screen** for the map image, street map pages and the spreadsheet. The HTML report is gone.
- **Easier to read over the map:** panels are more solid, so street names no longer show through.
- **Map credit on the map:** "© OpenStreetMap" now looks like a name on the map, not like a button.
- **Simpler Settings and saved checks**, a new About screen, and better layouts for large text, small phones and tablets.
- **New versions:** the app tells you when a new version is on GitHub. You can turn this off in Settings.
- The app is now under the MIT license.

## [0.2.0] - 2026-12-15

First public release.

### Features
- **Signal survey map:** log how a radio check went (Good, Medium, Weak or No contact) and see where it happened. Accurate GPS fixes drop a pin on the map; checks without an accurate fix are saved without one.
- **RSSI logging:** for long-range checks, optionally record the raw RSSI shown by the radio. It is saved as entered and included in the CSV export.
- **Offline OpenStreetMap packs:** download a supported region and choose the Street, Dark streets or Survey layer. Logging and saved checks work without an installed area.
- **PNG export:** share a plot of the recorded points, with or without the installed map, plus CSV export and CSV import. Exports that use the map carry the OpenStreetMap attribution.
- **Projects:** keep separate surveys, each with its own pins, saved checks and exports.
- **Languages:** English, Hebrew and Arabic, with right-to-left layout for Hebrew and Arabic, plus System, Light and Dark appearance.

### Improvements
- Smaller signal dots on the live map, with a thin outline, so the streets underneath stay readable.
- Clearer roads and map labels on the Street, Dark streets and Survey layers.
- Sharper exported PNG: the map is rendered at twice the previous resolution, with small dots, a compact legend, more whitespace and the OpenStreetMap attribution kept.
- UI cleanup: removed leftover unused code and strings, and unified spacing, sizes and colors on one set of theme tokens. The map packs sheet uses slightly tighter, consistent spacing.
- Freshly downloaded map packs are verified while the download is written.
