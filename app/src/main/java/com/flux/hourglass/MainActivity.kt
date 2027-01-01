package com.flux.hourglass

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.flux.hourglass.alarm.Alarms
import com.flux.hourglass.alarm.Chime
import com.flux.hourglass.alarm.Notices
import com.flux.hourglass.glass.GlassSurface
import com.flux.hourglass.glass.Scene
import com.flux.hourglass.glass.Tilt
import com.flux.hourglass.glass.Wish
import com.flux.hourglass.sound.RustlePlayer
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.ui.Deeds
import com.flux.hourglass.ui.Face
import com.flux.hourglass.ui.Show
import com.flux.hourglass.ui.asideBy
import kotlinx.coroutines.delay

/** 유리, 기울기, 소리, 화면을 한데 잇는다. 셈은 저마다 따로 한다. */
class MainActivity : ComponentActivity(), Deeds {
    private val model by viewModels<HourglassModel>()
    private val timer get() = model.timer
    private lateinit var glass: GlassSurface; private lateinit var tilt: Tilt; private lateinit var chime: Chime; private lateinit var rustle: RustlePlayer
    private val prefs by lazy { getSharedPreferences("glass", MODE_PRIVATE) }

    private var way by mutableIntStateOf(1)
    private var settings by mutableStateOf(false)
    private var noGlass by mutableStateOf(false)
    private var notices by mutableStateOf(true); private var exact by mutableStateOf(true); private var spoken by mutableStateOf(false)
    private var learned by mutableStateOf(false)
    private var day = false; private var before = Phase.SETUP
    private val askNotice = registerForActivityResult(ActivityResultContracts.RequestPermission()) { look() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val main = android.os.Handler(android.os.Looper.getMainLooper()); val born = SystemClock.uptimeMillis()
        Thread({
            while (true) {
                val at = SystemClock.uptimeMillis(); val l = java.util.concurrent.CountDownLatch(1); main.post { l.countDown() }
                if (!l.await(700, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    val s = android.os.Looper.getMainLooper().thread.stackTrace.take(16).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName }
                    l.await(); Log.i("Probe", "MAIN ${at - born}ms에 ${SystemClock.uptimeMillis() - at}ms 막힘: $s")
                }
                Thread.sleep(100)
            }
        }, "probe").start()
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        settings = savedInstanceState?.getBoolean("settings") ?: false; learned = prefs.getBoolean("learned", false)
        chime = Chime(this); before = timer.run.value.phase
        tilt = Tilt(this, { @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation }, ::flipped) { glass.jolt(it) }
        glass = GlassSurface(this, { if (glass.width == 0) 0f else asideBy(glass.width.toFloat(), glass.height.toFloat(), resources.displayMetrics.density) }, ::wish, { tilt.level.pose }) { noGlass = true; Toast.makeText(this, R.string.no_gl, Toast.LENGTH_LONG).show() }
        rustle = RustlePlayer({ glass.kind }, { glass.rush }, { glass.slide })
        setContent { Screen() }
    }

