package dev.brahmkshatriya.ktui.terminal

import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiSize

/**
 * Platform terminal I/O abstraction supporting raw TUI sessions and line-oriented CLI helpers.
 */
public interface TerminalBackend {
    public val isInteractive: Boolean
    public val supportsColor: Boolean
    public val blocksOnPoll: Boolean get() = true

    public fun size(): TuiSize
    public fun enterRawMode()
    public fun exitRawMode()
    public fun write(text: String)
    public fun writeErr(text: String)
    public fun pollEvent(timeoutMs: Int): TuiEvent?
    public fun pollResize(): TuiSize?
    public fun readLine(prompt: String? = null, secret: Boolean = false): String?
    public fun close() {}
}

/**
 * Creates the platform-native [TerminalBackend] for POSIX, Windows, or JVM hosts.
 */
public expect fun createPlatformTerminalBackend(): TerminalBackend

/**
 * In-memory [TerminalBackend] for headless tests and deterministic frame verification.
 */
public class VirtualTerminalBackend(
    initialSize: TuiSize = TuiSize.Default,
    override val isInteractive: Boolean = true,
    override val supportsColor: Boolean = true,
) : TerminalBackend {
    override val blocksOnPoll: Boolean = false
    private var currentSize: TuiSize = initialSize
    private var pendingResize: TuiSize? = null
    private val inputQueue = ArrayDeque<TuiEvent>()
    private val lineQueue = ArrayDeque<String?>()
    private val stdoutBuffer = StringBuilder()
    private val stderrBuffer = StringBuilder()

    public var isRawMode: Boolean = false
        private set

    public fun pushEvent(event: TuiEvent) {
        inputQueue.addLast(event)
    }

    public fun pushLine(line: String?) {
        lineQueue.addLast(line)
    }

    public fun resize(newSize: TuiSize) {
        currentSize = newSize
        pendingResize = newSize
    }

    public fun stdout(): String = stdoutBuffer.toString()
    public fun stderr(): String = stderrBuffer.toString()
    public fun clearOutput() {
        stdoutBuffer.clear()
        stderrBuffer.clear()
    }

    override fun size(): TuiSize = currentSize

    override fun enterRawMode() {
        isRawMode = true
    }

    override fun exitRawMode() {
        isRawMode = false
    }

    override fun write(text: String) {
        stdoutBuffer.append(text)
    }

    override fun writeErr(text: String) {
        stderrBuffer.append(text)
    }

    override fun pollEvent(timeoutMs: Int): TuiEvent? {
        val resize = pollResize()
        if (resize != null) return TuiEvent.Resize(resize)
        return inputQueue.removeFirstOrNull()
    }

    override fun pollResize(): TuiSize? = pendingResize.also { pendingResize = null }

    override fun readLine(prompt: String?, secret: Boolean): String? {
        if (!prompt.isNullOrEmpty()) write(prompt)
        return lineQueue.removeFirstOrNull()
    }
}
