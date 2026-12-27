package com.app.ralaunch.ui.controls.editor

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.view.View
import com.app.ralaunch.models.ControlData
import com.app.ralaunch.ui.controls.views.ControlView
import com.app.ralaunch.ui.controls.views.VirtualMouseWheel
import com.app.ralaunch.ui.controls.views.VirtualText
import com.app.ralaunch.ui.controls.views.VirtualTouchPad
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge
import com.app.ralaunch.utils.controls.textures.TextureConfig
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.textures.TextureLoader
import com.app.ralaunch.utils.controls.textures.resolveTextureAsset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextureImageHandlerTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun importedImageIsOnlyListedAfterConfirmation() = runBlocking {
        ControlPackManager.initialize(folder.root.toPath())
        val id = ControlPackManager.create("test").id
        val context = RuntimeEnvironment.getApplication()
        val loader = TextureLoader.getInstance(context)
        val input = folder.newFile("source.png")
        input.outputStream().use { Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val staged = stageTexture(context, Uri.fromFile(input))
        try {
            assertTrue(packTextures(id, loader).isEmpty())
            val preview = loader.preview(staged, 120)!!
            assertEquals(120, preview.width)
            assertEquals(60, preview.height)
            val path = importTexture(id, staged)
            assertEquals(listOf(path), packTextures(id, loader))
            val root = ControlPackManager.assetsDirectory(id)!!.toFile()
            assertArrayEquals(input.readBytes(), resolveTextureAsset(root, path)!!.readBytes())
            assertNull(resolveTextureAsset(root, input.absolutePath))
            assertNull(resolveTextureAsset(root, input.relativeTo(root).path))
            assertNull(resolveTextureAsset(root, "missing.png"))
        } finally {
            staged.delete()
        }
    }

    @Test
    fun backgroundTexturesRenderOnTouchPadWheelAndEmptyText() {
        val context = RuntimeEnvironment.getApplication()
        val image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.RED)
        folder.newFile("red.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val background = TextureConfig.simple("red.png")
        val touch = ControlData.TouchPad().apply { texture = texture.copy(background = background) }
        val wheel = ControlData.MouseWheel().apply { texture = texture.copy(background = background) }
        val text = ControlData.Text().apply { texture = texture.copy(background = background) }
        val bridge = DummyInputBridge()
        val controls = listOf<ControlView>(VirtualTouchPad(context, touch, bridge),
            VirtualMouseWheel(context, wheel, bridge), VirtualText(context, text, bridge))
        for (control in controls) {
            control.controlData.opacity = 1f
            control.setPackAssetsDir(folder.root)
            val view = control as View
            view.layout(0, 0, 64, 64)
            image.eraseColor(Color.TRANSPARENT)
            view.draw(Canvas(image))
            assertEquals(view.javaClass.simpleName, Color.RED, image.getPixel(32, 32))
        }
    }

    @Test
    fun unreadableImageDoesNotLeaveATemporaryFile() {
        val context = RuntimeEnvironment.getApplication()
        val file = folder.newFile("invalid.png").apply { writeText("not a texture") }
        val before = context.cacheDir.listFiles()!!.toSet()
        assertThrows(IOException::class.java) { stageTexture(context, Uri.fromFile(file)) }
        assertEquals(before, context.cacheDir.listFiles()!!.toSet())
    }
}
