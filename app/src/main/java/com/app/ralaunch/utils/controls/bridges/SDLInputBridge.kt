package com.app.ralaunch.utils.controls.bridges

import android.os.Handler
import android.os.Looper
import timber.log.Timber
import android.view.MotionEvent
import com.app.ralaunch.models.ControlData
import org.libsdl.app.SDLActivity
import org.libsdl.app.SDLControllerManager
import org.libsdl.app.VirtualXboxController

/**
 * SDL输入桥接实现
 * 将虚拟控制器输入转发到SDL
 *
 * 注意：游戏使用触屏控制，鼠标按键通过虚拟触屏点实现
 */
class SDLInputBridge : ControlInputBridge {
    private val mainHandler = Handler(Looper.getMainLooper())

    // 控件保存的就是 SDL 扫描码，转成 Android 键码再转回会丢失 Num Lock 等按键。
    private external fun nativeSendScancode(scancode: Int, isDown: Boolean)

    override fun sendKey(keycode: ControlData.KeyCode, isDown: Boolean) {
        if (keycode.type != ControlData.KeyType.KEYBOARD || keycode == ControlData.KeyCode.UNKNOWN) return
        mainHandler.post { nativeSendScancode(keycode.code, isDown) }
    }

    fun sdlOnNativeMouseDirect(button: Int, action: Int, x: Float, y: Float, relative: Boolean) {
        SDLActivity.onNativeMouseDirect(button, action, x, y, relative)
    }

    fun sdlNativeGetMouseStateX(): Int {
        return SDLActivity.nativeGetMouseStateX()
    }

    fun sdlNativeGetMouseStateY(): Int {
        return SDLActivity.nativeGetMouseStateY()
    }

    override fun sendMouseButton(button: ControlData.KeyCode, isDown: Boolean) {
        try {
            // 使用 SDL 按钮常量（1=左键, 2=中键, 3=右键）
            // 使用新的 onNativeMouseButtonOnly 方法
            val sdlButton: Int = when (button) {
                ControlData.KeyCode.MOUSE_LEFT -> MotionEvent.BUTTON_PRIMARY
                ControlData.KeyCode.MOUSE_RIGHT -> MotionEvent.BUTTON_SECONDARY
                ControlData.KeyCode.MOUSE_MIDDLE -> MotionEvent.BUTTON_TERTIARY
                else -> {
                    Timber.w("Unknown mouse button: $button")
                    return
                }
            }


            // 添加日志查看发送的值
//            Timber.d("Sending mouse button (no cursor move): button=" + button + " -> sdlButton=" + sdlButton +
//                  ", isDown=" + isDown);

            sdlOnNativeMouseDirect(
                sdlButton,
                if (isDown) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP,
                0f, 0f,
                true)
        } catch (e: Exception) {
            Timber.e(e, "Error sending mouse button: $button")
        }
    }

    override fun sendMousePosition(x: Float, y: Float) {
        try {
            // 调用SDLActivity的静态native方法，使用绝对位置（relative = false）
            SDLActivity.onNativeMouseDirect(0, MotionEvent.ACTION_MOVE, x, y, false)
        } catch (e: Exception) {
            Timber.e(e, "Error sending mouse position")
        }
    }

    override fun sendMouseMove(deltaX: Float, deltaY: Float) {
        try {
            SDLActivity.onNativeMouseDirect(0, MotionEvent.ACTION_MOVE, deltaX, deltaY, true)
        } catch (e: Exception) {
            Timber.e(e, "Error sending mouse move")
        }
    }

    override fun sendMouseWheel(scrollY: Float) {
        try {
            // 调用native方法发送鼠标滚轮事件
            nativeSendMouseWheelSDL(scrollY)
            //            Timber.d("Sending mouse wheel: scrollY=" + scrollY);
        } catch (e: Exception) {
            Timber.e(e, "Error sending mouse wheel")
        }
    }

    override fun sendXboxLeftStick(x: Float, y: Float) {
        try {
            val controller =
                SDLControllerManager.getVirtualController()
            if (controller != null) {
                controller.setLeftStick(x, y)
            } else {
                Timber.w("Virtual Xbox controller not available")
            }
        } catch (e: Exception) {
            Timber.e(e, "Error sending Xbox left stick")
        }
    }

    override fun sendXboxRightStick(x: Float, y: Float) {
        try {
            val controller =
                SDLControllerManager.getVirtualController()
            if (controller != null) {
                controller.setRightStick(x, y)
            } else {
                Timber.w("Virtual Xbox controller not available")
            }
        } catch (e: Exception) {
            Timber.e(e, "Error sending Xbox right stick")
        }
    }

