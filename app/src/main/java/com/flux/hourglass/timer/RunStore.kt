package com.flux.hourglass.timer

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

class DeviceClock(private val context: Context) : Clock {
    override fun elapsed() = SystemClock.elapsedRealtime()
    override fun wall() = System.currentTimeMillis()
    override fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}

/**
 * 재고 있는 판을 바로 적어 둔다. 알람을 받는 쪽이 앱이 죽은 뒤에도 읽어야 해서 DataStore가 아니라 그 자리에서 쓰고 읽는 저장소를 쓴다.
 * 백업에는 넣지 않는다(다른 기기에서 되살아나면 안 된다).
 */
class RunStore(context: Context) {
    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(): Run = try {
        Run(
            Phase.entries.firstOrNull { it.name == prefs.getString("phase", null) } ?: Phase.SETUP,
            prefs.getLong("total", 0), prefs.getLong("end_at", 0), prefs.getLong("end_wall", 0), prefs.getInt("boot", 0), prefs.getLong("held", 0), prefs.getInt("turns", 0),
        )
    } catch (_: ClassCastException) { Run() }

    fun save(r: Run) {
        prefs.edit().putString("phase", r.phase.name).putLong("total", r.total).putLong("end_at", r.endAt).putLong("end_wall", r.endWall).putInt("boot", r.boot).putLong("held", r.held).putInt("turns", r.turns).commit()
    }

    companion object { const val NAME = "timer_run" }
}
