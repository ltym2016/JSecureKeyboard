package com.ltym.sbk.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.io.File

/**
 * 运行环境启发式检测（可绕过，仅作风险提示/策略输入）。
 */
object EnvironmentDetector {

    data class Report(
        val risks: List<String>,
        val level: RiskLevel,
    ) {
        val isHigh: Boolean get() = level == RiskLevel.High
    }

    enum class RiskLevel { None, Low, Medium, High }

    fun inspect(context: Context): Report {
        val risks = mutableListOf<String>()

        if (isDebuggerAttached()) risks += "debugger"
        if (isDebuggable(context)) risks += "debuggable"
        if (isEmulator()) risks += "emulator"
        if (isRootedHeuristic()) risks += "root"
        if (hasHookTraces()) risks += "hook_trace"

        val level = when {
            risks.any { it == "hook_trace" || it == "root" } -> RiskLevel.High
            risks.any { it == "debugger" || it == "emulator" } -> RiskLevel.Medium
            risks.isNotEmpty() -> RiskLevel.Low
            else -> RiskLevel.None
        }
        return Report(risks, level)
    }

    fun verifySigningCertSha256(
        context: Context,
        expectedSha256Hex: String,
    ): Boolean {
        return try {
            val actual = signingCertSha256(context) ?: return false
            actual.equals(expectedSha256Hex, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun signingCertSha256(context: Context): String? {
        return try {
            val pm = context.packageManager
            val packageName = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val sig = signatures?.firstOrNull() ?: return null
            val md = java.security.MessageDigest.getInstance("SHA-256")
            md.update(sig.toByteArray())
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun isDebuggerAttached(): Boolean =
        Debug.isDebuggerConnected() || Debug.waitingForDebugger()

    private fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun isEmulator(): Boolean {
        val fp = Build.FINGERPRINT
        val model = Build.MODEL
        val product = Build.PRODUCT
        val manufacturer = Build.MANUFACTURER
        val brand = Build.BRAND
        val device = Build.DEVICE
        return fp.startsWith("generic") ||
            fp.contains("emulator") ||
            model.contains("Emulator", true) ||
            model.contains("Android SDK", true) ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            manufacturer.contains("Genymotion", true) ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            "google_sdk" == product
    }

    private fun isRootedHeuristic(): Boolean {
        val paths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/app/Superuser.apk",
            "/system/app/SuperSU.apk",
            "/data/local/tmp/su",
        )
        if (paths.any { File(it).exists() }) return true
        return try {
            Runtime.getRuntime().exec(arrayOf("which", "su")).inputStream.bufferedReader()
                .readLine()?.isNotBlank() == true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasHookTraces(): Boolean {
        val suspicious = listOf(
            "de.robv.android.xposed",
            "com.saurik.substrate",
            "frida",
        )
        return try {
            for (el in Thread.currentThread().stackTrace) {
                val name = el.className.lowercase()
                if (suspicious.any { name.contains(it) }) return true
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
