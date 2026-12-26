package com.app.ralaunch.ui.screen.game

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.logging.ConsoleManager
import com.app.ralaunch.ui.theme.RaLaunchTheme
import com.app.ralaunch.utils.controls.bridges.SDLInputBridge
import com.app.ralaunch.ui.controls.overlay.GameControlsOverlay
import com.app.ralaunch.ui.controls.views.ControlLayout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.libsdl.app.SDLSurface
import timber.log.Timber

/**
 * 负责虚拟按键和 FPS 叠层的初始化与显示控制
 * 使用 Compose UI 实现悬浮菜单
 */
class GameVirtualControlsManager {

    var controlLayout: ControlLayout? = null
        private set
    var inputBridge: SDLInputBridge? = null
        private set
    private var fpsDisplayView: FPSDisplayView? = null
    private var composeOverlay: ComposeView? = null
    private var onExitGameCallback: (() -> Unit)? = null
    
    // 悬浮球可见性切换事件流
    private val _toggleFloatingBallEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val toggleFloatingBallEvent = _toggleFloatingBallEvent.asSharedFlow()
    
    /**
     * 切换悬浮球可见性 (通过返回键触发)
     */
    fun toggleFloatingBall() {
        _toggleFloatingBallEvent.tryEmit(Unit)
    }

    fun initialize(
        activity: ComponentActivity,
        sdlLayout: ViewGroup?,
        sdlSurface: SDLSurface?,
        onExitGame: () -> Unit = {}
    ) {
        try {
            inputBridge = SDLInputBridge()
            onExitGameCallback = onExitGame

            controlLayout = ControlLayout(activity).apply {
                this.inputBridge = this@GameVirtualControlsManager.inputBridge
                loadLayoutFromPackManager()
            }
            disableClippingRecursive(controlLayout!!)

            val params = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            sdlLayout?.let { layout ->
                // 添加 ControlLayout
                layout.addView(controlLayout, params)

                sdlSurface?.let { surface ->
                    controlLayout?.setSDLSurface(surface)
                }

                // 添加 FPS 显示
                fpsDisplayView = FPSDisplayView(activity).apply {
                    setInputBridge(inputBridge)
                }
                layout.addView(fpsDisplayView, params)
                fpsDisplayView?.start()

                // 添加 Compose 悬浮菜单
                setupComposeOverlay(activity, layout)
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize virtual controls")
        }
    }

    private fun setupComposeOverlay(activity: ComponentActivity, parentLayout: ViewGroup) {
        val control = controlLayout ?: return

        composeOverlay = ComposeView(activity).apply {
            setViewTreeLifecycleOwner(activity)
            setViewTreeSavedStateRegistryOwner(activity)

            setContent {
                RaLaunchTheme {
                    GameControlsOverlay(
                        controlLayoutView = control,
                        toggleFloatingBallEvent = toggleFloatingBallEvent,
                        onExitGame = { onExitGameCallback?.invoke() }
                    )
                }
            }
        }

        // 让父布局按实际命中区域分发：Compose 优先，未命中时交给下层控件和 SDL。
        val params = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        parentLayout.addView(composeOverlay, params)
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

    fun stop() {
        fpsDisplayView?.stop()
        ConsoleManager.stop()
    }

    private fun disableClippingRecursive(view: View) {
        if (view is ViewGroup) {
            view.clipChildren = false
            view.clipToPadding = false
            for (i in 0 until view.childCount) {
                disableClippingRecursive(view.getChildAt(i))
            }
        }
        view.clipToOutline = false
        view.clipBounds = null
    }
}
