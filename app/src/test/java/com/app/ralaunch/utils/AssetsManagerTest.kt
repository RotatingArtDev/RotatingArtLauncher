package com.app.ralaunch.utils

import android.app.Application
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.utils.runtime.BundledRuntime
import com.app.ralaunch.utils.runtime.RuntimeManager
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AssetsManagerTest {
    @get:Rule val folder = TemporaryFolder()

    @After fun cleanup() {
        RuntimeManager.deleteRuntimeTree(folder.root.toPath())
    }

    @Test fun `startup joins active install and retries without storage permission`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        RuntimeManager.initialize(folder.root.toPath())
        val bundle = BundledRuntime.required(context).single()
        assertFalse(AssetIntegrityChecker.checkIntegrity(context).isValid)
        val cancel = launch(Dispatchers.Unconfined) {
            AssetsManager.state.first { it.isExtracting }
            AssetsManager.cancelInstallation()
        }
        assertEquals(AssetsManager.Phase.CANCELLED, AssetsManager.install(context).phase)
        cancel.join()
        assertFalse(context.cacheDir.list()!!.any { it.startsWith("runtime-") })

        val first = async(start = CoroutineStart.UNDISPATCHED) { AssetsManager.install(context) }
        val second = AssetsManager.install(context)
        assertSame(first.await(), second)
        assertTrue(second.isComplete)
        assertTrue(AssetIntegrityChecker.checkIntegrity(context).isValid)
        assertTrue(bundle.root.toFile().setWritable(true))
        val sentinel = Files.createFile(bundle.root.resolve("sentinel"))
        assertTrue(bundle.root.toFile().setReadOnly())
        assertTrue(AssetsManager.install(context).isComplete)
        assertTrue(Files.exists(sentinel))

        val selected = "9.0.0"
        val sibling = RuntimeManager.getRuntimeInstallPath(bundle.type, selected)
        RuntimeManager.backend(bundle.type)!!.criticalFiles(sibling, selected).keys.forEach {
            Files.createDirectories(it.parent)
            Files.write(it, byteArrayOf(1))
        }
        val previous = AppConfig.c.selectedDotnetRuntimeVersion
        try {
            AppConfig.c.selectedDotnetRuntimeVersion = selected
            assertTrue(AssetsManager.install(context, force = true).isComplete)
            assertFalse(Files.exists(sentinel))
            assertEquals(selected, RuntimeManager.getSelectedRuntime(bundle.type)?.version)
            val issues = AssetIntegrityChecker.checkIntegrity(context)
            assertFalse(issues.isValid)
            assertFalse(issues.canAutoFix)
            assertTrue(issues.issues.all { selected in it.description })
        } finally {
            AppConfig.c.selectedDotnetRuntimeVersion = previous
        }
    }
}
