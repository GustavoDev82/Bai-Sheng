package com.grx.exclusive.bsse

data class AxisResult(
    val distanceMillimeters: Double,
    val virtualCounts: Double,
    val measuredDegrees: Double,
    val compensation: Double,
    val correctedCounts: Double,
    val emittedCounts: Long,
    val fractionalRemainder: Double,
    val correctedDegrees: Double
)

data class BSSEOutput(
    val x: AxisResult,
    val y: AxisResult
)
