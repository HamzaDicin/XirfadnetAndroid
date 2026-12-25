package com.xirfadnet.app.ui.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMathTest {
    @Test fun `the lines of an axis stand at whole and round numbers`() {
        val steps = listOf(
            0L to 1L, 1L to 1L, 4L to 1L, 5L to 2L, 12L to 3L, 14L to 4L, 22L to 6L, 39L to 10L, 40L to 10L, 41L to 15L, 400L to 100L, 401L to 150L,
            1300L to 350L,
        )
        assertEquals(steps, steps.map { (max, _) -> max to axisStep(max) })
        assertTrue("the highest value is on the axis", (0L..5000L).all { axisStep(it) * AXIS_STEPS >= it })
    }

    /** Points of the curve between two of its values. */
    private fun curve(from: Float, to: Float, slopeFrom: Float, slopeTo: Float) = (0..20).map { step ->
        val t = step / 20f
        val s = 1 - t
        s * s * s * from + 3 * s * s * t * (from + slopeFrom / 3) + 3 * s * t * t * (to - slopeTo / 3) + t * t * t * to
    }

    @Test fun `a curve goes through its values and never swings beyond them`() {
        val values = listOf(2f, 9f, 7f, 5f, 3f, 3f, 10f, 0f, 0f, 1f, 1f, 8f, 9f, 40f, 41f, 42f, 12f, 11f, 0f)
        val slopes = slopes(values)
        assertEquals(values.size, slopes.size)
        for (i in 0 until values.lastIndex) {
            val low = minOf(values[i], values[i + 1]) - 0.001f
            val high = maxOf(values[i], values[i + 1]) + 0.001f
            assertTrue("between value $i and the next", curve(values[i], values[i + 1], slopes[i], slopes[i + 1]).all { it in low..high })
        }
        assertEquals("flat at a peak", 0f, slopes[1])
        assertEquals("goes on where the values do", -2f, slopes[2])
    }

    @Test fun `short curves are straight`() {
        assertEquals(listOf(3f, 3f), slopes(listOf(1f, 4f)))
        assertEquals(listOf(0f), slopes(listOf(5f)))
        assertEquals(emptyList<Float>(), slopes(emptyList()))
    }

    @Test fun `a touch finds the week it is on`() {
        for (axis in listOf(TimeAxis(26, bands = true), TimeAxis(26, bands = false), TimeAxis(1, bands = true), TimeAxis(1, bands = false))) {
            val weeks = (0 until axis.count).toList()
            assertEquals(weeks, weeks.map { axis.at(axis.part(it)) })
            assertEquals("beside the chart", listOf(0, axis.count - 1), listOf(axis.at(-0.2f), axis.at(1.2f)))
        }
        assertEquals("areas reach from edge to edge", listOf(0f, 0.5f, 1f), List(3) { TimeAxis(3, bands = false).part(it) })
        assertEquals("bars have a band each", listOf(0.25f, 0.75f), List(2) { TimeAxis(2, bands = true).part(it) })
    }

    @Test fun `labels are written where they have room, the last one always`() {
        val centers = listOf(20f, 40f, 60f, 80f, 100f)
        assertEquals("all of them", centers.indices.associateWith { centers[it] }, roomFor(centers, List(5) { 10f }, end = 105f, gap = 5f))
        assertEquals("moved in", mapOf(0 to 20f, 2 to 60f, 4 to 95f), roomFor(centers, List(5) { 20f }, end = 105f, gap = 5f))
        assertEquals("not cut off at the start", mapOf(4 to 80f), roomFor(centers, List(5) { 50f }, end = 105f, gap = 5f))
        assertEquals(emptyMap<Int, Float>(), roomFor(emptyList(), emptyList(), end = 105f, gap = 5f))
    }
}
