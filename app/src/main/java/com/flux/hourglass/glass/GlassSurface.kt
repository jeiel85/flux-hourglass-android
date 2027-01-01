package com.flux.hourglass.glass

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLES30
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
    private var last = 0L; private var time = 0f; @Volatile private var tick = 0L
    /** 부탁한 장을 아직 그리기 시작하지 못했는지. 쉬어 가며 그릴 때는 다 그릴 때까지. 그리고 [free](System.nanoTime)까지는 다음 장을 부탁하지 않는다. */
    @Volatile private var waiting = false; @Volatile private var free = 0L; private var strain = 0; private var heavy = 0; private var quick = 0
    /** 한 장 그리기가 너무 무거운 기기. 아주 성기게 그린다. 잠깐 바빴던 것일 수도 있어 저장하지 않는다. [hold]는 판이 작아지기를 기다리는 동안이다. */
    @Volatile private var weak = false; private var hold = false
    private var sized = false; private var blank = false; private var woke = 0L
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
        last = 0; waiting = false; free = 0; calmFrom = System.nanoTime(); running = true; beat()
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
        val k = min(1f, FULL / min(width, height)) * (if (weak) BARE else Quality.entries[min(quality.ordinal + if (hot) 1 else 0, Quality.entries.lastIndex)].scale)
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
        if (!waiting && nanos >= free && nanos - tick >= gap) { tick = nanos; wish = w; now = p; waiting = true; requestRender() }
        // 다음 장까지 먼 때는 화면이 바뀔 때마다 깨어나지 않는다. 기울인 것은 늦어도 이만큼 뒤에 알아챈다.
        Choreographer.getInstance().postFrameCallbackDelayed(this, if (gap <= Pace.BUSY.soon && free <= nanos) 0 else ((maxOf(tick + gap, free) - nanos) / 1_000_000 - 14).coerceIn(0, 40))
    }

    /** 유리를 문지른다. 자리는 화면의 몫(0~1, y는 위에서 아래로), 빠르기는 초당 화면 높이의 몫. */
    fun rub(x: Float, y: Float, vx: Float, vy: Float) { if (ready) { wake(); queueEvent {
        val w = width.toFloat(); val h = height.toFloat(); val unit = GlassRenderer.unit(w, h) * scene.zoom
        val sx = (x - 0.5f) * w / unit; val sy = (0.5f - y) * h / unit; val c = kotlin.math.cos(scene.turn); val s = kotlin.math.sin(scene.turn); val u = vx * h / unit; val v = -vy * h / unit
        scene.poke(c * sx + s * sy, -s * sx + c * sy, c * u + s * v, -s * u + c * v); pace = Pace.BUSY
    } } }
    fun jolt(power: Float) { if (ready) { wake(); queueEvent { scene.jolt(power); pace = Pace.BUSY } } }
    private fun wake() { calmFrom = System.nanoTime(); beat() }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { ready = false; sized = false; blank = false; free = 0; pace = Pace.BUSY; woke = SystemClock.elapsedRealtime(); renderer.start(); post { made = true; beat() } }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (broken) return
        if (Build.VERSION.SDK_INT >= 30) try { holder.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) } catch (e: IllegalStateException) { Log.w("Glass", "화면 갱신 빠르기를 정하지 못함", e) }
        try { renderer.resize(width, height); scene.shape(width, height); sized = true; hold = false } catch (e: IllegalStateException) { fail(e) }
    }

    override fun onDrawFrame(gl: GL10?) {
        val began = System.nanoTime(); val behind = if (waiting) began - tick else 0L
        // 쉬어 가며 그릴 때는 얼마나 쉴지([free]) 정해질 때까지 다음 장을 부탁받지 않는다. 먼저 받아 두면 쉬지 못하고 곧바로 이어 그린다.
        val rests = !ready || strain >= STRAINED; waiting = rests
        paint(began, behind); if (rests) waiting = false
    }

    private fun paint(began: Long, behind: Long) {
        if (broken || !sized) return
        if (!ready) { prepare(began); return }
        if (hold) { renderer.blank(); return }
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
        watch(dt, sums); ease(began, behind)
    }

    /** 빈 벽을 먼저 내보내고, 남은 준비는 한 장에 조금씩 한다. 하나에 오래 걸리는 기기에서는 그만큼 쉬어, 처음 뜨는 글자와 단추에 차례를 내준다. */
    private fun prepare(began: Long) {
        renderer.blank()
        if (blank) try { while (!ready && System.nanoTime() - began < CHORE) ready = !renderer.prepare() } catch (e: IllegalStateException) { fail(e); return }
        if (ready) {
            Log.i("Glass", "그릴 준비를 마침: ${SystemClock.elapsedRealtime() - woke}ms, 벽 굽기 ${renderer.baking / 1_000_000}ms")
            // 느린 줄 모르고 그린 첫 장 하나가 몇 초씩 걸릴 수 있어, 그리기 전에 알아챈다.
            if (renderer.baking > SLUGGISH && !weak) { hold = true; weaken() }
        }
        blank = true; val end = System.nanoTime()
        // 쉰 뒤의 부탁은 doFrame이 한다.
        if (end - began > LONG) free = end + min(end - began, REST / 2) else requestRender()
    }

    /**
     * 부탁한 때보다 한참 늦게 시작하는 장([behind]ns)이 이어지면 그래픽 장치가 밀린 것이다. 그래도 쉬지 않고 밀어 넣으면 앱의 글자와 시스템 화면까지 멈춘다.
     * 그때부터는 다 그려지기를 기다려 걸린 시간을 재고, 그만큼 쉰 뒤에 다음 장을 그린다.
     */
    private fun ease(began: Long, behind: Long) {
        if (scene.sim == null) return // 모래를 만드는 동안의 빈 벽은 빨라도 아무것도 알려 주지 않는다.
        if (strain < STRAINED) {
            strain = if (behind > STUCK) STRAINED else if (behind > BEHIND) strain + 1 else 0
            if (strain < STRAINED) return
            Log.i("Glass", "그래픽 장치가 밀려 쉬어 가며 그림")
        }
        GLES30.glFinish(); val end = System.nanoTime(); val cost = end - began + behind
        heavy = if (end - began > HEAVY) heavy + 1 else 0; if (heavy >= 2 && !weak) weaken()
        if (cost > BEHIND) free = end + min(cost, REST) else { free = 0; if (!weak) strain = 0 }
        // 잠깐 바빴던 기기를 느리다고 여긴 것이면 되돌린다. 정말 느린 기기는 아주 성기게 그려도 이만큼 빠르지 못하다.
        quick = if (weak && end - began < QUICK) quick + 1 else 0
        if (quick >= 30) { quick = 0; weak = false; Log.i("Glass", "느린 기기가 아니어서 본래대로 그림"); post(::fit) }
    }
    private fun weaken() { weak = true; strain = STRAINED; Log.i("Glass", "그래픽 장치가 느려 아주 성기게 그림"); post(::fit) }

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

    private companion object { const val FULL = 1260f; const val CALM = 7_000_000_000L; const val DAY = 86_400_000L; const val CHORE = 40_000_000L; const val BEHIND = 60_000_000L; const val STUCK = 500_000_000L; const val STRAINED = 4; const val HEAVY = 300_000_000L; const val SLUGGISH = 250_000_000L; const val LONG = 150_000_000L; const val QUICK = 15_000_000L; const val BARE = 0.36f; const val REST = 2_000_000_000L }
}
