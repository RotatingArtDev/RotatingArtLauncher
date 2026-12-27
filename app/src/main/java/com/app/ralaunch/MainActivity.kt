package com.app.ralaunch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.utils.logging.CrashHandler
import com.app.ralaunch.ui.screen.InitializationScreen
import com.app.ralaunch.ui.screen.MainScreen
import com.app.ralaunch.ui.theme.RaLaunchTheme
import androidx.core.content.edit

/*******************************************************************************
 * RotatingArtLauncher - MainActivity
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/4)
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

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences

    // 使用Compose状态来实时跟踪权限
    companion object {
        var hasStoragePermission by mutableStateOf(false)
            private set

        @SuppressLint("StaticFieldLeak")
        var context: Activity? = null
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        context = this
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CrashHandler.observeCrashes(this)

        prefs = getSharedPreferences(AppConstants.PREFS_NAME, 0)

        updateStoragePermission()

        setContent {
            var shouldShowMainScreen by remember { mutableStateOf(prefs.getBoolean(AppConstants.InitKeys.COMPONENTS_EXTRACTED, false)) }

            RaLaunchTheme {
                val background = MaterialTheme.colorScheme.surfaceContainer
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = background.luminance() > 0.5f
                        isAppearanceLightNavigationBars = isAppearanceLightStatusBars
                    }
                }
                Surface(Modifier.fillMaxSize(), color = background) {
                    val showMain = hasStoragePermission && shouldShowMainScreen
                    // The main pager handles IME insets inside each page, not around the navigation bar.
                    val insets = if (showMain) WindowInsets.systemBars.union(WindowInsets.displayCutout)
                        else WindowInsets.safeDrawing
                    Box(Modifier.windowInsetsPadding(insets)) {
                        if (showMain) {
                            MainScreen()
                        } else {
                            InitializationScreen(
                                appContext = applicationContext,
                                prefs = prefs,
                                onNavigateToMain = { shouldShowMainScreen = true }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun updateStoragePermission() {
        hasStoragePermission = (application as RALApp).initializeControlPacksIfPermitted()
        prefs.edit { putBoolean(AppConstants.InitKeys.PERMISSIONS_GRANTED, hasStoragePermission) }
    }

    override fun onResume() {
        super.onResume()
        updateStoragePermission()
    }
}
