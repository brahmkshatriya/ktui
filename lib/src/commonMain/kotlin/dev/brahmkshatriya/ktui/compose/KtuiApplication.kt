package dev.brahmkshatriya.ktui.compose

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import dev.brahmkshatriya.ktui.input.TuiEvent
import dev.brahmkshatriya.ktui.input.TuiKey
import dev.brahmkshatriya.ktui.input.TuiMouseButton
import dev.brahmkshatriya.ktui.input.TuiMouseKind
import dev.brahmkshatriya.ktui.input.TuiSize
import dev.brahmkshatriya.ktui.render.AnsiDiffRenderer
import dev.brahmkshatriya.ktui.render.ScreenBuffer
import dev.brahmkshatriya.ktui.terminal.TerminalBackend
import dev.brahmkshatriya.ktui.terminal.createPlatformTerminalBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

/**
 * Runs a full-screen interactive Compose Runtime TUI application inside the terminal alternate
 * screen buffer with differential ANSI rendering, keyboard/mouse dispatch, and clean restore.
 */
public suspend fun runKtuiApplication(
    backend: TerminalBackend = createPlatformTerminalBackend(),
    fps: Int = 30,
    enableMouse: Boolean = true,
    onGlobalKey: ((TuiEvent.Key) -> Boolean)? = null,
    content: @Composable () -> Unit,
): Unit = coroutineScope {
    val root = KtuiRootNode()
    val focusManager = KtuiFocusManager()
    val diffRenderer = AnsiDiffRenderer()
    var running = true
    var terminalSize by mutableStateOf(backend.size())
    var frameIndex = 0L
    val frameClock = BroadcastFrameClock()
    val recomposer = Recomposer(coroutineContext + frameClock)
    val composition = Composition(KtuiApplier(root), recomposer)

    var snapshotDirty = true
    val observerHandle = Snapshot.registerGlobalWriteObserver {
        snapshotDirty = true
    }

    val exitFn: () -> Unit = { running = false }

    backend.enterRawMode()
    backend.write(
        AnsiDiffRenderer.ALT_SCREEN_ENTER +
            AnsiDiffRenderer.CURSOR_HIDE +
            AnsiDiffRenderer.BRACKETED_PASTE_ENABLE,
    )
    if (enableMouse) backend.write(AnsiDiffRenderer.MOUSE_ENABLE)

    val recomposeJob = launch(frameClock, start = CoroutineStart.UNDISPATCHED) {
        recomposer.runRecomposeAndApplyChanges()
    }

    val frameDelayMs = (1000 / fps.coerceIn(5, 60)).toLong()
    val eventChannel = if (backend.blocksOnPoll) Channel<TuiEvent>(capacity = 64) else null
    val inputReaderJob: Job? = if (eventChannel != null) {
        launch(Dispatchers.IO) {
            while (isActive && running) {
                val ev = backend.pollEvent(frameDelayMs.toInt()) ?: continue
                if (!eventChannel.trySend(ev).isSuccess) {
                    eventChannel.send(ev)
                }
            }
        }
    } else {
        null
    }

    try {
        composition.setContent {
            CompositionLocalProvider(
                LocalTerminalSize provides terminalSize,
                LocalKtuiFocusManager provides focusManager,
                LocalKtuiExit provides exitFn,
            ) {
                content()
            }
        }

        // Flush initial composition before polling input
        Snapshot.sendApplyNotifications()
        yield()
        frameIndex++
        frameClock.sendFrame(frameIndex * 1_000_000L)
        yield()
        renderCurrentFrame(root, terminalSize, diffRenderer, backend)
        snapshotDirty = false

        while (running && isActive) {
            backend.pollResize()?.let { resized ->
                terminalSize = resized
                diffRenderer.invalidate()
                snapshotDirty = true
            }

            val nextEvents = collectPendingEvents(backend, eventChannel, frameDelayMs)
            for (ev in nextEvents) {
                val keepRunning = handleTerminalEvent(
                    ev = ev,
                    root = root,
                    focusManager = focusManager,
                    onGlobalKey = onGlobalKey,
                    onResize = { resized ->
                        terminalSize = resized
                        diffRenderer.invalidate()
                    },
                )
                if (!keepRunning) {
                    running = false
                    break
                }
                // Recompose immediately between events so rapid keystrokes and paste
                // never see stale state closures from the previous frame.
                snapshotDirty = false
                Snapshot.sendApplyNotifications()
                yield()
                frameIndex++
                frameClock.sendFrame(frameIndex * frameDelayMs * 1_000_000L)
                yield()
            }

            if (!running) break

            if (snapshotDirty) {
                snapshotDirty = false
                Snapshot.sendApplyNotifications()
                yield()
            }
            if (nextEvents.isEmpty()) {
                frameIndex++
                frameClock.sendFrame(frameIndex * frameDelayMs * 1_000_000L)
                yield()
            }
            renderCurrentFrame(root, terminalSize, diffRenderer, backend)
        }
    } catch (ce: CancellationException) {
        throw ce
    } finally {
        running = false
        inputReaderJob?.cancel()
        eventChannel?.close()
        observerHandle.dispose()
        composition.dispose()
        recomposer.close()
        recomposeJob.cancelAndJoin()
        if (enableMouse) backend.write(AnsiDiffRenderer.MOUSE_DISABLE)
        backend.write(
            AnsiDiffRenderer.BRACKETED_PASTE_DISABLE +
                AnsiDiffRenderer.CURSOR_SHOW +
                AnsiDiffRenderer.ALT_SCREEN_EXIT,
        )
        backend.exitRawMode()
    }
}