    @Composable private fun Screen() {
        val run by timer.run.collectAsState(); val choice by model.choice.collectAsState(); val habits by model.habits.collectAsState(); val sandbox by model.sandbox.collectAsState()
        val dark = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        day = when (habits.light) { RoomLight.SYSTEM -> !dark; RoomLight.DAY -> true; RoomLight.NIGHT -> false }
        var left by remember { mutableLongStateOf(timer.remaining()) }
        LaunchedEffect(run) {
            left = timer.remaining(); val rings = before == Phase.RUNNING && run.phase == Phase.DONE; before = run.phase
            if (rings && timer.visible) { Log.i("Hourglass", "끝: 화면이 알림 ${habits.signal}, 어긋남 ${SystemClock.elapsedRealtime() - run.endAt}ms"); chime.ring(habits.signal) } else if (run.phase != Phase.DONE) chime.stop()
            // 재는 동안과 끝을 알리는 1분 동안은 화면을 켜 둔다. 화면이 꺼지면 소리도 멎기 때문이다.
            if (run.phase == Phase.RUNNING || rings) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // 글자는 초가 바뀔 때만 새로 그리면 되지만, 끝은 그 장면에 바로 알아채야 한다.
            while (run.phase == Phase.RUNNING) { withFrameMillis { }; val now = timer.remaining(); if ((now + 999) / 1000 != (left + 999) / 1000 || now == 0L) left = now; if (timer.check()) break; delay(if (now > 1500) 60 else 4) }
            if (rings) { delay(Chime.LAST); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        LaunchedEffect(run.phase, habits.rustle) { rustle.play(habits.rustle && run.phase != Phase.PAUSED && timer.visible) }
        Box(Modifier.fillMaxSize()) {
            if (!noGlass) AndroidView({ glass }, Modifier.fillMaxSize())
            choice?.let { c -> Face(Show(run.phase, left, run.total, c.seconds, c.kind, habits, sandbox, day, way, notices, exact, !learned && tilt.works, spoken, settings), this@MainActivity) }
        }
    }

    /** 유리가 한 장면에 한 번 묻는다. 화면과 같은 스레드에서 불러 상태가 엇갈리지 않는다. */
    private fun wish(): Wish {
        val c = model.choice.value; val b = model.sandbox.value
        return Wish(timer.run.value, (c?.seconds ?: 0) * 1000L, (c?.kind ?: DisplayMode.SAND).ordinal, b.particleSize, b.gravityScale, way, day, if (settings) 1f else 0f, c != null)
    }

    /** 기기를 진짜로 뒤집었다. */
    private fun flipped() {
        if (!model.habits.value.flip || settings) return
        way = tilt.level.way; val phase = timer.run.value.phase; Log.i("Hourglass", "기기를 뒤집음: $phase")
        when (phase) {
            Phase.SETUP, Phase.DONE -> if ((model.choice.value?.seconds ?: 0) > 0) { learn(); begin(250) }
            Phase.RUNNING -> timer.flip()
            Phase.PAUSED -> Unit
        }
    }
    private fun learn() { if (!learned) { learned = true; prefs.edit { putBoolean("learned", true) } } }

    private fun begin(lead: Long) {
        chime.stop(); model.start(lead)
        // 처음 시작할 때 한 번 묻는다. 거절해도 재는 데는 지장이 없다.
        if (Build.VERSION.SDK_INT >= 33 && !Notices.allowed(this) && !prefs.getBoolean("asked", false)) { prefs.edit { putBoolean("asked", true) }; askNotice.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    private fun look() { notices = Notices.allowed(this); exact = Alarms.exact(this); spoken = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }

    override fun onStart() {
        super.onStart(); timer.show(); look()
        // 기울여도 화면이 따라 돌면 모래시계가 아니다. 큰 화면은 켤 때의 방향에 묶고, 휴대전화는 세로로 둔다.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LOCKED
    }
    override fun onResume() { super.onResume(); tilt.start(); glass.onResume(); hideBars(); rustle.play(model.habits.value.rustle && timer.run.value.phase != Phase.PAUSED); glass.postDelayed(::settleWay, 250) }
    override fun onPause() { tilt.stop(); glass.onPause(); rustle.play(false); super.onPause() }
    override fun onStop() {
        super.onStop(); chime.stop(); timer.hide()
        if (resources.configuration.smallestScreenWidthDp >= 600) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putBoolean("settings", settings) }

    /** 거꾸로 든 채 열었으면 그 방향에 맞춘다. 뒤집은 것으로 치지 않는다. */
    private fun settleWay() { if (model.habits.value.flip) way = tilt.level.way }

    @SuppressLint("WrongConstant") private fun hideBars() = WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) }

    override fun set(seconds: Int) = model.set(seconds)
    override fun fill(kind: DisplayMode) = model.fill(kind)
    override fun start() = begin((Scene.TURN * 1000).toLong())
    override fun pause() = timer.pause()
    override fun resume() = timer.resume(650)
    override fun stop() = timer.reset()
    override fun change(h: Habits) { if (!h.flip) way = 1; model.change(h) }
    override fun change(s: SandboxSettings) = model.change(s)
    override fun settings(open: Boolean) { settings = open }
    override fun touched() { chime.stop(); timer.touched() }
    override fun rub(x: Float, y: Float, vx: Float, vy: Float) = glass.rub(x, y, vx, vy)
    override fun openNotices() = open(if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName) else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    override fun openExact() { if (Build.VERSION.SDK_INT >= 31) open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
    override fun openPrivacy() = open(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY + if (resources.configuration.locales[0].language == "ko") "#kr" else "")))
    private fun open(i: Intent) { try { startActivity(i) } catch (e: android.content.ActivityNotFoundException) { Log.w("Hourglass", "열 수 있는 앱이 없음: ${i.action}", e) } }

    private companion object { const val PRIVACY = "https://jeiel85.github.io/flux-hourglass-android/privacy.html" }
}
