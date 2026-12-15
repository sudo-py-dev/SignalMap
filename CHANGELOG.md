# Changelog

All notable changes to SignalMap are listed here.

## [0.2.0] - 2026-12-15

First public release.

### Features
- **Signal survey map:** log how a radio check went (Good, Medium, Weak or No contact) and see where it happened. Accurate GPS fixes drop a pin on the map; checks without an accurate fix are saved without one.
- **RSSI logging:** for long-range checks, optionally record the raw RSSI shown by the radio. It is saved as entered and included in the CSV export.
- **Offline OpenStreetMap packs:** download published map areas (or import the verified Northern Israel pack) and choose the Street, Dark streets or Survey layer. Logging and saved checks keep working without an installed area.
- **PNG export:** share a plot of the recorded points, with or without the installed map, plus CSV export and CSV import. Exports that use the map carry the OpenStreetMap attribution.
- **Projects:** keep separate surveys, each with its own pins, saved checks and exports.
- **Languages:** English, Hebrew and Arabic, with right-to-left layout for Hebrew and Arabic, plus System, Light and Dark appearance.

### Improvements
- Smaller signal dots on the live map, with a thin outline, so the streets underneath stay readable.
- Clearer roads and map labels on the Street, Dark streets and Survey layers.
- Sharper exported PNG: the map is rendered at twice the previous resolution, with small dots, a compact legend, more whitespace and the OpenStreetMap attribution kept.
- UI cleanup: removed leftover unused code and strings, and unified spacing, sizes and colors on one set of theme tokens. The map packs sheet uses slightly tighter, consistent spacing.
- Freshly downloaded map packs are verified while the download is written.
