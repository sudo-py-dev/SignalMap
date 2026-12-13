# Offline OpenStreetMap layers

The live map and PNG export will use the same regional OpenStreetMap-derived PMTiles archive with MapLibre Native. No Google Map tiles or API key are used in the proposed replacement. Install only a trusted, versioned regional archive with an OpenStreetMap source and data license; an area must be picked before bundling a default pack.

- `street`: light roads, water, land use and buildings.
- `dark`: darker palette for low light.
- `survey`: muted features for clearer survey dots.

The styles use local vector tiles. Android draws street and place names from a bundled OpenStreetMap index using system fonts. Labels prefer the app language and fall back to the local name. They appear after camera motion stops and in map-backed PNGs. Satellite imagery and shaded relief are outside this dataset.

Use the Settings default when opening a live map. A picker on the live map changes only the current view. The PNG options start with its selected layer; the existing grid, RSSI, coordinate-label and result options remain independent. Use a fresh local snapshot fitted to the selected survey pins, and MapLibre's own coordinate-to-pixel conversion for overlays. The live map credits `© OpenStreetMap` at the bottom edge and links to the copyright page. The PNG prints `© OpenStreetMap contributors` and the full copyright URL in a footer below the map and summary. With no local pack or render failure, label the export as dots/grid only. No survey coordinate is sent to a remote tile or snapshot provider.

- MapLibre local archives: https://github.com/maplibre/maplibre-native/blob/main/platform/android/docs/data/PMTiles.md
- Protomaps schema: https://docs.protomaps.com/basemaps/layers
- OpenStreetMap attribution: https://osmfoundation.org/wiki/Licence/Attribution_Guidelines

## Regional pack delivery

Offer Northern Israel first in a curated catalog, followed by individually installed regions. Use versioned public GitHub Release assets with a pinned SHA-256 and exact byte length, and display size and descriptive coverage before the user taps Download. With no published asset, do not show a download that will fail. Do not send survey coordinates, current GPS or viewport to select/download a region.

The download verifier allows only this project's map-data release URLs and GitHub's asset redirects. Stream into internal storage, verify PMTiles v3 header, pinned byte length and SHA-256, then atomically replace the active file. Keep any previous valid file on error and leave surveys in the separate local database. The catalog may avoid package-size growth and can list packs for Central/coastal, Jerusalem area, South/Negev, and Eilat/Arava once coverage and assets are verified. Packs are geographically bounded, and region selection is not arbitrary viewport download.
