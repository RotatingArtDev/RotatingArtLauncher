package com.app.ralaunch.utils.controls

import androidx.compose.runtime.derivedStateOf
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlData

/**
 * 按键映射辅助类
 * 提供按键码和按键名称的映射关系
 */
object KeyMapper {
    /**
     * 获取所有可用的按键映射（KeyCode -> 显示名称）
     */
    private val keyNames = derivedStateOf { getAllKeys() }

    private fun getAllKeys(): Map<ControlData.KeyCode, String> {
        val keys: MutableMap<ControlData.KeyCode, String> = LinkedHashMap()

        // 特殊功能
        keys[ControlData.KeyCode.SPECIAL_KEYBOARD] = Strings.keys.keyboard
        keys[ControlData.KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON] = Strings.keys.touchpadButtons

        // 鼠标按键
        keys[ControlData.KeyCode.MOUSE_LEFT] = Strings.keys.mouseLeft
        keys[ControlData.KeyCode.MOUSE_RIGHT] = Strings.keys.mouseRight
        keys[ControlData.KeyCode.MOUSE_MIDDLE] = Strings.keys.mouseMiddle
        keys[ControlData.KeyCode.MOUSE_WHEEL_UP] = Strings.keys.mouseWheelUp
        keys[ControlData.KeyCode.MOUSE_WHEEL_DOWN] = Strings.keys.mouseWheelDown

        // 手柄按钮
        keys.putAll(getXboxButtons())

        // 常用键盘按键
        keys[ControlData.KeyCode.KEYBOARD_SPACE] = Strings.keys.space
        keys[ControlData.KeyCode.KEYBOARD_RETURN] = Strings.keys.enter
        keys[ControlData.KeyCode.KEYBOARD_APPLICATION] = Strings.keys.menuKey
        keys[ControlData.KeyCode.KEYBOARD_PRINTSCREEN] = Strings.keys.printScreen
        keys[ControlData.KeyCode.KEYBOARD_LGUI] = Strings.keys.winLeft
        keys[ControlData.KeyCode.KEYBOARD_RGUI] = Strings.keys.winRight
        keys[ControlData.KeyCode.KEYBOARD_SCROLLLOCK] = Strings.keys.scrollLock
        keys[ControlData.KeyCode.KEYBOARD_PAUSE] = Strings.keys.pause
        keys[ControlData.KeyCode.KEYBOARD_ESCAPE] = "ESC"

        // 字母键 (完整的A-Z)
        keys[ControlData.KeyCode.KEYBOARD_A] = "A"
        keys[ControlData.KeyCode.KEYBOARD_B] = "B"
        keys[ControlData.KeyCode.KEYBOARD_C] = "C"
        keys[ControlData.KeyCode.KEYBOARD_D] = "D"
        keys[ControlData.KeyCode.KEYBOARD_E] = "E"
        keys[ControlData.KeyCode.KEYBOARD_F] = "F"
        keys[ControlData.KeyCode.KEYBOARD_G] = "G"
        keys[ControlData.KeyCode.KEYBOARD_H] = "H"
        keys[ControlData.KeyCode.KEYBOARD_I] = "I"
        keys[ControlData.KeyCode.KEYBOARD_J] = "J"
        keys[ControlData.KeyCode.KEYBOARD_K] = "K"
        keys[ControlData.KeyCode.KEYBOARD_L] = "L"
        keys[ControlData.KeyCode.KEYBOARD_M] = "M"
        keys[ControlData.KeyCode.KEYBOARD_N] = "N"
        keys[ControlData.KeyCode.KEYBOARD_O] = "O"
        keys[ControlData.KeyCode.KEYBOARD_P] = "P"
        keys[ControlData.KeyCode.KEYBOARD_Q] = "Q"
        keys[ControlData.KeyCode.KEYBOARD_R] = "R"
        keys[ControlData.KeyCode.KEYBOARD_S] = "S"
        keys[ControlData.KeyCode.KEYBOARD_T] = "T"
        keys[ControlData.KeyCode.KEYBOARD_U] = "U"
        keys[ControlData.KeyCode.KEYBOARD_V] = "V"
        keys[ControlData.KeyCode.KEYBOARD_W] = "W"
        keys[ControlData.KeyCode.KEYBOARD_X] = "X"
        keys[ControlData.KeyCode.KEYBOARD_Y] = "Y"
        keys[ControlData.KeyCode.KEYBOARD_Z] = "Z"

        // 数字键
        keys[ControlData.KeyCode.KEYBOARD_1] = "1"
        keys[ControlData.KeyCode.KEYBOARD_2] = "2"
        keys[ControlData.KeyCode.KEYBOARD_3] = "3"
        keys[ControlData.KeyCode.KEYBOARD_4] = "4"
        keys[ControlData.KeyCode.KEYBOARD_5] = "5"
        keys[ControlData.KeyCode.KEYBOARD_6] = "6"
        keys[ControlData.KeyCode.KEYBOARD_7] = "7"
        keys[ControlData.KeyCode.KEYBOARD_8] = "8"
        keys[ControlData.KeyCode.KEYBOARD_9] = "9"
        keys[ControlData.KeyCode.KEYBOARD_0] = "0"

        // 功能键 (F1-F12)
        keys[ControlData.KeyCode.KEYBOARD_F1] = "F1"
        keys[ControlData.KeyCode.KEYBOARD_F2] = "F2"
        keys[ControlData.KeyCode.KEYBOARD_F3] = "F3"
        keys[ControlData.KeyCode.KEYBOARD_F4] = "F4"
        keys[ControlData.KeyCode.KEYBOARD_F5] = "F5"
        keys[ControlData.KeyCode.KEYBOARD_F6] = "F6"
        keys[ControlData.KeyCode.KEYBOARD_F7] = "F7"
        keys[ControlData.KeyCode.KEYBOARD_F8] = "F8"
        keys[ControlData.KeyCode.KEYBOARD_F9] = "F9"
        keys[ControlData.KeyCode.KEYBOARD_F10] = "F10"
        keys[ControlData.KeyCode.KEYBOARD_F11] = "F11"
        keys[ControlData.KeyCode.KEYBOARD_F12] = "F12"

        // 修饰键 (左侧)
        keys[ControlData.KeyCode.KEYBOARD_LSHIFT] = Strings.keys.shiftLeft
        keys[ControlData.KeyCode.KEYBOARD_LCTRL] = Strings.keys.ctrlLeft
        keys[ControlData.KeyCode.KEYBOARD_LALT] = Strings.keys.altLeft

        // 修饰键 (右侧)
        keys[ControlData.KeyCode.KEYBOARD_RSHIFT] = Strings.keys.shiftRight
        keys[ControlData.KeyCode.KEYBOARD_RCTRL] = Strings.keys.ctrlRight
        keys[ControlData.KeyCode.KEYBOARD_RALT] = Strings.keys.altRight

        // 其他常用键
        keys[ControlData.KeyCode.KEYBOARD_TAB] = Strings.keys.tab
        keys[ControlData.KeyCode.KEYBOARD_CAPSLOCK] = Strings.keys.capsLock
        keys[ControlData.KeyCode.KEYBOARD_BACKSPACE] = Strings.keys.backspace
        keys[ControlData.KeyCode.KEYBOARD_DELETE] = Strings.keys.delete
        keys[ControlData.KeyCode.KEYBOARD_INSERT] = Strings.keys.insert
        keys[ControlData.KeyCode.KEYBOARD_HOME] = Strings.keys.home
        keys[ControlData.KeyCode.KEYBOARD_END] = Strings.keys.end
        keys[ControlData.KeyCode.KEYBOARD_PAGEUP] = Strings.keys.pageUp
        keys[ControlData.KeyCode.KEYBOARD_PAGEDOWN] = Strings.keys.pageDown

        // 方向键
        keys[ControlData.KeyCode.KEYBOARD_UP] = Strings.keys.arrowUp
        keys[ControlData.KeyCode.KEYBOARD_DOWN] = Strings.keys.arrowDown
        keys[ControlData.KeyCode.KEYBOARD_LEFT] = Strings.keys.arrowLeft
        keys[ControlData.KeyCode.KEYBOARD_RIGHT] = Strings.keys.arrowRight

        // 符号键
        keys[ControlData.KeyCode.KEYBOARD_MINUS] = "-"
        keys[ControlData.KeyCode.KEYBOARD_EQUALS] = "="
        keys[ControlData.KeyCode.KEYBOARD_LEFTBRACKET] = "["
        keys[ControlData.KeyCode.KEYBOARD_RIGHTBRACKET] = "]"
        keys[ControlData.KeyCode.KEYBOARD_BACKSLASH] = "\\"
        keys[ControlData.KeyCode.KEYBOARD_SEMICOLON] = ";"
        keys[ControlData.KeyCode.KEYBOARD_APOSTROPHE] = "'"
        keys[ControlData.KeyCode.KEYBOARD_GRAVE] = "`"
        keys[ControlData.KeyCode.KEYBOARD_COMMA] = ","
        keys[ControlData.KeyCode.KEYBOARD_PERIOD] = "."
        keys[ControlData.KeyCode.KEYBOARD_SLASH] = "/"

        // 小键盘数字键
        keys[ControlData.KeyCode.KEYBOARD_KP_0] = Strings.keys.numpad0
        keys[ControlData.KeyCode.KEYBOARD_KP_1] = Strings.keys.numpad1
        keys[ControlData.KeyCode.KEYBOARD_KP_2] = Strings.keys.numpad2
        keys[ControlData.KeyCode.KEYBOARD_KP_3] = Strings.keys.numpad3
        keys[ControlData.KeyCode.KEYBOARD_KP_4] = Strings.keys.numpad4
        keys[ControlData.KeyCode.KEYBOARD_KP_5] = Strings.keys.numpad5
        keys[ControlData.KeyCode.KEYBOARD_KP_6] = Strings.keys.numpad6
        keys[ControlData.KeyCode.KEYBOARD_KP_7] = Strings.keys.numpad7
        keys[ControlData.KeyCode.KEYBOARD_KP_8] = Strings.keys.numpad8
        keys[ControlData.KeyCode.KEYBOARD_KP_9] = Strings.keys.numpad9

        // 小键盘功能键
        keys[ControlData.KeyCode.KEYBOARD_NUMLOCKCLEAR] = "Num Lock"
        keys[ControlData.KeyCode.KEYBOARD_KP_PLUS] = Strings.keys.numpadPlus
        keys[ControlData.KeyCode.KEYBOARD_KP_MINUS] = Strings.keys.numpadMinus
        keys[ControlData.KeyCode.KEYBOARD_KP_MULTIPLY] = Strings.keys.numpadMultiply
        keys[ControlData.KeyCode.KEYBOARD_KP_DIVIDE] = Strings.keys.numpadDivide
        keys[ControlData.KeyCode.KEYBOARD_KP_PERIOD] = Strings.keys.numpadPeriod
        keys[ControlData.KeyCode.KEYBOARD_KP_ENTER] = Strings.keys.numpadEnter

        return keys
    }
    
