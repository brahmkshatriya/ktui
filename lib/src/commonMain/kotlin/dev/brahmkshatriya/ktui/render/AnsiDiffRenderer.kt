package dev.brahmkshatriya.ktui.render

import dev.brahmkshatriya.ktui.style.TuiStyle

/**
 * Diff-based ANSI terminal renderer writing only changed cells inside synchronized output blocks
 * (`CSI ? 2026 h` / `CSI ? 2026 l`) to eliminate flicker.
 */
public class AnsiDiffRenderer {
    private var previous: ScreenBuffer? = null

    public fun invalidate() {
        previous = null
    }

    public fun render(current: ScreenBuffer): String {
        val prev = previous
        val fullRedraw = prev == null || prev.width != current.width || prev.height != current.height
        val out = StringBuilder(current.width * current.height)
        out.append(SYNC_START)
        if (fullRedraw) {
            out.append("\u001b[0m\u001b[2J\u001b[H")
        }

        var cursorX = -1
        var cursorY = -1
        var activeStyle: TuiStyle? = null
        var anyChange = fullRedraw

        for (y in 0 until current.height) {
            for (x in 0 until current.width) {
                val cell = current.get(x, y)
                if (!fullRedraw && prev.get(x, y) == cell) {
                    continue
                }
                if (cell.isContinuation) continue
                anyChange = true
                if (cursorY != y || cursorX != x) {
                    out.append("\u001b[${y + 1};${x + 1}H")
                    cursorX = x
                    cursorY = y
                }
                if (activeStyle != cell.style) {
                    out.append(cell.style.toAnsiSgr())
                    activeStyle = cell.style
                }
                out.append(cell.glyph)
                cursorX += if (x + 1 < current.width && current.get(x + 1, y).isContinuation) 2 else 1
            }
        }

        if (!anyChange) return ""
        out.append("\u001b[0m")
        out.append(SYNC_END)

        val snapshot = if (prev != null && prev.width == current.width && prev.height == current.height) {
            prev
        } else {
            ScreenBuffer(current.width, current.height)
        }
        snapshot.copyFrom(current)
        previous = snapshot
        return out.toString()
    }

    public companion object {
        public const val SYNC_START: String = "\u001b[?2026h"
        public const val SYNC_END: String = "\u001b[?2026l"
        public const val ALT_SCREEN_ENTER: String = "\u001b[?1049h"
        public const val ALT_SCREEN_EXIT: String = "\u001b[?1049l"
        public const val BRACKETED_PASTE_ENABLE: String = "\u001b[?2004h"
        public const val BRACKETED_PASTE_DISABLE: String = "\u001b[?2004l"
        public const val CURSOR_HIDE: String = "\u001b[?25l"
        public const val CURSOR_SHOW: String = "\u001b[?25h"
        public const val MOUSE_ENABLE: String = "\u001b[?1000h\u001b[?1006h"
        public const val MOUSE_DISABLE: String = "\u001b[?1006l\u001b[?1000l"
    }
}
