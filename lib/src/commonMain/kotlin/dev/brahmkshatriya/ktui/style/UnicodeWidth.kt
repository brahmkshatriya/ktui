package dev.brahmkshatriya.ktui.style

/**
 * Terminal column-width utilities (East Asian wide chars, emoji, combining marks).
 */
public object UnicodeWidth {
    public fun codePointWidth(cp: Int): Int {
        if (cp == 0 || cp < 0x20 || (cp in 0x7F..0x9F)) return 0
        if (isCombiningMark(cp)) return 0
        return if (isWideCodePoint(cp)) 2 else 1
    }

    public fun stringWidth(text: String): Int {
        var width = 0
        var i = 0
        while (i < text.length) {
            val cp = codePointAt(text, i)
            width += codePointWidth(cp)
            i += if (cp > 0xFFFF) 2 else 1
        }
        return width
    }

    public fun truncate(text: String, maxWidth: Int, ellipsis: String = "…"): String {
        if (maxWidth <= 0) return ""
        if (stringWidth(text) <= maxWidth) return text
        val ellipsisWidth = stringWidth(ellipsis)
        if (ellipsisWidth >= maxWidth) {
            return takeByWidth(text, maxWidth)
        }
        return takeByWidth(text, maxWidth - ellipsisWidth) + ellipsis
    }

    public fun takeByWidth(text: String, maxWidth: Int): String {
        if (maxWidth <= 0) return ""
        val sb = StringBuilder()
        var width = 0
        var i = 0
        while (i < text.length) {
            val cp = codePointAt(text, i)
            val cw = codePointWidth(cp)
            if (width + cw > maxWidth) break
            val step = if (cp > 0xFFFF) 2 else 1
            sb.append(text, i, i + step)
            width += cw
            i += step
        }
        return sb.toString()
    }

    public fun wrap(text: String, maxWidth: Int): List<String> {
        if (maxWidth <= 0) return emptyList()
        if (text.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        for (rawLine in text.split('\n')) {
            if (rawLine.isEmpty()) {
                lines += ""
                continue
            }
            wrapParagraph(rawLine, maxWidth, lines)
        }
        return lines
    }

    public fun codePointAt(text: String, index: Int): Int {
        val high = text[index]
        if (high.isHighSurrogate() && index + 1 < text.length) {
            val low = text[index + 1]
            if (low.isLowSurrogate()) {
                return 0x10000 + ((high.code - 0xD800) shl 10) + (low.code - 0xDC00)
            }
        }
        return high.code
    }

    private fun wrapParagraph(paragraph: String, maxWidth: Int, out: MutableList<String>) {
        var current = StringBuilder()
        var currentWidth = 0
        val words = paragraph.split(' ')
        for (word in words) {
            val wordWidth = stringWidth(word)
            if (currentWidth == 0) {
                if (wordWidth <= maxWidth) {
                    current.append(word)
                    currentWidth = wordWidth
                } else {
                    appendHardWrapped(word, maxWidth, out)
                }
            } else if (currentWidth + 1 + wordWidth <= maxWidth) {
                current.append(' ').append(word)
                currentWidth += 1 + wordWidth
            } else {
                out += current.toString()
                current = StringBuilder()
                currentWidth = 0
                if (wordWidth <= maxWidth) {
                    current.append(word)
                    currentWidth = wordWidth
                } else {
                    appendHardWrapped(word, maxWidth, out)
                }
            }
        }
        if (currentWidth > 0) {
            out += current.toString()
        }
    }

    private fun appendHardWrapped(word: String, maxWidth: Int, out: MutableList<String>) {
        var line = StringBuilder()
        var width = 0
        var i = 0
        while (i < word.length) {
            val cp = codePointAt(word, i)
            val cw = codePointWidth(cp).coerceAtLeast(1)
            val step = if (cp > 0xFFFF) 2 else 1
            if (width + cw > maxWidth && width > 0) {
                out += line.toString()
                line = StringBuilder()
                width = 0
            }
            line.append(word, i, i + step)
            width += cw
            i += step
        }
        if (line.isNotEmpty()) out += line.toString()
    }

    private fun isCombiningMark(cp: Int): Boolean =
        cp in 0x0300..0x036F ||
            cp in 0x1AB0..0x1AFF ||
            cp in 0x1DC0..0x1DFF ||
            cp in 0x20D0..0x20FF ||
            cp in 0xFE20..0xFE2F ||
            cp == 0x200D ||
            cp in 0xFE00..0xFE0F

    private fun isWideCodePoint(cp: Int): Boolean =
        cp in 0x1100..0x115F ||
            cp in 0x2329..0x232A ||
            cp in 0x2E80..0x303E ||
            cp in 0x3040..0xA4CF ||
            cp in 0xAC00..0xD7A3 ||
            cp in 0xF900..0xFAFF ||
            cp in 0xFE10..0xFE19 ||
            cp in 0xFE30..0xFE6F ||
            cp in 0xFF00..0xFF60 ||
            cp in 0xFFE0..0xFFE6 ||
            cp in 0x1F300..0x1FAFF ||
            cp in 0x20000..0x2FFFD ||
            cp in 0x30000..0x3FFFD
}
