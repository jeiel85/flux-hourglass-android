package com.flux.hourglass

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.flux.hourglass.alarm.AlarmReceiver
import com.flux.hourglass.alarm.RearmReceiver
import com.flux.hourglass.timer.Clock
import com.flux.hourglass.timer.DeviceClock
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Timer
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSystemClock

/** 앱이 뒤에 있거나 죽었거나 기기가 다시 켜져도 제시간에 끝을 알리는지. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val alarms = app.getSystemService(AlarmManager::class.java); private val notes = app.getSystemService(NotificationManager::class.java)
    private val timer get() = Timer.of(app)
    private val END = 2; private val GOING = 1
    /** 벽시계도 함께 흐르고, 다시 켜면 켜진 횟수가 는다. */
    private var boots = 5; private val born = SystemClock.elapsedRealtime()
    private val clock = object : Clock { override fun elapsed() = SystemClock.elapsedRealtime(); override fun wall() = 1_800_000_000_000 + elapsed() - born; override fun boot() = boots }
    private fun end() = shadowOf(notes).getNotification(END); private fun going() = shadowOf(notes).getNotification(GOING)
    private fun next() = shadowOf(alarms).peekNextScheduledAlarm()
    private fun pass(seconds: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
    /** 알람이 울린다. 앱의 프로세스는 죽어 있었다. */
    private fun ring(dead: Boolean = true, action: String = AlarmReceiver.END) { if (dead) Timer.forget(); AlarmReceiver().onReceive(app, Intent(app, AlarmReceiver::class.java).setAction(action)) }
    private fun reboot() { boots++; shadowOf(alarms).scheduledAlarms.clear(); Timer.forget(); RearmReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)) }

    @Before fun setUp() { Timer.clock = { clock }; Timer.forget(); runBlocking { app.timerDataStore.edit { it.clear() } }; ShadowAlarmManager.setCanScheduleExactAlarms(true); shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS) }
    @After fun tearDown() { Timer.forget(); Timer.clock = ::DeviceClock }

    @Test fun startingSetsAnExactAlarmThatWakesTheDevice() {
        val at = SystemClock.elapsedRealtime(); timer.start(60_000, 1_100)
        val a = next()!!; assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, a.type); assertEquals(at + 61_100, a.triggerAtMs); assertTrue("잠든 동안에도", a.isAllowWhileIdle)
    }

    @Test fun theAlarmFollowsPauseResumeFlipAndStop() {
        timer.start(60_000, 0); pass(20); timer.pause(); assertNull(next())
        timer.resume(0); assertEquals(SystemClock.elapsedRealtime() + 40_000, next()!!.triggerAtMs)
        pass(10); timer.flip(); assertEquals(SystemClock.elapsedRealtime() + 30_000, next()!!.triggerAtMs); assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        timer.reset(); assertNull(next())
    }

    @Test fun aDeadAppStillAnnouncesTheEnd() {
        timer.start(60_000, 0); pass(60); ring()
        val n = end(); assertNotNull(n); assertEquals("end_sound", n.channelId); assertTrue("치울 때까지 되풀이", n.flags and Notification.FLAG_INSISTENT != 0); assertEquals(Notification.CATEGORY_ALARM, n.category)
        assertEquals(Phase.DONE, timer.run.value.phase); val sound = notes.getNotificationChannel("end_sound"); assertEquals(NotificationManager.IMPORTANCE_HIGH, sound.importance); assertEquals(android.media.AudioAttributes.USAGE_ALARM, sound.audioAttributes.usage)
        // 1분 뒤에는 소리 없는 알림으로 바뀐다.
        pass(60); ring(action = AlarmReceiver.HUSH); assertEquals("end_quiet", end().channelId)
    }

    @Test fun anEndSwipedAwayDoesNotComeBack() { timer.start(60_000, 0); pass(60); ring(); notes.cancel(END); pass(60); ring(action = AlarmReceiver.HUSH); assertNull(end()) }

    /** 끝난 뒤, 알람보다 먼저 알림의 멈춤을 눌렀다. */
    @Test fun pausingTooLateStillAnnouncesTheEnd() { timer.start(60_000, 0); timer.hide(); pass(60); ring(dead = false, action = AlarmReceiver.PAUSE); assertEquals(Phase.DONE, timer.run.value.phase); assertNotNull(end()); assertNull(going()) }

    @Test fun theVisibleAppAnnouncesTheEndItself() { timer.start(5_000, 0); timer.show(); pass(5); ring(dead = false); assertNull(end()); assertEquals(Phase.DONE, timer.run.value.phase) }

    @Test fun anAlarmForAnOldRunIsIgnored() { timer.start(60_000, 0); pass(30); timer.pause(); ring(); assertNull(end()); assertEquals(Phase.PAUSED, timer.run.value.phase) }
    @Test fun anEarlyAlarmIsSetAgain() { timer.start(60_000, 0); val at = next()!!.triggerAtMs; shadowOf(alarms).scheduledAlarms.clear(); pass(30); ring(); assertNull(end()); assertEquals(at, next()!!.triggerAtMs) }

    @Test fun leavingTheAppShowsTheTimeLeft() {
        timer.show(); timer.start(600_000, 0); assertNull(going()); timer.hide(); val n = going(); assertNotNull(n); assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)); assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)); assertEquals(2, n.actions.size)
        ring(dead = false, action = AlarmReceiver.PAUSE); assertEquals(Phase.PAUSED, timer.run.value.phase); assertNull(next()); ring(dead = false, action = AlarmReceiver.RESUME); assertEquals(Phase.RUNNING, timer.run.value.phase); assertNotNull(next())
        ring(dead = false, action = AlarmReceiver.STOP); assertNull(going()); assertNull(next()); timer.show(); assertNull(going())
    }

    @Test fun rebootingSetsTheAlarmAgain() {
        timer.start(600_000, 0); ShadowSystemClock.advanceBy(Duration.ofSeconds(100)); reboot()
        assertEquals(Phase.RUNNING, timer.run.value.phase); val left = timer.remaining(); assertTrue("$left", left in 499_000L..500_000L); assertEquals(SystemClock.elapsedRealtime() + left, next()!!.triggerAtMs)
    }
    @Test fun aTimerThatRanOutWhileTheDeviceWasOffIsAnnouncedLate() { timer.start(60_000, 0); pass(3_600); reboot(); assertNotNull(end()); assertEquals(Phase.DONE, timer.run.value.phase) }

    @Test fun withoutNotificationsTheTimerStillEnds() { shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS); timer.start(60_000, 0); timer.hide(); assertNull(going()); pass(60); ring(); assertNull(end()); assertEquals(Phase.DONE, timer.run.value.phase) }

    @Test @Config(sdk = [31]) fun withoutExactAlarmsAnInexactOneIsSet() { ShadowAlarmManager.setCanScheduleExactAlarms(false); timer.start(60_000, 0); val a = next(); assertNotNull(a); assertTrue(a!!.isAllowWhileIdle) }

    @Test fun finishedRunsAreForgottenOnceSeen() { timer.show(); timer.start(5_000, 0); pass(5); timer.check(); timer.touched(); timer.hide(); assertNull(end()); Timer.forget(); assertEquals(Phase.SETUP, timer.run.value.phase) }

    @Test fun anEndNobodySawLeavesAQuietNote() {
        // 끝을 알리는 동안 아무도 건드리지 않았고, 화면이 꺼졌다.
        timer.show(); timer.start(5_000, 0); pass(5); timer.check(); timer.hide(); assertEquals("end_quiet", end().channelId); assertEquals(Phase.DONE, timer.run.value.phase)
        // 돌아와서 열면 끝난 화면이 보이고, 다시 나가면 잊는다.
        timer.show(); assertNull(end()); assertEquals(Phase.DONE, timer.run.value.phase); timer.hide(); assertNull(end()); assertEquals(Phase.SETUP, timer.run.value.phase)
    }

    @Test fun settingsFromOneElevenCarryOver() = runBlocking {
        // 1.11.0이 쓰던 열쇠와 값 그대로
        app.timerDataStore.edit { p ->
            p[androidx.datastore.preferences.core.intPreferencesKey("last_hours")] = 1; p[androidx.datastore.preferences.core.intPreferencesKey("last_minutes")] = 25; p[androidx.datastore.preferences.core.intPreferencesKey("last_seconds")] = 30
            p[androidx.datastore.preferences.core.stringPreferencesKey("last_mode")] = "WATER"; p[androidx.datastore.preferences.core.floatPreferencesKey("sandbox_gravity_scale")] = 1.7f; p[androidx.datastore.preferences.core.floatPreferencesKey("sandbox_particle_size")] = 1.4f; p[androidx.datastore.preferences.core.floatPreferencesKey("sandbox_particle_count")] = 2f
        }
        assertEquals(LastDuration(1, 25, 30, DisplayMode.WATER), TimerPreferences.observe(app).first()); assertEquals(SandboxSettings(1.7f, 1.4f), TimerPreferences.observeSandbox(app).first()); assertEquals(Habits(), TimerPreferences.observeHabits(app).first())
        val h = Habits(EndSignal.VIBRATE, RoomLight.DAY, true, false, false); TimerPreferences.saveHabits(app, h); assertEquals(h, TimerPreferences.observeHabits(app).first()); assertEquals(DisplayMode.WATER, TimerPreferences.observe(app).first().mode)
        // 끝 신호를 진동으로 골랐으면 알림도 진동 통로로 간다.
        timer.start(60_000, 0); pass(60); ring(); assertEquals("end_vibrate", end().channelId)
        for ((old, new) in listOf("SAND" to DisplayMode.SAND, "LED" to DisplayMode.LED, "FIRE" to DisplayMode.FIRE, "모르는 값" to DisplayMode.SAND, null to DisplayMode.SAND)) assertEquals(new, DisplayMode.parse(old))
    }
}
