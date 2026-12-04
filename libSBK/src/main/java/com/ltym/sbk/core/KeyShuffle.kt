package com.ltym.sbk.core

import java.security.SecureRandom

/**
 * 使用 SecureRandom 的 Fisher–Yates 打乱键表。
 * 空格键始终不参与乱序，固定在原槽位。
 */
fun shuffleKeyboardRows(
    template: List<List<KeySpec>>,
    shuffleCharacters: Boolean,
    shuffleFunctionKeys: Boolean,
    characterFilter: (KeyAction.CharKey) -> Boolean = { true },
    random: SecureRandom = SecureRandom(),
): List<List<KeySpec>> {
    if (!shuffleCharacters && !shuffleFunctionKeys) return template

    if (shuffleFunctionKeys) {
        return shuffleAllSlotPayloads(template, random) { !isSpaceKey(it) }
    }

    // 仅打乱符合条件的字符键；功能键与空格槽位不动
    val charActions = mutableListOf<KeyAction.CharKey>()
    for (row in template) {
        for (spec in row) {
            val action = spec.action
            if (action is KeyAction.CharKey &&
                !isSpaceKey(action) &&
                characterFilter(action)
            ) {
                charActions += action
            }
        }
    }
    if (charActions.isEmpty()) return template

    val shuffled = charActions.toMutableList()
    fisherYates(shuffled, random)

    var index = 0
    return template.map { row ->
        row.map { spec ->
            val action = spec.action
            if (action is KeyAction.CharKey &&
                !isSpaceKey(action) &&
                characterFilter(action)
            ) {
                val next = shuffled[index++]
                spec.copy(action = next, displayLabel = null)
            } else {
                spec
            }
        }
    }
}

/**
 * 行内可移动键语义随机换位，槽位宽高不变。
 * [movable] 为 false 的键（如空格）保持原位。
 */
private fun shuffleAllSlotPayloads(
    template: List<List<KeySpec>>,
    random: SecureRandom,
    movable: (KeySpec) -> Boolean = { true },
): List<List<KeySpec>> {
    return template.map { row ->
        val movableIndices = row.indices.filter { movable(row[it]) }
        if (movableIndices.size <= 1) return@map row
        val payloads = movableIndices.map { i ->
            val spec = row[i]
            SlotPayload(spec.action, spec.icon, spec.displayLabel, spec.repeatable)
        }.toMutableList()
        fisherYates(payloads, random)
        row.mapIndexed { i, spec ->
            val pos = movableIndices.indexOf(i)
            if (pos < 0) {
                spec
            } else {
                val p = payloads[pos]
                spec.copy(
                    action = p.action,
                    icon = p.icon,
                    displayLabel = p.displayLabel,
                    repeatable = p.repeatable,
                )
            }
        }
    }
}

private data class SlotPayload(
    val action: KeyAction,
    val icon: KeyIcon?,
    val displayLabel: String?,
    val repeatable: Boolean,
)

private fun <T> fisherYates(list: MutableList<T>, random: SecureRandom) {
    for (i in list.lastIndex downTo 1) {
        val j = random.nextInt(i + 1)
        val tmp = list[i]
        list[i] = list[j]
        list[j] = tmp
    }
}

fun isDigitKey(action: KeyAction.CharKey): Boolean =
    action.code in '0'.code..'9'.code

fun isLetterKey(action: KeyAction.CharKey): Boolean =
    action.label.length == 1 && action.label[0].isLetter()

fun isSpaceKey(action: KeyAction.CharKey): Boolean = action.code == 32

fun isSpaceKey(spec: KeySpec): Boolean {
    val action = spec.action
    return action is KeyAction.CharKey && isSpaceKey(action)
}

/** 兼容旧 API */
fun shuffleNumberRows(
    template: List<List<KeySpec>> = KeyLayouts.numberRows,
    random: SecureRandom = SecureRandom(),
): List<List<KeySpec>> = shuffleKeyboardRows(
    template = template,
    shuffleCharacters = true,
    shuffleFunctionKeys = false,
    characterFilter = ::isDigitKey,
    random = random,
)