    /**
     * 根据按键码获取按键名称（本地化版本）
     */
    fun getKeyName(keycode: ControlData.KeyCode): String {
        if (keycode == ControlData.KeyCode.UNKNOWN) return Strings.editor.keyNotBound
        return keyNames.value[keycode] ?: keycode.name.removePrefix("KEYBOARD_")
    }

    private fun getXboxButtons(): Map<ControlData.KeyCode, String> {
        val keys: MutableMap<ControlData.KeyCode, String> = LinkedHashMap()
        keys[ControlData.KeyCode.XBOX_BUTTON_A] = "A"
        keys[ControlData.KeyCode.XBOX_BUTTON_B] = "B"
        keys[ControlData.KeyCode.XBOX_BUTTON_X] = "X"
        keys[ControlData.KeyCode.XBOX_BUTTON_Y] = "Y"
        keys[ControlData.KeyCode.XBOX_BUTTON_LB] = "LB"
        keys[ControlData.KeyCode.XBOX_BUTTON_RB] = "RB"
        keys[ControlData.KeyCode.XBOX_TRIGGER_LEFT] = "LT"
        keys[ControlData.KeyCode.XBOX_TRIGGER_RIGHT] = "RT"
        keys[ControlData.KeyCode.XBOX_BUTTON_BACK] = Strings.keys.gamepadBack
        keys[ControlData.KeyCode.XBOX_BUTTON_START] = Strings.keys.gamepadStart
        keys[ControlData.KeyCode.XBOX_BUTTON_GUIDE] = Strings.keys.gamepadGuide
        keys[ControlData.KeyCode.XBOX_BUTTON_LEFT_STICK] = "L3"
        keys[ControlData.KeyCode.XBOX_BUTTON_RIGHT_STICK] = "R3"
        keys[ControlData.KeyCode.XBOX_BUTTON_DPAD_UP] = Strings.keys.gamepadDpadUp
        keys[ControlData.KeyCode.XBOX_BUTTON_DPAD_DOWN] = Strings.keys.gamepadDpadDown
        keys[ControlData.KeyCode.XBOX_BUTTON_DPAD_LEFT] = Strings.keys.gamepadDpadLeft
        keys[ControlData.KeyCode.XBOX_BUTTON_DPAD_RIGHT] = Strings.keys.gamepadDpadRight
        return keys
    }
}
