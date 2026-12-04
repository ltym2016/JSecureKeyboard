package com.ltym.sbk.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ltym.sbk.R
import com.ltym.sbk.core.KeyAction
import com.ltym.sbk.core.KeyIcon
import com.ltym.sbk.core.KeySpec
import com.ltym.sbk.core.KeyboardMode
import com.ltym.sbk.core.resolvedIcon
import com.ltym.sbk.core.resolvedLabel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun SecureKeyButton(
    spec: KeySpec,
    mode: KeyboardMode,
    isUpper: Boolean,
    keyWidth: Dp,
    gapStart: Dp,
    onAction: (KeyAction) -> Unit,
) {
    val corner = if (mode == KeyboardMode.Number) {
        SecureKeyboardTokens.NumberCorner
    } else {
        SecureKeyboardTokens.LetterCorner
    }
    val boldNumber = mode == KeyboardMode.Number
    var pressed by remember { mutableStateOf(false) }
    val latestAction by rememberUpdatedState(spec.action)
    val latestOnAction by rememberUpdatedState(onAction)

    Box(
        modifier = Modifier
            .padding(start = gapStart)
            .width(keyWidth)
            .height(SecureKeyboardTokens.KeyHeight)
            .clip(RoundedCornerShape(corner))
            .background(
                if (pressed) SecureKeyboardTokens.KeyPressed
                else SecureKeyboardTokens.KeyBackground,
            )
            .pointerInput(spec.repeatable) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try {
                            latestOnAction(latestAction)
                            if (spec.repeatable) {
                                // 长按连删：必须等松手结束；短按只删一次
                                coroutineScope {
                                    val releaseJob = launch {
                                        tryAwaitRelease()
                                    }
                                    delay(REPEAT_START_DELAY_MS)
                                    while (isActive && releaseJob.isActive) {
                                        latestOnAction(latestAction)
                                        delay(REPEAT_INTERVAL_MS)
                                    }
                                    releaseJob.join()
                                }
                            } else {
                                tryAwaitRelease()
                            }
                        } finally {
                            pressed = false
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val icon = spec.resolvedIcon(isUpper)
        if (icon != null) {
            val res = when (icon) {
                KeyIcon.DeleteNumber -> R.drawable.keyboard_del_default_number
                KeyIcon.DeleteWord -> R.drawable.keyboard_del_word
                KeyIcon.ShiftDefault -> R.drawable.icon_keyboard_capital_default
                KeyIcon.ShiftSelected -> R.drawable.icon_keyboard_capital_selected
            }
            Image(
                painter = painterResource(res),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(SecureKeyboardTokens.KeyIconSize),
            )
        } else {
            val label = when (spec.action) {
                KeyAction.ModeNumberLetter -> spec.displayLabel
                    ?: if (mode == KeyboardMode.Number) "ABC" else "123"
                KeyAction.ModeLetterSymbol -> spec.displayLabel
                    ?: if (mode == KeyboardMode.Symbol) "ABC" else "#+="
                else -> spec.resolvedLabel(isUpper)
            }
            val isFunctionLabel = label.length > 1
            Text(
                text = label,
                color = SecureKeyboardTokens.KeyText,
                fontSize = when {
                    isFunctionLabel -> SecureKeyboardTokens.FunctionTextSize
                    boldNumber -> SecureKeyboardTokens.NumberTextSize
                    else -> SecureKeyboardTokens.LetterTextSize
                },
                fontWeight = when {
                    isFunctionLabel -> FontWeight.Medium
                    boldNumber -> FontWeight.Bold
                    else -> FontWeight.Normal
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private const val REPEAT_START_DELAY_MS = 400L
private const val REPEAT_INTERVAL_MS = 70L
