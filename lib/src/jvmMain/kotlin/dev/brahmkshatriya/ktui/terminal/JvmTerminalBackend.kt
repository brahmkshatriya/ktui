package dev.brahmkshatriya.ktui.terminal

import dev.brahmkshatriya.ktui.input.AnsiInputParser
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiSize
import java.io.BufferedReader
import java.io.InputStreamReader

public actual fun createPlatformTerminalBackend(): TerminalBackend = JvmTerminalBackend()

internal class JvmTerminalBackend : TerminalBackend {
    private val parser = AnsiInputParser()
    private val queuedEvents = ArrayDeque<TuiEvent>()
    private val reader = BufferedReader(InputStreamReader(System.`in`))

    override val isInteractive: Boolean
        get() = System.console() != null

    override val supportsColor: Boolean
        get() = isInteractive && System.getenv("NO_COLOR").isNullOrEmpty() && System.getenv("TERM") != "dumb"

    override fun size(): TuiSize {
        val cols = System.getenv("COLUMNS")?.toIntOrNull()?.takeIf { it > 0 } ?: TuiSize.Default.width
        val rows = System.getenv("LINES")?.toIntOrNull()?.takeIf { it > 0 } ?: TuiSize.Default.height
        return TuiSize(cols, rows)
    }

    override fun enterRawMode() = Unit
    override fun exitRawMode() = Unit

    override fun write(text: String) {
        System.out.print(text)
        System.out.flush()
    }

    override fun writeErr(text: String) {
        System.err.print(text)
        System.err.flush()
    }

    override fun pollResize(): TuiSize? = null

    override fun pollEvent(timeoutMs: Int): TuiEvent? {
        if (queuedEvents.isNotEmpty()) return queuedEvents.removeFirst()
        val available = System.`in`.available()
        if (available <= 0) {
            if (timeoutMs > 0) Thread.sleep(timeoutMs.coerceAtMost(50).toLong())
            return parser.flushPendingEscape()
        }
        val buf = ByteArray(available.coerceAtMost(128))
        val n = System.`in`.read(buf)
        if (n <= 0) return parser.flushPendingEscape()
        for (ev in parser.feed(buf, n)) queuedEvents.addLast(ev)
        return queuedEvents.removeFirstOrNull()
    }

    override fun readLine(prompt: String?, secret: Boolean): String? {
        if (!prompt.isNullOrEmpty()) write(prompt)
        val console = System.console()
        if (secret && console != null) {
            return console.readPassword()?.concatToString()
        }
        return reader.readLine()
    }
}
