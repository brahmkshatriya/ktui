package dev.brahmkshatriya.ktui.input

/**
 * Incremental ANSI/VT/UTF-8 terminal input parser supporting standard xterm CSI/SS3 sequences,
 * Kitty CSI-u keys, SGR mouse reports, control keys, Alt combinations, and UTF-8 text.
 */
public class AnsiInputParser {
    private val buffer = mutableListOf<Byte>()
    private val events = ArrayDeque<TuiEvent>()
    private var inBracketedPaste = false
    private val pasteBytes = mutableListOf<Byte>()

    public fun feed(bytes: ByteArray, length: Int = bytes.size): List<TuiEvent> {
        for (i in 0 until length.coerceAtMost(bytes.size)) {
            buffer += bytes[i]
        }
        parseAvailable()
        return drainEvents()
    }

    /**
     * Flushes a trailing bare ESC byte (`0x1B`) as [TuiKey.Escape] when no follow-up bytes arrive.
     */
    public fun flushPendingEscape(): TuiEvent? {
        if (buffer.size == 1 && (buffer[0].toInt() and 0xFF) == 0x1B) {
            buffer.clear()
            return TuiEvent.Key(TuiKey.Escape)
        }
        return null
    }

    public fun hasPendingBytes(): Boolean = buffer.isNotEmpty()

    private fun drainEvents(): List<TuiEvent> {
        if (events.isEmpty()) return emptyList()
        val out = ArrayList<TuiEvent>(events.size)
        while (events.isNotEmpty()) out += events.removeFirst()
        return out
    }

    private fun parseAvailable() {
        while (buffer.isNotEmpty()) {
            if (inBracketedPaste) {
                if (!consumeBracketedPaste()) return
                continue
            }
            val b0 = buffer[0].toInt() and 0xFF
            if (b0 == 0x1B) {
                if (!tryParseEscapeSequence()) return
                continue
            }
            if (b0 < 0x80) {
                buffer.removeAt(0)
                parseAsciiByte(b0)?.let(events::addLast)
                continue
            }
            if (!tryParseUtf8Char()) return
        }
    }

    private fun consumeBracketedPaste(): Boolean {
        val endIdx = findPasteEndIndex()
        if (endIdx >= 0) {
            for (i in 0 until endIdx) {
                pasteBytes += buffer.removeAt(0)
            }
            repeat(PASTE_END_SEQ.size) { buffer.removeAt(0) }
            inBracketedPaste = false
            val text = ByteArray(pasteBytes.size) { pasteBytes[it] }.decodeToString()
            pasteBytes.clear()
            events.addLast(TuiEvent.Paste(text))
            return true
        }
        val keepTail = PASTE_END_SEQ.size - 1
        val safeFlush = (buffer.size - keepTail).coerceAtLeast(0)
        repeat(safeFlush) { pasteBytes += buffer.removeAt(0) }
        return false
    }

