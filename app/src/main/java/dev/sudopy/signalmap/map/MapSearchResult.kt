package dev.sudopy.signalmap.map

import dev.sudopy.signalmap.offline.MapRegion

internal data class MapSearchResult(val name: MapName, val region: MapRegion?)

internal fun searchMapNames(names: List<MapName>, query: String, installed: List<MapRegion>): List<MapSearchResult> {
    val term = query.trim()
    if (term.length < 2) return emptyList()

    val prefix = mutableListOf<MapSearchResult>()
    val partial = mutableListOf<MapSearchResult>()
    val seen = mutableSetOf<Pair<String, MapRegion?>>()
    for (name in names) {
        if (!name.aliases.contains(term, ignoreCase = true)) continue
        val region = installed.firstOrNull { it.bounds.includes(name.latitude, name.longitude) }
        if (region == null && name.rank != 0) continue
        val matchesPrefix = name.aliases.splitToSequence('\t').any { it.startsWith(term, ignoreCase = true) }
        val matches = if (matchesPrefix) prefix else partial
        if (matches.size < 8 && seen.add(name.text to region)) matches.add(MapSearchResult(name, region))
        if (prefix.size == 8) break
    }
    return (prefix + partial).take(8)
}
