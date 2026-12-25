package com.app.ralaunch.ui.screen

import android.app.Application
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.descendants
import com.app.ralaunch.strings.StringsResource.Strings
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "land")
class GameInstallScreenTest {
    @Test
    fun importButtonIsDisabledBeforePickingGame() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            activity.setContent { GameInstallScreen() }
            shadowOf(Looper.getMainLooper()).idle()
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val root = content.descendants.filterIsInstance<ViewRootForTest>().single()
            val button = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).single { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == Strings.importScreen.start } == true
            }
            assertTrue(SemanticsProperties.Disabled in button.config)
        }
    }
}