    private fun findPasteEndIndex(): Int {
        val limit = buffer.size - PASTE_END_SEQ.size
        if (limit < 0) return -1
        for (start in 0..limit) {
            var matched = true
            for (j in PASTE_END_SEQ.indices) {
                if ((buffer[start + j].toInt() and 0xFF) != PASTE_END_SEQ[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return start
        }
        return -1
    }

    private fun parseAsciiByte(b: Int): TuiEvent? = when (b) {
        0x0D, 0x0A -> TuiEvent.Key(TuiKey.Enter)
        0x09 -> TuiEvent.Key(TuiKey.Tab)
        0x7F, 0x08 -> TuiEvent.Key(TuiKey.Backspace)
        0x00 -> TuiEvent.Key(TuiKey.Character(' '), TuiModifiers(ctrl = true))
        in 0x01..0x1A -> {
            val ch = ('a'.code + b - 1).toChar()
            TuiEvent.Key(TuiKey.Character(ch), TuiModifiers(ctrl = true))
        }
        in 0x20..0x7E -> TuiEvent.Key(TuiKey.Character(b.toChar()))
        else -> null
    }

    private fun tryParseUtf8Char(): Boolean {
        val b0 = buffer[0].toInt() and 0xFF
        val expectedLen = when {
            (b0 and 0xE0) == 0xC0 -> 2
            (b0 and 0xF0) == 0xE0 -> 3
            (b0 and 0xF8) == 0xF0 -> 4
            else -> {
                buffer.removeAt(0)
                return true
            }
        }
        if (buffer.size < expectedLen) return false
        val slice = ByteArray(expectedLen) { buffer.removeAt(0) }
        val decoded = slice.decodeToString()
        for (ch in decoded) {
            events.addLast(TuiEvent.Key(TuiKey.Character(ch)))
        }
        return true
    }

    private fun tryParseEscapeSequence(): Boolean {
        if (buffer.size < 2) return false
        val b1 = buffer[1].toInt() and 0xFF
        return when (b1) {
            '['.code -> tryParseCsi()
            'O'.code -> tryParseSs3()
            0x1B -> {
                buffer.removeAt(0)
                events.addLast(TuiEvent.Key(TuiKey.Escape))
                true
            }
            else -> {
                buffer.removeAt(0)
                buffer.removeAt(0)
                val inner = parseAsciiByte(b1) as? TuiEvent.Key
                if (inner != null) {
                    events.addLast(inner.copy(modifiers = inner.modifiers.copy(alt = true)))
                }
                true
            }
        }
    }

    private fun tryParseSs3(): Boolean {
        if (buffer.size < 3) return false
        val finalByte = buffer[2].toInt() and 0xFF
        repeat(3) { buffer.removeAt(0) }
        val key = when (finalByte.toChar()) {
            'A' -> TuiKey.Up
            'B' -> TuiKey.Down
            'C' -> TuiKey.Right
            'D' -> TuiKey.Left
            'H' -> TuiKey.Home
            'F' -> TuiKey.End
            'P' -> TuiKey.Function(1)
            'Q' -> TuiKey.Function(2)
            'R' -> TuiKey.Function(3)
            'S' -> TuiKey.Function(4)
            else -> null
        }
        if (key != null) events.addLast(TuiEvent.Key(key))
        return true
    }

    private fun tryParseCsi(): Boolean {
        var finalIdx = -1
        for (i in 2 until buffer.size) {
            val v = buffer[i].toInt() and 0xFF
            if (v in 0x40..0x7E) {
                finalIdx = i
                break
            }
            if (i > 48) {
                buffer.removeAt(0)
                return true
            }
        }
        if (finalIdx < 0) return false

        val params = buildString {
            for (i in 2 until finalIdx) {
                append((buffer[i].toInt() and 0xFF).toChar())
            }
        }
        val finalChar = (buffer[finalIdx].toInt() and 0xFF).toChar()
        repeat(finalIdx + 1) { buffer.removeAt(0) }

        if (params == "200" && finalChar == '~') {
            inBracketedPaste = true
            pasteBytes.clear()
            return true
        }
        if (params.startsWith("<") && (finalChar == 'M' || finalChar == 'm')) {
            parseSgrMouse(params.substring(1), isRelease = finalChar == 'm')?.let(events::addLast)
            return true
        }
        parseCsiKey(params, finalChar)?.let(events::addLast)
        return true
    }

    private fun parseSgrMouse(body: String, isRelease: Boolean): TuiEvent.Mouse? {
        val parts = body.split(';')
        if (parts.size < 3) return null
        val cb = parts[0].toIntOrNull() ?: return null
        val x = (parts[1].toIntOrNull() ?: 1) - 1
        val y = (parts[2].toIntOrNull() ?: 1) - 1
        val mods = TuiModifiers(
            shift = (cb and 4) != 0,
            alt = (cb and 8) != 0,
            ctrl = (cb and 16) != 0,
        )
        val isMotion = (cb and 32) != 0
        val isWheel = (cb and 64) != 0
        val buttonCode = cb and 3
        val button = when {
            isWheel && buttonCode == 0 -> TuiMouseButton.WheelUp
            isWheel && buttonCode == 1 -> TuiMouseButton.WheelDown
            buttonCode == 0 -> TuiMouseButton.Left
            buttonCode == 1 -> TuiMouseButton.Middle
            buttonCode == 2 -> TuiMouseButton.Right
            else -> TuiMouseButton.None
        }
        val kind = when {
            isWheel -> TuiMouseKind.Press
            isRelease -> TuiMouseKind.Release
            isMotion && button != TuiMouseButton.None -> TuiMouseKind.Drag
            isMotion -> TuiMouseKind.Move
            else -> TuiMouseKind.Press
        }
        return TuiEvent.Mouse(x = x.coerceAtLeast(0), y = y.coerceAtLeast(0), button = button, kind = kind, modifiers = mods)
    }

    private fun parseCsiKey(params: String, finalChar: Char): TuiEvent.Key? {
        val parts = if (params.isEmpty()) emptyList() else params.split(';')
        val first = parts.getOrNull(0)?.substringBefore(':')?.toIntOrNull()
        val modCode = parts.getOrNull(1)?.substringBefore(':')?.toIntOrNull()
        val mods = decodeXtermModifiers(modCode)

        if (finalChar == 'u' && first != null) {
            return decodeKittyCodepoint(first, mods)
        }
        if (finalChar == '~' && first != null) {
            val key = when (first) {
                1, 7 -> TuiKey.Home
                2 -> TuiKey.Insert
                3 -> TuiKey.Delete
                4, 8 -> TuiKey.End
                5 -> TuiKey.PageUp
                6 -> TuiKey.PageDown
                11 -> TuiKey.Function(1)
                12 -> TuiKey.Function(2)
                13 -> TuiKey.Function(3)
                14 -> TuiKey.Function(4)
                15 -> TuiKey.Function(5)
                17 -> TuiKey.Function(6)
                18 -> TuiKey.Function(7)
                19 -> TuiKey.Function(8)
                20 -> TuiKey.Function(9)
                21 -> TuiKey.Function(10)
                23 -> TuiKey.Function(11)
                24 -> TuiKey.Function(12)
                else -> null
            } ?: return null
            return TuiEvent.Key(key, mods)
        }
        val key = when (finalChar) {
            'A' -> TuiKey.Up
            'B' -> TuiKey.Down
            'C' -> TuiKey.Right
            'D' -> TuiKey.Left
            'H' -> TuiKey.Home
            'F' -> TuiKey.End
            'Z' -> return TuiEvent.Key(TuiKey.BackTab, mods.copy(shift = true))
            'P' -> TuiKey.Function(1)
            'Q' -> TuiKey.Function(2)
            'R' -> TuiKey.Function(3)
            'S' -> TuiKey.Function(4)
            else -> null
        } ?: return null
        return TuiEvent.Key(key, mods)
    }

    private fun decodeKittyCodepoint(cp: Int, mods: TuiModifiers): TuiEvent.Key? = when (cp) {
        9 -> TuiEvent.Key(if (mods.shift) TuiKey.BackTab else TuiKey.Tab, mods)
        13 -> TuiEvent.Key(TuiKey.Enter, mods)
        27 -> TuiEvent.Key(TuiKey.Escape, mods)
        127 -> TuiEvent.Key(TuiKey.Backspace, mods)
        in 32..0x10FFFF -> TuiEvent.Key(TuiKey.Character(cp.toChar()), mods)
        else -> null
    }

    private fun decodeXtermModifiers(raw: Int?): TuiModifiers {
        if (raw == null || raw <= 1) return TuiModifiers.None
        val mask = raw - 1
        return TuiModifiers(
            shift = (mask and 1) != 0,
            alt = (mask and 2) != 0,
            ctrl = (mask and 4) != 0,
        )
    }

    private companion object {
        // ESC [ 2 0 1 ~
        val PASTE_END_SEQ = intArrayOf(0x1B, '['.code, '2'.code, '0'.code, '1'.code, '~'.code)
    }
}
