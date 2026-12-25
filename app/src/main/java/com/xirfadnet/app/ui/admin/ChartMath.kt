package com.xirfadnet.app.ui.admin

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign

/** A value axis goes from zero to this many steps. */
internal const val AXIS_STEPS = 4

private const val TEN = 10L
private const val FIVE = 5L

/** How much lies between two lines of a value axis that reaches [max]: whole numbers that are easy to count on, as on the website. */
internal fun axisStep(max: Long): Long {
    // 1, 2, 3… as long as they do, then 10, 15, 20…, then 100, 150, 200…
    var unit = 1L
    var next = AXIS_STEPS * TEN
    while (max >= next) {
        unit = if (unit == 1L) FIVE else unit * TEN
        next *= TEN
    }
    val least = AXIS_STEPS * unit
    return ((max + least - 1) / least).coerceAtLeast(1) * unit
}

/**
 * How steep a curve is at each of its [values], which are one apart, so that it goes through all of them and never swings
 * beyond them: a week with no sign-ups must not look like less than none. (The "monotone" curves of the website's charts.)
 */
internal fun slopes(values: List<Float>): List<Float> {
    val steps = values.zipWithNext { a, b -> b - a }
    if (steps.size < 2) return values.map { steps.firstOrNull() ?: 0f }
    val inner = steps.zipWithNext { a, b -> if (a * b <= 0) 0f else sign(a) * minOf(2 * abs(a), 2 * abs(b), abs(a + b) / 2) }
    return listOf(endSlope(steps.first(), inner.first())) + inner + endSlope(steps.last(), inner.last())
}

@Suppress("MagicNumber") // the formula of a cubic curve
private fun endSlope(step: Float, inner: Float) = (3 * step - inner) / 2

/**
 * Which labels of an axis are written, and around which point: the last one always, moved in if it would reach beyond the
 * [end], and from there back those that keep a [gap] to the next one.
 */
internal fun roomFor(centers: List<Float>, widths: List<Float>, end: Float, gap: Float): Map<Int, Float> = buildMap {
    var free = end
    for (i in centers.indices.reversed()) {
        val half = widths[i] / 2
        val center = if (i == centers.lastIndex) min(centers[i], free - half) else centers[i]
        if (center - half >= 0 && center + half <= free + ROUNDING) {
            put(i, center)
            free = center - half - gap
        }
    }
}

private const val ROUNDING = 0.5f

/**
 * Where the weeks of a chart over time are, between its beginning (0) and its end (1): bars stand in [bands] of the same
 * width, an area reaches from its first week at one edge to its last at the other.
 */
internal class TimeAxis(val count: Int, private val bands: Boolean) {
    fun part(at: Int): Float = if (bands || count == 1) (at + MIDDLE) / count else at / (count - 1f)

    fun at(part: Float): Int {
        val at = if (bands || count == 1) floor(part * count) else round(part * (count - 1))
        return at.toInt().coerceIn(0, count - 1)
    }

    private companion object {
        const val MIDDLE = 0.5f
    }
}
