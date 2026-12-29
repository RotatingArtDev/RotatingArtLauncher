package org.libsdl.app.ral

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.view.InputDevice
import android.view.KeyEvent
import org.libsdl.app.SDLActivity
import java.io.File

/** Adapters for static SDL callbacks that GameActivity cannot override. */
object SdlHooks {
    private const val KEY_DELAY_MS = 40L
    private val keyHandler = Handler(Looper.getMainLooper())

    // Some games poll key state once per frame and miss an IME's immediate down/up pair.
    @JvmStatic
    fun handleImeKey(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> Unit
            else -> return false
        }
        if (event.deviceId != -1 && event.deviceId != 0) {
            val device = event.device ?: return false
            val source = if (event.source == InputDevice.SOURCE_UNKNOWN) device.sources else event.source
            if (!device.isVirtual || source and InputDevice.SOURCE_KEYBOARD != InputDevice.SOURCE_KEYBOARD) return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            SDLActivity.onNativeKeyDown(keyCode)
            keyHandler.postDelayed({ SDLActivity.onNativeKeyUp(keyCode) }, KEY_DELAY_MS)
        }
        return true
    }

    // Android blocks file:// when launching an external file manager.
    @JvmStatic
    fun setViewUri(intent: Intent, uri: Uri) {
        val path = uri.path
        if (uri.scheme == "file" && path != null && File(path).isDirectory) {
            val root = Environment.getExternalStorageDirectory().path + "/"
            if (path.startsWith(root)) {
                val relative = path.removePrefix(root).removeSuffix("/")
                val document = DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:$relative"
                )
                intent.setDataAndType(document, DocumentsContract.Document.MIME_TYPE_DIR)
                return
            }
        }
        intent.data = uri
    }
}
