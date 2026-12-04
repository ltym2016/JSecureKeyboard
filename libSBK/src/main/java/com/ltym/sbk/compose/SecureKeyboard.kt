package com.ltym.sbk.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.ltym.sbk.core.KeyboardController
import com.ltym.sbk.core.KeyboardMode
import com.ltym.sbk.core.SecureKeyboardConfig

/** 创建并在离开组合时清理 PIN；监听进程前后台。 */
@Composable
fun rememberKeyboardController(
    config: SecureKeyboardConfig = SecureKeyboardConfig.Default,
): KeyboardController {
    val controller = remember { KeyboardController(config) }
    DisposableEffect(config) {
        controller.updateConfig(config)
        onDispose { }
    }
    DisposableEffect(controller) {
        val owner = ProcessLifecycleOwner.get()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                controller.onAppBackground()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            controller.clearPin()
            controller.dismiss()
        }
    }
    return controller
}

/**
 * 同窗内嵌底部安全键盘。
 * 建议放在页面 [Box] 底部，或使用 [SecureKeyboardOverlay]。
 */
@Composable
fun SecureKeyboard(
    controller: KeyboardController,
    modifier: Modifier = Modifier,
    dismissOnTouchOutside: Boolean = true,
) {
    SecureKeyboardHost(
        controller = controller,
        modifier = modifier,
        dismissOnTouchOutside = dismissOnTouchOutside,
    )
}

/** 带 Context 的 show，便于环境检测。 */
fun KeyboardController.showSecure(
    targetId: Any,
    initialMode: KeyboardMode = KeyboardMode.Number,
    context: android.content.Context,
) {
    show(targetId, initialMode, context)
}

typealias InitialKeyboardMode = KeyboardMode
