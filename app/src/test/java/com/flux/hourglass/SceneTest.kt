package com.flux.hourglass

import com.flux.hourglass.glass.Level
import com.flux.hourglass.glass.Pose
import com.flux.hourglass.glass.Scene
import com.flux.hourglass.glass.Wish
import com.flux.hourglass.glass.wrap
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Run
import com.flux.hourglass.sound.Rustle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 남은 시간과 남은 모래가 맞는지, 유리가 제대로 도는지. 그리는 일 없이 장면만 흘려 본다. */
class SceneTest {
    private val c = FakeClock(); private val scene = Scene().apply { shape(1080, 2340) }
    private var run = Run(); private var way = 1; private var pose = Pose(); private var setting = 60_000L; private var kind = 0; private var day = false
    private fun play(ms: Long, each: () -> Unit = {}) { var t = 0L; while (t < ms) { scene.frame(0.016f, Wish(run, setting, kind, way = way, day = day), pose, run.remaining(c.now)); each(); c.pass(16); t += 16; run = run.due(c) } }
    private val s get() = scene.sim!!
    private fun expected() = ceil(s.count() * (run.remaining(c.now - 16) / run.total.toDouble())).toInt()
    private fun upright() = abs(wrap(scene.turn - if ((scene.upper == 1) == (way > 0)) 0f else PI.toFloat())) < 1e-3f

    @Test fun setupHoldsTheSandBelow() {
        play(200); assertEquals(0, s.countIn(1)); assertEquals(s.max * Scene.fill(60_000), s.countIn(0).toFloat(), 1f)
        setting = 1_500_000; play(4_000); assertEquals(s.max * Scene.fill(1_500_000), s.countIn(0).toFloat(), 1f); assertEquals(0, s.countIn(1))
        setting = 5_000; play(4_000); assertEquals(s.max * Scene.fill(5_000), s.countIn(0).toFloat(), 1f)
    }

    @Test fun theSandAboveIsAlwaysTheTimeLeft() {
        play(200); run = run.start(60_000, 1_100, c); var worst = 0; play(1_900); assertTrue(upright())
        assertEquals("남은 모래가 있는 방", 0, scene.upper)
        play(57_000) { if (run.phase == Phase.RUNNING) worst = maxOf(worst, abs(s.countIn(scene.upper) - expected())) }
        assertTrue("가장 크게 벌어진 알갱이 수 $worst", worst <= 8)
        play(3_000); assertEquals(Phase.DONE, run.phase); assertEquals(0, s.countIn(scene.upper)); assertEquals(s.count(), s.countIn(1 - scene.upper))
    }

    /** 아주 느린 기기. 유리는 제때 뒤집히고, 위의 모래는 그래도 남은 시간이다. */
    @Test fun slowDevicesKeepUpWithTheClock() {
        for (frame in longArrayOf(100, 250, 900)) {
            fun slowly(ms: Long, each: () -> Unit = {}) { var t = 0L; while (t < ms) { c.pass(frame); t += frame; run = run.due(c); scene.frame(frame / 1000f, Wish(run, setting, kind, way = way), pose, run.remaining(c.now)); each() } }
            run = run.reset(); slowly(15_000); run = run.start(60_000, 1_100, c); slowly(3_000); assertTrue("${frame}ms마다 그릴 때 3초 뒤에 서 있다", upright())
            var worst = 0; slowly(50_000) { val want = ceil(s.count() * (run.remaining(c.now) / run.total.toDouble())).toInt(); worst = maxOf(worst, abs(s.countIn(scene.upper) - want)) }
            assertTrue("${frame}ms: 가장 크게 벌어진 알갱이 수 $worst / ${s.count()}", worst <= s.count() / 50)
            slowly(12_000); assertEquals(Phase.DONE, run.phase); assertEquals("${frame}ms", 0, s.countIn(scene.upper))
        }
    }

    /** 느린 기기에서 짧은 타이머를 이어 재도 모래가 새로 쌓이지 않는다. */
    @Test fun resumingAShortTimerSlowlyDoesNotRefillIt() {
        fun slowly(ms: Long) { var t = 0L; while (t < ms) { c.pass(250); t += 250; run = run.due(c); scene.frame(0.25f, Wish(run, setting, kind, way = way), pose, run.remaining(c.now)) } }
        setting = 5_000; play(3_000); run = run.start(5_000, 1_100, c); slowly(3_000); run = run.pause(c); slowly(6_000); assertEquals(0, s.flying())
        // 유리가 서는 동안에는 아직 흐르지 않는다. 새로 쌓았다면 넘친 만큼이 한꺼번에 날린다.
        run = run.resume(1_100, c); slowly(250); assertTrue("나는 알갱이 ${s.flying()}", s.flying() < 20)
    }

