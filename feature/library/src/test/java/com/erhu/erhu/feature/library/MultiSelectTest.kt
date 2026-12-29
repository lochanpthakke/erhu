package com.erhu.erhu.feature.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSelectTest {
    @Test
    fun multiSelectState_enterToggleAndAutoExit() {
        val state = MultiSelectState<Long>()
        assertFalse(state.isActive)
        assertEquals(0, state.count)

        state.enter(10L)
        assertTrue(state.isActive)
        assertTrue(state.isSelected(10L))
        assertEquals(1, state.count)

        state.toggle(20L)
        assertEquals(setOf(10L, 20L), state.selectedKeys)

        state.toggle(10L)
        assertEquals(setOf(20L), state.selectedKeys)

        // Deselecting the last item exits multi-select automatically.
        state.toggle(20L)
        assertFalse(state.isActive)
        assertEquals(0, state.count)
    }

    @Test
    fun multiSelectState_toggleAllAndRetainExisting() {
        val state = MultiSelectState<Long>()
        val all = listOf(1L, 2L, 3L)

        state.enter(1L)
        state.toggleAll(all)
        assertEquals(setOf(1L, 2L, 3L), state.selectedKeys)

        // Calling toggleAll when all are selected clears selection.
        state.toggleAll(all)
        assertFalse(state.isActive)

        state.toggleAll(all)
        state.retainExisting(setOf(2L, 3L))
        assertEquals(setOf(2L, 3L), state.selectedKeys)
    }

    @Test
    fun smartGate_uniformFieldIsUnlockedAndUnchangedReturnsNull() {
        val analysis = analyzeBulkField(listOf("Album A", "Album A", "Album A"))
        assertFalse(analysis.isMixed)
        assertEquals("Album A", analysis.uniformValue)

        // Leaving the pre-filled value untouched writes nothing.
        assertNull(resolveBulkFieldWrite(analysis, overrideEnabled = false, input = "Album A"))
        // Typing something and erasing back to blank writes nothing.
        assertNull(resolveBulkFieldWrite(analysis, overrideEnabled = false, input = "   "))
        // Changing to a new non-blank value writes the new value.
        assertEquals("Album B", resolveBulkFieldWrite(analysis, overrideEnabled = false, input = "  Album B  "))
    }

    @Test
    fun smartGate_mixedFieldRequiresOverrideAndBlankRemainsUntouched() {
        val analysis = analyzeBulkField(listOf("Album A", "Album B"))
        assertTrue(analysis.isMixed)
        assertNull(analysis.uniformValue)

        // Gated without override -> always untouched.
        assertNull(resolveBulkFieldWrite(analysis, overrideEnabled = false, input = "New Album"))
        // Override enabled, but blank / erased back to blank -> untouched.
        assertNull(resolveBulkFieldWrite(analysis, overrideEnabled = true, input = ""))
        assertNull(resolveBulkFieldWrite(analysis, overrideEnabled = true, input = "   "))
        // Override enabled with a non-blank value -> writes the override.
        assertEquals("Compilation", resolveBulkFieldWrite(analysis, overrideEnabled = true, input = "Compilation"))
    }
}
