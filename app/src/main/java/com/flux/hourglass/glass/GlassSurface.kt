package com.flux.hourglass.glass

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import com.flux.hourglass.timer.Phase
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** 그리는 품. 기기가 버거워하면 한 단계씩 내린다. */
enum class Quality(val scale: Float) { FINE(1f), GOOD(0.8f), LIGHT(0.62f) }

/** 얼마나 바쁘게 그릴지. [soon]은 무언가 바뀐 직후, [later]는 한동안 그대로일 때 다음 장까지 쉬는 시간(ns)이다. */
private enum class Pace(val soon: Long, val later: Long) {
    BUSY(13_200_000, 13_200_000), FLOW(13_200_000, 30_000_000), EMBER(46_000_000, 46_000_000), STILL(62_000_000, 1_000_000_000)
}

/** 화면 뒤에 늘 깔려 있는 유리. 보일 때만 그리고, 움직이는 것이 적으면 쉬엄쉬엄 그린다. */
@SuppressLint("ViewConstructor")
class GlassSurface(context: Context, private val asideBy: () -> Float, private val ask: () -> Wish, private val pose: () -> Pose, private val onFail: () -> Unit) :
    GLSurfaceView(context), GLSurfaceView.Renderer, Choreographer.FrameCallback {
    private val prefs = context.getSharedPreferences("glass", Context.MODE_PRIVATE)
    private val maker = Executors.newSingleThreadExecutor()
    private val renderer = GlassRenderer(context.assets)
    private val scene = Scene { maker.execute(it) }
    private var quality = Quality.entries[prefs.getInt("quality", 0).coerceIn(0, Quality.entries.lastIndex)]
    @Volatile private var wish = Wish(); @Volatile private var now = Pose()
    @Volatile private var ready = false
    @Volatile private var pace = Pace.BUSY; @Volatile private var gap = Pace.BUSY.soon; private var calmFrom = 0L
    /** 소리 내는 쪽이 읽는 세기: 흐르는 것과 구르는 것 */
    @Volatile var rush = 0f; private set
    @Volatile var slide = 0f; private set
    @Volatile var kind = 0; private set
    private var broken = false; private var running = false; private var made = false
    private var last = 0L; private var time = 0f; private var tick = 0L
    private var aimed = 0L; private var slow = 0f; private var summed = 0f; private var counted = 0; private var late = 0

    /** 기기가 뜨겁다고 알리는 동안. 장수와 품을 잠시 낮추고, 식으면 되돌린다. 저장하지 않는다. */
    @Volatile private var hot = false
    private val power = context.getSystemService(PowerManager::class.java)
    private val heat = if (Build.VERSION.SDK_INT >= 29) PowerManager.OnThermalStatusChangedListener { s -> val now = s >= PowerManager.THERMAL_STATUS_SEVERE; if (now != hot) { hot = now; Log.i("Glass", "열 상태 $s"); fit() } } else null

    init {
        // 잠깐 느렸던 것일 수도 있어, 품을 정한 지 하루가 지나면 한 단계 올려 다시 해 본다. 여전히 버거우면 watch가 도로 내린다.
        if (quality != Quality.FINE && System.currentTimeMillis() - prefs.getLong("set", 0) !in 0..DAY) set(Quality.entries[quality.ordinal - 1])
        setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 0, 0, 0); preserveEGLContextOnPause = true
        setRenderer(this); renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onResume() {
        super.onResume()
        // 두 번 걸거나 걸지 않은 것을 풀면 예외가 난다.
        if (Build.VERSION.SDK_INT >= 29 && heat != null && !running) power?.addThermalStatusListener(context.mainExecutor, heat)
        last = 0; calmFrom = System.nanoTime(); running = true; beat()
    }
    override fun onPause() {
        if (Build.VERSION.SDK_INT >= 29 && heat != null && running) power?.removeThermalStatusListener(heat)
        running = false; Choreographer.getInstance().removeFrameCallback(this); super.onPause()
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); maker.shutdown() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); fit() }

    /** 아주 촘촘한 화면은 조금 성기게 그려도 눈에 띄지 않고 발열이 크게 준다. 늘리는 일은 화면 장치가 한다. */
    private fun fit() {
        if (width == 0 || height == 0) return
        val k = min(1f, FULL / min(width, height)) * Quality.entries[min(quality.ordinal + if (hot) 1 else 0, Quality.entries.lastIndex)].scale
        holder.setFixedSize((width * k).roundToInt(), (height * k).roundToInt())
    }

    private fun beat() {
        if (!running || !made) return
        Choreographer.getInstance().removeFrameCallback(this); Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(nanos: Long) {
        if (!running) return
        val w = ask(); val p = pose()
        if (pace == Pace.BUSY || w != wish || abs(wrap(p.angle - now.angle)) > 0.004f || abs(p.leanX - now.leanX) + abs(p.leanY - now.leanY) > 0.006f) calmFrom = nanos
        // 화면을 켜 둔 채 세워 두는 앱이라 여기서 발열이 갈린다. 만지거나 기울이면 곧바로 촘촘히 그린다.
        gap = maxOf(if (nanos - calmFrom > CALM) pace.later else pace.soon, if (hot) Pace.FLOW.later else 0)
        if (nanos - tick >= gap) { tick = nanos; wish = w; now = p; requestRender() }
        // 다음 장까지 먼 때는 화면이 바뀔 때마다 깨어나지 않는다. 기울인 것은 늦어도 이만큼 뒤에 알아챈다.
        Choreographer.getInstance().postFrameCallbackDelayed(this, if (gap <= Pace.BUSY.soon) 0 else ((tick + gap - nanos) / 1_000_000 - 14).coerceIn(0, 40))
    }

    /** 유리를 문지른다. 자리는 화면의 몫(0~1, y는 위에서 아래로), 빠르기는 초당 화면 높이의 몫. */
    fun rub(x: Float, y: Float, vx: Float, vy: Float) { if (ready) { wake(); queueEvent {
        val w = width.toFloat(); val h = height.toFloat(); val unit = GlassRenderer.unit(w, h) * scene.zoom
        val sx = (x - 0.5f) * w / unit; val sy = (0.5f - y) * h / unit; val c = kotlin.math.cos(scene.turn); val s = kotlin.math.sin(scene.turn); val u = vx * h / unit; val v = -vy * h / unit
        scene.poke(c * sx + s * sy, -s * sx + c * sy, c * u + s * v, -s * u + c * v); pace = Pace.BUSY
    } } }
    fun jolt(power: Float) { if (ready) { wake(); queueEvent { scene.jolt(power); pace = Pace.BUSY } } }
    private fun wake() { calmFrom = System.nanoTime(); beat() }

    private var drawn = 0
    override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, w: Int, h: Int) { val t = SystemClock.uptimeMillis(); super.surfaceChanged(holder, format, w, h); Log.i("Probe", "surfaceChanged ${w}x$h ${SystemClock.uptimeMillis() - t}ms") }
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { try { val t = SystemClock.uptimeMillis(); renderer.start(); android.opengl.GLES30.glFinish(); Log.i("Probe", "GL 준비 ${SystemClock.uptimeMillis() - t}ms"); post { made = true; beat() } } catch (e: IllegalStateException) { fail(e) } }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (broken) return
        if (Build.VERSION.SDK_INT >= 30) try { holder.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) } catch (e: IllegalStateException) { Log.w("Glass", "화면 갱신 빠르기를 정하지 못함", e) }
        try { renderer.resize(width, height); scene.shape(width, height); ready = true } catch (e: IllegalStateException) { fail(e) }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (broken || !ready) return
        // 쉬엄쉬엄 그리다 깨어난 첫 장에서는 그 사이 흐른 시간을 치지 않는다. 안 그러면 뒤집기가 중간을 건너뛴다.
        val at = SystemClock.elapsedRealtimeNanos(); val dt = if (last == 0L) 0.016f else ((at - last) / 1e9f).coerceIn(0.001f, if (gap < Pace.STILL.soon) 1f else 0.05f)
        last = at; time = (time + dt) % 1800f
        val w = wish
        scene.frame(dt, w, now, w.run.remaining(at / 1_000_000)); val sums = (SystemClock.elapsedRealtimeNanos() - at) / 1e9f
        rush = scene.rush; slide = scene.slide
        kind = scene.kind; renderer.draw(scene, time, asideBy())
        // 불씨는 가만히 있어도 일렁인다.
        pace = when {
            !scene.calm -> Pace.BUSY
            w.run.phase == Phase.RUNNING -> Pace.FLOW
            !scene.still -> Pace.BUSY
            scene.kind == 3 -> Pace.EMBER
            else -> Pace.STILL
        }
        if (drawn < 400) { val t1 = SystemClock.elapsedRealtimeNanos(); android.opengl.GLES30.glFinish(); val t2 = SystemClock.elapsedRealtimeNanos(); if (drawn++ < 6 || drawn % 25 == 0) Log.i("Probe", "그림 $drawn: 셈+명령 ${(t1 - at) / 1000000}ms 마치기 ${(t2 - t1) / 1000000}ms 품 $quality") }
        watch(dt, sums)
    }

    /**
     * 그리려던 장수의 셋에 둘을 채우지 못하는 때가 이어지면 품을 한 단계 줄이고, 다음에도 그대로 쓴다.
     * 모래가 크게 무너져 셈([sums]초)이 밀린 때는 치지 않는다. 그때는 성기게 그려도 빨라지지 않는다.
     */
    private fun watch(dt: Float, sums: Float) {
        val aim = gap; if (hot || aim != aimed || aim >= Pace.EMBER.soon) { aimed = aim; slow = 0f; summed = 0f; counted = 0; return }
        slow += dt; summed += sums; counted++; if (counted < 90 && slow < 3f) return
        val mean = slow / counted; val sand = summed / counted; slow = 0f; summed = 0f; counted = 0
        late = if (mean > (if (aim == Pace.BUSY.soon) 0.025f else 0.050f) && sand < mean * 0.4f) late + 1 else 0
        if (late >= 2 && quality != Quality.entries.last()) {
            late = 0; set(Quality.entries[quality.ordinal + 1])
            Log.i("Glass", "한 장에 ${(mean * 1000).toInt()}ms(모래 셈 ${(sand * 1000).toInt()}ms)라 ${quality}로 줄임"); post(::fit)
        }
    }

    private fun set(q: Quality) { quality = q; prefs.edit().putInt("quality", q.ordinal).putLong("set", System.currentTimeMillis()).apply() }
    private fun fail(e: Exception) { broken = true; Log.e("Glass", "이 기기에서 유리를 그리지 못함", e); post(onFail) }

    private companion object { const val FULL = 1260f; const val CALM = 7_000_000_000L; const val DAY = 86_400_000L }
}
