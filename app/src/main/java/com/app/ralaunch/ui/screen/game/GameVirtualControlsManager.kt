package com.app.ralaunch.ui.screen.game

import android.app.Activity
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.controls.overlay.GameControlsOverlay
import com.app.ralaunch.ui.controls.views.ControlLayout
import com.app.ralaunch.ui.theme.RaLaunchTheme
import com.app.ralaunch.utils.controls.bridges.SDLInputBridge
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.libsdl.app.SDLSurface
import timber.log.Timber

/** 游戏叠层的所有者。SDL Surface 始终留在 SDL 自己的布局中。 */
class GameVirtualControlsManager {
    var controlLayout: ControlLayout? = null
        private set
    var inputBridge: SDLInputBridge? = null
        private set
    private var stack: GameOverlayStack? = null
    private var fpsDisplayView: FPSDisplayView? = null
    private var composeOverlay: ComposeView? = null

    private val _toggleFloatingBallEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val toggleFloatingBallEvent = _toggleFloatingBallEvent.asSharedFlow()

    fun toggleFloatingBall() {
        _toggleFloatingBallEvent.tryEmit(Unit)
    }

    fun initialize(
        activity: ComponentActivity,
        sdlLayout: ViewGroup?,
        sdlSurface: SDLSurface?,
        onExitGame: () -> Unit = {}
    ) {
        stop()
        try {
            val bridge = SDLInputBridge()
            inputBridge = bridge
            val controls = ControlLayout(activity)
            controlLayout = controls
            controls.inputBridge = bridge
            controls.setSDLSurface(sdlSurface)
            controls.loadLayoutFromPackManager()
            if (sdlLayout == null) return

            val fps = FPSDisplayView(activity)
            fpsDisplayView = fps
            val menu = ComposeView(activity)
            composeOverlay = menu
            menu.setViewTreeLifecycleOwner(activity)
            menu.setViewTreeSavedStateRegistryOwner(activity)
            menu.setContent {
                RaLaunchTheme {
                    GameControlsOverlay(controls, toggleFloatingBallEvent, onExitGame)
                }
            }
            val layers = GameOverlayStack(controls, fps, menu)
            stack = layers
            sdlLayout.addView(layers, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            fps.start()
        } catch (e: Exception) {
            stop()
            Timber.e(e, "Failed to initialize virtual controls")
        }
    }

    fun toggle(activity: Activity) {
        controlLayout?.let {
            val visible = !it.isControlsVisible
            it.isControlsVisible = visible
            Toast.makeText(
                activity,
                if (visible) Strings.game.menuControlsOn else Strings.game.menuControlsOff,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun setVisible(visible: Boolean) {
        controlLayout?.isControlsVisible = visible
    }

    /** GameActivity.onDestroy 或重新初始化时调用；释放输入时 Surface 仍然有效。 */
    fun stop() {
        fpsDisplayView?.stop()
        controlLayout?.cancelActiveInput()
        composeOverlay?.disposeComposition()
        stack?.let { (it.parent as? ViewGroup)?.removeView(it) }
        controlLayout?.setSDLSurface(null)
        controlLayout?.inputBridge = null
        stack = null
        composeOverlay = null
        fpsDisplayView = null
        controlLayout = null
        inputBridge = null
    }
}