    @Test fun shortTimersEndExactlyEmptyToo() {
        for (ms in longArrayOf(1_000, 3_000, 10_000)) { run = run.reset(); setting = ms; play(3_000); run = run.start(ms, 1_100, c); play(1_100 + ms - 200); assertEquals(Phase.RUNNING, run.phase); assertTrue(s.countIn(scene.upper) > 0); play(300); assertEquals(Phase.DONE, run.phase); assertEquals("$ms", 0, s.countIn(scene.upper)) }
    }

    @Test fun startingAgainFlipsTheOtherWay() {
        setting = 2_000; play(200); run = run.start(2_000, 1_100, c); play(4_000); assertEquals(Phase.DONE, run.phase); val before = scene.upper
        run = run.start(2_000, 1_100, c); play(1_300); assertEquals(1 - before, scene.upper); assertTrue(upright()); assertTrue(s.countIn(scene.upper) > s.count() * 0.8)
    }

    /** 그리는 쪽이 장수를 줄여도 되는 때. 뒤집히거나 기울거나 벽이 바뀌는 동안은 아니다. */
    @Test fun onlyTheFlowingSandIsCalm() {
        play(200); run = run.start(60_000, 1_100, c); play(600); assertTrue("뒤집는 중", !scene.calm)
        play(6_000); assertTrue("모래만 흐른다", scene.calm); assertTrue(!scene.still)
        pose = Pose(0f, 0.4f, 0f); play(48); assertTrue("기울이는 중", !scene.calm); play(3_000); assertTrue(scene.calm)
        day = true; play(48); assertTrue("벽이 밝아지는 중", !scene.calm); play(3_000); assertTrue(scene.calm)
    }

    /** 떨어진 불씨는 재로 식는다. 다시 위로 올라가면 달아올라서, 두 번째부터도 처음처럼 환하게 시작한다. */
    @Test fun embersGlowAgainWhenTurnedUp() {
        fun cold(room: Int) = (0 until s.count()).count { s.roomOf(it) == room && s.heat[it] < 1f } / s.countIn(room).coerceAtLeast(1).toFloat()
        kind = 3; setting = 3_000; play(3_000); assertEquals("고를 때는 모두 달아 있다", 0f, cold(0), 0f)
        run = run.start(3_000, 1_100, c); play(12_000); assertEquals(Phase.DONE, run.phase); assertEquals("다 떨어지면 재가 된다", 1f, cold(1 - scene.upper), 0f)
        run = run.start(60_000, 1_100, c); play(4_000); assertEquals("위로 올라간 재", 0f, cold(scene.upper), 0f); assertTrue(cold(1 - scene.upper) > 0.9f)
        play(20_000); val up = scene.upper; pose = Pose(PI.toFloat()); play(450); way = -1; run = run.flip(c); play(4_000); assertEquals(1 - up, scene.upper); assertEquals("기기를 뒤집었을 때", 0f, cold(scene.upper), 0f)
    }

    @Test fun turningTheDeviceOverSwapsTheRooms() {
        play(200); run = run.start(60_000, 1_100, c); play(21_100); val up = scene.upper; val fallen = s.countIn(1 - up); val turn = scene.turn
        // 기기가 거꾸로 선다. 화면 속 유리는 그대로이고 방만 뒤바뀐다.
        pose = Pose(PI.toFloat()); play(450); way = -1; run = run.flip(c); play(64); assertEquals(1 - up, scene.upper); assertEquals(turn, scene.turn, 1e-3f); assertEquals(fallen.toFloat(), s.countIn(scene.upper).toFloat(), 130f)
        play(10_000); assertTrue("어긋남 ${abs(s.countIn(scene.upper) - expected())}", abs(s.countIn(scene.upper) - expected()) <= 8); assertTrue(upright())
    }

    @Test fun pausingLaysTheGlassDownAndNothingFlows() {
        play(200); run = run.start(60_000, 1_100, c); play(10_000); run = run.pause(c); play(200); val n = s.countIn(scene.upper)
        // 옆으로 누운 모래가 쏠려 내려앉는 데 몇 초 걸린다. 다 멎으면 그리는 쪽이 쉰다.
        play(4_000); assertTrue("아직 구르는 것 ${s.rolled}", s.rolled < s.count() * 0.03f); play(4_000)
        assertEquals(n, s.countIn(scene.upper)); assertEquals(PI.toFloat() / 2, abs(wrap(scene.turn)), 1e-3f); assertTrue("눕힌 유리가 화면에 들어온다", scene.zoom < 0.47f); assertEquals(0f, scene.flow, 0.01f); assertTrue(scene.still)
        s.changed = 0; play(500); assertEquals("멎은 모래는 다시 잴 것이 없다", 0, s.changed)
        run = run.resume(650, c); play(1_500); assertTrue(upright()); assertEquals(1f, scene.zoom, 0.02f); assertTrue(abs(s.countIn(scene.upper) - expected()) <= 8)
    }

