package com.flux.hourglass.glass

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import com.flux.hourglass.timer.Phase
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.min
import kotlin.math.roundToInt

/** 그리는 품. 기기가 버거워하면 한 단계씩 내린다. */
enum class Quality(val scale: Float) { FINE(1f), GOOD(0.8f), LIGHT(0.62f) }

/** 화면 뒤에 늘 깔려 있는 유리. 보일 때만 그리고, 움직이는 것이 없으면 쉬엄쉬엄 그린다. */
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
    @Volatile private var lazy = false
    /** 소리 내는 쪽이 읽는 세기: 흐르는 것과 구르는 것 */
    @Volatile var rush = 0f; private set
    @Volatile var slide = 0f; private set
    @Volatile var kind = 0; private set
    private var broken = false; private var running = false; private var made = false
    private var last = 0L; private var time = 0f; private var tick = 0L
    private var slow = 0f; private var counted = 0; private var late = 0

    init {
        setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 0, 0, 0); preserveEGLContextOnPause = true
        setRenderer(this); renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onResume() { super.onResume(); last = 0; running = true; beat() }
    override fun onPause() { running = false; Choreographer.getInstance().removeFrameCallback(this); super.onPause() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); maker.shutdown() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); fit() }

    /** 아주 촘촘한 화면은 조금 성기게 그려도 눈에 띄지 않고 발열이 크게 준다. 늘리는 일은 화면 장치가 한다. */
    private fun fit() {
        if (width == 0 || height == 0) return
        val k = min(1f, FULL / min(width, height)) * quality.scale
        holder.setFixedSize((width * k).roundToInt(), (height * k).roundToInt())
    }

    private fun beat() {
        if (!running || !made) return
        Choreographer.getInstance().removeFrameCallback(this); Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(nanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        wish = ask(); now = pose()
        if (nanos - tick >= if (lazy) 62_000_000L else 13_200_000L) { tick = nanos; requestRender() }
    }

    /** 유리를 문지른다. 자리는 화면의 몫(0~1, y는 위에서 아래로), 빠르기는 초당 화면 높이의 몫. */
    fun rub(x: Float, y: Float, vx: Float, vy: Float) { if (ready) queueEvent {
        val w = width.toFloat(); val h = height.toFloat(); val unit = GlassRenderer.unit(w, h) * scene.zoom
        val sx = (x - 0.5f) * w / unit; val sy = (0.5f - y) * h / unit; val c = kotlin.math.cos(scene.turn); val s = kotlin.math.sin(scene.turn); val u = vx * h / unit; val v = -vy * h / unit
        scene.poke(c * sx + s * sy, -s * sx + c * sy, c * u + s * v, -s * u + c * v); lazy = false
    } }
    fun jolt(power: Float) { if (ready) queueEvent { scene.jolt(power); lazy = false } }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { try { renderer.start(); post { made = true; beat() } } catch (e: IllegalStateException) { fail(e) } }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (broken) return
        if (Build.VERSION.SDK_INT >= 30) try { holder.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) } catch (e: IllegalStateException) { Log.w("Glass", "화면 갱신 빠르기를 정하지 못함", e) }
        try { renderer.resize(width, height); scene.shape(width, height); ready = true } catch (e: IllegalStateException) { fail(e) }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (broken || !ready) return
        val at = SystemClock.elapsedRealtimeNanos(); val dt = if (last == 0L) 0.016f else ((at - last) / 1e9f).coerceIn(0.001f, 0.25f)
        last = at; time = (time + dt) % 1800f
        val w = wish; val eager = !lazy
        scene.frame(dt, w, now, w.run.remaining(at / 1_000_000))
        rush = scene.rush; slide = scene.slide
        kind = scene.kind; renderer.draw(scene, time, asideBy())
        // 불씨는 가만히 있어도 일렁인다.
        lazy = scene.still && w.run.phase != Phase.RUNNING && scene.kind != 3
        if (eager && !lazy) watch(dt) else { slow = 0f; counted = 0 }
    }

    /** 초당 40장을 채우지 못하는 때가 이어지면 품을 한 단계 줄이고, 다음에도 그대로 쓴다. */
    private fun watch(dt: Float) {
        if (dt > 0.2f) return
        slow += dt; counted++; if (counted < 90) return
        val mean = slow / counted; slow = 0f; counted = 0; late = if (mean > 0.025f) late + 1 else 0
        if (late >= 2 && quality != Quality.entries.last()) {
            late = 0; quality = Quality.entries[quality.ordinal + 1]; prefs.edit().putInt("quality", quality.ordinal).apply()
            Log.i("Glass", "한 장에 ${(mean * 1000).toInt()}ms라 ${quality}로 줄임"); post(::fit)
        }
    }

    private fun fail(e: Exception) { broken = true; Log.e("Glass", "이 기기에서 유리를 그리지 못함", e); post(onFail) }

    private companion object { const val FULL = 1260f }
}
