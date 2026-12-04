package com.ltym.sbk.compose

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import com.ltym.sbk.core.KeyboardController

/**
 * 窗口被遮挡时丢弃触摸，降低点击劫持风险。
 */
class SecureTouchGuardView(context: Context) : FrameLayout(context) {
    private var onObscuredChanged: ((Boolean) -> Unit)? = null

    init {
        filterTouchesWhenObscured = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun setOnObscuredChanged(listener: (Boolean) -> Unit) {
        onObscuredChanged = listener
    }

    override fun onFilterTouchEventForSecurity(event: MotionEvent): Boolean {
        val obscured = isObscured(event)
        onObscuredChanged?.invoke(obscured)
        if (obscured) return false
        return super.onFilterTouchEventForSecurity(event)
    }

    companion object {
        fun isObscured(event: MotionEvent): Boolean {
            val flags = event.flags
            if (flags and MotionEvent.FLAG_WINDOW_IS_OBSCURED != 0) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED != 0
            ) {
                return true
            }
            return false
        }
    }
}

/** 在 Compose 层监听触摸是否被遮挡（不消费事件）。 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.monitorWindowObscured(controller: KeyboardController): Modifier =
    pointerInteropFilter { event ->
        controller.reportWindowObscured(SecureTouchGuardView.isObscured(event))
        false
    }
