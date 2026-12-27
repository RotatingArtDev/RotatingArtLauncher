package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.ralaunch.models.ControlData.KeyCode
import com.app.ralaunch.models.ControlData.KeyType
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.controls.KeyMapper

@Composable
internal fun KeyBindingButton(currentKey: KeyCode, onSelected: (KeyCode, String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilledTonalButton(
        onClick = { open = true },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(
            if (currentKey.type == KeyType.GAMEPAD) Icons.Default.SportsEsports else Icons.Default.Keyboard,
            null, Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(KeyMapper.getKeyName(currentKey), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (open) {
        KeyBindingDialog(currentKey, onSelected, onDismiss = { open = false })
    }
}

@Composable
internal fun KeyBindingDialog(
    currentKey: KeyCode,
    onKeySelected: (KeyCode, String) -> Unit,
    onDismiss: () -> Unit
) {
    var gamepad by rememberSaveable(currentKey) { mutableStateOf(currentKey.type == KeyType.GAMEPAD) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.displayCutoutPadding().padding(8.dp).widthIn(max = 1100.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SingleChoiceSegmentedButtonRow {
                        listOf(Strings.keys.keyboard, Strings.keys.selectorGamepadMode).forEachIndexed { i, label ->
                            SegmentedButton(
                                modifier = Modifier.widthIn(min = 100.dp),
                                selected = gamepad == (i == 1),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = MaterialTheme.colorScheme.primary,
                                    activeContentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                onClick = { gamepad = i == 1 },
                                shape = SegmentedButtonDefaults.itemShape(i, 2),
                                icon = {
                                    Icon(
                                        if (i == 0) Icons.Default.Keyboard else Icons.Default.SportsEsports,
                                        null, Modifier.size(18.dp)
                                    )
                                }
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    Text(
                        KeyMapper.getKeyName(currentKey),
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp).wrapContentWidth(Alignment.End),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, Strings.close) }
                }
                Spacer(Modifier.height(6.dp))
                key(gamepad) {
                    BindingPanel(gamepad, currentKey) { code, label ->
                        onKeySelected(code, label)
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun BindingPanel(gamepad: Boolean, currentKey: KeyCode, onSelect: (KeyCode, String) -> Unit) {
    val keys = if (gamepad) gamepadKeys else keyboardKeys
    val columns = if (gamepad) 13f else 23f
    val rows = if (gamepad) 5.25f else 7.5f
    // Keep the physical layout intact in RTL locales and scroll instead of shrinking tiny screens.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val unit = minOf(maxWidth / columns, maxHeight / rows).let {
                if (gamepad) it.coerceIn(44.dp, 64.dp) else it.coerceIn(32.dp, 48.dp)
            }
            Box(Modifier.horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
                Box(Modifier.size(unit * columns, unit * rows)) {
                    keys.forEach { key ->
                        val label = when (key.code) {
                            KeyCode.XBOX_BUTTON_START, KeyCode.XBOX_BUTTON_BACK, KeyCode.XBOX_BUTTON_GUIDE ->
                                KeyMapper.getKeyName(key.code)
                            else -> key.label
                        }
                        BindingCap(
                            key.code, label, currentKey, unit, onSelect,
                            Modifier.offset(unit * key.x, unit * key.y).size(unit * key.width, unit * key.height),
                            accent = key.y == 0f || key.width > 1f || key.x >= 15.5f && key.x < 19f
                        )
                    }
                    if (!gamepad) {
                        HorizontalDivider(Modifier.offset(y = unit * 6.36f))
                        Row(Modifier.offset(y = unit * 6.5f).fillMaxWidth().height(unit)) {
                            val extras = listOf(
                                KeyCode.MOUSE_LEFT to Strings.keys.mouseLeftShort,
                                KeyCode.MOUSE_MIDDLE to Strings.keys.mouseMiddleShort,
                                KeyCode.MOUSE_RIGHT to Strings.keys.mouseRightShort,
                                KeyCode.MOUSE_WHEEL_UP to Strings.keys.wheelUpShort,
                                KeyCode.MOUSE_WHEEL_DOWN to Strings.keys.wheelDownShort,
                                KeyCode.SPECIAL_KEYBOARD to Strings.keys.keyboard,
                                KeyCode.SPECIAL_TOUCHPAD_RIGHT_BUTTON to Strings.keys.touchpadButtons
                            )
                            extras.forEach { (code, label) ->
                                val weight = if (code.type == KeyType.SPECIAL) 1.8f else 1f
                                BindingCap(code, label, currentKey, unit, onSelect, Modifier.weight(weight).fillMaxHeight())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BindingCap(
    code: KeyCode,
    label: String,
    currentKey: KeyCode,
    unit: Dp,
    onSelect: (KeyCode, String) -> Unit,
    modifier: Modifier,
    accent: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val active = code == currentKey
    val face = when (code) {
        KeyCode.XBOX_BUTTON_A -> Color(0xFF237846)
        KeyCode.XBOX_BUTTON_B -> Color(0xFFBA3636)
        KeyCode.XBOX_BUTTON_X -> Color(0xFF2364B5)
        KeyCode.XBOX_BUTTON_Y -> Color(0xFFFFC548)
        else -> null
    }
    val round = face != null || code == KeyCode.XBOX_BUTTON_LEFT_STICK || code == KeyCode.XBOX_BUTTON_RIGHT_STICK
    val shape = if (round) CircleShape else RoundedCornerShape(unit * 0.18f)
    val background = when {
        active -> colors.primary
        face != null -> face
        accent -> colors.secondaryContainer
        else -> colors.surfaceContainerLowest
    }
    val foreground = when {
        active -> colors.onPrimary
        code == KeyCode.XBOX_BUTTON_Y -> Color.Black
        face != null -> Color.White
        accent -> colors.onSecondaryContainer
        else -> colors.onSurface
    }
    val fontSize = with(LocalDensity.current) {
        val scale = when {
            code.type == KeyType.GAMEPAD -> if (label.length == 1) 0.4f else 0.28f
            code.type != KeyType.KEYBOARD -> 0.34f
            label.length >= 4 -> 0.28f
            label.length == 3 -> 0.32f
            else -> 0.41f
        }
        (unit * scale).toSp()
    }
    Box(
        modifier
            .semantics {
                selected = active
                contentDescription = KeyMapper.getKeyName(code)
            }
            .clickable(role = Role.Button) { onSelect(code, label) }
            .padding(if (code.type == KeyType.GAMEPAD) 3.dp else 2.dp)
            .clip(shape).background(background),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = fontSize, lineHeight = fontSize, letterSpacing = 0.sp,
            fontWeight = FontWeight.Medium, color = foreground, maxLines = 1)
    }
}
