package com.flux.hourglass.ui

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flux.hourglass.DisplayMode
import com.flux.hourglass.R

val Digits = FontFamily(Font(R.font.digits_thin))
val Words = FontFamily(Font(R.font.text_regular, FontWeight.Normal), Font(R.font.text_medium, FontWeight.Medium))
/** 벽에 얹는 글자의 빛깔. 밤에는 흰 글자, 낮에는 검은 글자. */
val LocalInk = compositionLocalOf { NIGHT_INK }
val NIGHT_INK = Color(0xFFF4F2EE); val DAY_INK = Color(0xFF1C1B1A)

/** 유리에 비친 창 위에 글자가 놓여도 읽히게 까는 옅은 그림자. */
@Composable fun halo(): Shadow = Shadow(if (LocalInk.current.red > 0.5f) Color.Black.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.75f), blurRadius = with(LocalDensity.current) { 7.dp.toPx() })

@Composable fun Say(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, strong: Boolean = false, color: Color = LocalInk.current, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, shadow: Shadow? = null) =
    BasicText(text, modifier, TextStyle(color, size, if (strong) FontWeight.Medium else FontWeight.Normal, fontFamily = Words, textAlign = align, lineHeight = size * 1.42f, lineBreak = LineBreak.Heading, shadow = shadow), maxLines = lines)

@Composable fun Icon(@DrawableRes id: Int, size: Dp = 24.dp, color: Color = LocalInk.current) = Image(painterResource(id), null, Modifier.size(size), colorFilter = ColorFilter.tint(color))

/** 모서리의 단추: 가는 그림과 그 아래 이름. */
@Composable fun Corner(@DrawableRes icon: Int, name: String, modifier: Modifier = Modifier, dot: Boolean = false, onClick: () -> Unit) =
    Column(modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).defaultMinSize(72.dp, 64.dp).padding(8.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        val ink = LocalInk.current
        Box(Modifier.drawWithContent { drawContent(); if (dot) drawCircle(Color(0xFFE8963A), 3.5.dp.toPx(), Offset(size.width + 1.dp.toPx(), 2.dp.toPx())) }) { Icon(icon, color = ink) }
        Say(name, size = 12.sp, lines = 1)
    }

/** 유리에 얹은 둥근 단추. 모래의 빛깔이 무엇이든 읽히도록 어두운 유리판을 깐다. */
@Composable fun Disc(@DrawableRes icon: Int, name: String, across: Dp, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier.size(across).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xB8262523), Color(0xD6121110)))).border(1.dp, Brush.verticalGradient(listOf(Color(0x8CFFFFFF), Color(0x1FFFFFFF))), CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icon(icon, 28.dp, NIGHT_INK); Say(name, size = 13.sp, strong = true, color = NIGHT_INK, align = TextAlign.Center, lines = 2)
    }

/** 재료를 담은 작은 유리구슬 */
@Composable fun Bead(kind: DisplayMode, across: Dp, modifier: Modifier = Modifier) {
    val pic = when (kind) { DisplayMode.SAND -> R.drawable.bead_sand; DisplayMode.LED -> R.drawable.bead_steel; DisplayMode.WATER -> R.drawable.bead_sea; DisplayMode.FIRE -> R.drawable.bead_ember }
    Image(painterResource(pic), null, modifier.size(across).clip(CircleShape).drawWithContent {
        drawContent(); val r = size.minDimension / 2
        drawCircle(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x99000000), center = Offset(r * 0.9f, r * 0.85f), radius = r * 1.15f))
        drawCircle(Brush.radialGradient(listOf(Color(0xA6FFFFFF), Color.Transparent), Offset(r * 0.66f, r * 0.55f), r * 0.42f), r * 0.42f, Offset(r * 0.66f, r * 0.55f))
    }, contentScale = ContentScale.Crop)
}

