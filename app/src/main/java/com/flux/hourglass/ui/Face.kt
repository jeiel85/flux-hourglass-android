package com.flux.hourglass.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flux.hourglass.DisplayMode
import com.flux.hourglass.Habits
import com.flux.hourglass.R
import com.flux.hourglass.SandboxSettings
import com.flux.hourglass.glass.GlassRenderer
import com.flux.hourglass.timer.Phase
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

/** 화면에 보일 것 */
data class Show(
    val phase: Phase = Phase.SETUP,
    /** 남은 시간(ms) */
    val left: Long = 0,
    val total: Long = 0,
    /** 고른 시간(초) */
    val setting: Int = 60,
    val kind: DisplayMode = DisplayMode.SAND,
    val habits: Habits = Habits(),
    val sandbox: SandboxSettings = SandboxSettings(),
    val day: Boolean = false,
    /** 기기가 바로 서 있으면 1, 거꾸로면 -1 */
    val way: Int = 1,
    /** 알림과 정확한 알람이 켜져 있는지 */
    val notices: Boolean = true, val exact: Boolean = true,
    /** 기기를 뒤집어 시작할 수 있다고 알려 줄지 */
    val hint: Boolean = false,
    /** 화면을 읽어 주는 기능이 켜져 있으면 단추를 숨기지 않는다. */
    val spoken: Boolean = false,
    val settings: Boolean = false,
)

/** 화면에서 할 수 있는 일 */
interface Deeds {
    fun set(seconds: Int) {}
    fun fill(kind: DisplayMode) {}
    fun start() {}
    fun pause() {}
    fun resume() {}
    fun stop() {}
    fun change(h: Habits) {}
    fun change(s: SandboxSettings) {}
    fun settings(open: Boolean) {}
    fun openNotices() {}
    fun openExact() {}
    fun openPrivacy() {}
    /** 아무 데나 건드렸다. 울리던 소리를 멈춘다. */
    fun touched() {}
    fun rub(x: Float, y: Float, vx: Float, vy: Float) {}
}

val PRESETS = listOf(1, 3, 5, 10, 25, 60)
const val MOST = 99 * 3600 + 59 * 60 + 59

/** 설정 글이 차지하는 너비와, 그 자리를 비우려고 유리를 왼쪽으로 옮기는 거리(화면 너비의 몫). */
fun panel(wide: Float, dense: Float): Float = min(wide * 0.88f, 420 * dense)
fun asideBy(wide: Float, tall: Float, dense: Float): Float = 0.5f - (wide - panel(wide, dense) - 0.415f * GlassRenderer.unit(wide, tall) - 4 * dense) / wide

