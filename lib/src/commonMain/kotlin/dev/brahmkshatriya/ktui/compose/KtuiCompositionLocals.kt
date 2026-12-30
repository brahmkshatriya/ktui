package dev.brahmkshatriya.ktui.compose

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.brahmkshatriya.ktui.input.TuiSize

/**
 * Tracks keyboard focus across focusable `ktui` nodes in the active tree.
 */
public class KtuiFocusManager {
    public var focusedId: String? by mutableStateOf(null)
        private set

    public fun requestFocus(id: String?) {
        focusedId = id
    }

    public fun isFocused(id: String): Boolean = focusedId == id

    internal fun moveFocus(focusableIds: List<String>, forward: Boolean) {
        if (focusableIds.isEmpty()) {
            focusedId = null
            return
        }
        val currentIdx = focusableIds.indexOf(focusedId)
        val nextIdx = when {
            currentIdx < 0 -> if (forward) 0 else focusableIds.lastIndex
            forward -> (currentIdx + 1) % focusableIds.size
            else -> (currentIdx - 1 + focusableIds.size) % focusableIds.size
        }
        focusedId = focusableIds[nextIdx]
    }
}

public val LocalTerminalSize: ProvidableCompositionLocal<TuiSize> =
    compositionLocalOf { TuiSize.Default }

public val LocalKtuiFocusManager: ProvidableCompositionLocal<KtuiFocusManager> =
    staticCompositionLocalOf { KtuiFocusManager() }

public val LocalKtuiExit: ProvidableCompositionLocal<() -> Unit> =
    staticCompositionLocalOf { {} }
