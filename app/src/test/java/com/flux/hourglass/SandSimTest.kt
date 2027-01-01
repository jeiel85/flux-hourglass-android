package com.flux.hourglass

import com.flux.hourglass.glass.Scene
import com.flux.hourglass.sand.Glass
import com.flux.hourglass.sand.SandSim
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 모래 알갱이의 셈. 1.x의 기울기 시험(issue #3)이 지키던 것도 여기서 지킨다. */
class SandSimTest {
    private val dt = 1 / 60f
    private fun sand(kind: Int = 0, grain: Float = 1f) = Scene.pitch(kind, grain).let { SandSim(Scene.room(it), it) }
    private fun SandSim.run(seconds: Float, tilt: Float = 0f) = repeat((seconds * 60).toInt()) { step(dt, sin(tilt), -cos(tilt), 1f) }
    private fun SandSim.outside() = (0 until count()).count { !x[it].isFinite() || !y[it].isFinite() || abs(x[it]) > Glass.inner(y[it]) + pitch * 0.6f || abs(y[it]) > Glass.END }
    /** 그 방의 모래가 어느 쪽으로 쏠렸는지. 유리 너비의 몫. */
    private fun SandSim.lean(room: Int) = (0 until count()).filter { (y[it] > 0) == (room == 1) }.map { x[it] }.average().toFloat() / Glass.WIDE

    @Test fun grainsAreNeitherLostNorMade() {
        val s = sand(); s.heap(1, 12_000, -0.4f); s.heap(0, 6_000, 0.5f)
        repeat(300) { s.release(1, 7, false); s.step(dt, 0f, -1f, 1f) }
        assertEquals(18_000, s.count()); assertEquals(18_000, s.countIn(0) + s.countIn(1)); assertEquals(12_000 - 2_100, s.countIn(1)); assertEquals("유리 밖의 알갱이", 0, s.outside())
    }

    @Test fun nothingPassesTheNeckUnlessReleased() {
        val s = sand(); s.heap(1, 8_000, -0.4f)
        // 뒤집고 눕히고 흔들어도 센 것만 지나간다.
        for (a in floatArrayOf(0f, 1.5f, 3.1f, 4.6f, 0.4f)) { s.run(1f, a); s.jolt(0.8f) }
        s.run(0.5f); assertEquals(8_000, s.countIn(1)); assertEquals(0, s.countIn(0)); assertEquals(0, s.outside())
        // 눈에 보이는 자리도 센 것과 같아야 한다.
        assertEquals(8_000, (0 until s.count()).count { s.y[it] > -Glass.GATE })
    }

    @Test fun theLastGrainLeavesTheUpperRoom() {
        val s = sand(); s.heap(1, 500, -0.4f); s.run(0.5f)
        repeat(120) { s.release(1, 5, true); s.step(dt, 0f, -1f, 1f) }
        assertEquals(0, s.countIn(1)); s.run(2f); assertEquals(500, (0 until s.count()).count { s.y[it] < 0 })
    }

    @Test fun tiltPoursTheHeapTowardTheLowSide() {
        fun after(tilt: Float) = sand().let { it.heap(0, 9_000, 0.5f); it.run(3f, tilt); it.lean(0) }
        val level = after(0f); val right = after(0.7f); val left = after(-0.7f)
        assertEquals("기울이지 않으면 가운데", 0f, level, 0.03f); assertTrue("오른쪽 $right", right > 0.05f); assertTrue("왼쪽 $left", left < -0.05f)
    }

    @Test fun noSlopeStaysSteeperThanSandCanHold() {
        // 얼마나 기울이든, 다 멎고 나면 중력에서 본 비탈이 35도를 넘지 않는다.
        val tilts = listOf(0f, 0.2f, 0.35f, 0.5f, 0.75f, 0.9f, 1.2f, 1.4f, 1.57f, -0.35f, -0.5f, -1f, -1.55f)
        tilts.flatMap { listOf(it to 0, it to 1) }.parallelStream().forEach { (tilt, room) ->
            val s = sand(); s.heap(room, 10_000, if (room == 0) 0.5f else -0.4f); s.run(3f, tilt); var more = 0
            while (s.moving() > 0 && more++ < 30) s.run(1f, tilt)
            assertEquals("기울기 $tilt 방 $room: 멎지 않음", 0, s.moving())
            // 유리에 닿은 가장자리를 뺀 가운데에서, 열 칸(0.0875)마다의 기울기를 본다.
            val top = FloatArray(2 * SandSim.TOPS); s.tops(top); val w = 2 * SandSim.SPAN / SandSim.TOPS
            val steep = (44..74).maxOf { abs(top[room * SandSim.TOPS + it + 10] - top[room * SandSim.TOPS + it]) / (10 * w) }
            assertTrue("기울기 $tilt 방 $room: $steep", steep < 0.70f)
        }
    }

    @Test fun theFirstGrainsPileUpOnTheEmptyFloor() {
        val s = sand(); s.heap(1, 3_000, -0.4f); repeat(300) { s.release(1, 3, false); s.step(dt, 0f, -1f, 1f) }; s.run(3f); assertEquals("아직도 나는 것", 0, s.flying()); assertEquals(900, s.countIn(0))
    }

    @Test fun aHeapComesToRestAndStopsCostingAnything() {
        val s = sand(); s.heap(1, 9_000, -0.4f); s.heap(0, 9_000, 0.5f); s.run(8f)
        assertEquals(0, s.flying()); assertEquals("깨어 있는 알갱이", 0, s.moving())
        val x = s.x.copyOf(); val y = s.y.copyOf(); s.run(1f); for (i in 0 until s.count()) { assertEquals(x[i], s.x[i], 1e-3f); assertEquals(y[i], s.y[i], 1e-3f) }
    }

    @Test fun aPileIsSteeperThanALevelAndNotATower() {
        val s = sand(); s.heap(1, 12_000, -0.4f); repeat(600) { s.release(1, 12, false); s.step(dt, 0f, -1f, 1f) }
        val low = (0 until s.count()).filter { s.y[it] < -Glass.GATE && !s.isFlying(it) }
        val peak = low.filter { abs(s.x[it]) < 0.03f }.maxOf { s.y[it] }; val side = low.filter { abs(s.x[it]) in 0.20f..0.24f }.maxOf { s.y[it] }; val slope = (peak - side) / 0.22f
        assertTrue("더미의 기울기 $slope", slope in 0.25f..0.95f)
    }

    @Test fun turningTheGlassOverSettlesOnTheOtherSide() {
        val s = sand(); s.heap(0, 12_000, 0.5f)
        for (i in 1..66) s.step(dt, sin(Math.PI.toFloat() * i / 66), -cos(Math.PI.toFloat() * i / 66), 1f)
        s.run(4f, Math.PI.toFloat()); assertEquals(12_000, s.countIn(0)); assertEquals(0, s.outside())
        assertTrue("목 쪽으로 모였다", (0 until s.count()).map { -s.y[it] }.average() < 0.42)
    }

    @Test fun pouringAndSkimmingKeepTheBooks() {
        val s = sand(1); s.pour(0, 1_500); s.run(2f); assertEquals(1_500, s.count()); s.skim(900); assertEquals(600, s.count()); s.run(1f); s.pour(0, 200); s.run(2f)
        assertEquals(800, s.countIn(0)); assertEquals(0, s.outside()); val out = FloatArray(s.max * SandSim.STRIDE); assertEquals(800, s.pack(out))
    }

    @Test fun strokingAndShakingLosesNothing() {
        val s = sand(); s.heap(0, 15_000, 0.5f); s.run(0.5f)
        repeat(120) { s.poke(-0.3f + it * 0.005f, -0.5f, 0.045f, 0.9f, 0.2f); if (it % 10 == 0) s.jolt(1f); s.step(dt, 0.2f, -0.98f, 1f) }
        s.run(4f); assertEquals(15_000, s.countIn(0)); assertEquals(0, s.outside())
    }

    @Test fun everyGrainSizeFlowsThroughTheNeck() {
        for ((kind, grain) in listOf(0 to Scene.FINE, 0 to 1.5f, 0 to Scene.COARSE, 1 to 0.8f, 1 to 1.25f)) {
            // 가장 빨리 흐르는 때: 10초에 가득 찬 양의 4분의 1(Scene.fill).
            val s = sand(kind, grain); val n = s.max / 4; s.heap(1, n, -0.4f); var late = 0
            for (f in 1..600) { val left = n - n * f / 600; s.release(1, s.countIn(1) - left, false); late = maxOf(late, s.countIn(1) - left); s.step(dt, 0f, -1f, 1f) }
            assertTrue("재료 $kind 굵기 $grain: 밀린 것 $late/$n", late <= n * 0.01f + 2); assertEquals(0, s.outside())
        }
    }
}
