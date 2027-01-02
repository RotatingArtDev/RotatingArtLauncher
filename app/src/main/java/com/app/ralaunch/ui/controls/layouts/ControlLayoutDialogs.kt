package com.app.ralaunch.ui.controls.layouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.ui.component.DetailSheet
import com.app.ralaunch.ui.component.PreviewPager
import java.nio.file.Path

@Composable
internal fun LayoutNameDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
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
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()) }) { Text(Strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@Composable
internal fun LocalLayoutPreviewDialog(
    pack: ControlPackInfo,
    previewImages: List<Path>,
    options: @Composable () -> Unit,
    onDismiss: () -> Unit,
    onEditClick: () -> Unit
) {
    val author = pack.author.ifBlank { Strings.controlPack.customLayout }
    LayoutPreviewSheet(
        title = pack.name,
        subtitle = "$author · v${pack.version}",
        tags = pack.tags,
        description = pack.description,
        onDismiss = onDismiss,
        preview = { sidePadding ->
            PreviewPager(previewImages.size + 1, sidePadding) { page, pageModifier ->
                if (page == 0) {
                    LayoutPreview(pack, pageModifier)
                } else {
                    AsyncImage(
                        model = previewImages[page - 1].toFile(),
                        contentDescription = Strings.layouts.previewImage,
                        modifier = pageModifier,
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    ) {
        options()
        Button(onClick = onEditClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(Strings.layouts.edit)
        }
    }
}

@Composable
internal fun LayoutPreviewSheet(
    title: String,
    subtitle: String,
    tags: List<String>,
    description: String,
    onDismiss: () -> Unit,
    preview: @Composable ColumnScope.(Dp) -> Unit,
    actions: @Composable ColumnScope.() -> Unit
) {
    DetailSheet(title, subtitle, onDismiss) { sidePadding ->
        preview(sidePadding)
        if (tags.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = sidePadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(tags.size) { index ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(tags[index], Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = sidePadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (description.isNotBlank()) {
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
            actions()
        }
    }
}
