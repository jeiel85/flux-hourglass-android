package com.flux.hourglass.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flux.hourglass.BuildConfig
import com.flux.hourglass.EndSignal
import com.flux.hourglass.R
import com.flux.hourglass.RoomLight
import com.flux.hourglass.glass.Scene

/** 유리가 비켜선 벽에 바로 적은 설정. */
@Composable
fun Settings(s: Show, d: Deeds) {
    val h = s.habits
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 24.dp, top = 28.dp, bottom = 40.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val close = stringResource(R.string.close)
            Say(stringResource(R.string.settings), Modifier.semantics { heading() }, 24.sp, true)
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { d.settings(false) }.semantics { contentDescription = close }, Alignment.Center) { Icon(R.drawable.ic_close) }
        }
        if (!s.notices) Warning(R.string.notice_off, R.string.notice_off_more, d::openNotices)
        if (!s.exact) Warning(R.string.exact_off, R.string.exact_off_more, d::openExact)
        Head(R.string.set_end)
        Pick(listOf(EndSignal.SOUND to stringResource(R.string.sound), EndSignal.VIBRATE to stringResource(R.string.vibrate), EndSignal.QUIET to stringResource(R.string.quiet)), h.signal) { d.change(h.copy(signal = it)) }
        Head(R.string.set_light)
        Pick(listOf(RoomLight.SYSTEM to stringResource(R.string.light_system), RoomLight.DAY to stringResource(R.string.light_day), RoomLight.NIGHT to stringResource(R.string.light_night)), h.light) { d.change(h.copy(light = it)) }
        Spacer(Modifier.height(14.dp))
        Switch(stringResource(R.string.set_flip), stringResource(R.string.set_flip_more), h.flip) { d.change(h.copy(flip = it)) }
        Switch(stringResource(R.string.set_digits), stringResource(R.string.set_digits_more), h.digits) { d.change(h.copy(digits = it)) }
        Switch(stringResource(R.string.set_rustle), null, h.rustle) { d.change(h.copy(rustle = it)) }
        Spacer(Modifier.height(10.dp))
        Rule(stringResource(R.string.set_grain), stringResource(R.string.grain_fine), stringResource(R.string.grain_coarse), s.sandbox.particleSize, Scene.FINE..Scene.COARSE) { d.change(s.sandbox.copy(particleSize = it)) }
        Rule(stringResource(R.string.set_lean), stringResource(R.string.lean_less), stringResource(R.string.lean_more), s.sandbox.gravityScale, 0.3f..2.5f) { d.change(s.sandbox.copy(gravityScale = it)) }
        Spacer(Modifier.height(18.dp))
        var license by remember { mutableStateOf(false) }; val context = LocalContext.current
        Link(stringResource(R.string.privacy), d::openPrivacy)
        Link(stringResource(R.string.fonts)) { license = !license }
        if (license) Say(remember { context.assets.open("licenses/Pretendard-OFL.txt").bufferedReader().use { it.readText() } }, Modifier.alpha(0.7f), 11.sp)
        Say(stringResource(R.string.version, BuildConfig.VERSION_NAME), Modifier.padding(top = 8.dp).alpha(0.6f), 13.sp)
    }
}

@Composable private fun Head(id: Int) = Say(stringResource(id), Modifier.padding(top = 18.dp).alpha(0.66f).semantics { heading() }, 13.sp)
@Composable private fun Link(text: String, onClick: () -> Unit) = Box(Modifier.clickable(role = Role.Button, onClick = onClick).defaultMinSize(48.dp, 44.dp), Alignment.CenterStart) { Say(text, size = 14.sp) }
@Composable private fun Warning(title: Int, more: Int, onClick: () -> Unit) = Column(Modifier.padding(top = 12.dp)) {
    Say(stringResource(title), strong = true); Say(stringResource(more), Modifier.padding(top = 2.dp).alpha(0.75f), 13.sp)
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).defaultMinSize(48.dp, 44.dp), Alignment.CenterStart) { Say(stringResource(R.string.turn_on), strong = true, color = if (LocalInk.current.red > 0.5f) androidx.compose.ui.graphics.Color(0xFFF2B366) else androidx.compose.ui.graphics.Color(0xFF8A4B08)) }
}
