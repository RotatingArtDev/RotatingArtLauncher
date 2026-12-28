package com.app.ralaunch.ui.controls.overlay

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.utils.logging.ConsoleManager

@Composable
internal fun DebugLogLayer() {
    val visible by ConsoleManager.debugLogVisible.collectAsStateWithLifecycle()
    DebugLogOverlay(visible)
}

/**
 * 调试日志覆盖层
 *
 * 半透明字体在游戏屏幕上全屏显示最近日志，不拦截触摸事件。
 */
@Composable
fun DebugLogOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val recentLogs by ConsoleManager.recentLogs.collectAsStateWithLifecycle()
        Layout(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 6.dp, vertical = 4.dp),
            content = {
                recentLogs.forEach { entry ->
                    key(entry.id) { DebugLogLine(entry) }
                }
            }
        ) { lines, constraints ->
            // 每条日志可能换行。从最新一条开始测量，只放下完整条目，不引入滚动手势。
            val lineConstraints = constraints.copy(minHeight = 0)
            val visibleLines = ArrayList<Placeable>(lines.size)
            var height = 0
            for (i in lines.indices.reversed()) {
                val line = lines[i].measure(lineConstraints)
                if (line.height > constraints.maxHeight - height) break
                visibleLines.add(line)
                height += line.height
            }
            layout(constraints.constrainWidth(visibleLines.firstOrNull()?.width ?: 0), constraints.constrainHeight(height)) {
                var y = height
                for (line in visibleLines) {
                    y -= line.height
                    line.placeRelative(0, y)
                }
            }
        }
    }
}

@Composable
private fun DebugLogLine(entry: ConsoleManager.LogEntry) {
    val levelColor = when (entry.level) {
        ConsoleManager.LogLevel.E -> Color(0xCCFF5252)
        ConsoleManager.LogLevel.W -> Color(0xBBFF9800)
        ConsoleManager.LogLevel.I -> Color(0x9980CBC4)
        ConsoleManager.LogLevel.D -> Color(0x8890CAF9)
        ConsoleManager.LogLevel.V -> Color(0x66BDBDBD)
    }

    Text(
        text = "${entry.timestamp} ${entry.level.name}/${entry.tag}: ${entry.message}",
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp
        ),
        color = levelColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
}