/** 유리 위에 얹는 글자와 단추 전부. 유리는 이 뒤에서 따로 그린다. */
@Composable
fun Face(s: Show, d: Deeds) {
    val light by animateFloatAsState(if (s.day) 1f else 0f, tween(500), label = "빛"); val over by animateFloatAsState(if (s.way > 0) 0f else 180f, tween(600), label = "위아래")
    CompositionLocalProvider(LocalInk provides lerp(NIGHT_INK, DAY_INK, light)) {
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { rotationZ = over }) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val unit = GlassRenderer.unit(w, h); val dense = LocalDensity.current.density
            var choosing by rememberSaveable { mutableStateOf(false) }; var woke by remember { mutableIntStateOf(0) }; var awake by remember { mutableStateOf(true) }
            LaunchedEffect(s.phase) { awake = true; woke++; if (s.phase != Phase.SETUP) choosing = false }
            LaunchedEffect(woke) { if (awake) { delay(3500); awake = false } }
            BackHandler(s.settings) { d.settings(false) }; BackHandler(choosing && !s.settings) { choosing = false }
            val touched by rememberUpdatedState { tap: Boolean -> d.touched(); if (choosing && tap) choosing = false; awake = if (tap && s.phase == Phase.RUNNING) !awake else true; woke++ }

            // 유리를 문지르면 모래가 비켜난다. 그냥 건드리면 단추가 나왔다 들어간다.
            Box(Modifier.fillMaxSize().pointerInput(over) {
                awaitEachGesture {
                    val down = awaitFirstDown(); var far = 0f; var before = down.uptimeMillis; val back = over > 90f
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break
                        val by = c.positionChange(); far += by.getDistance(); val dt = (c.uptimeMillis - before).coerceAtLeast(4) / 1000f; before = c.uptimeMillis
                        if (far > viewConfiguration.touchSlop) { c.consume(); val k = if (back) -1 else 1; val x = c.position.x / size.width; val y = c.position.y / size.height; d.rub(if (back) 1 - x else x, if (back) 1 - y else y, k * by.x / size.height / dt, k * by.y / size.height / dt) }
                    }
                    touched(far <= viewConfiguration.touchSlop)
                }
            })

            val shown by animateFloatAsState(if (s.settings) 0f else 1f, tween(260), label = "비켜서기")
            if (shown > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown; translationX = -(1 - shown) * w * 0.25f }) {
                val controls = s.phase != Phase.RUNNING || awake || s.spoken
                Clock(s, d, unit, w, controls)
                if (s.phase == Phase.SETUP) Presets(s, d, unit)
                Middle(s, d, unit, choosing) { choosing = it }
                AnimatedVisibility(controls, Modifier.align(Alignment.BottomStart), fadeIn(), fadeOut()) { Box(Modifier.padding(start = 12.dp, bottom = 16.dp)) { Left(s, d, choosing) { choosing = it } } }
                AnimatedVisibility(controls && s.phase != Phase.DONE, Modifier.align(Alignment.BottomEnd), fadeIn(), fadeOut()) { Box(Modifier.padding(end = 12.dp, bottom = 16.dp)) { Right(s, d) } }
            }
            AnimatedVisibility(s.settings, Modifier.align(Alignment.CenterEnd), fadeIn(tween(300, 140)), fadeOut(tween(160))) { Box(Modifier.fillMaxHeight().width((panel(w, dense) / dense).dp)) { Settings(s, d) } }
        }
    }
}

