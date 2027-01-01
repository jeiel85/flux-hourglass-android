package com.flux.hourglass.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 숫자 글자의 모양. [tall]은 글자 크기(px). 기기의 글자 크기 설정과 상관없이 유리에 맞춘다. */
@Composable fun digitStyle(tall: Float) = with(LocalDensity.current) { TextStyle(LocalInk.current, tall.toSp(), fontFamily = Digits, fontFeatureSettings = "tnum", letterSpacing = (-0.02f * tall).toSp(), lineHeight = (tall * 1.2f).toSp()) }

/**
 * 위아래로 굴려 고르는 숫자. 가만히 있을 때는 숫자 하나만 보이고, 굴리는 동안 앞뒤 숫자가 비친다.
 * 위쪽을 누르면 하나 늘고 아래쪽을 누르면 하나 준다.
 */
@Composable
fun Drum(value: Int, count: Int, name: String, tall: Float, modifier: Modifier, pad: Boolean = true, align: Alignment = Alignment.Center, onChange: (Int) -> Unit) {
    val at = remember { Animatable(value.toFloat()) }; val scope = rememberCoroutineScope(); val touch = LocalHapticFeedback.current; val send by rememberUpdatedState(onChange)
    var mine by remember { mutableStateOf(false) }; var told by remember { mutableStateOf(value) }; var job by remember { mutableStateOf<Job?>(null) }
    fun tell() { val v = at.value.roundToInt().mod(count); if (v != told) { told = v; touch.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(v) } }
    fun roll(to: Int) { job?.cancel(); mine = true; job = scope.launch { at.animateTo(to.toFloat(), spring(Spring.DampingRatioNoBouncy, 220f)) { tell() }; mine = false } }
    LaunchedEffect(value) {
        if (mine || told == value) return@LaunchedEffect
        told = value; val here = at.value.roundToInt(); var by = (value - here).mod(count); if (by > count / 2) by -= count
        at.animateTo((here + by).toFloat(), spring(Spring.DampingRatioNoBouncy, 160f))
    }
    Box(
        modifier.pointerInput(count) {
            val step = 30.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(); val speed = VelocityTracker(); speed.addPosition(down.uptimeMillis, down.position)
                job?.cancel(); val start = at.value; var gone = 0f
                val slop = awaitVerticalTouchSlopOrCancellation(down.id) { c, over -> c.consume(); gone = over }
                if (slop == null) {
                    val up = currentEvent.changes.firstOrNull { it.id == down.id }
                    if (up != null && !up.pressed && !up.isConsumed) { up.consume(); roll(start.roundToInt() + if (down.position.y < size.height / 2) 1 else -1) } else roll(at.value.roundToInt())
                    return@awaitEachGesture
                }
                mine = true
                verticalDrag(slop.id) { c -> gone += c.positionChange().y; speed.addPosition(c.uptimeMillis, c.position); c.consume(); scope.launch { at.snapTo(start - gone / step); tell() } }
                val fling = -speed.calculateVelocity().y / step * 0.16f
                roll((start - gone / step + fling.coerceIn(-25f, 25f)).roundToInt())
            }
        }.clearAndSetSemantics {
            contentDescription = name; stateDescription = "$value"; progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..(count - 1).toFloat(), count - 2)
            setProgress { roll(it.roundToInt().coerceIn(0, count - 1)); true }
        },
        align,
    ) {
        val style = digitStyle(tall); val mid = at.value.roundToInt()
        for (k in mid - 1..mid + 1) {
            val off = k - at.value; if (k != mid && !mine && abs(off) > 0.98f) continue
            BasicText(k.mod(count).let { if (pad) "%02d".format(java.util.Locale.ROOT, it) else "$it" }, Modifier.graphicsLayer { translationY = (k - at.value) * tall * 0.86f; alpha = (1f - abs(k - at.value) * 0.78f).coerceIn(0f, 1f) }, style, softWrap = false, maxLines = 1)
        }
    }
}
