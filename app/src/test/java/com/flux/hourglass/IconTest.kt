package com.flux.hourglass

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 홈 화면의 아이콘이 실제로 열리고 그려지는지. 한 겹이라도 열리지 않으면 런처는 안드로이드 기본 아이콘을 보여 준다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theLauncherIconOpensWithAllItsLayers() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = app.getDrawable(id) as AdaptiveIconDrawable
            assertNotNull("바탕", icon.background); assertNotNull("앞판", icon.foreground); assertNotNull("한 가지 색", icon.monochrome)
            val b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888); icon.setBounds(0, 0, 216, 216); icon.draw(Canvas(b))
            // 가운데 세로줄에는 유리 안의 모래가 있다. 모래는 벽보다 붉은 기가 많다.
            val sand = (60 until 160).count { y -> b.getPixel(108, y).let { Color.red(it) - Color.blue(it) > 24 } }
            assertTrue("모래가 보이는 곳 $sand", sand > 20)
        }
    }
}
