package com.ltym.sbk.compose

import android.os.Build
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import com.ltym.sbk.core.KeyboardController

/** 接近系统 IME 的弹出时长 */
private const val IME_ENTER_MS = 280
/** 接近系统 IME 的收起时长 */
private const val IME_EXIT_MS = 250

/**
 * 同窗内嵌底部安全键盘（非 Dialog）。
 * 弹出 / 收起使用自下而上滑动动画，观感接近系统软键盘。
 */
@Composable
fun SecureKeyboardHost(
    controller: KeyboardController,
    modifier: Modifier = Modifier,
    dismissOnTouchOutside: Boolean = true,
) {
    val visible = controller.visible
    val animVisible = remember {
        MutableTransitionState(false)
    }
    animVisible.targetState = visible

    val isAnimatingOrShown = animVisible.currentState || animVisible.targetState

    SecureFlagEffect(enabled = visible && controller.config.enableFlagSecure)
    HardenHostView()

    BackHandler(enabled = visible) {
        controller.dismiss()
    }

    // 完全隐藏且无动画时不占位，避免拦截下层点击
    if (!isAnimatingOrShown) return

    ProvideSecureKeyboardTheme(controller.config.theme) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .focusProperties { canFocus = false }
                .zIndex(1f),
        ) {
            // 上方遮罩区：随键盘淡入淡出；仅目标可见时可点关闭
            AnimatedVisibility(
                visibleState = animVisible,
                enter = fadeIn(animationSpec = tween(IME_ENTER_MS, easing = LinearOutSlowInEasing)),
                exit = fadeOut(animationSpec = tween(IME_EXIT_MS, easing = FastOutLinearInEasing)),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (dismissOnTouchOutside) {
                    val dismiss = rememberUpdatedState { controller.dismiss() }
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = false }
                            .pointerInput(Unit) {
                                detectTapGestures(onPress = { dismiss.value.invoke() })
                            },
                    )
                } else {
                    Spacer(modifier = Modifier.fillMaxSize())
                }
            }

            AnimatedVisibility(
                visibleState = animVisible,
                enter = slideInVertically(
                    animationSpec = tween(IME_ENTER_MS, easing = LinearOutSlowInEasing),
                    initialOffsetY = { fullHeight -> fullHeight },
                ),
                exit = slideOutVertically(
                    animationSpec = tween(IME_EXIT_MS, easing = FastOutLinearInEasing),
                    targetOffsetY = { fullHeight -> fullHeight },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics { },
            ) {
                SecureKeyboardPanel(
                    mode = controller.mode,
                    isUpper = controller.isUpper,
                    numberRows = controller.numberRows,
                    letterRows = controller.letterRows,
                    symbolRows = controller.symbolRows,
                    onKey = { controller.onKey(it) },
                    onDone = { controller.onDonePressed() },
                    rootModifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun SecureKeyboardOverlay(
    controller: KeyboardController,
    modifier: Modifier = Modifier,
    dismissOnTouchOutside: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()
        SecureKeyboardHost(
            controller = controller,
            dismissOnTouchOutside = dismissOnTouchOutside,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun HardenHostView() {
    val view = LocalView.current
    DisposableEffect(view) {
        val previousA11y = view.importantForAccessibility
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        onDispose {
            view.importantForAccessibility = previousA11y
        }
    }
}