@Composable fun DisplayMode.label(): String = androidx.compose.ui.res.stringResource(when (this) { DisplayMode.SAND -> R.string.sand; DisplayMode.LED -> R.string.steel; DisplayMode.WATER -> R.string.sea; DisplayMode.FIRE -> R.string.ember })

/** 여럿 가운데 하나. 고른 것에 밑줄이 그어진다. */
@Composable fun <T> Pick(items: List<Pair<T, String>>, chosen: T, onPick: (T) -> Unit) = Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(22.dp)) {
    val ink = LocalInk.current
    for ((v, name) in items) Box(
        Modifier.selectable(v == chosen, MutableInteractionSource(), null, role = Role.RadioButton) { onPick(v) }.defaultMinSize(44.dp, 48.dp).drawWithContent {
            drawContent(); if (v == chosen) drawLine(ink, Offset(0f, size.height - 9.dp.toPx()), Offset(size.width, size.height - 9.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
        },
        Alignment.CenterStart,
    ) { Say(name, Modifier.alpha(if (v == chosen) 1f else 0.62f), strong = v == chosen, lines = 1) }
}

@Composable fun Switch(name: String, more: String?, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, MutableInteractionSource(), null, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    val ink = LocalInk.current
    Column(Modifier.weight(1f)) { Say(name); if (more != null) Say(more, Modifier.alpha(0.66f).padding(top = 2.dp), 13.sp) }
    Spacer(Modifier.width(18.dp))
    // 켜면 알갱이가 오른쪽으로 내려간다.
    Canvas(Modifier.size(38.dp, 20.dp)) {
        val y = size.height / 2; val r = 7.dp.toPx(); drawLine(ink.copy(alpha = if (on) 0.9f else 0.35f), Offset(r, y), Offset(size.width - r, y), 1.5.dp.toPx(), StrokeCap.Round)
        drawCircle(if (on) ink else ink.copy(alpha = 0.5f), r, Offset(if (on) size.width - r else r, y))
    }
}

/** 가는 줄 위의 알갱이 하나. 줄을 건드리거나 끌면 따라온다. */
@Composable fun Rule(name: String, low: String, high: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    val ink = LocalInk.current; val part = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f); val send by rememberUpdatedState(onChange)
    Say(name)
    Canvas(Modifier.fillMaxWidth().height(40.dp).semantics {
        contentDescription = name; stateDescription = "${(part * 100).toInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range)
        setProgress { send(it.coerceIn(range)); true }
    }.pointerInput(range) {
        awaitEachGesture {
            val down = awaitFirstDown(); val r = 9.dp.toPx()
            fun to(x: Float) = send(range.start + ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * (range.endInclusive - range.start))
            var x = down.position.x; to(x); down.consume()
            horizontalDrag(down.id) { x += it.positionChange().x; to(x); it.consume() }
        }
    }) {
        val r = 9.dp.toPx(); val y = size.height / 2; val at = r + part * (size.width - 2 * r)
        drawLine(ink.copy(alpha = 0.35f), Offset(r, y), Offset(size.width - r, y), 1.5.dp.toPx(), StrokeCap.Round); drawLine(ink, Offset(r, y), Offset(at, y), 1.5.dp.toPx(), StrokeCap.Round); drawCircle(ink, r, Offset(at, y))
    }
    Row(Modifier.fillMaxWidth().alpha(0.66f), Arrangement.SpaceBetween) { Say(low, size = 12.sp); Say(high, size = 12.sp) }
}

/** 시간을 말로: 1시간 30분, 45초 */
fun Context.spoken(ms: Long): String {
    val s = (ms + 999) / 1000; val h = (s / 3600).toInt(); val m = (s / 60 % 60).toInt(); val r = (s % 60).toInt()
    return listOfNotNull(if (h > 0) getString(R.string.time_h, h) else null, if (m > 0) getString(R.string.time_m, m) else null, if (r > 0 || s == 0L) getString(R.string.time_s, r) else null).joinToString(" ")
}
