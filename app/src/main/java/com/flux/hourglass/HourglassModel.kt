package com.flux.hourglass

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Timer
import com.flux.hourglass.ui.MOST
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 고른 시간과 설정을 쥐고, 바뀌면 저장한다. 재는 일은 [Timer]가 한다. */
class HourglassModel(app: Application) : AndroidViewModel(app) {
    val timer = Timer.of(app)
    /** 저장된 것을 읽기 전에는 null. 그동안 유리에 모래를 담지 않는다. */
    data class Choice(val seconds: Int, val kind: DisplayMode)
    private val choices = MutableStateFlow<Choice?>(null); private val habit = MutableStateFlow(Habits()); private val box = MutableStateFlow(SandboxSettings())
    val choice: StateFlow<Choice?> = choices; val habits: StateFlow<Habits> = habit; val sandbox: StateFlow<SandboxSettings> = box

    init {
        viewModelScope.launch {
            habit.value = TimerPreferences.observeHabits(app).first(); box.value = TimerPreferences.observeSandbox(app).first()
            val d = TimerPreferences.observe(app).first(); choices.value = Choice(d.hours * 3600 + d.minutes * 60 + d.seconds, d.mode)
            // 끄는 동안 줄줄이 바뀌어도 마지막 것은 꼭 저장한다. 쓰는 중에 온 값은 마지막 하나만 남는다.
            launch { choices.drop(1).collect { c -> if (c != null) { TimerPreferences.save(app, c.seconds / 3600, c.seconds / 60 % 60, c.seconds % 60, c.kind); delay(150) } } }
            launch { habit.drop(1).collect { TimerPreferences.saveHabits(app, it) } }
            launch { box.drop(1).collect { TimerPreferences.saveSandbox(app, it); delay(150) } }
        }
    }

    fun set(seconds: Int) { choices.value = choices.value?.copy(seconds = seconds.coerceIn(0, MOST)) }
    fun fill(kind: DisplayMode) { choices.value = choices.value?.copy(kind = kind) }
    fun change(h: Habits) { habit.value = h }
    fun change(s: SandboxSettings) { box.value = s }

    /** 고른 시간으로 시작한다. 끝난 뒤에는 같은 시간으로 다시 시작한다. */
    fun start(lead: Long) { val c = choices.value ?: return; val p = timer.run.value.phase; if (p == Phase.SETUP || p == Phase.DONE) timer.start(c.seconds * 1000L, lead) }
}
