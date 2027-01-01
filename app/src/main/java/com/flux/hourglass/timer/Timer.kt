package com.flux.hourglass.timer

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.VisibleForTesting
import com.flux.hourglass.alarm.Alarms
import com.flux.hourglass.alarm.Notices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 타이머 하나. 화면과 알람이 함께 쓴다.
 * 바뀔 때마다 적어 두고, 끝나는 때에 알람을 걸고, 앱이 보이지 않으면 알림을 맞춘다.
 */
class Timer(private val context: Context, private val clock: Clock = DeviceClock(context)) {
    private val store = RunStore(context)
    private val state = MutableStateFlow(store.load().restored(clock))
    val run: StateFlow<Run> = state
    /** 화면이 앞에 떠 있는지. 떠 있으면 끝을 화면이 알리고, 아니면 알림이 알린다. */
    @Volatile var visible = false
        private set

    /** 끝난 것을 사용자가 알아챘는지. 화면을 건드렸거나, 끝난 뒤에 앱을 열었으면 알아챈 것이다. */
    private var seen = false

    fun remaining(): Long = state.value.remaining(clock.elapsed())

    fun start(duration: Long, lead: Long) = change { it.start(duration, lead, clock) }
    fun pause() = change { it.pause(clock) }
    fun resume(lead: Long) = change { it.resume(lead, clock) }
    fun flip() = change { it.flip(clock) }
    fun reset() = change { it.reset() }
    /** 시간이 다 됐는지 살핀다. 화면이 매 장면 부르고, 알람이 울려도 부른다. 방금 끝났으면 true. */
    fun check(): Boolean { val before = state.value.phase; change { it.due(clock) }; return before == Phase.RUNNING && state.value.phase == Phase.DONE }

    @Synchronized private fun change(step: (Run) -> Run) {
        val old = state.value; val new = step(old); if (new == old) return
        store.save(new); state.value = new; if (new.phase == Phase.DONE) seen = false
        if (new.phase == Phase.RUNNING) Alarms.set(context, new.endAt) else Alarms.cancel(context)
        Notices.sync(context, this)
    }

    fun show() { visible = true; if (state.value.phase == Phase.DONE) seen = true; Notices.clear(context) }
    fun touched() { if (state.value.phase == Phase.DONE) seen = true }
    fun hide() {
        visible = false
        // 끝난 것을 보고 나갔으면 다음에는 새로 고르는 화면부터 연다. 아무도 못 본 채 화면이 꺼졌으면 끝났다는 알림을 남긴다.
        if (state.value.phase != Phase.DONE) Notices.sync(context, this) else if (seen) reset() else Notices.quiet(context)
    }

    /** 기기를 다시 켰거나 앱을 새 판으로 바꾼 뒤 알람을 다시 건다. 끄고 있던 사이에 끝났으면 늦게라도 알린다. */
    fun rearm() {
        val saved = store.load(); val now = saved.restored(clock).due(clock)
        store.save(now); state.value = now
        if (now.phase == Phase.RUNNING) Alarms.set(context, now.endAt)
        if (saved.phase == Phase.RUNNING && now.phase == Phase.DONE) Notices.ended(context) else Notices.sync(context, this)
    }

    /** 끝나는 때의 시계. 알림의 거꾸로 가는 시계에 쓴다. */
    fun endWall(): Long = clock.wall() + remaining()

    companion object {
        @SuppressLint("StaticFieldLeak") @Volatile private var one: Timer? = null   // 앱 문맥만 붙잡는다
        fun of(context: Context): Timer = one ?: synchronized(this) { one ?: context.applicationContext.let { Timer(it, clock(it)) }.also { one = it } }
        /** 시험에서는 가짜 시계를 넣는다. */
        @VisibleForTesting var clock: (Context) -> Clock = ::DeviceClock
        /** 시험에서 프로세스가 죽었다 살아난 것을 흉내 낸다. */
        @VisibleForTesting fun forget() { one = null }
    }
}
