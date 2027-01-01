package com.flux.hourglass.glass

import com.flux.hourglass.sand.SandSim
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.timer.Run
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 화면이 바라는 모습. UI 쪽이 한 장면에 한 번 통째로 넘긴다. */
data class Wish(
    val run: Run = Run(),
    /** 고르고 있는 시간(ms). 재는 중에는 쓰지 않는다. */
    val setting: Long = 60_000,
    /** 0 모래, 1 쇠구슬, 2 밤바다, 3 불씨 */
    val kind: Int = 0,
    val grain: Float = 1f,
    /** 기울기에 얼마나 민감한지 */
    val lean: Float = 1f,
    /** 기기가 바로 서 있으면 1, 거꾸로면 -1 */
    val way: Int = 1,
    val day: Boolean = false,
    /** 유리를 옆으로 비켜 세우는 정도(0~1). 설정을 열었을 때. */
    val aside: Float = 0f,
    /** 저장된 시간과 재료를 다 읽었는지. 그 전에는 모래를 담지 않는다. */
    val ready: Boolean = true,
)

/**
 * 타이머의 상태를 유리와 모래의 움직임으로 옮긴다. 안드로이드와 OpenGL에 기대지 않아 그대로 시험할 수 있다.
 * 위에 남은 알갱이 수는 언제나 남은 시간에서 셈한다: 남은 수 = 올림(모두 × 남은 시간 / 처음 시간).
 */
class Scene(private val build: (Runnable) -> Unit = { it.run() }) {
    private class Made(val key: Pair<Int, Float>, val sim: SandSim)

    var sim: SandSim? = null; private set
    var kind = 0; private set
    /** 유리가 화면에서 왼쪽으로 돌아간 각 */
    var turn = 0f; private set
    /** 방의 위쪽이 화면에서 왼쪽으로 돌아간 각 */
    var room = 0f; private set
    var zoom = 1f; private set
    var aside = 0f; private set
    var day = -1f; private set
    /** 줄기의 굵기(0이면 없음)와, 끝났을 때 유리를 훑는 빛의 자리 */
    var flow = 0f; private set
    var gleam = -2f; private set
    var leanX = 0f; private set
    var leanY = 0f; private set
    /** 모래가 떨어지는 쪽(유리 기준) */
    var downX = 0f; private set
    var downY = -1f; private set
    /** 유리도 눈길도 가만히 있고 모래만 흐르는지. 그리는 쪽이 장수를 줄여도 된다. */
    var calm = false; private set
    /** 움직이는 것이 하나도 없는지. 그리는 쪽이 거의 그리지 않아도 된다. */
    var still = false; private set
    /** 이번 장면에 모래가 내는 소리의 세기: 흐르는 것과 구르는 것 */
    var rush = 0f; private set
    var slide = 0f; private set
    /** 위에 있는(또는 있어야 할) 방 */
    var upper = 1; private set

    private var wanted: Pair<Int, Float>? = null
    @Volatile private var made: Made? = null
    private var turns = 0; private var first = true; private var phase = Phase.SETUP
    private var from = 0f; private var goal = 0f; private var upright = 0f; private var going = 1f; private var lasts = 1f
    private var fall = 0f; private var near = 0.55f; private var gleaming = 9f; private var owe = 0f
    private var wide = 1f

    /** 화면의 가로세로 비 */
    fun shape(w: Int, h: Int) { wide = w / h.toFloat().coerceAtLeast(1f) }

    /**
     * 한 장면만큼 흘린다. 초당 20장을 못 그리는 기기에서도 모래가 시계를 따라가도록 긴 장면은 잘라서 셈한다.
     * 그보다 더 느리면 모래의 움직임은 놓쳐도 유리는 제때 돈다.
     */
    fun frame(dt: Float, w: Wish, pose: Pose, remaining: Long) {
        val n = ceil(dt / LONGEST).toInt().coerceIn(1, 5); val part = dt / n
        for (i in n - 1 downTo 0) advance(part, w, pose, if (w.run.phase == Phase.RUNNING) min(remaining + (i * part * 1000).toLong(), w.run.total) else remaining)
    }

