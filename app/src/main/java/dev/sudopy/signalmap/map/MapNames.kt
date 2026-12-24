package dev.sudopy.signalmap.map

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLngBounds
import java.util.zip.GZIPInputStream

internal data class MapName(
    val rank: Int,
    val latitude: Double,
    val longitude: Double,
    val text: String,
    val aliases: String,
)

internal object MapNames {
    private var cached: Pair<String, List<MapName>>? = null
    private var liveCached: Pair<List<MapName>, LiveMapNameIndex>? = null

    suspend fun load(context: Context): List<MapName> = withContext(Dispatchers.IO) { loadFromAssets(context) }

    /** For export work already running off the UI thread. */
    fun loadFromAssets(context: Context): List<MapName> {
        val language = context.resources.configuration.locales[0].language
        return synchronized(this) {
            cached?.takeIf { it.first == language }?.second ?: run {
                val column = when (language) {
                    "iw", "he" -> 5
                    "ar" -> 6
                    else -> 4
                }
                readNames(context, "names.bin", column).also { cached = language to it }
            }
        }
    }

    suspend fun loadLive(context: Context): LiveMapNameIndex {
        val names = load(context)
        return withContext(Dispatchers.IO) {
            synchronized(this@MapNames) {
                liveCached?.takeIf { it.first === names }?.second ?: LiveMapNameIndex(
                    names,
                    readNames(context, "route-refs.bin", 3),
                ).also { liveCached = names to it }
            }
        }
    }

    private fun readNames(context: Context, file: String, column: Int): List<MapName> = GZIPInputStream(context.assets.open("osm/$file")).bufferedReader().useLines { lines ->
        lines.map { line ->
            val fields = line.split('\t')
            MapName(
                fields[0].toInt(),
                fields[1].toDouble() / 1e6,
                fields[2].toDouble() / 1e6,
                fields[column].ifBlank { fields[3] },
                fields.drop(3).joinToString("\t"),
            )
        }.toList()
    }
}

/** Indexed once per locale so a draw only projects names within the visible area. */
internal class LiveMapNameIndex(names: List<MapName>, routeRefs: List<MapName>) {
    private val byRank = List(7) { rank ->
        (if (rank == ROUTE_REFS) routeRefs else names.filter { it.rank == rank }).sortedBy { it.latitude }
    }

    fun visible(rank: Int, bounds: LatLngBounds): Sequence<MapName> = sequence {
        val names = byRank[rank]
        var low = 0
        var high = names.size
        while (low < high) {
            val mid = (low + high) / 2
            if (names[mid].latitude < bounds.latitudeSouth) low = mid + 1 else high = mid
        }
        for (i in low until names.size) {
            val name = names[i]
            if (name.latitude > bounds.latitudeNorth) break
            if (name.longitude in bounds.longitudeWest..bounds.longitudeEast) yield(name)
        }
    }

    companion object {
        const val ROUTE_REFS = 6
    }
}
