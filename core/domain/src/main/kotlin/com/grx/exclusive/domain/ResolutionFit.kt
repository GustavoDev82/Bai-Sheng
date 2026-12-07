package com.grx.exclusive.domain

import kotlin.math.floor

object ResolutionFit {
    /** Fits the requested box using the native display's long/short-side ratio, independent of rotation. */
    fun fitWithin(requested: DisplayProfile, nativeSize: String): DisplayProfile {
        val parts = nativeSize.split('x')
        if (parts.size != 2) return requested
        val first = parts[0].toIntOrNull() ?: return requested
        val second = parts[1].toIntOrNull() ?: return requested
        if (first <= 0 || second <= 0) return requested

        val nativeLong = maxOf(first, second).toDouble()
        val nativeShort = minOf(first, second).toDouble()
        val requestedIsLandscape = requested.width >= requested.height
        val requestedLong = if (requestedIsLandscape) requested.width.toDouble() else requested.height.toDouble()
        val requestedShort = if (requestedIsLandscape) requested.height.toDouble() else requested.width.toDouble()
        val scale = minOf(requestedLong / nativeLong, requestedShort / nativeShort)
        if (scale <= 0.0) return requested

        var longSide = floor(nativeLong * scale).toInt().coerceAtLeast(2)
        var shortSide = floor(nativeShort * scale).toInt().coerceAtLeast(2)
        longSide -= longSide % 2
        shortSide -= shortSide % 2
        longSide = longSide.coerceAtMost(requestedLong.toInt() - requestedLong.toInt() % 2)
        shortSide = shortSide.coerceAtMost(requestedShort.toInt() - requestedShort.toInt() % 2)

        return if (requestedIsLandscape) DisplayProfile(longSide, shortSide, requested.densityDpi)
        else DisplayProfile(shortSide, longSide, requested.densityDpi)
    }
}
