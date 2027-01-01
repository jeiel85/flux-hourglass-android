package com.flux.hourglass

import com.flux.hourglass.timer.Clock
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FakeClock(var now: Long = 1_000_000, var wallAt: Long = 1_800_000_000_000, var boots: Int = 5) : Clock {
    override fun elapsed() = now
    override fun wall() = wallAt
    override fun boot() = boots
    fun pass(ms: Long) { now += ms; wallAt += ms }
}

/** 타이머의 상태가 바뀌는 규칙. 1.x의 TimerViewModelTest가 지키던 것도 여기서 지킨다. */
class RunTest {
    private val c = FakeClock()
    private fun started(ms: Long = 60_000, lead: Long = 0) = Run().start(ms, lead, c)

    @Test fun setupIsTheInitialState() { assertEquals(Phase.SETUP, Run().phase); assertEquals(0, Run().remaining(c.now)) }
    @Test fun zeroDurationStaysInSetup() = assertSame(Phase.SETUP, started(0).phase)

    @Test fun remainingFollowsTheClock() {
        val r = started(90_000); assertEquals(Phase.RUNNING, r.phase); assertEquals(90_000, r.total); assertEquals(90_000, r.remaining(c.now))
        c.pass(30_500); assertEquals(59_500, r.remaining(c.now)); c.pass(70_000); assertEquals(0, r.remaining(c.now)); assertEquals(Phase.DONE, r.due(c).phase)
    }

    @Test fun timeStandsStillWhileTheGlassIsTurning() {
        val r = started(10_000, lead = 1_100); c.pass(1_000); assertEquals(10_000, r.remaining(c.now)); c.pass(1_100); assertEquals(9_000, r.remaining(c.now))
        c.pass(8_999); assertEquals(Phase.RUNNING, r.due(c).phase); c.pass(1); assertEquals(Phase.DONE, r.due(c).phase)
    }

    @Test fun pauseKeepsTheTimeLeftHoweverLongItTakes() {
        var r = started(); c.pass(20_000); r = r.pause(c); assertEquals(Phase.PAUSED, r.phase); assertEquals(60_000, r.total)
        c.pass(3_600_000); assertEquals(40_000, r.remaining(c.now)); r = r.resume(0, c); assertEquals(Phase.RUNNING, r.phase); assertEquals(40_000, r.remaining(c.now)); assertEquals(60_000, r.total)
        c.pass(40_000); assertEquals(Phase.DONE, r.due(c).phase)
    }

    @Test fun pauseAndResumeAreNoOpsElsewhere() { val s = Run(); assertSame(s, s.pause(c)); assertSame(s, s.resume(0, c)); val r = started(); assertSame(r, r.resume(0, c)) }
    @Test fun pausingAfterTheEndEnds() { val r = started(); c.pass(60_001); assertEquals(Phase.DONE, r.pause(c).phase); assertEquals(Phase.DONE, r.flip(c).phase) }

    @Test fun flippingTurnsWhatHasFallenIntoWhatIsLeft() {
        var r = started(); c.pass(20_000); r = r.flip(c); assertEquals(20_000, r.remaining(c.now)); c.pass(5_000); r = r.flip(c); assertEquals(45_000, r.remaining(c.now)); assertEquals(60_000, r.total); assertEquals(3, r.turns)
    }

    @Test fun resetClearsTheTime() { val r = started().reset(); assertEquals(Phase.SETUP, r.phase); assertEquals(0, r.total); assertEquals(0, r.remaining(c.now)) }

    @Test fun changingTheWallClockDoesNotMatter() { val r = started(); c.pass(10_000); c.wallAt += 7_200_000; assertEquals(50_000, r.restored(c).remaining(c.now)) }

    @Test fun aRebootIsBridgedByTheWallClock() {
        val r = started(600_000); c.pass(120_000)
        // 기기가 꺼졌다 켜진다. 켜진 뒤 흐른 시간은 처음부터 다시 센다.
        c.boots++; c.now = 30_000; c.wallAt += 60_000
        val back = r.restored(c); assertEquals(Phase.RUNNING, back.phase); assertEquals(420_000, back.remaining(c.now)); assertEquals(c.boots, back.boot)
        c.pass(420_000); assertEquals(Phase.DONE, back.due(c).phase)
    }

    @Test fun aTimerThatEndedWhileTheDeviceWasOffIsDone() { val r = started(); c.boots++; c.now = 20_000; c.wallAt += 3_600_000; assertEquals(Phase.DONE, r.restored(c).due(c).phase) }
    @Test fun aWallClockSetBackNeverAddsTime() { val r = started(); c.boots++; c.now = 20_000; c.wallAt -= 86_400_000; assertEquals(60_000, r.restored(c).remaining(c.now)) }
    @Test fun aPausedTimerSurvivesAReboot() { var r = started(); c.pass(15_000); r = r.pause(c); c.boots++; c.now = 5; assertEquals(45_000, r.restored(c).remaining(c.now)) }
}
