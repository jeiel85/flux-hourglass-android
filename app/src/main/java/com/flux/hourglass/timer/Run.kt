package com.flux.hourglass.timer

enum class Phase { SETUP, RUNNING, PAUSED, DONE }

/** 지금이 언제인지. 시험에서는 가짜로 바꾼다. [elapsed]는 켜진 뒤 흐른 시간이라 사용자가 시계를 바꿔도 흔들리지 않는다. */
interface Clock {
    fun elapsed(): Long
    fun wall(): Long
    /** 기기가 몇 번째로 켜진 것인지. 이 값이 바뀌면 [elapsed]는 처음부터 다시 센다. */
    fun boot(): Int
}

/**
 * 재고 있는 한 판. 바꿀 때마다 새로 만든다.
 * 남은 시간은 세어 두는 값이 아니라 끝나는 때([endAt])에서 언제나 다시 구하는 값이다. 그래서 화면이 꺼지거나 앱이 죽어도 어긋나지 않는다.
 */
data class Run(
    val phase: Phase = Phase.SETUP,
    /** 처음 맞춘 시간 */
    val total: Long = 0,
    /** 끝나는 때(elapsed 기준). RUNNING·DONE에서만 뜻이 있다. */
    val endAt: Long = 0,
    /** 끝나는 때(시계 기준). 기기를 다시 켠 뒤에는 이것으로 되살린다. */
    val endWall: Long = 0,
    val boot: Int = 0,
    /** 멈춘 때 남아 있던 시간. 흐르는 중에는 남은 시간이 넘지 못하는 위쪽 끝. */
    val held: Long = 0,
    /** 유리를 뒤집은 횟수. 그리는 쪽이 어느 방이 위인지 아는 데 쓴다. */
    val turns: Int = 0,
) {
    fun remaining(now: Long): Long = when (phase) {
        Phase.SETUP -> total
        Phase.RUNNING -> (endAt - now).coerceIn(0, held)
        Phase.PAUSED -> held
        Phase.DONE -> 0
    }

    /** [lead]는 유리가 돌아 서는 데 걸리는 시간. 모래가 흐르기 시작할 때부터 잰다. */
    fun start(duration: Long, lead: Long, c: Clock): Run = if (duration <= 0) this else go(duration, duration, lead, c, turns + 1)

    fun pause(c: Clock): Run = if (phase != Phase.RUNNING) this else due(c).let { if (it.phase == Phase.DONE) it else copy(phase = Phase.PAUSED, held = remaining(c.elapsed())) }

    fun resume(lead: Long, c: Clock): Run = if (phase != Phase.PAUSED) this else go(total, held, lead, c, turns)

    /** 흐르던 모래시계를 뒤집는다. 아래에 쌓였던 만큼이 이제 남은 시간이다. */
    fun flip(c: Clock): Run = if (phase != Phase.RUNNING) this else due(c).let { if (it.phase == Phase.DONE) it else go(total, (total - remaining(c.elapsed())).coerceAtLeast(1), 0, c, turns + 1) }

    /** 끝날 때가 지났으면 끝난 것으로 바꾼다. */
    fun due(c: Clock): Run = if (phase == Phase.RUNNING && c.elapsed() >= endAt) copy(phase = Phase.DONE, held = 0) else this

    fun reset(): Run = Run(turns = turns)

    /**
     * 저장했던 것을 되살린다. 그 사이 기기가 꺼졌다 켜졌으면 시계로 다시 맞춘다.
     * 끝났는지는 여기서 정하지 않는다. 그래야 되살린 쪽이 '방금 끝났다'를 알아채고 알릴 수 있다([due]).
     */
    fun restored(c: Clock): Run {
        if (phase != Phase.RUNNING || boot == c.boot()) return this
        val left = (endWall - c.wall()).coerceIn(0, held)
        return copy(endAt = c.elapsed() + left, boot = c.boot())
    }

    private fun go(total: Long, left: Long, lead: Long, c: Clock, turns: Int) =
        Run(Phase.RUNNING, total, c.elapsed() + lead + left, c.wall() + lead + left, c.boot(), left, turns)
}
