@file:OptIn(ExperimentalForeignApi::class)

package dev.brahmkshatriya.ktui.terminal

import dev.brahmkshatriya.ktui.input.TuiSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import platform.posix.BRKINT
import platform.posix.CS8
import platform.posix.ECHO
import platform.posix.ICANON
import platform.posix.ICRNL
import platform.posix.IEXTEN
import platform.posix.INPCK
import platform.posix.ISIG
import platform.posix.ISTRIP
import platform.posix.IXON
import platform.posix.OPOST
import platform.posix.POLLIN
import platform.posix.STDIN_FILENO
import platform.posix.TIOCGWINSZ
import platform.posix.VMIN
import platform.posix.VTIME
import platform.posix.ioctl
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.termios
import platform.posix.winsize

internal actual fun posixConfigureRawTermios(raw: termios) {
    raw.c_iflag = raw.c_iflag and (BRKINT or ICRNL or INPCK or ISTRIP or IXON).toULong().inv()
    raw.c_oflag = raw.c_oflag and OPOST.toULong().inv()
    raw.c_cflag = raw.c_cflag or CS8.toULong()
    raw.c_lflag = raw.c_lflag and (ECHO or ICANON or IEXTEN or ISIG).toULong().inv()
    raw.c_cc[VMIN] = 0u
    raw.c_cc[VTIME] = 0u
}

internal actual fun posixDisableEchoTermios(t: termios) {
    t.c_lflag = t.c_lflag and ECHO.toULong().inv()
}

internal actual fun posixQueryTerminalSize(fd: Int): TuiSize? = memScoped {
    val ws = alloc<winsize>()
    if (ioctl(fd, TIOCGWINSZ.toULong(), ws.ptr) == 0) {
        val cols = ws.ws_col.toInt()
        val rows = ws.ws_row.toInt()
        if (cols > 0 && rows > 0) return@memScoped TuiSize(cols, rows)
    }
    null
}

internal actual fun posixPollStdin(timeoutMs: Int): Boolean = memScoped {
    val pfd = alloc<pollfd>()
    pfd.fd = STDIN_FILENO
    pfd.events = POLLIN.toShort()
    pfd.revents = 0
    val rc = poll(pfd.ptr, 1u, timeoutMs)
    rc > 0 && (pfd.revents.toInt() and POLLIN) != 0
}
