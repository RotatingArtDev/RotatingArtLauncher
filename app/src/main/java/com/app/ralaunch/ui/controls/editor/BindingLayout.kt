package com.app.ralaunch.ui.controls.editor

import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyCode.*

/** Coordinates are in key units, including the gap around each key. */
internal data class BindingKey(
    val code: KeyCode,
    val label: String,
    val x: Float,
    val y: Float,
    val width: Float = 1f,
    val height: Float = 1f
)

internal val keyboardKeys = buildList {
    fun row(x: Float, y: Float, vararg keys: KeyCode) {
        keys.forEachIndexed { index, code ->
            add(BindingKey(code, code.name.substringAfterLast('_'), x + index, y))
        }
    }

    // ANSI 104: 15u main block, navigation cluster and numpad separated by 0.5u.
    add(BindingKey(KEYBOARD_ESCAPE, "Esc", 0f, 0f))
    row(2f, 0f, KEYBOARD_F1, KEYBOARD_F2, KEYBOARD_F3, KEYBOARD_F4)
    row(6.5f, 0f, KEYBOARD_F5, KEYBOARD_F6, KEYBOARD_F7, KEYBOARD_F8)
    row(11f, 0f, KEYBOARD_F9, KEYBOARD_F10, KEYBOARD_F11, KEYBOARD_F12)

    add(BindingKey(KEYBOARD_GRAVE, "`", 0f, 1.25f))
    row(1f, 1.25f, KEYBOARD_1, KEYBOARD_2, KEYBOARD_3, KEYBOARD_4, KEYBOARD_5,
        KEYBOARD_6, KEYBOARD_7, KEYBOARD_8, KEYBOARD_9, KEYBOARD_0)
    add(BindingKey(KEYBOARD_MINUS, "-", 11f, 1.25f))
    add(BindingKey(KEYBOARD_EQUALS, "=", 12f, 1.25f))
    add(BindingKey(KEYBOARD_BACKSPACE, "Backspace", 13f, 1.25f, 2f))

    add(BindingKey(KEYBOARD_TAB, "Tab", 0f, 2.25f, 1.5f))
    row(1.5f, 2.25f, KEYBOARD_Q, KEYBOARD_W, KEYBOARD_E, KEYBOARD_R, KEYBOARD_T,
        KEYBOARD_Y, KEYBOARD_U, KEYBOARD_I, KEYBOARD_O, KEYBOARD_P)
    add(BindingKey(KEYBOARD_LEFTBRACKET, "[", 11.5f, 2.25f))
    add(BindingKey(KEYBOARD_RIGHTBRACKET, "]", 12.5f, 2.25f))
    add(BindingKey(KEYBOARD_BACKSLASH, "\\", 13.5f, 2.25f, 1.5f))

    add(BindingKey(KEYBOARD_CAPSLOCK, "Caps", 0f, 3.25f, 1.75f))
    row(1.75f, 3.25f, KEYBOARD_A, KEYBOARD_S, KEYBOARD_D, KEYBOARD_F, KEYBOARD_G,
        KEYBOARD_H, KEYBOARD_J, KEYBOARD_K, KEYBOARD_L)
    add(BindingKey(KEYBOARD_SEMICOLON, ";", 10.75f, 3.25f))
    add(BindingKey(KEYBOARD_APOSTROPHE, "'", 11.75f, 3.25f))
    add(BindingKey(KEYBOARD_RETURN, "Enter", 12.75f, 3.25f, 2.25f))

    add(BindingKey(KEYBOARD_LSHIFT, "Shift", 0f, 4.25f, 2.25f))
    row(2.25f, 4.25f, KEYBOARD_Z, KEYBOARD_X, KEYBOARD_C, KEYBOARD_V, KEYBOARD_B, KEYBOARD_N, KEYBOARD_M)
    add(BindingKey(KEYBOARD_COMMA, ",", 9.25f, 4.25f))
    add(BindingKey(KEYBOARD_PERIOD, ".", 10.25f, 4.25f))
    add(BindingKey(KEYBOARD_SLASH, "/", 11.25f, 4.25f))
    add(BindingKey(KEYBOARD_RSHIFT, "Shift", 12.25f, 4.25f, 2.75f))

    add(BindingKey(KEYBOARD_LCTRL, "Ctrl", 0f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_LGUI, "Win", 1.25f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_LALT, "Alt", 2.5f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_SPACE, "Space", 3.75f, 5.25f, 6.25f))
    add(BindingKey(KEYBOARD_RALT, "Alt", 10f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_RGUI, "Win", 11.25f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_APPLICATION, "Menu", 12.5f, 5.25f, 1.25f))
    add(BindingKey(KEYBOARD_RCTRL, "Ctrl", 13.75f, 5.25f, 1.25f))

    add(BindingKey(KEYBOARD_PRINTSCREEN, "PrtSc", 15.5f, 0f))
    add(BindingKey(KEYBOARD_SCROLLLOCK, "ScrLk", 16.5f, 0f))
    add(BindingKey(KEYBOARD_PAUSE, "Pause", 17.5f, 0f))
    add(BindingKey(KEYBOARD_INSERT, "Ins", 15.5f, 1.25f))
    add(BindingKey(KEYBOARD_HOME, "Home", 16.5f, 1.25f))
    add(BindingKey(KEYBOARD_PAGEUP, "PgUp", 17.5f, 1.25f))
    add(BindingKey(KEYBOARD_DELETE, "Del", 15.5f, 2.25f))
    add(BindingKey(KEYBOARD_END, "End", 16.5f, 2.25f))
    add(BindingKey(KEYBOARD_PAGEDOWN, "PgDn", 17.5f, 2.25f))
    add(BindingKey(KEYBOARD_UP, "↑", 16.5f, 4.25f))
    add(BindingKey(KEYBOARD_LEFT, "←", 15.5f, 5.25f))
    add(BindingKey(KEYBOARD_DOWN, "↓", 16.5f, 5.25f))
    add(BindingKey(KEYBOARD_RIGHT, "→", 17.5f, 5.25f))

    add(BindingKey(KEYBOARD_NUMLOCKCLEAR, "Num", 19f, 1.25f))
    add(BindingKey(KEYBOARD_KP_DIVIDE, "/", 20f, 1.25f))
    add(BindingKey(KEYBOARD_KP_MULTIPLY, "*", 21f, 1.25f))
    add(BindingKey(KEYBOARD_KP_MINUS, "-", 22f, 1.25f))
    row(19f, 2.25f, KEYBOARD_KP_7, KEYBOARD_KP_8, KEYBOARD_KP_9)
    row(19f, 3.25f, KEYBOARD_KP_4, KEYBOARD_KP_5, KEYBOARD_KP_6)
    row(19f, 4.25f, KEYBOARD_KP_1, KEYBOARD_KP_2, KEYBOARD_KP_3)
    add(BindingKey(KEYBOARD_KP_PLUS, "+", 22f, 2.25f, height = 2f))
    add(BindingKey(KEYBOARD_KP_ENTER, "Enter", 22f, 4.25f, height = 2f))
    add(BindingKey(KEYBOARD_KP_0, "0", 19f, 5.25f, 2f))
    add(BindingKey(KEYBOARD_KP_PERIOD, ".", 21f, 5.25f))
}

