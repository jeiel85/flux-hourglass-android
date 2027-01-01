package com.flux.hourglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.ui.Deeds
import com.flux.hourglass.ui.Face
import com.flux.hourglass.ui.Show
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 유리 위에 얹히는 글자와 단추. 유리 자체는 OpenGL이라 여기서는 벽 색만 깐다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ko-w412dp-h915dp-420dpi", sdk = [36])
class HourglassScreenshotTest {
    @get:Rule val rule = createComposeRule()
    private fun show(s: Show, d: Deeds = object : Deeds {}) { rule.setContent { Box(Modifier.fillMaxSize().background(if (s.day) Color(0xFFD0CFCC) else Color(0xFF3A3A39))) { Face(s, d) } }; rule.waitForIdle() }
    private fun shot(name: String, s: Show) { show(s); rule.mainClock.advanceTimeBy(1500); rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/$name.png") }

    @Test fun setup() = shot("setup", Show(setting = 25 * 60, hint = true))
    @Test fun setupWithHours() = shot("setup_hours", Show(setting = 12 * 3600 + 34 * 60 + 56, day = true, notices = false))
    @Test fun running() = shot("running", Show(Phase.RUNNING, 771_000, 1_500_000, spoken = true))
    @Test fun paused() = shot("paused", Show(Phase.PAUSED, 4_371_000, 5_400_000))
    @Test fun done() = shot("done", Show(Phase.DONE, 0, 1_500_000))
    @Test fun settings() = shot("settings", Show(settings = true, notices = false))
    @Test @Config(qualifiers = "en-w800dp-h1280dp-320dpi") fun tablet() = shot("tablet", Show(setting = 3600, hint = true))
    @Test @Config(qualifiers = "en-w1280dp-h800dp-land-320dpi") fun landscape() = shot("landscape", Show(setting = 600))
    @Test @Config(qualifiers = "en-w360dp-h640dp-320dpi") fun small() = shot("small", Show(setting = 5400, hint = true))

    @Test fun presetsPickersAndButtonsWork() {
        var at by mutableIntStateOf(60); var started = 0; var chosen = DisplayMode.SAND; var filling by mutableStateOf(DisplayMode.SAND)
        val deeds = object : Deeds { override fun set(seconds: Int) { at = seconds }; override fun start() { started++ }; override fun fill(kind: DisplayMode) { chosen = kind; filling = kind } }
        rule.setContent { Face(Show(setting = at, kind = filling), deeds) }
        rule.onNodeWithContentDescription("25 분").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick(); rule.waitForIdle(); assertEquals(1500, at)
        rule.onNodeWithContentDescription("초").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }; rule.waitForIdle(); assertEquals(1530, at)
        rule.onNodeWithContentDescription("시간").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }; rule.waitForIdle(); assertEquals(2 * 3600 + 1530, at)
        rule.onNodeWithContentDescription("분").performTouchInput { swipeUp(durationMillis = 300) }; rule.waitForIdle(); val m = at / 60 % 60; assertTrue("위로 굴리면 늘어난다: $m", m > 25); assertEquals("시간과 초는 그대로", 2 * 3600 + 30, at - m * 60)
        rule.onNodeWithText("뒤집기").assertHasClickAction().performClick(); assertEquals(1, started)
        rule.onNodeWithContentDescription("안에 든 것, 모래").performClick(); rule.onNodeWithText("불씨").performClick(); rule.waitForIdle(); assertEquals(DisplayMode.FIRE, chosen)
    }

    @Test fun zeroCannotStart() { show(Show(setting = 0)); rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button) and androidx.compose.ui.test.hasText("뒤집기")).assertIsNotEnabled() }

    @Test fun touchingWhileRunningBringsTheButtonsBack() {
        var paused = 0; show(Show(Phase.RUNNING, 60_000, 60_000), object : Deeds { override fun pause() { paused++ } })
        rule.mainClock.advanceTimeBy(6000); rule.onNodeWithText("일시 정지").assertDoesNotExist(); rule.onRoot().performTouchInput { down(center.copy(y = center.y * 0.5f)); up() }; rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("일시 정지").performClick(); assertEquals(1, paused)
    }
}
