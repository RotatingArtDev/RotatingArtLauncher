package com.app.ralaunch.ui.controls.layouts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlPackInfo
import java.nio.file.Path
import kotlin.math.abs

@Composable
internal fun CreateLayoutDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultName = Strings.layouts.newLayoutButton
    var name by remember(defaultName) { mutableStateOf(defaultName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.layouts.createLayout) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(Strings.layouts.nameHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(Strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@Composable
internal fun RenameLayoutDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.layouts.renameLayout) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(Strings.layouts.nameHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(Strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

/**
 * 本地布局预览对话框 - 横向布局
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalLayoutPreviewDialog(
    pack: ControlPackInfo,
    previewImages: List<Path>,
    options: @Composable () -> Unit,
    onDismiss: () -> Unit,
    onEditClick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceBright
    ) {
        val sidePadding = 16.dp
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.padding(horizontal = sidePadding)) {
                Text(pack.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val author = pack.author.ifBlank { Strings.controlPack.customLayout }
                Text("$author · v${pack.version}", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val pages = rememberPagerState { previewImages.size + 1 }
            HorizontalPager(
                state = pages,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = sidePadding),
                pageSpacing = sidePadding,
                // 提前加载相邻页，避免滑动时创建原生控件或加载图片。
                beyondViewportPageCount = 1,
                overscrollEffect = null
            ) { page ->
                val pageModifier = Modifier.fillMaxWidth().aspectRatio(2f)
                if (page == 0) {
                    LayoutPreview(pack, pageModifier)
                } else {
                    AsyncImage(
                        model = previewImages[page - 1].toFile(),
                        contentDescription = Strings.layouts.previewImage,
                        modifier = pageModifier.clip(MaterialTheme.shapes.large),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            if (previewImages.isNotEmpty()) {
                Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(pages.pageCount) { index ->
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
            Column(
                modifier = Modifier.padding(horizontal = sidePadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pack.tags.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(pack.tags.size) { index ->
                            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(pack.tags[index], Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (pack.description.isNotBlank()) {
                    Text(pack.description, style = MaterialTheme.typography.bodyMedium)
                }
                options()
                Button(onClick = onEditClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(Strings.layouts.edit)
                }
            }
        }
    }
}
