package com.app.ralaunch.utils.env

import com.app.ralaunch.core.model.AppSettings

internal fun gameEnvironment(settings: AppSettings): EnvVars = mapOf(
    "SDL_TOUCH_MOUSE_EVENTS" to "1",
    "SDL_TOUCH_MOUSE_MULTITOUCH" to if (settings.touchMultitouchEnabled) "1" else "0",

    "SDL_AAUDIO_LOW_LATENCY" to if (settings.sdlAaudioLowLatency) "1" else "0",
    "RAL_AUDIO_BUFFERSIZE" to settings.ralAudioBufferSize?.toString(),

    "RAL_GL_DIAGNOSTICS" to if (
        settings.fnaGlPerfDiagnosticsEnabled && settings.fpsDisplayEnabled
    ) "1" else "0",
    "RAL_GL_DIAG" to null,
    "RAL_GL_PATH" to null,
    "RAL_GL_TIMING" to null,
    "RAL_GL_COUNT_W" to null,
    "RAL_GL_UPLOAD_W" to null,
    "RAL_GL_COUNT_T" to null,
    "RAL_GL_UPLOAD_T" to null,
    "RAL_GL_UPLOAD_PATH" to null,
    "RAL_GL_MAP_WRITES_S" to null,
    "RAL_GL_SUBDATA_WRITES_S" to null,
    "RAL_GL_DRAW_S" to null,
    "RAL_GL_UPLOAD_MB_S" to null,
    "RAL_GL_DRAWS_FRAME" to null,
    "RAL_GL_FRAME_MS" to null,
    "RAL_GL_SWAP_MS" to null,
    "RAL_GL_SLEEP_MS" to null,
    "RAL_GL_MAP_RATIO" to null,
    "RAL_GL_MAP_ENABLED" to null,
)
