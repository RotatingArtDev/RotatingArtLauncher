package com.app.ralaunch.ui.controls.editor

import com.app.ralaunch.utils.controls.ControlPackManager
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ControlEditorStateTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `discard keeps the last explicitly saved layout`() = runBlocking {
        ControlPackManager.initialize(folder.root.toPath())
        val id = ControlPackManager.create("test").id
        coroutineScope {
            val state = ControlEditorState(this) { error("Save failed") }
            state.loadLayout(id)
            yield()
            assertTrue(state.requestExit())
            state.addNewControl("button")
            assertFalse(state.requestExit())
            assertTrue(state.showExitDialog.value)
            state.dismissExitDialog()
            state.saveLayout()
            state.layoutState.value!!.controls.single().x = 0.7f
        }
        assertEquals(0.5f, ControlPackManager.layout(id)!!.controls.single().x)

        var exited = false
        coroutineScope {
            val state = ControlEditorState(this) { error("Save failed") }
            state.loadLayout(id)
            yield()
            val button = state.layoutState.value!!.controls.single()
            button.x = 0.8f
            assertFalse(state.requestExit())
            state.dismissExitDialog()
            state.selectControl(button)
            state.duplicateSelectedControl()
            state.deleteSelectedControl()
            state.addNewControl("button")
            assertFalse(state.requestExit())
            state.exitWithoutSaving { exited = true }
        }
        assertTrue(exited)
        assertEquals(0.5f, ControlPackManager.layout(id)!!.controls.single().x)
    }

    @Test
    fun `save and exit writes before closing`() = runBlocking {
        ControlPackManager.initialize(folder.root.toPath())
        val id = ControlPackManager.create("test").id
        var exited = false
        coroutineScope {
            val state = ControlEditorState(this) { error("Save failed") }
            state.loadLayout(id)
            yield()
            state.addNewControl("button")
            assertFalse(state.requestExit())
            state.saveAndExit {
                assertEquals(1, ControlPackManager.layout(id)!!.controls.size)
                assertTrue(state.requestExit())
                exited = true
            }
        }
        assertTrue(exited)
    }
}
