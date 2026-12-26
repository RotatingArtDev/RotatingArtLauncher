package com.app.ralaunch.ui.screen

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.GameManager
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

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

/**
 * 游戏列表页面 - 纯 Material Design 3，无 ViewModel
 *
 * 直接从 [GameManager] 收藏游戏状态，双栏布局：左侧游戏网格 + 右侧详情面板。
 * 启动/删除直接调用 [GameManager]，反馈用 Toast。
 */
@Composable
fun GameListScreen(onEditGame: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val gamesFlow = remember { GameManager.games }
    val games by gamesFlow.collectAsStateWithLifecycle(GameManager.currentGames)

    var selectedGameId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeletion by remember { mutableStateOf<GameItem?>(null) }

    val selectedGame = games.firstOrNull { it.id == selectedGameId } ?: games.firstOrNull()

    GameListContent(
        games = games,
        selectedGame = selectedGame,
        onGameClick = { selectedGameId = it.id },
        onLaunchClick = {
            val game = selectedGame
            if (game == null) {
                Toast.makeText(
                    context,
                    Strings.main.selectGameFirst,
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                scope.launch {
                    runCatching { GameManager.launch(game.id).start() }
                        .onFailure {
                            Timber.e(it, "Launch failed: ${game.displayedName}")
                            Toast.makeText(
                                context,
                                Strings.game.launchFailed,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                }
            }
        },
        onEditClick = { selectedGame?.let { onEditGame(it.id) } },
        onDeleteClick = { selectedGame?.let { pendingDeletion = it } },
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

/**
 * 游戏列表内容：左侧游戏网格 + 右侧详情面板
 */
@Composable
fun GameListContent(
    games: List<GameItem>,
    selectedGame: GameItem?,
    onGameClick: (GameItem) -> Unit,
    onLaunchClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        if (games.isEmpty()) {
            EmptyGameListContent(Modifier.fillMaxSize())
            return@Surface
        }

        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 128.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(0.6f).fillMaxHeight()
            ) {
                items(games, key = { it.id }) { game ->
                    GameCard(
                        game = game,
                        isSelected = game.id == selectedGame?.id,
                        onClick = { onGameClick(game) }
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(0.4f).fillMaxHeight(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceBright
            ) {
                GameDetailPanel(selectedGame, onLaunchClick, onEditClick, onDeleteClick)
            }
        }
    }
}

private const val SelectionFadeMillis = 240

@Composable
private fun GameCard(game: GameItem, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        targetValue = if (isSelected) colors.primaryContainer else colors.surfaceBright,
        animationSpec = tween(SelectionFadeMillis),
        label = "Game selection highlight"
    )
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { selected = isSelected },
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = background,
            contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface
        )
    ) {
        GameIcon(game.iconPathFull, Modifier.fillMaxWidth().aspectRatio(1f).padding(14.dp))
        Text(
            text = game.displayedName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun GameDetailPanel(
    game: GameItem?,
    onLaunchClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    if (game == null) {
        EmptySelectionContent(Modifier.fillMaxSize())
        return
    }

    val scrollState = key(game.id) { rememberScrollState() }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .wrapContentHeight(Alignment.CenterVertically)
                .animateContentSize(animationSpec = tween(SelectionFadeMillis)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Crossfade(
                    targetState = game.iconPathFull,
                    animationSpec = tween(SelectionFadeMillis),
                    label = "Selected game icon"
                ) { iconPath ->
                    GameIcon(iconPath, Modifier.size(104.dp).padding(10.dp))
                }
            }
            Text(
                text = game.displayedName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (game.displayedDescription.isNotBlank()) {
                Text(
                    text = game.displayedDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        key(game.id) { GameActions(onLaunchClick, onEditClick, onDeleteClick) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GameActions(
    onLaunchClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        Button(
            onClick = onLaunchClick,
            modifier = Modifier.weight(1f).height(56.dp),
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
                modifier = Modifier.size(56.dp),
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
private fun EmptyGameListContent(modifier: Modifier = Modifier) {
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
    }
}

/**
 * 未选择游戏提示
 */
@Composable
private fun EmptySelectionContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.TouchApp,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.outline
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = Strings.main.noGameSelected,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = Strings.main.selectGame,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// roughly the width and height of pixel 10XL
@Preview(
    device = "spec:width=891dp,height=411dp,dpi=420,orientation=landscape"
)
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
        selectedGame = sampleGames.first(),
        onGameClick = {},
        onLaunchClick = {},
        onEditClick = {},
        onDeleteClick = {}
    )
}