internal val gamepadKeys = listOf(
    BindingKey(XBOX_TRIGGER_LEFT, "LT", 0.5f, 0f, 2f),
    BindingKey(XBOX_TRIGGER_RIGHT, "RT", 10.5f, 0f, 2f),
    BindingKey(XBOX_BUTTON_LB, "LB", 0f, 1f, 3f),
    BindingKey(XBOX_BUTTON_RB, "RB", 10f, 1f, 3f),
    BindingKey(XBOX_BUTTON_BACK, "Back", 3.5f, 1f, 2f),
    BindingKey(XBOX_BUTTON_GUIDE, "Guide", 5.5f, 1f, 2f),
    BindingKey(XBOX_BUTTON_START, "Start", 7.5f, 1f, 2f),
    BindingKey(XBOX_BUTTON_DPAD_UP, "↑", 1f, 2.25f),
    BindingKey(XBOX_BUTTON_DPAD_LEFT, "←", 0f, 3.25f),
    BindingKey(XBOX_BUTTON_DPAD_RIGHT, "→", 2f, 3.25f),
    BindingKey(XBOX_BUTTON_DPAD_DOWN, "↓", 1f, 4.25f),
    BindingKey(XBOX_BUTTON_LEFT_STICK, "L3", 3.75f, 3f, 1.5f, 1.5f),
    BindingKey(XBOX_BUTTON_RIGHT_STICK, "R3", 7.75f, 3f, 1.5f, 1.5f),
    BindingKey(XBOX_BUTTON_Y, "Y", 11f, 2.25f),
    BindingKey(XBOX_BUTTON_X, "X", 10f, 3.25f),
    BindingKey(XBOX_BUTTON_B, "B", 12f, 3.25f),
    BindingKey(XBOX_BUTTON_A, "A", 11f, 4.25f)
)
