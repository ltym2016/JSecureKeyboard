package com.ltym.sbk.compose

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 键盘显示期间对 Activity Window 加 FLAG_SECURE；
 * 关闭时仅清除「本次会话新加」的 flag，保留业务侧原有设置。
 * 同窗内嵌方案不再操作独立 Dialog Window。
 */
@Composable
internal fun SecureFlagEffect(enabled: Boolean) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val tracker = remember { SecureFlagTracker() }

    DisposableEffect(enabled) {
        if (enabled) {
            tracker.apply(activity?.window)
            clearClipboard(context)
        }
        onDispose {
            if (enabled) {
                tracker.clear(activity?.window)
                clearClipboard(context)
            }
        }
    }
}

internal fun clearClipboard(context: Context) {
    try {
        val cm = context.applicationContext
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cm.clearPrimaryClip()
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    } catch (_: Exception) {
        // ignore
    }
}

private class SecureFlagTracker {
    private var applied = false
    private var activitySecureBefore = false

    fun apply(activityWindow: Window?) {
        if (!applied) {
            activitySecureBefore = hasSecure(activityWindow)
            applied = true
        }
        addSecure(activityWindow)
    }

    fun clear(activityWindow: Window?) {
        if (!applied) return
        try {
            if (!activitySecureBefore) {
                clearSecure(activityWindow)
            }
        } finally {
            applied = false
            activitySecureBefore = false
        }
    }

    private fun hasSecure(window: Window?): Boolean {
        if (window == null) return false
        return window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    }

    private fun addSecure(window: Window?) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun clearSecure(window: Window?) {
        window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

internal fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
