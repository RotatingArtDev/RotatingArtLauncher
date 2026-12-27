package com.app.ralaunch.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun Modifier.checkerboardBackground(cellSize: Dp = 8.dp): Modifier = drawWithCache {
    val side = cellSize.roundToPx().coerceAtLeast(1)
    val cells = Path()
    for (y in 0 until size.height.toInt() step side) {
        for (x in (y / side % 2) * side until size.width.toInt() step side * 2) {
            cells.addRect(Rect(Offset(x.toFloat(), y.toFloat()), Size(side.toFloat(), side.toFloat())))
        }
    }
    onDrawBehind {
        drawRect(Color(0xFFE6E6E6))
        drawPath(cells, Color(0xFFCACACA))
    }
}
