package com.flux.hourglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.flux.hourglass.timer.Phase
import com.flux.hourglass.ui.Deeds
import com.flux.hourglass.ui.Face
import com.flux.hourglass.ui.Show
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 시험이 아니라 스토어 그림의 재료다. 앱의 글자와 단추를 검은 바탕과 흰 바탕에 한 번씩 찍어 두면, tools/store/shots.py가 둘의 차이로 비치는 정도를 구해 앱의 셰이더로 그린 유리 위에 얹는다.
 * 환경 변수 STORE_FACES에 폴더를 줄 때만 찍는다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class StoreFaces {
    @get:Rule val rule = createComposeRule()
    private val shows = linkedMapOf(
        "running" to Show(Phase.RUNNING, 771_000, 1_500_000),
        "setup" to Show(setting = 25 * 60, hint = true),
        "sea" to Show(Phase.RUNNING, 218_000, 300_000, kind = DisplayMode.WATER),
        "tilt" to Show(Phase.RUNNING, 95_000, 180_000),
        "ember" to Show(Phase.RUNNING, 402_000, 600_000, kind = DisplayMode.FIRE),
        "paused" to Show(Phase.PAUSED, 1_934_000, 3_600_000),
        "day" to Show(Phase.RUNNING, 156_000, 300_000, kind = DisplayMode.LED, day = true),
    )

    private fun all(name: String) {
        val dir = System.getenv("STORE_FACES"); assumeNotNull(dir)
        var at by mutableStateOf(shows.entries.first()); var back by mutableStateOf(Color.Black)
        rule.setContent { key(at.key) { Box(Modifier.fillMaxSize().background(back)) { Face(at.value, object : Deeds {}) } } }
        for (e in shows.entries) { 
            at = e; rule.waitForIdle(); rule.mainClock.advanceTimeBy(8000)
            for ((tag, color) in listOf("k" to Color.Black, "w" to Color.White)) { back = color; rule.waitForIdle(); rule.onRoot().captureRoboImage(filePath = "$dir/$name-${e.key}-$tag.png") }
        }
    }

    @Test @Config(qualifiers = "ko-w432dp-h936dp-400dpi") fun phoneKo() = all("phone-ko-KR")
    @Test @Config(qualifiers = "en-w432dp-h936dp-400dpi") fun phoneEn() = all("phone-en-US")
    @Test @Config(qualifiers = "ko-w800dp-h1280dp-320dpi") fun tabletKo() = all("tablet10-ko-KR")
    @Test @Config(qualifiers = "en-w800dp-h1280dp-320dpi") fun tabletEn() = all("tablet10-en-US")
}
