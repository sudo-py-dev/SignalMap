# Offline OpenStreetMap layers

The live map and PNG export will use the same regional OpenStreetMap-derived PMTiles archive with MapLibre Native. No Google Map tiles or API key are used in the proposed replacement. Install only a trusted, versioned regional archive with an OpenStreetMap source and data license; an area must be picked before bundling a default pack.

- `street`: light roads, water, land use and buildings.
- `dark`: darker palette for low light.
- `survey`: muted features for clearer survey dots.

These styles use a common Protomaps layer schema. They contain no network URLs, fonts, or sprite requests. Street-name labels need local glyph assets first, including fonts that cover the app's supported languages. Satellite imagery and shaded relief are not part of this dataset.

Use the Settings default when opening a live map. A picker on the live map changes only the current view. The PNG options start with its selected layer; the existing grid, RSSI, coordinate-label and result options remain independent. Use a fresh local snapshot fitted to the selected survey pins, and MapLibre's own coordinate-to-pixel conversion for overlays. Put readable `© OpenStreetMap contributors · openstreetmap.org/copyright` attribution in the saved image itself as well as in the live view. With no local pack or render failure, label the export as dots/grid only. No survey coordinate is sent to a remote tile or snapshot provider.

- MapLibre local archives: https://github.com/maplibre/maplibre-native/blob/main/platform/android/docs/data/PMTiles.md
- Protomaps schema: https://docs.protomaps.com/basemaps/layers
- OpenStreetMap attribution: https://osmfoundation.org/wiki/Licence/Attribution_Guidelines
