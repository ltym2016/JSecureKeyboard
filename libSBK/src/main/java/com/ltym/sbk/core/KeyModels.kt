package com.ltym.sbk.core

/** 按键语义（UI 与 core 共用） */
sealed class KeyAction {
    data class CharKey(val code: Int, val label: String) : KeyAction()
    data object Delete : KeyAction()
    data object Shift : KeyAction()
    data object ModeNumberLetter : KeyAction()
    data object ModeLetterSymbol : KeyAction()
}

enum class KeyIcon {
    DeleteNumber,
    DeleteWord,
    ShiftDefault,
    ShiftSelected,
}

enum class KeyEdge {
    Left,
    Right,
}

enum class KeyboardMode {
    Number,
    Letter,
    Symbol,
}

data class KeySpec(
    val action: KeyAction,
    val widthPercent: Float,
    val gapStartPercent: Float = 1f,
    val repeatable: Boolean = false,
    val icon: KeyIcon? = null,
    val edge: KeyEdge? = null,
    /** 模式键等固定文案；字符键优先用 action.label */
    val displayLabel: String? = null,
)

fun KeySpec.resolvedLabel(isUpper: Boolean): String {
    return when (val a = action) {
        is KeyAction.CharKey -> {
            if (displayLabel != null) {
                displayLabel
            } else if (a.code == 32) {
                "空格"
            } else {
                val raw = a.label
                if (raw.length == 1 && raw[0].isLetter()) {
                    if (isUpper) raw.uppercase() else raw.lowercase()
                } else {
                    raw
                }
            }
        }
        KeyAction.ModeNumberLetter -> displayLabel ?: "123"
        KeyAction.ModeLetterSymbol -> displayLabel ?: "#+="
        KeyAction.Delete, KeyAction.Shift -> displayLabel.orEmpty()
    }
}

fun KeySpec.resolvedIcon(isUpper: Boolean): KeyIcon? {
    return when (action) {
        KeyAction.Shift -> if (isUpper) KeyIcon.ShiftSelected else KeyIcon.ShiftDefault
        else -> icon
    }
}

fun KeySpec.resolvedChar(isUpper: Boolean): Char? {
    val a = action
    if (a !is KeyAction.CharKey) return null
    var code = a.code
    if (a.label.length == 1 && a.label[0].isLetter()) {
        code = if (isUpper) a.label[0].uppercaseChar().code else a.label[0].lowercaseChar().code
    }
    return code.toChar()
}