/** 목의 양옆에 선 숫자. 목이 쌍점 노릇을 한다. 멈추면 유리가 눕기 때문에 그 위로 올라간다. */
@Composable
private fun Clock(s: Show, d: Deeds, unit: Float, w: Float, controls: Boolean) {
    val context = LocalContext.current; val tall = 0.195f * unit; val setup = s.phase == Phase.SETUP
    val lying = min(1f, w / 2 / (1.03f * unit)) * 0.94f; val up by animateFloatAsState(if (s.phase == Phase.PAUSED) 1f else 0f, tween(700), label = "눕기")
    val seen by animateFloatAsState(if (setup || s.habits.digits || controls) 1f else 0f, tween(400), label = "숫자")
    val sec = if (setup) s.setting else ((s.left + 999) / 1000).toInt(); val hours = sec / 3600; val minutes = sec / 60 % 60; val seconds = sec % 60
    val gap = (0.096f - 0.062f * up) * unit; val lift = -up * (0.43f * lying + 0.15f) * unit; val box = 0.245f * unit
    fun dp(px: Float): Dp = (px / context.resources.displayMetrics.density).dp
    val told = stringResource(R.string.time_left, context.spoken(s.left))
    Box(Modifier.fillMaxSize().graphicsLayer { translationY = lift; alpha = seen }.then(if (setup) Modifier else Modifier.clearAndSetSemantics { if (seen > 0.5f || s.spoken) contentDescription = told; if (s.phase == Phase.DONE) liveRegion = LiveRegionMode.Assertive })) {
        val tallBox = dp(tall * 1.75f); val half = w / 2 - gap
        // 시간
        if (setup || hours > 0) Box(Modifier.align(Alignment.CenterStart).width(dp(half - box - 0.012f * unit)).height(tallBox), Alignment.CenterEnd) {
            val small = (if (hours > 9) 0.074f else 0.088f) * unit
            if (setup) Drum(hours, 100, stringResource(R.string.hours), small, Modifier.fillMaxSize().alpha(if (hours > 0) 1f else 0.5f), false, Alignment.CenterEnd) { d.set(it * 3600 + s.setting % 3600) }
            else BasicText("$hours", style = digitStyle(small), maxLines = 1, softWrap = false)
        }
        Box(Modifier.align(Alignment.CenterStart).offset { IntOffset((half - box).roundToInt(), 0) }.width(dp(box)).height(tallBox), Alignment.Center) {
            if (setup) Drum(minutes, 60, stringResource(R.string.minutes), tall, Modifier.fillMaxSize()) { d.set(s.setting / 3600 * 3600 + it * 60 + s.setting % 60) } else Two(minutes, tall)
        }
        Box(Modifier.align(Alignment.CenterStart).offset { IntOffset((w / 2 + gap).roundToInt(), 0) }.width(dp(box)).height(tallBox), Alignment.Center) {
            if (setup) Drum(seconds, 60, stringResource(R.string.seconds), tall, Modifier.fillMaxSize()) { d.set(s.setting / 60 * 60 + it) } else Two(seconds, tall)
        }
        if (setup) {
            val under = Modifier.align(Alignment.Center); val y = (0.63f * tall).roundToInt() + (12 * LocalDensity.current.density).roundToInt()
            for ((name, x) in listOf(R.string.minutes to -(gap + box / 2), R.string.seconds to gap + box / 2)) Say(stringResource(name), under.offset { IntOffset(x.roundToInt(), y) }.alpha(0.62f).clearAndSetSemantics { }, 12.sp)
            Say(stringResource(R.string.hours), under.offset { IntOffset(-(gap + box + 0.045f * unit).roundToInt(), y) }.alpha(if (hours > 0) 0.62f else 0.4f).clearAndSetSemantics { }, 12.sp)
        }
        // 유리가 누워 목이 비키면 진짜 쌍점이 나온다.
        val ink = LocalInk.current
        if (up > 0.01f) Box(Modifier.align(Alignment.Center).size(1.dp).drawBehind { for (k in intArrayOf(-1, 1)) drawCircle(ink.copy(alpha = up), 0.0105f * unit, Offset(0f, (0.045f * k + 0.008f) * unit)) })
    }
}

@Composable private fun Two(v: Int, tall: Float) = BasicText("%02d".format(java.util.Locale.ROOT, v), style = digitStyle(tall), maxLines = 1, softWrap = false)

/** 비어 있는 위쪽 방에 새긴 숫자 여섯. 누르면 그만큼의 모래가 아래에 담긴다. */
@Composable
private fun Presets(s: Show, d: Deeds, unit: Float) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    val ink = LocalInk.current; val minute = stringResource(R.string.minutes); val dense = LocalDensity.current; val halo = halo()
    for ((i, m) in PRESETS.withIndex()) {
        val on = s.setting == m * 60; val x = (i % 3 - 1) * 0.205f * unit; val y = -(if (i < 3) 0.615f else 0.435f) * unit
        Row(
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.size((0.2f * unit / dense.density).dp, (0.165f * unit / dense.density).dp).clip(CircleShape)
                .selectable(on, role = Role.RadioButton) { d.touched(); d.set(m * 60) }.semantics { contentDescription = "$m $minute" }.alpha(if (on) 1f else 0.84f),
            Arrangement.Center, Alignment.CenterVertically,
        ) {
            val big = with(dense) { (0.074f * unit).toSp() }; val small = with(dense) { (0.029f * unit).toSp() }
            BasicText("$m", Modifier.alignByBaseline().clearAndSetSemantics { }, TextStyle(ink, big, if (on) FontWeight.Medium else FontWeight.Normal, fontFamily = Words, fontFeatureSettings = "tnum", shadow = halo))
            BasicText(minute.take(3), Modifier.alignByBaseline().padding(start = 2.dp).clearAndSetSemantics { }, TextStyle(ink, small, if (on) FontWeight.Medium else FontWeight.Normal, fontFamily = Words, shadow = halo))
        }
    }
    if (s.hint && s.habits.flip) Say(stringResource(R.string.flip_hint), Modifier.offset { IntOffset(0, (-0.29f * unit).roundToInt()) }.width((0.43f * unit / dense.density).dp).alpha(0.8f), 12.sp, align = TextAlign.Center, shadow = halo)
}

