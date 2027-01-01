package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.SearchablePane
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.installer.GameInstaller
import com.app.ralaunch.utils.mods.ModManager
import java.io.File
import kotlinx.coroutines.launch
import timber.log.Timber

/*******************************************************************************
 * RotatingArtLauncher - GameListScreen
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/9/19)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

@Composable
fun GameListScreen(
    onLocalMods: (String) -> Unit,
    onEditGame: (String) -> Unit,
    onUpdateModLoader: (String) -> Unit,
    onAnnouncements: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val games by GameManager.games.collectAsStateWithLifecycle(GameManager.currentGames)
    var pendingDeletion by remember { mutableStateOf<GameItem?>(null) }

    GameListContent(
        games = games,
        onUpdateClick = { onUpdateModLoader(it.id) },
        onAnnouncements = onAnnouncements,
        onImport = onImport,
        onLaunchClick = { game ->
            scope.launch {
                runCatching { GameManager.launch(game.id).start() }
                    .onFailure {
                        Timber.e(it, "Launch failed: ${game.displayedName}")
                        Toast.makeText(context, Strings.game.launchFailed, Toast.LENGTH_SHORT).show()
                    }
            }
        },
        onModsClick = { onLocalMods(it.id) },
        onEditClick = { onEditGame(it.id) },
        onDeleteClick = { pendingDeletion = it },
        modifier = modifier
    )

    pendingDeletion?.let { game ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            title = { Text(Strings.delete) },
            text = {
                Text(Strings.main.deleteGameConfirmMessage(game.displayedName) +
                    "\n\n" + Strings.main.deleteGameIrreversible)
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeletion = null
                    scope.launch {
                        runCatching { GameManager.remove(game.id) }
                            .onSuccess {
                                Toast.makeText(
                                    context,
                                    Strings.main.gameDeleted,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .onFailure {
                                Timber.e(it, "Delete failed: ${game.id}")
                                Toast.makeText(
                                    context,
                                    Strings.operationFailed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                    }
                }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletion = null }) {
                    Text(Strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun GameListContent(
    games: List<GameItem>,
    onAnnouncements: () -> Unit,
    onImport: () -> Unit,
    onLaunchClick: (GameItem) -> Unit,
    onModsClick: (GameItem) -> Unit,
    onEditClick: (GameItem) -> Unit,
    onUpdateClick: (GameItem) -> Unit,
    onDeleteClick: (GameItem) -> Unit,
    modifier: Modifier = Modifier
) {
    SearchablePane(
        title = Strings.nav.games,
        hint = Strings.nav.searchGames,
        items = games,
        matches = { game, term ->
            game.displayedName.contains(term, ignoreCase = true) || game.displayedDescription.contains(term, ignoreCase = true)
        },
        modifier = modifier,
        actions = {
            IconButton(onClick = onAnnouncements) {
                Icon(Icons.Outlined.Campaign, Strings.nav.announcements)
            }
        }
    ) { results ->
        if (games.isEmpty()) {
            EmptyGameListContent(onImport, Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(results, key = { it.id }) { game ->
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceBright
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    GameIcon(game.iconPathFull, Modifier.size(68.dp).padding(6.dp))
                                }
                                Text(game.displayedName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold)
                            }
                            if (game.displayedDescription.isNotBlank()) {
                                Text(game.displayedDescription, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            GameActions(
                                onLaunchClick = { onLaunchClick(game) },
                                onModsClick = if (ModManager.supports(game)) {
                                    { onModsClick(game) }
                                } else null,
                                onEditClick = { onEditClick(game) },
                                onUpdateClick = if (GameInstaller.canUpdateModLoader(game)) {
                                    { onUpdateClick(game) }
                                } else null,
                                onDeleteClick = { onDeleteClick(game) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GameActions(
    onLaunchClick: () -> Unit,
    onModsClick: (() -> Unit)?,
    onEditClick: () -> Unit,
    onUpdateClick: (() -> Unit)?,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        Button(
            onClick = onLaunchClick,
            modifier = Modifier.weight(1f).height(48.dp),
            shapes = ButtonDefaults.shapes(
                shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
            ),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(24.dp))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(Strings.main.launchGame, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            FilledTonalButton(
                onClick = { expanded = true },
                modifier = Modifier.size(48.dp),
                shapes = ButtonDefaults.shapes(
                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                    pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(Icons.Filled.MoreVert, Strings.layouts.moreActions)
            }
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(0, 1),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    DropdownMenuItem(
                        shape = MenuDefaults.leadingItemShape,
                        text = { Text(Strings.layouts.edit) },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = {
                            expanded = false
                            onEditClick()
                        }
                    )
                    if (onModsClick != null) {
                        DropdownMenuItem(
                            shape = MenuDefaults.middleItemShape,
                            text = { Text(Strings.mods.title) },
                            leadingIcon = { Icon(Icons.Outlined.Extension, null) },
                            onClick = {
                                expanded = false
                                onModsClick()
                            }
                        )
                    }
                    if (onUpdateClick != null) {
                        DropdownMenuItem(
                            shape = MenuDefaults.middleItemShape,
                            text = { Text(Strings.main.updateModLoader) },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            onClick = {
                                expanded = false
                                onUpdateClick()
                            }
                        )
                    }
                    DropdownMenuItem(
                        shape = MenuDefaults.trailingItemShape,
                        text = { Text(Strings.delete) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null) },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error
                        ),
                        onClick = {
                            expanded = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}

/**
 * 游戏图标：优先加载本地图标文件，缺失时回退默认图标
 */
@Composable
internal fun GameIcon(
    iconPath: String?,
    modifier: Modifier = Modifier
) {
    if (iconPath != null) {
        AsyncImage(
            model = File(iconPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(MaterialTheme.shapes.medium)
        )
    } else {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize(0.6f)
            )
        }
    }
}

/**
 * 空游戏列表提示
 */
@Composable
private fun EmptyGameListContent(onImport: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.SportsEsports,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.outline
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = Strings.main.noGames,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onImport) { Text(Strings.nav.importGame) }
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
fun PreviewGameListContent() {
    val sampleGames = listOf(
        GameItem(
            id = "celeste_demo",
            displayedName = "Celeste",
            gameId = "celeste",
            gameExePathRelative = "Celeste.exe"
        ),
        GameItem(
            id = "terraria_demo",
            displayedName = "Terraria",
            displayedDescription = "Dig, fight, explore, build!",
            gameId = "terraria",
            gameExePathRelative = "Terraria.exe"
        ),
        GameItem(
            id = "stardew_demo",
            displayedName = "Stardew Valley",
            gameId = "stardew",
            gameExePathRelative = "Stardew Valley.exe"
        )
    )
    GameListContent(
        games = sampleGames,
        onAnnouncements = {},
        onImport = {},
        onLaunchClick = {},
        onModsClick = {},
        onEditClick = {},
        onUpdateClick = {},
        onDeleteClick = {}
    )
}
