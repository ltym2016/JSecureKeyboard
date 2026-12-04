package com.ltym.sbk.compose

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ltym.sbk.core.KeyboardController
import com.ltym.sbk.core.KeyboardMode
import kotlinx.coroutines.delay

/**
 * SDK 专用安全输入框（非系统 TextField），与安全键盘成套使用。
 *
 * 支持 [SecureFieldStyle] 与 leading/trailing/label 槽位高度自定义。
 */
@Composable
fun SecureField(
    modifier: Modifier = Modifier,
    controller: KeyboardController,
    targetId: Any,
    initialMode: KeyboardMode = KeyboardMode.Number,
    enabled: Boolean = true,
    hint: String = "请输入",
    label: String? = null,
    style: SecureFieldStyle = SecureFieldDefaults.style(),
    labelContent: (@Composable () -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** 完全自定义内容区；为 null 时使用默认掩码 + 光标 */
    content: (@Composable SecureFieldContentScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    val softKeyboard = LocalSoftwareKeyboardController.current
    val active = controller.activeTargetId == targetId
    val selected = enabled && controller.visible && active
    // 按 target 独立展示；切换其它输入框不会清空本框
    val displayText = controller.displayTextFor(targetId)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    LaunchedEffect(selected) {
        if (selected) {
            // 等 Overlay 键盘占位完成后再滚入，避免仍被挡住
            delay(IME_ENTER_MS.toLong())
            bringIntoViewRequester.bringIntoView()
        }
    }

    val openKeyboard = {
        if (enabled) {
            softKeyboard?.hide()
            controller.show(targetId, initialMode, context)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(style.labelSpacing),
    ) {
        when {
            labelContent != null -> labelContent()
            !label.isNullOrEmpty() -> {
                Text(
                    text = label,
                    style = style.labelTextStyle,
                    color = style.labelColor,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(style.minHeight)
                .clip(style.shape)
                .border(
                    width = if (selected) style.focusedBorderWidth else style.borderWidth,
                    color = when {
                        !enabled -> style.disabledBorderColor
                        selected -> style.focusedBorderColor
                        else -> style.borderColor
                    },
                    shape = style.shape,
                )
                .background(
                    when {
                        !enabled -> style.disabledContainerColor
                        selected -> style.focusedContainerColor
                        else -> style.containerColor
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = openKeyboard,
                )
                .clearAndSetSemantics { }
                .padding(style.contentPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides style.iconTint,
                    ) {
                        leading()
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    val scope = remember(displayText, selected, hint, style, enabled) {
                        SecureFieldContentScope(
                            displayText = displayText,
                            selected = selected,
                            hint = hint,
                            style = style,
                            enabled = enabled,
                        )
                    }
                    if (content != null) {
                        scope.content()
                    } else {
                        DefaultSecureFieldContent(scope)
                    }
                }
                if (trailing != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides style.iconTint,
                    ) {
                        trailing()
                    }
                }
            }
        }
    }
}

class SecureFieldContentScope internal constructor(
    val displayText: String,
    val selected: Boolean,
    val hint: String,
    val style: SecureFieldStyle,
    val enabled: Boolean,
)

@Composable
private fun DefaultSecureFieldContent(scope: SecureFieldContentScope) {
    val cursorAlpha by rememberInfiniteTransition(label = "secure_field_cursor")
        .animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(530),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "alpha",
        )

    val scrollState = rememberScrollState()
    LaunchedEffect(scope.displayText) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    // hint：仅在无内容时显示（获焦也不消失）；有输入后才隐藏
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (scope.displayText.isEmpty()) {
            Text(
                text = scope.hint,
                style = scope.style.hintTextStyle,
                color = scope.style.hintColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (scope.displayText.isNotEmpty()) {
                Text(
                    text = scope.displayText,
                    style = scope.style.textStyle,
                    color = if (scope.enabled) {
                        scope.style.textColor
                    } else {
                        scope.style.disabledTextColor
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
            if (scope.selected && scope.style.showCursor) {
                Box(
                    modifier = Modifier
                        .padding(start = if (scope.displayText.isEmpty()) 0.dp else 2.dp)
                        .width(scope.style.cursorWidth)
                        .height(scope.style.cursorHeight)
                        .alpha(cursorAlpha)
                        .background(scope.style.cursorColor),
                )
            }
        }
    }
}

data class SecureFieldStyle(
    val minHeight: Dp = 48.dp,
    val shape: Shape = RoundedCornerShape(8.dp),
    val borderWidth: Dp = 1.dp,
    val focusedBorderWidth: Dp = 1.5.dp,
    val borderColor: Color = Color(0xFFBDBDBD),
    val focusedBorderColor: Color = Color(0xFF3F51B5),
    val disabledBorderColor: Color = Color(0xFFBDBDBD).copy(alpha = 0.4f),
    val containerColor: Color = Color.White,
    val focusedContainerColor: Color = Color.White,
    val disabledContainerColor: Color = Color(0xFFF5F5F5),
    val contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    val labelSpacing: Dp = 6.dp,
    val labelTextStyle: TextStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    val labelColor: Color = Color(0xFF757575),
    val textStyle: TextStyle = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    ),
    val textColor: Color = Color(0xFF212121),
    val disabledTextColor: Color = Color(0xFF9E9E9E),
    val hintTextStyle: TextStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    val hintColor: Color = Color(0xFF9E9E9E),
    val showCursor: Boolean = true,
    val cursorColor: Color = Color(0xFF3F51B5),
    val cursorWidth: Dp = 1.5.dp,
    val cursorHeight: Dp = 18.dp,
    val iconTint: Color = Color(0xFF757575),
)

object SecureFieldDefaults {
    @Composable
    fun style(
        fromMaterial: Boolean = true,
    ): SecureFieldStyle {
        if (!fromMaterial) return SecureFieldStyle()
        val scheme = MaterialTheme.colorScheme
        return SecureFieldStyle(
            borderColor = scheme.outline,
            focusedBorderColor = scheme.primary,
            disabledBorderColor = scheme.outline.copy(alpha = 0.4f),
            containerColor = scheme.surface,
            focusedContainerColor = scheme.surface,
            disabledContainerColor = scheme.surfaceVariant.copy(alpha = 0.5f),
            labelColor = scheme.onSurfaceVariant,
            textColor = scheme.onSurface,
            disabledTextColor = scheme.onSurface.copy(alpha = 0.38f),
            hintColor = scheme.onSurfaceVariant.copy(alpha = 0.7f),
            cursorColor = scheme.primary,
            iconTint = scheme.onSurfaceVariant,
            labelTextStyle = MaterialTheme.typography.bodySmall,
            textStyle = MaterialTheme.typography.bodyLarge,
            hintTextStyle = MaterialTheme.typography.bodyLarge,
            cursorHeight = 18.dp,
        )
    }
}
