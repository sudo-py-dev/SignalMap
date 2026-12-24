package dev.sudopy.signalmap.map

import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/** One degree of latitude on the ground. */
internal const val METERS_PER_DEGREE = 111_195.0

/** How far north a latitude is drawn on a Web Mercator map. */
internal fun mercatorRadians(latitude: Double): Double = ln(tan(PI / 4 + Math.toRadians(latitude) / 2))

/** The same, on the scale of longitude degrees. */
internal fun mercatorDegrees(latitude: Double): Double = Math.toDegrees(mercatorRadians(latitude))
