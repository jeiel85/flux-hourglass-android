package com.flux.hourglass.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Timer

/** 끝나는 때에 깨우는 알람. 기기가 잠들어도 제때 울리도록 정확한 알람을 쓴다. */
object Alarms {
    fun exact(context: Context): Boolean = Build.VERSION.SDK_INT < 31 || manager(context).canScheduleExactAlarms()

    fun set(context: Context, endAt: Long) {
        val m = manager(context); val to = intent(context)
        try {
            if (exact(context)) { m.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAt, to); return }
        } catch (e: SecurityException) { Log.w("Hourglass", "정확한 알람이 막혀 있어 어림 알람으로 건다", e) }
        // 사용자가 알람 권한을 꺼 둔 안드로이드 12. 늦을 수 있어 설정 화면에서 알린다.
        m.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAt, to)
    }

    fun cancel(context: Context) = manager(context).cancel(intent(context))

    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)
    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context, 1, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.END), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** 알람과 알림의 단추를 받는다. 앱이 죽어 있으면 이때 프로세스가 새로 뜬다. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = Timer.of(context)
        when (intent.action) {
            END -> {
                val ended = timer.check(); val run = timer.run.value
                Log.i("Hourglass", "알람 도착: 끝남=$ended 화면=${timer.visible} 상태=${run.phase} 어긋남=${SystemClock.elapsedRealtime() - run.endAt}ms")
                if (ended && !timer.visible) Notices.ended(context, this) else if (run.phase == Phase.RUNNING) Alarms.set(context, run.endAt)
            }
            // 끝난 뒤에 알람보다 먼저 눌렀으면 멈출 것이 없다. 끝났다고 알린다.
            PAUSE -> if (timer.check()) { if (!timer.visible) Notices.ended(context, this) } else timer.pause()
            RESUME -> timer.resume(0)
            // 그 사이 밀어서 치웠으면 다시 띄우지 않는다.
            HUSH -> if (Notices.ringing(context)) Notices.quiet(context)
            STOP -> { timer.reset(); Notices.clear(context) }
        }
    }

    companion object {
        const val END = "com.flux.hourglass.END"; const val PAUSE = "com.flux.hourglass.PAUSE"; const val RESUME = "com.flux.hourglass.RESUME"; const val STOP = "com.flux.hourglass.STOP"; const val HUSH = "com.flux.hourglass.HUSH"
    }
}

/** 기기를 다시 켜거나 앱을 새로 깔면 걸어 둔 알람이 사라진다. 다시 건다. */
class RearmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Timer.of(context).rearm()
    }
}
