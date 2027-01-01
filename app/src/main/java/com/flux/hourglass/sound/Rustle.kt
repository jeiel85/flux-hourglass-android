package com.flux.hourglass.sound

import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 모래 흐르는 소리를 그 자리에서 만든다. 안드로이드에 기대지 않아 소리 없이도 시험할 수 있다.
 * 바탕은 좁은 대역의 잡음이고, 그 위에 알갱이 하나하나가 유리에 부딪히는 아주 짧은 소리가 얹힌다.
 */
class Rustle(private val rate: Int) {
    private val rnd = Random(11)
    private var low = 0f; private var high = 0f; private var level = 0f; private var slid = 0f; private var swell = 0.0
    private val phase = FloatArray(VOICES); private val pitch = FloatArray(VOICES); private val loud = FloatArray(VOICES); private val fade = FloatArray(VOICES); private var next = 0

    /** [kind] 재료, [rush] 흐르는 세기(0~1), [slide] 더미가 무너지는 세기(0~1). */
    fun fill(out: ShortArray, kind: Int, rush: Float, slide: Float) {
        val flow = sqrt(rush.coerceIn(0f, 1f)) * (if (rush > 0.01f) 1 else 0); val fallen = (slide * 14f).coerceIn(0f, 1f)
        // 재료마다 다른 것: 잡음이 걸러지는 위아래 끝, 바탕의 크기, 부딪히는 소리의 잦기(초당)·높이·여운
        val t = TONES[kind.coerceIn(0, TONES.lastIndex)]; val a = 1 - exp(-2 * PI.toFloat() * t.top / rate); val b = 1 - exp(-2 * PI.toFloat() * t.bottom / rate)
        for (i in out.indices) {
            level += (flow - level) * 0.00012f; slid += (fallen - slid) * 0.0006f; swell += 2 * PI * 0.13 / rate
            val n = rnd.nextFloat() * 2 - 1; low += (n - low) * a; high += (low - high) * b
            var v = (low - high) * t.bed * (level * (0.86f + 0.14f * sin(swell).toFloat()) + 1.5f * slid)
            if (rnd.nextFloat() * rate < t.ticks * (level + 2.5f * slid)) { next = (next + 1) % VOICES; phase[next] = 0f; pitch[next] = t.pitch * (0.7f + 0.9f * rnd.nextFloat()); loud[next] = t.tick * (0.25f + 0.75f * rnd.nextFloat() * rnd.nextFloat()); fade[next] = exp(-1f / (rate * t.ring * (0.6f + 0.8f * rnd.nextFloat()))) }
            for (k in 0 until VOICES) if (loud[k] > 0.0004f) { phase[k] += pitch[k] / rate; if (phase[k] > 1) phase[k] -= 1f; v += loud[k] * sin(phase[k] * 2 * PI.toFloat()); loud[k] *= fade[k] }
            out[i] = (v.coerceIn(-0.9f, 0.9f) * 32767).toInt().toShort()
        }
    }
    /** 아무 소리도 나지 않을 만큼 잦아들었는지 */
    val silent get() = level < 0.004f && slid < 0.004f && loud.all { it < 0.0004f }

    private class Tone(val bottom: Float, val top: Float, val bed: Float, val ticks: Float, val pitch: Float, val ring: Float, val tick: Float)
    private companion object {
        const val VOICES = 10
        val TONES = listOf(
            Tone(900f, 6500f, 0.17f, 46f, 4200f, 0.0016f, 0.030f),     // 모래: 마르고 고운 쉿 소리
            Tone(500f, 2600f, 0.030f, 24f, 3300f, 0.030f, 0.034f),      // 쇠구슬: 작은 구슬이 부딪히는 잔울림
            Tone(160f, 1100f, 0.34f, 5f, 1500f, 0.012f, 0.012f),        // 밤바다: 낮고 부드러운 물결
            Tone(120f, 900f, 0.22f, 11f, 1900f, 0.0022f, 0.16f),        // 불씨: 낮은 일렁임과 타닥거림
        )
    }
}
