package com.flux.hourglass.glass

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

/** -π에서 π 사이로 접는다. */
fun wrap(a: Float): Float { var x = a % TAU; if (x > PI.toFloat()) x -= TAU; if (x < -PI.toFloat()) x += TAU; return x }
const val TAU = 6.2831855f

/** 기기가 놓인 모습. [angle]은 방의 위쪽이 화면에서 왼쪽으로 돌아간 각, [leanX]·[leanY]는 평소 들고 있던 자세에서 기운 정도. */
data class Pose(val angle: Float = 0f, val leanX: Float = 0f, val leanY: Float = 0f)

/**
 * 가속도에서 기기의 기울기, 뒤집힘, 흔들림을 읽는다. 안드로이드에 기대지 않는다.
 * 값은 화면 기준(x 오른쪽, y 위, z 보는 사람 쪽)이고, 똑바로 세워 들면 (0, 9.8, 0)이다.
 */
class Level {
    private var gx = 0f; private var gy = 9.8f; private var gz = 0f
    private var restX = 0f; private var restZ = 0f
    private var angle = 0f; private var held = 0f; private var calm = 0f; private var fresh = true
    /** 기기가 바로 서 있으면 1, 거꾸로 서 있으면 -1. */
    var way = 1; private set
    var pose = Pose(); private set
    /** 이번에 뒤집혔는지 */
    var flipped = false; private set
    /** 이번에 흔들린 세기(0이면 가만히 있음) */
    var jolt = 0f; private set

    /** 화면이 다시 떴을 때. 지금 자세를 처음 자세로 삼는다. 이때 거꾸로 있어도 뒤집은 것으로 치지 않는다. */
    fun restart() { fresh = true }

    fun feed(x: Float, y: Float, z: Float, dt: Float) {
        flipped = false; jolt = 0f
        if (!(x + y + z).isFinite() || dt <= 0) return
        val k = if (fresh) 1f else 1 - exp(-dt / 0.09f)
        gx += (x - gx) * k; gy += (y - gy) * k; gz += (z - gz) * k
        // 눕혀 두면 화면 안에서 어느 쪽이 위인지 알 수 없다. 그때는 마지막 방향을 지킨다.
        val upright = hypot(gx, gy); val to = atan2(-gx, gy)
        if (fresh) { fresh = false; restX = gx; restZ = gz; angle = if (upright > 2.2f) to else 0f; way = if (upright > 5f && cos(to) < 0) -1 else 1; held = 0f; calm = 0.5f }
        val sure = ((upright - 2.2f) / 3f).coerceIn(0f, 1f)
        angle = wrap(angle + wrap(to - angle) * (1 - exp(-dt * 16 * sure)))
        val slow = 1 - exp(-dt / 6f); restX += (gx - restX) * slow; restZ += (gz - restZ) * slow
        pose = Pose(angle, ((gx - restX) / 9.8f).coerceIn(-1f, 1f), ((gz - restZ) / 9.8f).coerceIn(-1f, 1f))
        // 손에서 잠깐 스친 것과 헷갈리지 않게, 거의 거꾸로 선 채 잠시 머물러야 뒤집은 것으로 본다.
        val over = abs(wrap(to - if (way > 0) 0f else PI.toFloat()))
        held = if (upright > 5f && over > TURNED) held + dt else 0f
        if (held > HOLD) { way = -way; held = 0f; flipped = true }
        calm -= dt; val shake = sqrt((x - gx) * (x - gx) + (y - gy) * (y - gy) + (z - gz) * (z - gz))
        if (shake > 7f && calm <= 0) { jolt = ((shake - 5f) / 16f).coerceIn(0.1f, 1f); calm = 0.09f }
    }

    companion object { const val TURNED = 2.45f; const val HOLD = 0.45f }   // 140도
}
