package com.erhu.erhu.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Shared selection state for multi-selecting items (Song IDs, Album IDs, Artist IDs, or
 * PlaylistEntry positions). Exiting automatically clears all selected keys.
 */
@Stable
internal class MultiSelectState<K> {
    var selectedKeys by mutableStateOf<Set<K>>(emptySet())
        private set

    val isActive: Boolean get() = selectedKeys.isNotEmpty()
    val count: Int get() = selectedKeys.size

    fun isSelected(key: K): Boolean = key in selectedKeys

    fun enter(key: K) {
        selectedKeys = selectedKeys + key
    }

    fun toggle(key: K) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun toggleAll(allKeys: Collection<K>) {
        if (allKeys.isEmpty()) {
            selectedKeys = emptySet()
            return
        }
        selectedKeys =
            if (selectedKeys.size >= allKeys.size && allKeys.all { it in selectedKeys }) {
                emptySet()
            } else {
                allKeys.toSet()
            }
    }

    fun retainExisting(validKeys: Set<K>) {
        if (selectedKeys.isEmpty()) return
        val filtered = selectedKeys.intersect(validKeys)
        if (filtered.size != selectedKeys.size) {
            selectedKeys = filtered
        }
    }

    fun clear() {
        if (selectedKeys.isNotEmpty()) {
            selectedKeys = emptySet()
        }
    }
}

@Composable
internal fun <K> rememberMultiSelectState(key: Any? = Unit): MultiSelectState<K> {
    val state = remember(key) { MultiSelectState<K>() }
    BackHandler(enabled = state.isActive) { state.clear() }
    return state
}
