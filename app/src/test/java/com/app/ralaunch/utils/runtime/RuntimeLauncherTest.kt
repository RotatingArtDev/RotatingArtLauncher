package com.app.ralaunch.utils.runtime

import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.models.AppSettings
import com.app.ralaunch.utils.env.AndroidProcess
import com.app.ralaunch.utils.env.ProcessState
import com.app.ralaunch.utils.env.baseEnvironment
import com.app.ralaunch.utils.env.coreClrEnvironment
import com.app.ralaunch.utils.env.interpolate
import com.app.ralaunch.utils.env.rendererEnvironment
import com.app.ralaunch.utils.env.withEnvironment
import com.app.ralaunch.utils.launch.GameLaunchRequest
import com.app.ralaunch.utils.launch.GameLauncher
import com.app.ralaunch.utils.modules.PatchModuleHandler
import com.app.ralaunch.utils.runtime.coreclr.CoreClrRuntime
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.io.path.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimeLauncherTest {
    private val executable = Path("/tool/installer.dll")
    private val process = object : ProcessState {
        override var directory = "/original"
        val variables = mutableMapOf("OLD" to "saved")
        override fun get(name: String) = variables[name]
        override fun set(name: String, value: String?) {
            if (value == null) variables.remove(name) else variables[name] = value
        }
    }

    @get:Rule val temp = TemporaryFolder()

    private fun mockLaunch(tool: java.nio.file.Path): RuntimeManager.InstalledRuntime {
        val installation = RuntimeManager.InstalledRuntime(RuntimeType.CORECLR, "10.0.0", Path("/dotnet"))
        mockkObject(RuntimeManager, CoreClrRuntime, AndroidProcess)
        mockkStatic(::baseEnvironment)
        every { baseEnvironment(tool.parent) } returns mapOf("HOME" to "/data")
        every { RuntimeManager.getSelectedRuntime(RuntimeType.CORECLR, null) } returns installation
        every { AndroidProcess.directory } answers { process.directory }
        every { AndroidProcess.directory = any() } answers { process.directory = firstArg() }
        every { AndroidProcess[any()] } answers { process[firstArg()] }
        every { AndroidProcess[any()] = matchNullable<String> { true } } answers { process[firstArg()] = secondArg() }
        every { CoreClrRuntime.environment(installation, any()) } returns mapOf("MODE" to "default")
        return installation
    }

    private fun mockGamePreparation(game: java.nio.file.Path, renderer: String? = null) {
        mockkStatic(::rendererEnvironment)
        mockkObject(PatchModuleHandler, GameLauncher, recordPrivateCalls = true)
        every { PatchModuleHandler.getApplicableAndEnabledPatches("test", game) } returns emptyList()
        every { rendererEnvironment(any(), renderer) } returns mapOf("DRIVER" to "test-driver")
        every { GameLauncher["loadGameLibraries"]() } answers { assertRestored() }
    }

    @Test
    fun gameResolvesOverridesOnlyAgainstBaseBeforeLoadingLibraries() {
        val game = temp.newFile("game.dll").toPath()
        try {
            val installation = mockLaunch(game)
            mockGamePreparation(game, "test-driver")
            every { CoreClrRuntime.execute(installation, any(), game, emptyList()) } answers {
                assertEquals("/data/game", process["MODE"])
                assertEquals("test-driver", process["DRIVER"])
                assertEquals(game.parent.toString(), process.directory)
                LaunchResult(0)
            }
            val request = GameLaunchRequest(
                game.toString(), "test", renderer = "test-driver",
                environment = mapOf("MODE" to "{HOME}/game")
            )
            assertEquals(LaunchResult(0), GameLauncher.launch(request))
            assertRestored()
            for (placeholder in listOf("{MODE}", "{DRIVER}", "{missing}")) {
                val invalid = request.copy(environment = mapOf("MODE" to placeholder))
                assertEquals(LaunchResult(-1, Strings.game.unknownPlaceholder(placeholder)), GameLauncher.launch(invalid))
            }
            verify(exactly = 1) { GameLauncher["loadGameLibraries"]() }
            assertRestored()
        } finally {
            unmockkAll()
        }
    }

    @Test
    fun toolRunsWithoutRendererAndRestoresProcessState() {
        val tool = temp.newFile("installer.dll").toPath()
        try {
            val installation = mockLaunch(tool)
            every { CoreClrRuntime.execute(installation, any(), tool, listOf("--patch")) } answers {
                assertEquals(tool.parent.toString(), process.directory)
                assertEquals(mapOf("HOME" to "/data", "MODE" to "{HOME}/tool", "TOOL" to "installer"), process.variables)
                LaunchResult(7, "native error")
            }
            val result = RuntimeLauncher.launch(
                tool, listOf("--patch"),
                environment = mapOf("OLD" to null, "MODE" to "{HOME}/tool", "TOOL" to "installer")
            )
            assertEquals(LaunchResult(7, "native error"), result)
            assertRestored()
        } finally {
            unmockkAll()
        }
    }

    @Test
    fun restoreAlsoCoversNativeAndConfigurationFailures() {
        val defaults = mapOf("OLD" to "temporary")
        assertThrows(UnsatisfiedLinkError::class.java) {
            process.withEnvironment(executable.parent, defaults) { throw UnsatisfiedLinkError() }
        }
        assertRestored()
        assertThrows(IllegalArgumentException::class.java) {
            process.withEnvironment(executable.parent, defaults + ("INVALID=KEY" to "x")) { error("Must not execute") }
        }
        assertRestored()
    }

    @Test
    fun interpolationIsExplicitAndSinglePass() {
        val values = mapOf("HOME" to "/data/{literal}", "DRIVER" to "native")
        val overrides = mapOf("OLD" to null, "DIR" to "{HOME}/{DRIVER}")
        val resolved = overrides.interpolate(values)
        process.withEnvironment(executable.parent, resolved) {
            assertEquals(mapOf("DIR" to "/data/{literal}/native"), process.variables)
        }
        assertRestored()
        assertThrows(IllegalArgumentException::class.java) {
            mapOf("KEY" to "{missing}").interpolate(values)
        }
    }

    @Test
    fun reservedRuntimesNeverFallBackToCoreClr() {
        assertEquals(setOf(RuntimeType.CORECLR), RuntimeManager.supportedTypes)
        try {
            mockkStatic(::baseEnvironment)
            every { baseEnvironment(executable.parent) } returns emptyMap()
            mockGamePreparation(executable)
            for (type in listOf(RuntimeType.MONO, RuntimeType.BOX64)) {
                val selection = RuntimeSelection(type)
                val result = RuntimeLauncher.launch(executable, runtime = selection)
                val request = GameLaunchRequest(executable.toString(), "test", runtime = selection)
                assertEquals(result, GameLauncher.launch(request))
                assertEquals(-1, result.exitCode)
                assertTrue(result.error.orEmpty().contains(type.displayName))
            }
            verify(exactly = 2) { GameLauncher["loadGameLibraries"]() }
        } finally {
            unmockkAll()
        }
    }

    @Test
    fun missingExecutableOrInstallationSkipsPreparation() {
        val tool = temp.newFile("installer.dll").toPath()
        mockkObject(RuntimeManager, CoreClrRuntime)
        mockkStatic(::baseEnvironment)
        try {
            every { RuntimeManager.getSelectedRuntime(RuntimeType.CORECLR, null) } returns null
            val missingFile = RuntimeLauncher.launch(tool.resolveSibling("missing.dll"))
            assertEquals(-1, missingFile.exitCode)
            assertEquals(Strings.runtime.executableMissing(tool.resolveSibling("missing.dll")), missingFile.error)
            val missingRuntime = RuntimeLauncher.launch(tool)
            assertEquals(LaunchResult(-1, Strings.runtime.missingInstallation(RuntimeType.CORECLR.displayName)), missingRuntime)
            verify(exactly = 0) { baseEnvironment(any()) }

            every { baseEnvironment(tool.parent) } returns emptyMap()
            mockGamePreparation(tool)
            assertEquals(missingRuntime, GameLauncher.launch(GameLaunchRequest(tool.toString(), "test")))
            verify(exactly = 1) {
                baseEnvironment(tool.parent)
                GameLauncher["loadGameLibraries"]()
            }
            verify(exactly = 0) { CoreClrRuntime.execute(any(), any(), any(), any()) }
        } finally {
            unmockkAll()
        }
    }

    @Test
    fun coreClrCompatibilityOverridesJitAndGcOnlyWhenEnabled() {
        val settings = AppSettings(concurrentGC = true, tieredCompilation = true, quickJIT = true)
        val normal = coreClrEnvironment(settings, "/dotnet", null)
        val compat = coreClrEnvironment(settings.copy(coreClrXiaomiCompatEnabled = true), "/dotnet", null)
        assertEquals("/dotnet", normal["DOTNET_ROOT"])
        assertNull(normal.getValue("RAL_CORECLR_XIAOMI_COMPAT"))
        assertEquals("100000", compat["DOTNET_Thread_DefaultStackSize"])
        for (key in listOf("DOTNET_gcConcurrent", "DOTNET_TieredCompilation", "DOTNET_TC_QuickJit")) {
            assertEquals("1", normal[key])
            assertEquals("0", compat[key])
        }
    }

    private fun assertRestored() {
        assertEquals("/original", process.directory)
        assertEquals(mapOf("OLD" to "saved"), process.variables)
    }
}
