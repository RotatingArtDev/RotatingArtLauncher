package com.app.ralaunch.feature.main.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.core.ui.dialog.RuntimeSelectDialog
import com.app.ralaunch.core.ui.dialog.RendererOption
import com.app.ralaunch.core.ui.dialog.RendererSelectDialog
import com.app.ralaunch.core.model.GameItemUi
import com.app.ralaunch.feature.main.vm.GameInfoEditViewModel
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeSelection
import com.app.ralaunch.utils.runtime.RuntimeType
import org.koin.compose.viewmodel.koinViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun GameInfoEditSubScreen(
    game: GameItemUi,
    rendererOptions: List<RendererOption>,
    onBack: () -> Unit,
    onSave: (GameItemUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val gameInfoEditViewModel: GameInfoEditViewModel = koinViewModel()
    val runtimeState by gameInfoEditViewModel.uiState.collectAsState()
    var editedName by remember(game.id) { mutableStateOf(game.displayedName) }
    var editedDescription by remember(game.id) { mutableStateOf(game.displayedDescription ?: "") }
    val initialRendererOverride = remember(game.id, rendererOptions) {
        game.rendererOverride?.takeIf { rendererId ->
            rendererOptions.any { option -> option.renderer == rendererId }
        }
    }
    var editedRendererOverride by remember(game.id, rendererOptions) { mutableStateOf(initialRendererOverride) }
    var showRendererDialog by remember { mutableStateOf(false) }
    var runtime by remember(game.id) { mutableStateOf(game.runtime) }
    var showRuntimeDialog by remember { mutableStateOf(false) }

    val rendererDisplayName = remember(editedRendererOverride, rendererOptions) {
        editedRendererOverride?.let { rendererId ->
            rendererOptions.firstOrNull { it.renderer == rendererId }?.name ?: rendererId
        } ?: ""
    }
    val versions = runtimeState[runtime.type].orEmpty()
    val effectiveVersion = RuntimeManager.resolveVersion(
        versions, RuntimeManager.getSelectedRuntimeVersion(runtime.type), runtime.version
    )
    val runtimeDisplayName = runtime.version ?: Strings.followGlobalSettings

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(Strings.main.editGameInfo) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.back
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = Strings.main.editDisplayInfo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            OutlinedTextField(
                value = editedName,
                onValueChange = { editedName = it },
                label = { Text(Strings.game.name) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = editedDescription,
                onValueChange = { editedDescription = it },
                label = { Text(Strings.game.description) },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = Strings.main.rendererOptional,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            OutlinedTextField(
                value = rendererDisplayName.ifEmpty {
                    Strings.followGlobalSettings
                },
                onValueChange = {},
                label = { Text(Strings.main.rendererOverride) },
                readOnly = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { editedRendererOverride = null },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(Strings.followGlobal)
                }

                Button(
                    onClick = { showRendererDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(Strings.settings.renderer.select)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = Strings.main.runtimeOptional,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RuntimeType.entries.forEach { type ->
                    FilterChip(
                        selected = runtime.type == type,
                        enabled = type in RuntimeManager.supportedTypes,
                        onClick = { if (type != runtime.type) runtime = RuntimeSelection(type) },
                        label = { Text(type.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = runtimeDisplayName,
                onValueChange = {},
                label = { Text(Strings.main.runtimeOverride) },
                readOnly = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "${Strings.runtime.currentVersion}: ${effectiveVersion ?: Strings.runtime.notInstalled}",
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.7f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { runtime = RuntimeSelection(runtime.type) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(Strings.followGlobal)
                }

                Button(
                    onClick = { showRuntimeDialog = true },
                    enabled = versions.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(Strings.runtime.selectVersion)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onBack) {
                    Text(Strings.cancel)
                }
                Button(
                    onClick = {
                        val updated = game.copy(
                            displayedName = editedName.trim(),
                            displayedDescription = editedDescription.trim().ifEmpty { null },
                            rendererOverride = editedRendererOverride,
                            runtime = runtime
                        )
                        onSave(updated)
                        onBack()
                    },
                    enabled = editedName.trim().isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(Strings.save)
                }
            }
        }
    }

    if (showRendererDialog) {
        RendererSelectDialog(
            currentRenderer = editedRendererOverride ?: (rendererOptions.firstOrNull()?.renderer ?: "native"),
            renderers = rendererOptions,
            onSelect = { renderer ->
                editedRendererOverride = renderer
            },
            onDismiss = { showRendererDialog = false }
        )
    }

    if (showRuntimeDialog) {
        RuntimeSelectDialog(
            currentRuntimeVersion = runtime.version,
            versions = versions,
            onSelect = { version ->
                runtime = runtime.copy(version = version)
            },
            onDismiss = { showRuntimeDialog = false }
        )
    }
}
