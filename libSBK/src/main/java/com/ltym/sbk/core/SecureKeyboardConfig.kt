package com.ltym.sbk.core

/**
 * SDK 统一安全与行为配置。
 */
data class SecureKeyboardConfig(
    val minLength: Int = 0,
    val maxLength: Int = PinSession.MAX_PIN_LEN,
    /** 打开时是否乱序 */
    val shuffleOnShow: Boolean = true,
    /** 确认/takePin 完成后是否重排 */
    val shuffleOnComplete: Boolean = false,
    /** 每次按键后是否重排 */
    val shuffleOnEachKey: Boolean = false,
    /** 数字键乱序 */
    val shuffleDigits: Boolean = true,
    /** 字母键乱序 */
    val shuffleLetters: Boolean = false,
    /** 符号键乱序 */
    val shuffleSymbols: Boolean = false,
    /** true=功能键位置也参与随机；false=仅字符键乱序、功能键固定 */
    val shuffleFunctionKeys: Boolean = false,
    /** 关闭键盘时清空输入 */
    /** 点遮罩/返回关闭时是否清空当前 target；「完成」本身不清空 */
    val clearOnDismiss: Boolean = false,
    /** App 进后台时隐藏键盘 */
    val hideOnBackground: Boolean = true,
    /** App 进后台时清空输入 */
    val clearOnBackground: Boolean = true,
    /** 无操作超时自动清空，0=关闭（毫秒） */
    val inputTimeoutMs: Long = 0L,
    /** 超时后锁定键盘直至重新 show，0=关闭 */
    val lockAfterTimeoutMs: Long = 0L,
    /** 连续确认失败（长度不足等）达到上限后锁定，0=关闭 */
    val maxConfirmErrors: Int = 0,
    /** UI 默认显示明文（仍建议业务用 getPin；字段展示用） */
    val showPlaintext: Boolean = false,
    /** 启用 FLAG_SECURE */
    val enableFlagSecure: Boolean = true,
    /** 遮挡时禁止 get/take/confirm */
    val blockWhenObscured: Boolean = true,
    /** 打开时跑环境启发式检测 */
    val enableEnvironmentCheck: Boolean = false,
    /** 发现高风险时是否直接锁定键盘 */
    val lockOnHighRisk: Boolean = false,
    val theme: SecureKeyboardTheme = SecureKeyboardTheme.Default,
) {
    init {
        require(minLength >= 0) { "minLength >= 0" }
        require(maxLength in 1..64) { "maxLength in 1..64" }
        require(minLength <= maxLength) { "minLength <= maxLength" }
    }

    companion object {
        val Default = SecureKeyboardConfig()
    }
}

/**
 * 可配置主题（颜色/圆角/键高/字号）。
 */
data class SecureKeyboardTheme(
    val panelBackground: Long = 0xFF7D7D7DL,
    val keyBackground: Long = 0xFF474749L,
    val keyPressed: Long = 0xFF868683L,
    val keyText: Long = 0xFFFFFFFFL,
    val headerTitle: Long = 0xFFBFBFBFL,
    val headerDone: Long = 0xFFFFFFFFL,
    val keyHeightDp: Float = 48f,
    val keyIconDp: Float = 24f,
    val functionTextSp: Float = 15f,
    val verticalGapDp: Float = 4f,
    /** 导航条 / 导航区之上的额外底边距（导航 inset 已单独处理） */
    val bottomPaddingDp: Float = 8f,
    val numberCornerDp: Float = 4f,
    val letterCornerDp: Float = 5f,
    val numberTextSp: Float = 22f,
    val letterTextSp: Float = 16f,
    val headerTextSp: Float = 15f,
) {
    companion object {
        val Default = SecureKeyboardTheme()
    }
}

enum class KeyboardInputState {
    Idle,
    Visible,
    Locked,
    Completed,
}

sealed class SecureKeyboardError {
    data class TooShort(val min: Int, val actual: Int) : SecureKeyboardError()
    data class TooLong(val max: Int) : SecureKeyboardError()
    data object Obscured : SecureKeyboardError()
    data object Locked : SecureKeyboardError()
    data class EnvironmentRisk(val risks: List<String>) : SecureKeyboardError()
    data object DuplicateSubmit : SecureKeyboardError()
}

fun interface SecureKeyboardListener {
    fun onEvent(event: SecureKeyboardEvent)
}

sealed class SecureKeyboardEvent {
    data class ContentChanged(val length: Int, val displayText: String) : SecureKeyboardEvent()
    data class StateChanged(val state: KeyboardInputState) : SecureKeyboardEvent()
    data class Completed(val pin: String) : SecureKeyboardEvent()
    data class Error(val error: SecureKeyboardError) : SecureKeyboardEvent()
}
