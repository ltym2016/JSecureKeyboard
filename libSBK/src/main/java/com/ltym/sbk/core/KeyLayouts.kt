package com.ltym.sbk.core

object KeyLayouts {
    val numberRows: List<List<KeySpec>> = listOf(
        listOf(
            KeySpec(KeyAction.CharKey(49, "1"), 32f),
            KeySpec(KeyAction.CharKey(50, "2"), 32f),
            KeySpec(KeyAction.CharKey(51, "3"), 32f),
        ),
        listOf(
            KeySpec(KeyAction.CharKey(52, "4"), 32f),
            KeySpec(KeyAction.CharKey(53, "5"), 32f),
            KeySpec(KeyAction.CharKey(54, "6"), 32f),
        ),
        listOf(
            KeySpec(KeyAction.CharKey(55, "7"), 32f),
            KeySpec(KeyAction.CharKey(56, "8"), 32f),
            KeySpec(KeyAction.CharKey(57, "9"), 32f),
        ),
        listOf(
            KeySpec(
                KeyAction.ModeNumberLetter,
                32f,
                displayLabel = "ABC",
            ),
            KeySpec(KeyAction.CharKey(48, "0"), 32f),
            KeySpec(
                KeyAction.Delete,
                32f,
                repeatable = true,
                icon = KeyIcon.DeleteNumber,
            ),
        ),
    )

    val letterRows: List<List<KeySpec>> = listOf(
        "qwertyuiop".mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                8.9f,
                edge = when (i) {
                    0 -> KeyEdge.Left
                    9 -> KeyEdge.Right
                    else -> null
                },
            )
        },
        "asdfghjkl".mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                9f,
                gapStartPercent = if (i == 0) 5.5f else 1f,
                edge = when (i) {
                    0 -> KeyEdge.Left
                    8 -> KeyEdge.Right
                    else -> null
                },
            )
        },
        listOf(
            KeySpec(KeyAction.Shift, 13f, icon = KeyIcon.ShiftDefault),
            *("zxcvbnm".mapIndexed { i, c ->
                KeySpec(
                    KeyAction.CharKey(c.code, c.toString()),
                    9f,
                    gapStartPercent = if (i == 0) 2f else 1f,
                )
            }.toTypedArray()),
            KeySpec(
                KeyAction.Delete,
                13f,
                gapStartPercent = 2f,
                repeatable = true,
                icon = KeyIcon.DeleteWord,
            ),
        ),
        listOf(
            KeySpec(
                KeyAction.ModeNumberLetter,
                19f,
                displayLabel = "123",
            ),
            KeySpec(
                KeyAction.CharKey(32, " "),
                58f,
                repeatable = true,
                displayLabel = "空格",
            ),
            KeySpec(
                KeyAction.ModeLetterSymbol,
                19f,
                edge = KeyEdge.Right,
                displayLabel = "#+=",
            ),
        ),
    )

    val symbolRows: List<List<KeySpec>> = listOf(
        listOf('!', '@', '#', '$', '%', '^', '&', '*', '(', ')').mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                9f,
                edge = when (i) {
                    0 -> KeyEdge.Left
                    9 -> KeyEdge.Right
                    else -> null
                },
            )
        },
        listOf('\'', '"', '=', '_', ':', ';', '?', '~', '|', '·').mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(if (c == '·') 183 else c.code, c.toString()),
                9f,
                edge = when (i) {
                    0 -> KeyEdge.Left
                    9 -> KeyEdge.Right
                    else -> null
                },
            )
        },
        listOf(
            KeySpec(KeyAction.CharKey(43, "+"), 9f, gapStartPercent = 3.5f),
            KeySpec(KeyAction.CharKey(45, "-"), 9f),
            KeySpec(KeyAction.CharKey(92, "\\"), 9f),
            KeySpec(KeyAction.CharKey(47, "/"), 9f),
            KeySpec(KeyAction.CharKey(91, "["), 9f),
            KeySpec(KeyAction.CharKey(93, "]"), 9f),
            KeySpec(KeyAction.CharKey(123, "{"), 9f),
            KeySpec(KeyAction.CharKey(125, "}"), 9f),
            KeySpec(
                KeyAction.Delete,
                13f,
                gapStartPercent = 3.5f,
                repeatable = true,
                icon = KeyIcon.DeleteWord,
            ),
        ),
        listOf(
            KeySpec(
                KeyAction.ModeNumberLetter,
                13f,
                displayLabel = "123",
            ),
            KeySpec(KeyAction.CharKey(44, ","), 9f, gapStartPercent = 2f),
            KeySpec(KeyAction.CharKey(46, "."), 9f),
            KeySpec(KeyAction.CharKey(60, "<"), 9f),
            KeySpec(KeyAction.CharKey(62, ">"), 9f),
            KeySpec(KeyAction.CharKey(8364, "€"), 9f),
            KeySpec(KeyAction.CharKey(163, "￡"), 9f),
            KeySpec(KeyAction.CharKey(165, "¥"), 9f),
            KeySpec(
                KeyAction.ModeLetterSymbol,
                13f,
                gapStartPercent = 2f,
                edge = KeyEdge.Right,
                displayLabel = "ABC",
            ),
        ),
    )
}
