package com.app.ralaunch.ui.screen.game

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.View
import com.app.ralaunch.config.AppConfig
import org.libsdl.app.SDLSurface
import timber.log.Timber

internal class GameSurface(context: Context) : SDLSurface(context) {
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        // Match SDL's two mouse sources, including Samsung DeX, even when touch is disabled.
        if (event.source != InputDevice.SOURCE_MOUSE &&
            event.source != (InputDevice.SOURCE_MOUSE or InputDevice.SOURCE_TOUCHSCREEN) &&
            !AppConfig.c.touchEventEnabled
        ) return true
        return super.onTouch(view, event)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        Timber.i("surfaceChanged: ${width}x$height, refresh=${mDisplay.refreshRate}Hz")
        super.surfaceChanged(holder, format, width, height)
    }
}
