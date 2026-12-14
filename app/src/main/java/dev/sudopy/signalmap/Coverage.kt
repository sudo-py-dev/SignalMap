package dev.sudopy.signalmap

import android.graphics.Bitmap

// A local interpolation limit, not a radio propagation range.
internal const val COVERAGE_RADIUS_M = 350f

internal data class CoverageSite(val x: Float, val y: Float, val score: Float)

// Average repeated visits per location. Raw RSSI and dBm have no shared calibration.
internal fun coverageSites(checks: List<Check>, project: (Check) -> Pair<Float, Float>): List<CoverageSite> {
    val groups = checks.filter { it.fix != null }.groupBy { check ->
        val fix = requireNotNull(check.fix)
        fix.latitude to fix.longitude
    }
    return groups.values.map { visits ->
        val (x, y) = project(visits.first())
        val score = visits.map {
            when (it.result) {
                Result.GOOD -> 1.0
                Result.WEAK -> 0.5
                Result.NO_CONTACT -> 0.0
            }
        }.average()
        CoverageSite(x, y, score.toFloat())
    }
}

// Compact inverse-distance weights. Fade out as the second supporting site leaves
// the neighborhood. Coordinates and radius are in the same projected pixel space.
internal fun coveragePixels(width: Int, height: Int, sites: List<CoverageSite>, radius: Float): IntArray {
    val pixels = IntArray(width * height)
    if (sites.size < 2 || !radius.isFinite() || radius < 1f) return pixels
    val weight = FloatArray(pixels.size)
    val sum = FloatArray(pixels.size)
    val first = FloatArray(pixels.size)
    val second = FloatArray(pixels.size)
    val nearest = IntArray(pixels.size)
    val spread = FloatArray(pixels.size)
    val squared = radius * radius
    for ((index, site) in sites.withIndex()) {
        if (!site.x.isFinite() || !site.y.isFinite()) continue
        val left = maxOf(0, (site.x - radius).toInt())
        val right = minOf(width - 1, (site.x + radius).toInt())
        for (y in maxOf(0, (site.y - radius).toInt())..minOf(height - 1, (site.y + radius).toInt())) {
            val dy = y + 0.5f - site.y
            for (x in left..right) {
                val dx = x + 0.5f - site.x
                val distance = (dx * dx + dy * dy) / squared
                if (distance >= 1f) continue
                val proximity = 1f - distance
                val w = proximity * proximity / maxOf(distance, 0.000001f)
                val i = y * width + x
                weight[i] += w
                sum[i] += w * site.score
                if (proximity > second[i]) {
                    val other = sites[nearest[i]]
                    val sx = other.x - site.x
                    val sy = other.y - site.y
                    spread[i] = sx * sx + sy * sy
                    second[i] = minOf(first[i], proximity)
                    if (proximity > first[i]) {
                        nearest[i] = index
                        first[i] = proximity
                    }
                }
            }
        }
    }
    for (i in pixels.indices) {
        if (second[i] == 0f) continue
        val score = (sum[i] / weight[i]).coerceIn(0f, 1f)
        // A close pair must not color a large area far beyond its measured span.
        val support = (spread[i] / maxOf(0.001f, (1f - second[i]) * squared)).coerceIn(0f, 1f)
        val alpha = (145 * second[i] * first[i] * support).toInt()
        if (alpha == 0) continue
        val red = if (score < 0.5f) 222 + 36 * score else 240 - 432 * (score - 0.5f)
        val green = if (score < 0.5f) 48 + 248 * score else 172 - 24 * (score - 0.5f)
        val blue = if (score < 0.5f) 65 - 72 * score else 29 + 154 * (score - 0.5f)
        pixels[i] = (alpha shl 24) or (red.toInt() shl 16) or (green.toInt() shl 8) or blue.toInt()
    }
    return pixels
}

internal fun coverageBitmap(width: Int, height: Int, sites: List<CoverageSite>, radius: Float): Bitmap? {
    val scale = 240f / maxOf(width, height)
    val w = (width * scale).toInt().coerceAtLeast(1)
    val h = (height * scale).toInt().coerceAtLeast(1)
    val samples = sites.map { it.copy(x = it.x * w / width, y = it.y * h / height) }
    val colors = coveragePixels(w, h, samples, radius * scale)
    if (colors.none { it ushr 24 > 0 }) return null
    return Bitmap.createBitmap(colors, w, h, Bitmap.Config.ARGB_8888)
}