/** 아래쪽 방 가운데: 시작 단추, 재료 고르기, 다시 뒤집기. */
@Composable
private fun Middle(s: Show, d: Deeds, unit: Float, choosing: Boolean, choose: (Boolean) -> Unit) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    val dense = LocalDensity.current.density; val across = (0.235f * unit / dense).coerceIn(84f, 132f).dp; val at = Modifier.offset { IntOffset(0, (0.49f * unit).roundToInt()) }
    AnimatedVisibility(!choosing && (s.phase == Phase.SETUP || s.phase == Phase.DONE), at, fadeIn(), fadeOut()) {
        Disc(R.drawable.ic_flip, stringResource(if (s.phase == Phase.DONE) R.string.flip_again else R.string.flip), across, s.phase == Phase.DONE || s.setting > 0) { d.touched(); d.start() }
    }
    AnimatedVisibility(choosing && s.phase == Phase.SETUP, at, fadeIn(), fadeOut()) {
        Row(Modifier.clip(CircleShape).background(Color(0xD1141312)).border(1.dp, Color(0x40FFFFFF), CircleShape).padding(horizontal = 14.dp, vertical = 10.dp).selectableGroup()) {
            for (k in DisplayMode.entries) Column(
                Modifier.width((0.172f * unit / dense).coerceIn(62f, 92f).dp).clip(CircleShape).selectable(k == s.kind, role = Role.RadioButton) { d.fill(k) }.padding(vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(52.dp).border(1.5.dp, if (k == s.kind) NIGHT_INK else Color.Transparent, CircleShape), Alignment.Center) { Bead(k, 42.dp) }
                Say(k.label(), Modifier.alpha(if (k == s.kind) 1f else 0.72f), 12.sp, k == s.kind, NIGHT_INK, lines = 1)
            }
        }
    }
}

@Composable
private fun Left(s: Show, d: Deeds, choosing: Boolean, choose: (Boolean) -> Unit) = when (s.phase) {
    Phase.SETUP -> {
        val name = stringResource(R.string.filling) + ", " + s.kind.label()
        Column(Modifier.clip(CircleShape).selectable(choosing, MutableInteractionSource(), null, role = Role.Button) { choose(!choosing) }.size(72.dp, 76.dp).semantics { contentDescription = name; selected = choosing }, Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Bead(s.kind, 40.dp); Say(s.kind.label(), Modifier.clearAndSetSemantics { }, 12.sp, lines = 1)
        }
    }
    Phase.DONE -> Corner(R.drawable.ic_time, stringResource(R.string.change_time)) { d.touched(); d.stop() }
    else -> Corner(R.drawable.ic_stop, stringResource(R.string.stop)) { d.stop() }
}

@Composable
private fun Right(s: Show, d: Deeds) = when (s.phase) {
    Phase.RUNNING -> Corner(R.drawable.ic_pause, stringResource(R.string.pause)) { d.pause() }
    Phase.PAUSED -> Corner(R.drawable.ic_resume, stringResource(R.string.resume)) { d.resume() }
    else -> Corner(R.drawable.ic_settings, stringResource(R.string.settings), dot = !s.notices || !s.exact) { d.settings(true) }
}
