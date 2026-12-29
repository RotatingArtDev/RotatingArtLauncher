package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.controls.KeyMapper

// 与 Joystick.joystickKeys 一致，从上开始顺时针排列。
private val wasd = arrayOf(KeyCode.KEYBOARD_W, KeyCode.KEYBOARD_D, KeyCode.KEYBOARD_S, KeyCode.KEYBOARD_A)
private val arrows = arrayOf(KeyCode.KEYBOARD_UP, KeyCode.KEYBOARD_RIGHT, KeyCode.KEYBOARD_DOWN, KeyCode.KEYBOARD_LEFT)
private val gamepad = arrayOf(
    KeyCode.XBOX_BUTTON_DPAD_UP, KeyCode.XBOX_BUTTON_DPAD_RIGHT,
    KeyCode.XBOX_BUTTON_DPAD_DOWN, KeyCode.XBOX_BUTTON_DPAD_LEFT
)

@Composable
internal fun DirectionBindingSection(keys: Array<KeyCode>, onChange: (Array<KeyCode>) -> Unit) {
    val bindings = Array(4) { keys.getOrNull(it) ?: KeyCode.UNKNOWN }
    var editing by remember { mutableStateOf<Int?>(null) }
    PropertySection(Strings.editor.directionKeys) {
        paddedItem {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, preset) in listOf(
                    "WASD" to wasd,
                    Strings.editor.arrowKeysCompact to arrows,
                    Strings.keys.selectorGamepadMode to gamepad
                )) {
                    FilterChip(
                        selected = bindings.contentEquals(preset),
                        onClick = { if (!bindings.contentEquals(preset)) onChange(preset.copyOf()) },
                        label = { Text(label) }
                    )
                }
            }
        }
        paddedItem {
            // 左右是物理方向，不随界面语言镜像。
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DirectionKey(bindings[0], Modifier.fillMaxWidth(0.4f)) { editing = 0 }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        DirectionKey(bindings[3], Modifier.weight(1f)) { editing = 3 }
                        Icon(
                            Icons.Default.Gamepad, null, Modifier.padding(horizontal = 12.dp).size(28.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        DirectionKey(bindings[1], Modifier.weight(1f)) { editing = 1 }
                    }
                    DirectionKey(bindings[2], Modifier.fillMaxWidth(0.4f)) { editing = 2 }
                }
            }
        }
    }
    editing?.let { index ->
        KeyBindingDialog(
            currentKey = bindings[index],
            onKeySelected = { code, _ -> onChange(bindings.copyOf().also { it[index] = code }) },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun DirectionKey(code: KeyCode, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                if (code.type == KeyType.GAMEPAD) Icons.Default.SportsEsports else Icons.Default.Keyboard,
                null, Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                KeyMapper.getKeyName(code), style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
