package com.flux.hourglass

import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic checks of the Sand-mode heap under tilt (issue #3).
 *
 * gravityX > 0 means gravity pulls toward the right edge of the screen, so a
 * tilted heap must pour to the right and its surface must end up higher at
 * the right wall than at the left one (perpendicular to gravity), not
 * screen-level.
 */
class SandTiltPhysicsTest {
    private val width = 1080f
    private val height = 2340f
    private val dt = 1f / 60f
    private val g = 9.81f

    private fun sim(seed: Int = 7) = ParticleSystem(random = Random(seed)).apply {
        initDimensions(width, height)
        reset()
    }

    private fun gravityY(gx: Float) = sqrt(g * g - gx * gx)

    private fun ParticleSystem.step(remaining: Float, gx: Float, totalMillis: Long, frames: Int) {
        repeat(frames) {
            update(
                remainingFraction = remaining,
                gravityX = gx,
                gravityY = gravityY(gx),
                dt = dt,
                totalMillis = totalMillis
            )
        }
    }

    /** Runs a 20 s timer to its half-way point with a constant tilt. */
    private fun halfWayHeap(gx: Float): FloatArray {
        val totalMillis = 20_000L
        val s = sim()
        val frames = (totalMillis / 2 / 1000f / dt).toInt()
        for (f in 0 until frames) {
            val remaining = 1f - (f * dt * 1000f) / totalMillis
            s.step(remaining, gx, totalMillis, 1)
        }
        return s.heights.copyOf()
    }

    private fun centroid(heights: FloatArray): Float {
        var mass = 0f
        var moment = 0f
        heights.forEachIndexed { i, hv ->
            mass += hv
            moment += hv * i
        }
        return moment / mass / heights.size
    }

    private fun FloatArray.meanOf(range: IntRange): Float = range.map { this[it] }.average().toFloat()

    @Test
    fun tiltingWhileFillingPoursTheHeapTowardTheLowSide() {
        val level = centroid(halfWayHeap(0f))
        val right = centroid(halfWayHeap(6f))
        val left = centroid(halfWayHeap(-6f))

        // The pre-fix code kept the centroid at 0.497 for every tilt.
        assertEquals("an untilted heap stays centred", 0.5f, level, 0.02f)
        assertTrue("tilt right shifts the pile right: $right vs $level", right > level + 0.05f)
        assertTrue("tilt left shifts the pile left: $left vs $level", left < level - 0.05f)
    }

    @Test
    fun tiltingALevelHeapMakesItsSurfaceLeanWithGravity() {
        for (gx in floatArrayOf(6f, -6f)) {
            val s = sim()
            // A level heap at 40 % with the timer at 60 % remaining, so the
            // baseline catch-up has nothing to add and only tilt moves sand.
            s.heights.fill(height * 0.4f)
            val massBefore = s.heights.sum()
            s.step(remaining = 0.6f, gx = gx, totalMillis = 600_000L, frames = 120)

            val cols = s.numCols
            val quarter = cols / 4
            val leftWall = s.heights.meanOf(0 until quarter)
            val rightWall = s.heights.meanOf(cols - quarter until cols)
            val lean = if (gx > 0f) rightWall - leftWall else leftWall - rightWall
            // The pre-fix code left the surface exactly level here (lean 0).
            assertTrue("gx=$gx: low side should be clearly higher (lean=$lean px)", lean > height * 0.02f)

            // Slumping only moves sand; the falling stream adds a little.
            assertTrue("gx=$gx: tilt must not destroy sand", s.heights.sum() >= massBefore * 0.999f)
            assertTrue("gx=$gx: heights stay in range", s.heights.all { it in 0f..height })
        }
    }

    @Test
    fun tiltingAFullHeapDoesNotDestroySand() {
        val s = sim()
        // At 99.9 % remaining the baseline catch-up is off, and grains landing
        // on a full heap cannot add height, so only the slump pass can change
        // the total: any loss would be sand it destroyed.
        s.heights.fill(height)
        val massBefore = s.heights.sum()
        s.step(remaining = 0.999f, gx = 6f, totalMillis = 600_000L, frames = 120)
        assertEquals("a full heap keeps its sand under tilt", massBefore, s.heights.sum(), massBefore * 1e-4f)
    }

    @Test
    fun aLevelHeapStaysLevelWithoutTilt() {
        val s = sim()
        s.heights.fill(height * 0.4f)
        s.step(remaining = 0.6f, gx = 0f, totalMillis = 600_000L, frames = 120)
        val cols = s.numCols
        val quarter = cols / 4
        val diff = s.heights.meanOf(0 until quarter) - s.heights.meanOf(cols - quarter until cols)
        assertEquals("no tilt, no lean", 0f, diff, height * 0.01f)
    }
}
