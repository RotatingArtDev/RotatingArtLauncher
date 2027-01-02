package com.app.ralaunch.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun ColumnScope.PreviewPager(
    count: Int,
    sidePadding: Dp,
    content: @Composable (Int, Modifier) -> Unit
) {
    val pages = rememberPagerState { count }
    HorizontalPager(
        state = pages,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = sidePadding),
        pageSpacing = sidePadding,
        // Preload adjacent previews to keep swipes smooth.
        beyondViewportPageCount = 1,
        overscrollEffect = null
    ) { page ->
        content(page, Modifier.fillMaxWidth().aspectRatio(2f)
            .clip(MaterialTheme.shapes.large).background(Color.Black))
    }
    if (count > 1) {
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val visible = minOf(count, 15)
            val first = (pages.currentPage - visible / 2).coerceIn(0, count - visible)
            for (index in first until first + visible) {
                val progress = 1f - abs(pages.getOffsetDistanceInPages(index)).coerceAtMost(1f)
                val color = lerp(
                    MaterialTheme.colorScheme.outlineVariant,
                    MaterialTheme.colorScheme.primary,
                    progress
                )
                Box(
                    Modifier.size(8.dp + 12.dp * progress, 8.dp)
                        .background(color, MaterialTheme.shapes.extraLarge)
                )
            }
        }
    }
}