/**
 * Renders a single Compose TUI snapshot directly into a [ScreenBuffer] (useful for tests).
 */
public suspend fun renderKtuiSnapshot(
    size: TuiSize = TuiSize.Default,
    content: @Composable () -> Unit,
): ScreenBuffer = coroutineScope {
    val root = KtuiRootNode()
    val focusManager = KtuiFocusManager()
    val frameClock = BroadcastFrameClock()
    val recomposer = Recomposer(coroutineContext + frameClock)
    val composition = Composition(KtuiApplier(root), recomposer)
    val job = launch(frameClock, start = CoroutineStart.UNDISPATCHED) {
        recomposer.runRecomposeAndApplyChanges()
    }
    try {
        composition.setContent {
            CompositionLocalProvider(
                LocalTerminalSize provides size,
                LocalKtuiFocusManager provides focusManager,
                LocalKtuiExit provides {},
            ) {
                content()
            }
        }
        Snapshot.sendApplyNotifications()
        yield()
        frameClock.sendFrame(1_000_000L)
        yield()
        root.layout(0, 0, size.width, size.height)
        ScreenBuffer(size.width, size.height).also(root::render)
    } finally {
        composition.dispose()
        recomposer.close()
        job.cancelAndJoin()
    }
}

private fun dispatchKeyEvent(
    root: KtuiRootNode,
    focusManager: KtuiFocusManager,
    event: TuiEvent.Key,
    onGlobalKey: ((TuiEvent.Key) -> Boolean)?,
) {
    val activeModal = root.collectModals(root).lastOrNull()
    val searchRoot: KtuiNode = activeModal ?: root

    // 1. Focused node inside active scope
    val focusedPath = focusManager.focusedId?.let { id -> findNodePathByFocusId(searchRoot, id) }
    if (focusedPath != null) {
        for (node in focusedPath.asReversed()) {
            if (node.modifier.onKey?.invoke(event) == true) return
        }
    }

    // 2. Any key handler inside active scope (bottom-up leaf-first)
    if (dispatchKeyTree(searchRoot, event)) return

    // 3. Modal Escape dismissal
    if (activeModal != null && event.key == TuiKey.Escape) {
        activeModal.onDismiss?.invoke()
        return
    }

    // 4. Focus cycling with Tab / Shift+Tab
    if (event.key == TuiKey.Tab || event.key == TuiKey.BackTab) {
        val ids = collectFocusableIds(searchRoot)
        if (ids.isNotEmpty()) {
            focusManager.moveFocus(ids, forward = event.key == TuiKey.Tab)
            return
        }
    }

    // 5. Global key handler (only when no modal is open, or for Ctrl+C)
    if ((activeModal == null || event.isCtrlC) && onGlobalKey?.invoke(event) == true) {
        return
    }
}

private fun handleTerminalEvent(
    ev: TuiEvent,
    root: KtuiRootNode,
    focusManager: KtuiFocusManager,
    onGlobalKey: ((TuiEvent.Key) -> Boolean)?,
    onResize: (TuiSize) -> Unit,
): Boolean = when (ev) {
    is TuiEvent.Resize -> {
        onResize(ev.size)
        true
    }
    is TuiEvent.Key -> {
        if (ev.isCtrlC && onGlobalKey?.invoke(ev) != true) {
            false
        } else {
            dispatchKeyEvent(root, focusManager, ev, onGlobalKey)
            true
        }
    }
    is TuiEvent.Mouse -> {
        dispatchMouseEvent(root, focusManager, ev)
        true
    }
    is TuiEvent.Paste -> {
        dispatchPasteEvent(root, focusManager, ev)
        true
    }
}

