package com.app.ralaunch

import android.app.Application
import com.app.ralaunch.core.di.service.StoragePathsProviderServiceV1
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.utils.controls.ControlPackManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeText

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], shadows = [StoragePermissionShadow::class])
class ControlPackPermissionTest {
    @Test
    fun `defer shared storage access until grant and rescan after regrant`() {
        val app = RaLaunchApp()
        val root = Path(StoragePathsProviderServiceV1(app).controlPacksDirPathFull())
        StoragePermissionShadow.granted = false
        assertFalse(app.initializeControlPacksIfPermitted())
        assertFalse(root.exists())

        StoragePermissionShadow.granted = true
        assertTrue(app.initializeControlPacksIfPermitted())
        assertTrue(root.exists())

        StoragePermissionShadow.granted = false
        root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("pack_test").createDirectories()
            .resolve(ControlPackInfo.MANIFEST_FILE_NAME).writeText("""{"id":"pack_test","name":"Test"}""")
        assertFalse(app.initializeControlPacksIfPermitted())
        assertNull(ControlPackManager.get("pack_test"))

        StoragePermissionShadow.granted = true
        assertTrue(app.initializeControlPacksIfPermitted())
        assertNotNull(ControlPackManager.get("pack_test"))
    }
}

@Implements(android.os.Environment::class)
class StoragePermissionShadow : org.robolectric.shadows.ShadowEnvironment() {
    companion object {
        var granted = false

        @JvmStatic
        @Implementation
        fun isExternalStorageManager(): Boolean = granted
    }
}
