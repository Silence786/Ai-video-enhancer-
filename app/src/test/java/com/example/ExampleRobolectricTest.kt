package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AiEnhanceParams
import com.example.data.model.ColorGradingParams
import com.example.data.model.EffectsParams
import com.example.data.model.EnhancementSuite
import com.example.data.model.RgbColorSharpenParams
import com.example.data.model.SharpenParams
import com.example.data.model.UpscaleFactor
import com.example.engine.BitmapProcessingEngine
import com.example.engine.HardwareCapabilities
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Ultra AI Enhancer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Ultra AI Enhancer", appName)
    }

    @Test
    fun `bitmap processing engine applies real sharpen color and upscale`() = runBlocking {
        val src = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val c = if ((x + y) % 2 == 0) Color.rgb(60, 120, 200) else Color.rgb(90, 140, 220)
                src.setPixel(x, y, c)
            }
        }
        val suite = EnhancementSuite(
            ai = AiEnhanceParams(upscaleFactor = UpscaleFactor.X2, detailReconstruction = 0.5f),
            sharpen = SharpenParams(masterSharpen = 0.6f, detailSharpen = 0.4f),
            rgbSharpen = RgbColorSharpenParams(masterRgbIntensity = 0.4f, cyanSharpen = 0.5f),
            color = ColorGradingParams(exposure = 0.25f, contrast = 0.2f),
            effects = EffectsParams(vignette = 0.3f, hdrLook = 0.3f)
        )

        val out = BitmapProcessingEngine.processBitmap(src, suite, applyUpscale = true)
        assertEquals(64, out.width)
        assertEquals(64, out.height)
        assertNotEquals(src.getPixel(16, 16), out.getPixel(32, 32))
    }

    @Test
    fun `hardware capabilities inspection returns valid device metrics`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val caps = HardwareCapabilities.inspect(context)
        assertTrue(caps.totalRamMb >= 256L)
        assertTrue(caps.maxSupportedWidth >= 1280)
        assertTrue(caps.maxSupportedFps >= 30)
    }
}
