package dev.brahmkshatriya.ktui.input

/**
 * Terminal viewport dimensions in character cells.
 */
public data class TuiSize(
    public val width: Int,
    public val height: Int,
) {
    public companion object {
        public val Default: TuiSize = TuiSize(width = 80, height = 24)
    }
}

/**
 * Logical terminal key value.
 */
public sealed interface TuiKey {
    public data class Character(public val char: Char) : TuiKey
    public data object Enter : TuiKey
    public data object Escape : TuiKey
    public data object Backspace : TuiKey
    public data object Tab : TuiKey
    public data object BackTab : TuiKey
    public data object Up : TuiKey
    public data object Down : TuiKey
    public data object Left : TuiKey
    public data object Right : TuiKey
    public data object Home : TuiKey
    public data object End : TuiKey
    public data object PageUp : TuiKey
    public data object PageDown : TuiKey
    public data object Insert : TuiKey
    public data object Delete : TuiKey
    public data class Function(public val number: Int) : TuiKey
}

/**
 * Modifier flags accompanying a keyboard or mouse event.
 */
public data class TuiModifiers(
    public val ctrl: Boolean = false,
    public val alt: Boolean = false,
    public val shift: Boolean = false,
) {
    public companion object {
        public val None: TuiModifiers = TuiModifiers()
    }
}

public enum class TuiMouseButton {
    Left,
    Middle,
    Right,
    WheelUp,
    WheelDown,
    None,
}

public enum class TuiMouseKind {
    Press,
    Release,
    Drag,
    Move,
}

/**
 * Normalized terminal input event.
 */
public sealed interface TuiEvent {
    public data class Key(
        public val key: TuiKey,
        public val modifiers: TuiModifiers = TuiModifiers.None,
    ) : TuiEvent {
        public val isCtrlC: Boolean
            get() = modifiers.ctrl && (key as? TuiKey.Character)?.char?.lowercaseChar() == 'c'
    }

    public data class Mouse(
        public val x: Int,
        public val y: Int,
        public val button: TuiMouseButton,
        public val kind: TuiMouseKind,
        public val modifiers: TuiModifiers = TuiModifiers.None,
    ) : TuiEvent

    public data class Resize(
        public val size: TuiSize,
    ) : TuiEvent

    public data class Paste(
        public val text: String,
    ) : TuiEvent
}