    override fun sendXboxButton(xboxButton: ControlData.KeyCode, isDown: Boolean) {
        try {
            val controller =
                SDLControllerManager.getVirtualController()
            if (controller == null) {
                Timber.w("Virtual Xbox controller not available")
                return
            }

            // Map ControlData button codes to VirtualXboxController button indices
            val buttonIndex = mapXboxButtonCode(xboxButton)
            if (buttonIndex >= 0) {
                controller.setButton(buttonIndex, isDown)
            } else {
                Timber.w("Unknown Xbox button code: " + xboxButton)
            }
        } catch (e: Exception) {
            Timber.e(e, "Error sending Xbox button")
        }
    }

    override fun sendXboxTrigger(xboxTrigger: ControlData.KeyCode, value: Float) {
        try {
            val controller =
                SDLControllerManager.getVirtualController()
            if (controller == null) {
                Timber.w("Virtual Xbox controller not available")
                return
            }

            when (xboxTrigger) {
                ControlData.KeyCode.XBOX_TRIGGER_LEFT -> {
                    controller.setAxis(VirtualXboxController.AXIS_LEFT_TRIGGER, value)
                }
                ControlData.KeyCode.XBOX_TRIGGER_RIGHT -> {
                    controller.setAxis(VirtualXboxController.AXIS_RIGHT_TRIGGER, value)
                }
                else -> {
                    Timber.w("Unknown Xbox trigger code: " + xboxTrigger)
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error sending Xbox trigger")
        }
    }

    override fun startTextInput() {
        try {
            nativeStartTextInput()
        } catch (e: Exception) {
            Timber.e(e, "Error starting text input")
        }
    }

    override fun stopTextInput() {
        try {
            nativeStopTextInput()
        } catch (e: Exception) {
            Timber.e(e, "Error stopping text input")
        }
    }

    /**
     * Map ControlData Xbox button codes to VirtualXboxController button indices
     */
    private fun mapXboxButtonCode(xboxButton: ControlData.KeyCode): Int {
        when (xboxButton) {
            ControlData.KeyCode.XBOX_BUTTON_A -> return VirtualXboxController.BUTTON_A
            ControlData.KeyCode.XBOX_BUTTON_B -> return VirtualXboxController.BUTTON_B
            ControlData.KeyCode.XBOX_BUTTON_X -> return VirtualXboxController.BUTTON_X
            ControlData.KeyCode.XBOX_BUTTON_Y -> return VirtualXboxController.BUTTON_Y
            ControlData.KeyCode.XBOX_BUTTON_BACK -> return VirtualXboxController.BUTTON_BACK
            ControlData.KeyCode.XBOX_BUTTON_GUIDE -> return VirtualXboxController.BUTTON_GUIDE
            ControlData.KeyCode.XBOX_BUTTON_START -> return VirtualXboxController.BUTTON_START
            ControlData.KeyCode.XBOX_BUTTON_LEFT_STICK -> return VirtualXboxController.BUTTON_LEFT_STICK
            ControlData.KeyCode.XBOX_BUTTON_RIGHT_STICK -> return VirtualXboxController.BUTTON_RIGHT_STICK
            ControlData.KeyCode.XBOX_BUTTON_LB -> return VirtualXboxController.BUTTON_LEFT_SHOULDER
            ControlData.KeyCode.XBOX_BUTTON_RB -> return VirtualXboxController.BUTTON_RIGHT_SHOULDER
            ControlData.KeyCode.XBOX_BUTTON_DPAD_UP -> return VirtualXboxController.BUTTON_DPAD_UP
            ControlData.KeyCode.XBOX_BUTTON_DPAD_DOWN -> return VirtualXboxController.BUTTON_DPAD_DOWN
            ControlData.KeyCode.XBOX_BUTTON_DPAD_LEFT -> return VirtualXboxController.BUTTON_DPAD_LEFT
            ControlData.KeyCode.XBOX_BUTTON_DPAD_RIGHT -> return VirtualXboxController.BUTTON_DPAD_RIGHT
            else -> return -1
        }
    }

    companion object {
        // SDL 原生方法（在 sdl_input_bridge_extend.c 中实现）
        @JvmStatic
        private external fun nativeSendMouseWheelSDL(scrollY: Float)

        @JvmStatic
        private external fun nativeStartTextInput()

        @JvmStatic
        private external fun nativeStopTextInput()


        // 静态初始化
        init {
            try {
                System.loadLibrary("main")
            } catch (e: UnsatisfiedLinkError) {
                Timber.w("Native library not loaded yet")
            }
        }
    }
}