private suspend fun collectPendingEvents(
    backend: TerminalBackend,
    eventChannel: Channel<TuiEvent>?,
    frameDelayMs: Long,
): List<TuiEvent> {
    if (eventChannel == null) {
        val single = backend.pollEvent(frameDelayMs.toInt()) ?: return emptyList()
        return listOf(single)
    }
    val first = withTimeoutOrNull(frameDelayMs.milliseconds) { eventChannel.receive() } ?: return emptyList()
    val batch = mutableListOf(first)
    while (batch.size < 32) {
        val extra = eventChannel.tryReceive().getOrNull() ?: break
        batch += extra
    }
    return batch
}

private fun dispatchPasteEvent(
    root: KtuiRootNode,
    focusManager: KtuiFocusManager,
    event: TuiEvent.Paste,
) {
    val activeModal = root.collectModals(root).lastOrNull()
    val searchRoot: KtuiNode = activeModal ?: root
    val focusedPath = focusManager.focusedId?.let { id -> findNodePathByFocusId(searchRoot, id) }
    if (focusedPath != null) {
        for (node in focusedPath.asReversed()) {
            if (node.modifier.onPaste?.invoke(event) == true) return
        }
    }
    dispatchPasteTree(searchRoot, event)
}

private fun dispatchPasteTree(node: KtuiNode, event: TuiEvent.Paste): Boolean {
    for (child in node.children.asReversed()) {
        if (child is KtuiModalNode) continue
        if (dispatchPasteTree(child, event)) return true
    }
    return node.modifier.onPaste?.invoke(event) == true
}

private fun renderCurrentFrame(
    root: KtuiRootNode,
    size: TuiSize,
    diffRenderer: AnsiDiffRenderer,
    backend: TerminalBackend,
) {
    val w = size.width.coerceAtLeast(1)
    val h = size.height.coerceAtLeast(1)
    root.layout(0, 0, w, h)
    val buffer = ScreenBuffer(w, h)
    root.render(buffer)
    val diff = diffRenderer.render(buffer)
    if (diff.isNotEmpty()) {
        backend.write(diff)
    }
}

private fun dispatchKeyTree(node: KtuiNode, event: TuiEvent.Key): Boolean {
    for (child in node.children.asReversed()) {
        if (child is KtuiModalNode) continue
        if (dispatchKeyTree(child, event)) return true
    }
    return node.modifier.onKey?.invoke(event) == true
}

private fun dispatchMouseEvent(
    root: KtuiRootNode,
    focusManager: KtuiFocusManager,
    event: TuiEvent.Mouse,
) {
    val activeModal = root.collectModals(root).lastOrNull()
    val scope: KtuiNode = activeModal ?: root
    val hitPath = hitTest(scope, event.x, event.y)
    if (hitPath.isEmpty()) {
        if (activeModal != null && event.kind == TuiMouseKind.Press && event.button == TuiMouseButton.Left) {
            activeModal.onDismiss?.invoke()
        }
        return
    }
    if (event.kind == TuiMouseKind.Press && event.button == TuiMouseButton.Left) {
        val focusTarget = hitPath.asReversed().firstOrNull { it.modifier.focusId != null && it.modifier.focusEnabled }
        focusTarget?.modifier?.focusId?.let(focusManager::requestFocus)
    }
    for (node in hitPath.asReversed()) {
        if (node.modifier.onMouse?.invoke(event) == true) return
        if (event.kind == TuiMouseKind.Press && event.button == TuiMouseButton.Left) {
            val click = node.modifier.onClick
            if (click != null) {
                click()
                return
            }
        }
    }
}

private fun hitTest(node: KtuiNode, x: Int, y: Int): List<KtuiNode> {
    if (!node.containsPoint(x, y)) return emptyList()
    for (child in node.children.asReversed()) {
        if (child is KtuiModalNode) continue
        val childHit = hitTest(child, x, y)
        if (childHit.isNotEmpty()) return listOf(node) + childHit
    }
    return listOf(node)
}

private fun findNodePathByFocusId(node: KtuiNode, id: String): List<KtuiNode>? {
    if (node.modifier.focusId == id && node.modifier.focusEnabled) return listOf(node)
    for (child in node.children) {
        if (child is KtuiModalNode) continue
        val found = findNodePathByFocusId(child, id)
        if (found != null) return listOf(node) + found
    }
    return null
}

private fun collectFocusableIds(node: KtuiNode, out: MutableList<String> = mutableListOf()): List<String> {
    val fid = node.modifier.focusId
    if (fid != null && node.modifier.focusEnabled) out += fid
    for (child in node.children) {
        if (child is KtuiModalNode) continue
        collectFocusableIds(child, out)
    }
    return out
}
