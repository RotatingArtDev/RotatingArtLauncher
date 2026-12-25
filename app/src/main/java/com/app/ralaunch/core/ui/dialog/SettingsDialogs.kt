package com.app.ralaunch.core.ui.dialog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ralaunch.strings.StringsResource.Strings

/**
 * 语言选择数据
 */
data class LanguageOption(
    val code: String,
    val name: String,
    val nativeName: String
)

/**
 * 语言选择对话框
 */
@Composable
fun LanguageSelectDialog(
    currentLanguage: String,
    languages: List<LanguageOption> = defaultLanguages(),
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val titleText = Strings.settings.appearance.languageSettings
    val cancelText = Strings.cancel

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(languages) { lang ->
                    val isSelected = lang.code == currentLanguage
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(lang.code)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (lang.name != lang.nativeName) Text(
                                    text = lang.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelText)
            }
        }
    )
}

fun defaultLanguages() = listOf(
    LanguageOption("auto", Strings.settings.system, Strings.settings.system),
    LanguageOption("zh", Strings.settings.appearance.chinese, "简体中文"),
    LanguageOption("en", Strings.settings.appearance.english, "English"),
    LanguageOption("ru", Strings.settings.appearance.russian, "Русский"),
    LanguageOption("es", Strings.settings.appearance.spanish, "Español")
)

// ==================== 颜色选择器 ====================
// 颜色选择器已移至单独文件: ColorPickerDialog.kt
// 为保持兼容性，提供别名
@Composable
fun ThemeColorSelectDialog(
    currentColor: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) = ColorPickerDialog(
    currentColor = currentColor,
    onSelect = onSelect,
    onDismiss = onDismiss
)

/**
 * 渲染器选项
 */
data class RendererOption(
    val renderer: String,
    val name: String,
    val description: String
)

/**
 * 渲染器选择对话框（横屏双列布局）
 */
@Composable
fun RendererSelectDialog(
    currentRenderer: String,
    renderers: List<RendererOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val titleText = Strings.settings.renderer.select
    val cancelText = Strings.cancel

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 600.dp),
        title = {
            Text(titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 300.dp)
            ) {
                items(renderers.size) { index ->
                    val renderer = renderers[index]
                    val isSelected = renderer.renderer == currentRenderer
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(renderer.renderer)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        border = if (isSelected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else null
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        onSelect(renderer.renderer)
                                        onDismiss()
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = renderer.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = renderer.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelText)
            }
        }
    )
}

@Composable
fun RuntimeSelectDialog(
    currentRuntimeVersion: String?,
    versions: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val titleText = Strings.runtime.selectorTitleText
    val cancelText = Strings.cancel
    val selectText = Strings.runtime.selectVersion

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 600.dp),
        title = {
            Text(titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = selectText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    items(versions) { version ->
                        val isSelected = version == currentRuntimeVersion
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(version)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = if (isSelected) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        onSelect(version)
                                        onDismiss()
                                    }
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = version,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelText)
            }
        }
    )
}

/**
 * 开源许可对话框
 */
@Composable
fun LicenseDialog(
    licenses: List<LicenseInfo> = defaultLicenses(),
    onDismiss: () -> Unit
) {
    val titleText = Strings.settings.about.openSourceLicenses
    val closeText = Strings.close

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(licenses) { license ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = license.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = license.license,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (license.description.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = license.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(closeText)
            }
        }
    )
}

data class LicenseInfo(
    val name: String,
    val license: String,
    val description: String = ""
)

fun defaultLicenses() = listOf(
    LicenseInfo("Kotlin", "Apache 2.0", Strings.settings.about.licenseKotlin),
    LicenseInfo("Jetpack Compose", "Apache 2.0", Strings.settings.about.licenseCompose),
    LicenseInfo("Coil", "Apache 2.0", Strings.settings.about.licenseCoil),
    LicenseInfo("OkHttp", "Apache 2.0", Strings.settings.about.licenseOkhttp),
    LicenseInfo("Kotlinx Coroutines", "Apache 2.0", Strings.settings.about.licenseCoroutines),
    LicenseInfo("Kotlinx Serialization", "Apache 2.0", Strings.settings.about.licenseSerialization),
    LicenseInfo("Material Icons", "Apache 2.0", Strings.settings.about.licenseMaterialIcons),
    LicenseInfo("AndroidX", "Apache 2.0", Strings.settings.about.licenseAndroidx),
    LicenseInfo("FNA", "Ms-PL", Strings.settings.about.licenseFna),
    LicenseInfo("MonoMod", "MIT", Strings.settings.about.licenseMonomod)
)
