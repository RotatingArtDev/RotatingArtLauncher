package com.app.ralaunch.ui.controls.editor

import android.content.Context
import android.widget.Toast
import com.app.ralaunch.strings.StringsResource.Strings
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.app.ralaunch.ui.theme.RaLaunchTheme
import androidx.lifecycle.lifecycleScope
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.utils.DensityAdapter
import com.app.ralaunch.utils.LocaleManager
import com.app.ralaunch.models.ThemeMode

/**
 * 控件编辑器 Activity
 * 已重构为 Jetpack Compose 架构
 *
 * 仅手动保存布局，重建时读取上次保存的版本。
 */
class ControlEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LAYOUT_ID = "layout_id"

        fun start(context: Context, layoutId: String?) {
            val intent = android.content.Intent(context, ControlEditorActivity::class.java)
            intent.putExtra(EXTRA_LAYOUT_ID, layoutId)
            context.startActivity(intent)
        }
    }

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(LocaleManager.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DensityAdapter.adapt(this, true)

        AppCompatDelegate.setDefaultNightMode(
            when (AppConfig.c.themeMode) {
                ThemeMode.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            }
        )

        super.onCreate(savedInstanceState)

        // 设置全屏沉浸模式
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val packId = intent.getStringExtra(EXTRA_LAYOUT_ID)
        if (packId.isNullOrEmpty()) {
            finish()
            return
        }
        
        val state = ControlEditorState(lifecycleScope) {
            Toast.makeText(this, Strings.operationFailed, Toast.LENGTH_SHORT).show()
        }.also {
            it.loadLayout(packId)
        }

        setContent {
            val layout by state.layoutState.collectAsState()
            val selectedControl by state.selectedControl.collectAsState()
            val isPropertyPanelVisible by state.isPropertyPanelVisible.collectAsState()
            val isPaletteVisible by state.isPaletteVisible.collectAsState()
            RaLaunchTheme {
                ControlEditorScreen(
                    state = state,
                    layout = layout,
                    selectedControl = selectedControl,
                    isPropertyPanelVisible = isPropertyPanelVisible,
                    isPaletteVisible = isPaletteVisible,
                    onExit = { finish() }
                )
            }
        }
    }
}
