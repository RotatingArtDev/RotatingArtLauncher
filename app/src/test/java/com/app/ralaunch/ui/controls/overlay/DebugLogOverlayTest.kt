package com.app.ralaunch.ui.controls.overlay

import android.app.Application
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import com.app.ralaunch.utils.logging.ConsoleManager
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "land")
class DebugLogOverlayTest {
    @After fun cleanup() = ConsoleManager.clearLogs()

    @Test fun newestWrappedLogStaysVisibleWhenTheBufferRollsOver() {
        repeat(30) { ConsoleManager.addMessage("line-$it") }
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            activity.setContent { DebugLogOverlay(true, Modifier.height(100.dp)) }
            val main = shadowOf(Looper.getMainLooper())
            main.idle()
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            val root = content.descendants.filterIsInstance<ViewRootForTest>().single()
            fun bounds(message: String) = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
                .single { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith(message) } == true }
                .boundsInRoot
            assertTrue(bounds("line-29").height > 0f)
            ConsoleManager.addMessage("newest\nsecond line")
            main.idleFor(100, TimeUnit.MILLISECONDS)
            val previous = bounds("line-29")
            val newest = bounds("second line")
            assertTrue(previous.height > 0f && previous.bottom <= newest.top)
            assertTrue(newest.height > previous.height)
            assertTrue(newest.bottom <= 100 * activity.resources.displayMetrics.density)
        }
    }
}
