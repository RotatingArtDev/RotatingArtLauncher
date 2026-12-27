package com.app.ralaunch.ui.controls.layouts

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.controls.views.ControlLayout as ControlLayoutView
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.controls.bridges.DummyInputBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

// 与编辑画布保持一致，避免浅色主题下白色按键不可见。
internal val ControlCanvasColor = Color(0xFF25272D)

@Composable
internal fun LayoutPreview(pack: ControlPackInfo, modifier: Modifier = Modifier) {
    val metrics = LocalContext.current.resources.displayMetrics
    val canvasWidth = maxOf(metrics.widthPixels, metrics.heightPixels)
    val canvasHeight = minOf(metrics.widthPixels, metrics.heightPixels)
    val description = Strings.layouts.previewImage
    Box(
        modifier.clip(MaterialTheme.shapes.large).background(ControlCanvasColor)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        key(pack.id, pack.updatedAt, canvasWidth, canvasHeight) {
            val layout by produceState<ControlLayout?>(null) {
                value = withContext(Dispatchers.IO) { ControlPackManager.layout(pack.id) } ?: ControlLayout()
            }
            val current = layout
            when {
                current == null -> CircularProgressIndicator(Modifier.size(24.dp))
                current.controls.isEmpty() -> Text(Strings.layouts.noPreview, color = Color.White)
                else -> {
                    // 原生控件按屏幕像素定位，先按原尺寸测量，再整体等比缩放。
                    AndroidView(
                        factory = { context ->
                            ControlLayoutView(context, canvasWidth, canvasHeight).apply {
                                inputBridge = DummyInputBridge()
                                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                setLayerType(View.LAYER_TYPE_NONE, null)
                                loadLayout(current)
                            }
                        },
                        modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                            val child = measurable.measure(Constraints.fixed(canvasWidth, canvasHeight))
                            val scale = minOf(constraints.maxWidth.toFloat() / canvasWidth, constraints.maxHeight.toFloat() / canvasHeight)
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                child.placeWithLayer((constraints.maxWidth - canvasWidth) / 2, (constraints.maxHeight - canvasHeight) / 2) {
                                    scaleX = scale
                                    scaleY = scale
                                }
                            }
                        }
                    )
                    // 拦住原生控件的命中测试，点击和滚动仍由外层 Compose 容器处理。
                    Box(Modifier.matchParentSize().pointerInput(Unit) { awaitCancellation() })
                }
            }
        }
    }
}
