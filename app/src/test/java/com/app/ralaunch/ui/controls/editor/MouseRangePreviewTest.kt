package com.app.ralaunch.ui.controls.editor

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.app.ralaunch.config.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "land")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MouseRangePreviewTest {
    @Test fun redCircleFollowsRadiusOnlyWhileDragging() {
        val original = AppConfig.value
        try {
            AppConfig.update { it.copy(mouseRangeEnabled = true, mouseRangeRadius = 0.5f) }
            Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
                val activity = controller.get()
                lateinit var interaction: MutableInteractionSource
                activity.setContent {
                    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                        EditorPanelLayer(controlId = "touchpad", panelAlpha = 0.35f) {
                            interaction = LocalMouseRangeInteraction.current
                        }
                    }
                }
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                val main = shadowOf(Looper.getMainLooper())
                main.idle()
                val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
                fun render() {
                    main.idleFor(100, TimeUnit.MILLISECONDS)
                    content.draw(Canvas(image))
                }
                fun pixel(dx: Int = 0, dy: Int = 0) = image.getPixel(image.width / 2 + dx, image.height / 2 + dy)
                val offset = minOf(image.width, image.height) / 5
                render()
                assertEquals(Color.BLACK, pixel())
                val drag = DragInteraction.Start()
                interaction.tryEmit(drag)
                render()
                assertTrue(Color.red(pixel()) in 1..254)
                assertEquals(0, Color.green(pixel()))
                assertEquals(0, Color.blue(pixel()))
                assertEquals(pixel(), pixel(offset))
                assertEquals(Color.BLACK, pixel(offset, offset))
                AppConfig.c.mouseRangeRadius = 0.8f
                render()
                assertEquals(pixel(), pixel(offset, offset))
                interaction.tryEmit(DragInteraction.Stop(drag))
                render()
                assertEquals(Color.BLACK, pixel())
                val canceled = DragInteraction.Start()
                interaction.tryEmit(canceled)
                render()
                assertTrue(Color.red(pixel()) > 0)
                interaction.tryEmit(DragInteraction.Cancel(canceled))
                render()
                assertEquals(Color.BLACK, pixel())
            }
        } finally {
            AppConfig.update { original }
        }
    }
}
