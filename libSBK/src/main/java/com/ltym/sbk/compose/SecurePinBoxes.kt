package com.ltym.sbk.compose

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ltym.sbk.core.KeyboardController
import com.ltym.sbk.core.KeyboardMode
import kotlinx.coroutines.delay

private const val MIN_BOX_COUNT = 4
private const val MAX_BOX_COUNT = 8

/**
 * 分格式 PIN / 验证码输入框，与安全键盘成套使用。
 *
 * - [boxCount]：方框个数，范围 [[MIN_BOX_COUNT], [MAX_BOX_COUNT]]
 * - 样式通过 [SecurePinBoxStyle] / [SecurePinBoxDefaults] 高度自定义
 * - 填满时可回调 [onCompleted]
 */
@Composable
fun SecurePinBoxes(
    controller: KeyboardController,
    targetId: Any,
    boxCount: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    initialMode: KeyboardMode = KeyboardMode.Number,
    label: String? = null,
    style: SecurePinBoxStyle = SecurePinBoxDefaults.style(),
    labelContent: (@Composable () -> Unit)? = null,
    /** 完全自定义单个格子；为 null 时使用默认方框 */
    cellContent: (@Composable SecurePinBoxCellScope.() -> Unit)? = null,
    onCompleted: ((length: Int) -> Unit)? = null,
) {
    val count = boxCount.coerceIn(MIN_BOX_COUNT, MAX_BOX_COUNT)
    val context = LocalContext.current
    val softKeyboard = LocalSoftwareKeyboardController.current
    val active = controller.activeTargetId == targetId
    val selected = enabled && controller.visible && active
    val displayText = controller.displayTextFor(targetId)
    val length = controller.pinLengthFor(targetId).coerceAtMost(count)
    val focusIndex = when {
        !selected -> -1
        length >= count -> count - 1
        else -> length
    }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    LaunchedEffect(targetId, count) {
        controller.setTargetMaxLength(targetId, count)
    }

    LaunchedEffect(length, count, selected) {
        if (selected && length >= count) {
            onCompleted?.invoke(length)
        }
    }

    LaunchedEffect(selected) {
        if (selected) {
            delay(IME_ENTER_MS.toLong())
            bringIntoViewRequester.bringIntoView()
        }
    }

    val openKeyboard = {
        if (enabled) {
            softKeyboard?.hide()
            controller.setTargetMaxLength(targetId, count)
            controller.show(targetId, initialMode, context)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(style.labelSpacing),
        horizontalAlignment = style.horizontalAlignment,
    ) {
        when {
            labelContent != null -> labelContent()
            !label.isNullOrEmpty() -> {
                Text(
                    text = label,
                    style = style.labelTextStyle,
                    color = style.labelColor,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { }
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = openKeyboard,
                ),
            horizontalArrangement = style.rowArrangement,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { index ->
                val filled = index < length
                val focused = index == focusIndex
                val char = displayText.getOrNull(index)?.toString().orEmpty()
                val cellScope = SecurePinBoxCellScope(
                    index = index,
                    char = char,
                    filled = filled,
                    focused = focused,
                    selected = selected,
                    enabled = enabled,
                    style = style,
                )
                if (cellContent != null) {
                    cellScope.cellContent()
                } else {
                    DefaultPinBoxCell(cellScope)
                }
            }
        }
    }
}

class SecurePinBoxCellScope internal constructor(
    val index: Int,
    val char: String,
    val filled: Boolean,
    val focused: Boolean,
    val selected: Boolean,
    val enabled: Boolean,
    val style: SecurePinBoxStyle,
)

@Composable
private fun DefaultPinBoxCell(scope: SecurePinBoxCellScope) {
    val style = scope.style
    val borderColor = when {
        !scope.enabled -> style.disabledBorderColor
        scope.focused -> style.focusedBorderColor
        scope.filled -> style.filledBorderColor
        else -> style.borderColor
    }
    val borderWidth = when {
        scope.focused -> style.focusedBorderWidth
        scope.filled -> style.filledBorderWidth
        else -> style.borderWidth
    }
    val containerColor = when {
        !scope.enabled -> style.disabledContainerColor
        scope.focused -> style.focusedContainerColor
        scope.filled -> style.filledContainerColor
        else -> style.containerColor
    }

    Box(
        modifier = Modifier
            .size(width = style.boxWidth, height = style.boxHeight)
            .clip(style.shape)
            .background(containerColor)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, style.shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            scope.char.isNotEmpty() -> {
                Text(
                    text = scope.char,
                    style = style.textStyle,
                    color = if (scope.enabled) style.textColor else style.disabledTextColor,
                )
            }
            scope.focused && style.showCursor -> {
                val cursorAlpha by rememberInfiniteTransition(label = "pin_box_cursor")
                    .animateFloat(
                        initialValue = 1f,
                        targetValue = 0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(530),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "alpha",
                    )
                Box(
                    modifier = Modifier
                        .width(style.cursorWidth)
                        .height(style.cursorHeight)
                        .alpha(cursorAlpha)
                        .background(style.cursorColor),
                )
            }
        }
    }
}

data class SecurePinBoxStyle(
    val boxWidth: Dp = 48.dp,
    val boxHeight: Dp = 48.dp,
    val shape: Shape = RoundedCornerShape(8.dp),
    val horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    val rowArrangement: Arrangement.Horizontal = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    val borderWidth: Dp = 0.dp,
    val focusedBorderWidth: Dp = 1.5.dp,
    val filledBorderWidth: Dp = 0.dp,
    val borderColor: Color = Color.Transparent,
    val focusedBorderColor: Color = Color(0xFF2E7D32),
    val filledBorderColor: Color = Color.Transparent,
    val disabledBorderColor: Color = Color(0xFFBDBDBD).copy(alpha = 0.4f),
    val containerColor: Color = Color(0xFFF2F2F2),
    val focusedContainerColor: Color = Color(0xFFF2F2F2),
    val filledContainerColor: Color = Color(0xFFF2F2F2),
    val disabledContainerColor: Color = Color(0xFFF5F5F5),
    val textStyle: TextStyle = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    val textColor: Color = Color(0xFF212121),
    val disabledTextColor: Color = Color(0xFF9E9E9E),
    val labelSpacing: Dp = 8.dp,
    val labelTextStyle: TextStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    val labelColor: Color = Color(0xFF757575),
    val showCursor: Boolean = false,
    val cursorColor: Color = Color(0xFF2E7D32),
    val cursorWidth: Dp = 1.5.dp,
    val cursorHeight: Dp = 18.dp,
)

object SecurePinBoxDefaults {
    const val MinCount: Int = MIN_BOX_COUNT
    const val MaxCount: Int = MAX_BOX_COUNT

    @Composable
    fun style(fromMaterial: Boolean = true): SecurePinBoxStyle {
        if (!fromMaterial) return SecurePinBoxStyle()
        val scheme = MaterialTheme.colorScheme
        return SecurePinBoxStyle(
            focusedBorderColor = scheme.primary,
            containerColor = scheme.surfaceVariant.copy(alpha = 0.45f),
            focusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.45f),
            filledContainerColor = scheme.surfaceVariant.copy(alpha = 0.45f),
            disabledContainerColor = scheme.surfaceVariant.copy(alpha = 0.3f),
            textColor = scheme.onSurface,
            disabledTextColor = scheme.onSurface.copy(alpha = 0.38f),
            labelColor = scheme.onSurfaceVariant,
            labelTextStyle = MaterialTheme.typography.bodySmall,
            textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
            cursorColor = scheme.primary,
        )
    }
}