    private fun advance(dt: Float, w: Wish, pose: Pose, remaining: Long) {
        val step = dt.coerceIn(0.001f, LONGEST)
        fun ease(a: Float, b: Float, rate: Float) = if (abs(b - a) < 1e-4f) b else a + (b - a) * (1 - exp(-step * rate))
        day = if (day < 0) (if (w.day) 1f else 0f) else ease(day, if (w.day) 1f else 0f, 5f)
        aside = if (first) w.aside else ease(aside, w.aside, 7f)
        room = pose.angle; leanX = ease(leanX, pose.leanX, 9f); leanY = ease(leanY, pose.leanY, 9f)

        rotate(w, dt)
        val turning = going < 1f
        val run = w.run; val flat = run.phase == Phase.PAUSED
        near = ease(near, if (flat) 1f else 0.55f, 5f); zoom = fit(turn, near) * (1 - 0.06f * (near - 0.55f) / 0.45f)

        // 모래가 느끼는 아래쪽. 재는 중에는 목에서 너무 멀어지지 않게 기울기를 막는다. 눕혀도 시간은 흐르기 때문이다.
        val stand = if (w.way > 0) 0f else PI.toFloat()
        var down = wrap(stand + (wrap(room - stand) * w.lean).coerceIn(-PI.toFloat(), PI.toFloat()) - turn)
        if (run.phase == Phase.RUNNING && !turning) { val axis = if (upper == 1) 0f else PI.toFloat(); down = axis + wrap(down - axis).coerceIn(-LIMIT, LIMIT) }
        fall = if (first) down else wrap(fall + wrap(down - fall).coerceIn(-16 * step, 16 * step))
        downX = sin(fall); downY = -cos(fall)

        val s = stuff(w) ?: return
        measure(s, w, remaining, turning, step)
        s.warm = when (run.phase) { Phase.SETUP -> SandSim.BOTH; Phase.RUNNING -> upper; else -> SandSim.NEITHER }
        s.step(step, downX, downY, 1f)
        rush = flow; slide = (s.landed * 0.4f + s.rolled) / s.max
        if (run.phase == Phase.DONE && phase == Phase.RUNNING) gleaming = 0f
        gleaming += step; gleam = if (gleaming < 3.2f) -1.35f + (gleaming % 1.6f) / 1.6f * 2.9f else -2f
        phase = run.phase; first = false
        calm = !turning && gleam < -1.9f && abs(aside - w.aside) < 1e-3f && abs(day - (if (w.day) 1f else 0f)) < 1e-3f && abs(leanX - pose.leanX) + abs(leanY - pose.leanY) < 0.004f
        still = calm && s.moving() == 0 && s.flying() == 0 && flow < 0.01f
    }

    /** 손가락이 유리를 문지른 자리(유리 좌표)와 움직인 빠르기. */
    fun poke(x: Float, y: Float, vx: Float, vy: Float) { sim?.poke(x, y, 0.045f, vx.coerceIn(-1.4f, 1.4f), vy.coerceIn(-1.4f, 1.4f)) }
    fun jolt(power: Float) { sim?.jolt(power) }

    /** 알갱이를 새로 만드는 데 시간이 걸려서 다른 곳에서 만들고, 다 되면 바꿔 넣는다. */
    private fun stuff(w: Wish): SandSim? {
        if (!w.ready) return sim
        val key = w.kind to w.grain.coerceIn(FINE, if (w.kind == 1) 1.25f else COARSE)
        if (key != wanted) { wanted = key; build { val p = pitch(key.first, key.second); made = Made(key, SandSim(room(p), p)) } }
        made?.takeIf { it.key == wanted }?.let { m ->
            made = null; val fresh = sim == null; sim = m.sim; kind = key.first
            m.sim.stirFade = if (kind == 2) 1.1f else 2.4f; m.sim.heatFade = 0.16f
            if (w.run.phase != Phase.SETUP || fresh) settle(m.sim, w, if (w.run.phase == Phase.SETUP) 0 else w.run.held)
        }
        return sim
    }

    private fun measure(s: SandSim, w: Wish, remaining: Long, turning: Boolean, dt: Float) {
        val run = w.run; val lower = 1 - upper; var stream = 0f
        when (run.phase) {
            Phase.SETUP -> {
                val want = (s.max * fill(w.setting)).roundToInt(); val stray = s.countIn(upper)
                if (stray > 0 && !turning) { s.release(upper, min(stray, 260), true); stream = 0.9f }
                // 고른 시간만큼 목에서 쏟아 붓거나 걷어 낸다.
                val gap = want - s.count()
                if (gap > 0) { owe += maxOf(gap * 2.2f, s.max * 0.25f) * dt; val n = owe.toInt(); owe -= n; s.pour(lower, min(n, min(gap, s.max / 50))); stream = 0.9f } else { owe = 0f; if (gap < 0) s.skim(min(-gap, s.max / 45)) }
            }
            Phase.RUNNING -> {
                if (s.count() < s.max * fill(run.total) * 0.5f) settle(s, w, remaining)
                val all = s.count(); val left = ceil(all * (remaining / run.total.toDouble())).toInt().coerceIn(0, all); val extra = s.countIn(upper) - left
                // 한동안 그리지 않았으면(뒤로 갔다 왔으면) 그 사이 흐른 만큼 한꺼번에 옮겨 놓는다.
                if (extra > maxOf(600f, all * 0.12f) && !turning || extra < -all * 0.02f) settle(s, w, remaining)
                else if (extra > 0) s.release(upper, extra, remaining == 0L || extra > maxOf(40f, all * 0.01f))
                if (!turning && remaining < run.held && remaining > 0) { val rate = all * 1000f / run.total; stream = (0.10f + 0.42f * log10(1 + rate) / 2.7f).coerceIn(0.12f, 0.62f) }
            }
            Phase.PAUSED -> if (s.count() == 0) settle(s, w, remaining)
            Phase.DONE -> { if (s.count() == 0) settle(s, w, 0) else s.release(upper, s.countIn(upper), true) }
        }
        flow = if (abs(stream - flow) < 0.005f) stream else flow + (stream - flow) * (1 - exp(-dt * 9))
    }