    @Test fun comingBackLaterShowsTheRightAmountAtOnce() {
        play(200); run = run.start(600_000, 1_100, c); play(5_000); c.pass(300_000); play(32); assertTrue(abs(s.countIn(scene.upper) - expected()) <= s.count() / 50)
    }

    @Test fun aFreshSceneRestoresARunningTimer() {
        run = run.start(600_000, 0, c); c.pass(200_000); play(64); assertEquals(s.count() * 2 / 3f, s.countIn(scene.upper).toFloat(), s.count() * 0.01f); assertTrue(upright())
    }

    @Test fun stoppingSendsTheRestDown() { play(200); run = run.start(60_000, 1_100, c); play(8_000); run = run.reset(); play(4_000); assertEquals(0, s.countIn(scene.upper)); assertEquals(s.max * Scene.fill(60_000), s.count().toFloat(), 1f) }

    @Test fun lyingOnItsSideDoesNotStopTheTime() {
        play(200); run = run.start(30_000, 1_100, c); pose = Pose(PI.toFloat() / 2); play(20_000); assertTrue("어긋남 ${abs(s.countIn(scene.upper) - expected())}", abs(s.countIn(scene.upper) - expected()) <= 12)
    }

    @Test fun everyFillingWorks() { for (k in 0..3) { run = run.reset(); kind = k; setting = 8_000; play(2_500); assertEquals(k, scene.kind); run = run.start(8_000, 1_100, c); play(9_400); assertEquals(Phase.DONE, run.phase); assertEquals(0, s.countIn(scene.upper)) } }

    @Test fun amountGrowsWithTimeAndNeverOverflows() {
        var last = -1f; for (t in longArrayOf(0, 1, 5, 10, 30, 60, 300, 1500, 3600, 36_000, 359_999)) { val f = Scene.fill(t * 1000); assertTrue(f >= last && f <= 1f); last = f }; assertEquals(0f, Scene.fill(0), 0f); assertEquals(1f, Scene.fill(3_600_000), 1e-4f)
    }

    // ---- 기울기 ----
    private fun Level.hold(angle: Float, seconds: Float, flat: Float = 0f): Int { var n = 0; repeat((seconds * 50).toInt()) { feed(-sin(angle) * 9.8f * cos(flat), cos(angle) * 9.8f * cos(flat), 9.8f * sin(flat), 0.02f); if (flipped) n++ }; return n }

    @Test fun theDeviceMustReallyBeTurnedOver() {
        val l = Level(); assertEquals(0, l.hold(0f, 1f)); assertEquals(1, l.way)
        assertEquals("옆으로 눕힘", 0, l.hold(PI.toFloat() / 2, 3f)); assertEquals("스쳐 지나감", 0, l.hold(3.1f, 0.3f)); l.hold(0f, 1f)
        assertEquals("뒤집음", 1, l.hold(3.1f, 2f)); assertEquals(-1, l.way); assertEquals("다시 세움", 1, l.hold(0.1f, 2f)); assertEquals(1, l.way)
    }
    @Test fun openingUpsideDownIsNotAFlip() { val l = Level(); assertEquals(0, l.hold(3.1f, 2f)); assertEquals(-1, l.way) }
    @Test fun lyingFlatKeepsTheLastDirection() { val l = Level(); l.hold(0.3f, 2f); assertEquals(0.3f, l.pose.angle, 0.02f); assertEquals(0, l.hold(2.9f, 3f, flat = 1.5f)); assertEquals(0.3f, l.pose.angle, 0.05f) }
    @Test fun brokenSensorValuesAreIgnored() { val l = Level(); l.hold(0.2f, 1f); val p = l.pose; l.feed(Float.NaN, 1f, 2f, 0.02f); assertEquals(p, l.pose) }
    @Test fun shakingIsFelt() { val l = Level(); l.hold(0f, 1f); var felt = 0f; repeat(20) { l.feed(if (it % 2 == 0) 18f else -18f, 9.8f, 0f, 0.02f); felt = maxOf(felt, l.jolt) }; assertTrue(felt > 0.3f) }

    // ---- 소리 ----
    @Test fun theRustleFollowsTheFlowAndFadesToNothing() {
        for (k in 0..3) {
            val r = Rustle(32_000); val a = ShortArray(32_000); fun power(rush: Float, slide: Float): Double { r.fill(a, k, rush, slide); return sqrt(a.map { it / 32768.0 * it / 32768.0 }.average()) }
            power(0.5f, 0f); val loud = power(0.5f, 0f); assertTrue("재료 $k 세기 $loud", loud in 0.002..0.12); assertTrue("잘리지 않음", a.maxOf { abs(it.toInt()) } < 29_000)
            assertFalse(r.silent); repeat(3) { power(0f, 0f) }; assertTrue("재료 $k", r.silent)
        }
    }
}