    /** 모래를 그 시각의 모습으로 바로 놓는다. */
    private fun settle(s: SandSim, w: Wish, remaining: Long) {
        val total = if (w.run.phase == Phase.SETUP) w.setting else w.run.total
        s.clear(); s.step(1e-4f, downX, downY, 1f)
        val all = (s.max * fill(total)).roundToInt(); val left = if (total <= 0) 0 else ceil(all * (remaining / total.toDouble())).toInt().coerceIn(0, all)
        s.heap(upper, left, -0.42f); s.heap(1 - upper, all - left, 0.52f); owe = 0f
    }

    /** 유리가 화면에서 도는 것. 위가 될 방이 정말 위로 오게 세우고, 멈추면 눕힌다. */
    private fun rotate(w: Wish, dt: Float) {
        if ((w.run.turns - turns) % 2 != 0 && !first) upper = 1 - upper
        turns = w.run.turns
        val side = if ((upper == 1) == (w.way > 0)) 0f else PI.toFloat()
        if (first) { upright = side } else if (abs(wrap(upright - side)) > 1f) upright += PI.toFloat()
        val to = if (w.run.phase == Phase.PAUSED) upright - PI.toFloat() / 2 else upright
        if (first) { turn = to; goal = to; going = 1f; return }
        if (abs(to - goal) > 1e-3f) { from = turn; goal = to; going = 0f; lasts = (TURN * abs(goal - from) / PI.toFloat()).coerceIn(0.5f, TURN) }
        if (going < 1f) {
            going = min(1f, going + dt / lasts); val t = going; turn = from + (goal - from) * (t * t * t * (t * (6 * t - 15) + 10))
            if (going >= 1f) { while (goal > TAU) { goal -= TAU; upright -= TAU }; turn = goal }
        }
    }

    /** 돌아간 유리가 화면에 다 들어오려면 얼마나 줄여야 하는지. [k]가 1이면 다 들어오고, 작으면 조금 넘치게 둔다. */
    private fun fit(a: Float, k: Float): Float {
        val c = cos(a); val s = sin(a); val w = wide; val unit = min(0.5f / TALL, w / 2 / WIDE)
        val across = sqrt(WIDE * WIDE * c * c + TALL * TALL * s * s); val up = sqrt(TALL * TALL * c * c + WIDE * WIDE * s * s)
        return min(1f, min(w / 2 / (across * unit), 0.5f / (up * unit))).pow(k)
    }

    companion object {
        /** 모래를 한 번에 흘리는 가장 긴 시간(초). 더 길면 알갱이가 벽을 건너뛴다. */
        private const val LONGEST = 0.05f
        /** 유리가 반 바퀴 도는 데 걸리는 시간(초) */
        const val TURN = 1.1f
        /** 재는 중에 모래가 느끼는 기울기의 끝. 65도 */
        private const val LIMIT = 1.13f
        /** 유리를 둘러싼 자리의 반높이와 반너비(유리 단위) */
        const val TALL = 1.03f; const val WIDE = 0.455f

        /** 알갱이 굵기의 아래위. 더 잘면 셈이 무겁고, 쇠구슬은 더 굵으면 목을 지날 수 없다. */
        const val FINE = 0.8f; const val COARSE = 2.2f

        fun pitch(kind: Int, grain: Float): Float = (if (kind == 1) 0.0115f else 0.00465f) * grain
        /** 방 하나를 넉넉히 채우는 알갱이 수 */
        fun room(pitch: Float): Int = (0.4325f / (pitch * pitch)).roundToInt()

        /** 그 시간에 쓸 모래의 양(0~1). 10초까지는 시간에 비례하고, 그 뒤로는 차츰 늘어 한 시간이면 가득 찬다. */
        fun fill(ms: Long): Float {
            val s = ms / 1000f
            return if (s <= 0) 0f else if (s <= 10) 0.25f * s / 10 else (0.25f + 0.75f * ln(s / 10) / ln(360f)).coerceAtMost(1f)
        }
    }
}
