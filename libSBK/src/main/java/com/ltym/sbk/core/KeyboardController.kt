package com.ltym.sbk.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 键盘状态机 + PIN 缓冲门面。
 */
class KeyboardController(
    config: SecureKeyboardConfig = SecureKeyboardConfig.Default,
) {
    var config: SecureKeyboardConfig = config
        private set

    /** 每个 SecureField target 独立会话，切换输入框互不影响 */
    private val sessions = mutableMapOf<Any, PinSession>()
    private var displayByTarget by mutableStateOf<Map<Any, String>>(emptyMap())

    private val random = SecureRandom()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val submitting = AtomicBoolean(false)

    private var listener: SecureKeyboardListener? = null
    private var inputTimeoutRunnable: Runnable? = null
    private var lockTimeoutRunnable: Runnable? = null
    private var confirmErrorCount = 0
    private var completeEmitted = false

    /**
     * 关闭后短时间忽略 show，防止「完成」按下后同一触摸穿透到 SecureField 又把键盘打开。
     */
    private var suppressShowUntilElapsed = 0L

    var visible by mutableStateOf(false)
        private set

    var mode by mutableStateOf(KeyboardMode.Number)
        private set

    var isUpper by mutableStateOf(false)
        private set

    /** 当前活跃 target 的展示文案 */
    var displayText by mutableStateOf("")
        private set

    /** 始终为掩码，便于对照 */
    var maskText by mutableStateOf("")
        private set

    var pinLengthState by mutableIntStateOf(0)
        private set

    var numberRows by mutableStateOf(KeyLayouts.numberRows)
        private set

    var letterRows by mutableStateOf(KeyLayouts.letterRows)
        private set

    var symbolRows by mutableStateOf(KeyLayouts.symbolRows)
        private set

    var activeTargetId by mutableStateOf<Any?>(null)
        private set

    var inputState by mutableStateOf(KeyboardInputState.Idle)
        private set

    var showPlaintext by mutableStateOf(config.showPlaintext)

    /** 窗口被遮挡时由 UI 层上报 */
    var windowObscured by mutableStateOf(false)
        private set

    var lockedReason by mutableStateOf<String?>(null)
        private set

    fun updateConfig(newConfig: SecureKeyboardConfig) {
        config = newConfig
        sessions.values.forEach { it.updateMaxLength(newConfig.maxLength) }
        showPlaintext = newConfig.showPlaintext
        refreshAllDisplays()
        syncDisplay()
    }

    fun setListener(listener: SecureKeyboardListener?) {
        this.listener = listener
    }

    /** 指定 target 的展示文案（掩码或明文），供 SecureField 使用 */
    fun displayTextFor(targetId: Any): String = displayByTarget[targetId].orEmpty()

    fun pinLengthFor(targetId: Any): Int = sessions[targetId]?.length() ?: 0

    /** 为指定 target 设置最大长度（如 PIN 方框个数），会截断超长内容 */
    fun setTargetMaxLength(targetId: Any, maxLen: Int) {
        val capped = maxLen.coerceIn(1, 64)
        sessionFor(targetId).updateMaxLength(capped)
        writeDisplay(targetId)
        if (targetId == activeTargetId) {
            syncDisplay(notify = false)
        }
    }

    fun show(
        targetId: Any,
        initialMode: KeyboardMode = KeyboardMode.Number,
        context: Context? = null,
    ) {
        if (SystemClock.elapsedRealtime() < suppressShowUntilElapsed) {
            return
        }
        if (inputState == KeyboardInputState.Locked && lockedReason != null) {
            // 允许重新 show 解锁（用户主动再次打开）
            unlock()
        }
        // 切换 target 时保留各自缓冲，不互相清空
        sessionFor(targetId)
        activeTargetId = targetId
        completeEmitted = false

        if (config.enableEnvironmentCheck && context != null) {
            val report = EnvironmentDetector.inspect(context)
            if (report.risks.isNotEmpty()) {
                emit(SecureKeyboardEvent.Error(SecureKeyboardError.EnvironmentRisk(report.risks)))
            }
            if (report.isHigh && config.lockOnHighRisk) {
                lock("environment")
                return
            }
        }

        windowObscured = false
        // 仅打开时打乱当前面板；输入过程中绝不重排
        applyInitialMode(
            initialMode,
            shuffle = config.shuffleOnShow && panelShuffleEnabled(initialMode),
        )
        syncDisplay()
        visible = true
        setState(KeyboardInputState.Visible)
        bumpInputTimeout()
        scheduleLockTimeout()
    }

    fun dismiss() {
        suppressShowFor(SHOW_SUPPRESS_MS)
        cancelTimers()
        windowObscured = false
        visible = false
        if (config.clearOnDismiss) {
            clearActivePin(notify = true)
        }
        if (inputState != KeyboardInputState.Locked) {
            setState(KeyboardInputState.Idle)
        }
    }

    /**
     * Header「完成」：只收起键盘，**保留**已输入内容（不 takePin / 不 clear）。
     * 提交请显式调用 [confirm] / [getPin] / [takePin]。
     */
    fun onDonePressed() {
        if (!visible) return
        suppressShowFor(SHOW_SUPPRESS_MS)
        windowObscured = false
        visible = false
        cancelTimers()
        if (inputState != KeyboardInputState.Locked) {
            setState(KeyboardInputState.Idle)
        }
    }

    private fun suppressShowFor(ms: Long) {
        suppressShowUntilElapsed = SystemClock.elapsedRealtime() + ms
    }

    fun hideKeyboard() = dismiss()

    /** App 进后台 */
    fun onAppBackground() {
        if (config.hideOnBackground && visible) {
            visible = false
        }
        if (config.clearOnBackground) {
            clearAllPins(notify = true)
        }
        if (inputState != KeyboardInputState.Locked) {
            setState(KeyboardInputState.Idle)
        }
        cancelTimers()
    }

    fun getPin(targetId: Any? = activeTargetId): String {
        if (!guardSensitiveOp()) return ""
        val id = targetId ?: return ""
        return sessionFor(id).getPin()
    }

    fun takePin(targetId: Any? = activeTargetId): String {
        if (!guardSensitiveOp()) return ""
        val id = targetId ?: return ""
        val pin = sessionFor(id).takePin()
        writeDisplay(id)
        if (id == activeTargetId) syncDisplay()
        if (config.shuffleOnComplete) reshuffleAllVisible()
        return pin
    }

    /** 清空指定 target；为 null 时清空全部 */
    fun clearPin(targetId: Any? = null) {
        if (targetId == null) {
            clearAllPins(notify = true)
        } else {
            clearTargetPin(targetId, notify = true)
        }
    }

    fun getPinLength(targetId: Any? = activeTargetId): Int {
        val id = targetId ?: return 0
        return sessions[id]?.length() ?: 0
    }

    fun togglePlaintext(show: Boolean) {
        showPlaintext = show
        syncDisplay()
    }

    fun reportWindowObscured(obscured: Boolean) {
        windowObscured = obscured
    }

    fun unlock() {
        lockedReason = null
        confirmErrorCount = 0
        completeEmitted = false
        setState(if (visible) KeyboardInputState.Visible else KeyboardInputState.Idle)
    }

    /**
     * 确认输入：校验最小长度后回调 [SecureKeyboardEvent.Completed]，并 takePin。
     * @param forceDismiss 为 true 时即使校验失败也会收起键盘（用于「完成」键）。
     */
    fun confirm(forceDismiss: Boolean = false): Boolean {
        if (inputState == KeyboardInputState.Locked) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.Locked))
            if (forceDismiss) dismiss()
            return false
        }
        if (!guardSensitiveOp()) {
            if (forceDismiss) dismiss()
            return false
        }
        if (!submitting.compareAndSet(false, true)) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.DuplicateSubmit))
            if (forceDismiss) dismiss()
            return false
        }
        try {
            if (completeEmitted) {
                emit(SecureKeyboardEvent.Error(SecureKeyboardError.DuplicateSubmit))
                if (forceDismiss) dismiss()
                return false
            }
            val session = activeSession() ?: run {
                if (forceDismiss) dismiss()
                return false
            }
            val len = session.length()
            if (len < config.minLength) {
                confirmErrorCount++
                emit(
                    SecureKeyboardEvent.Error(
                        SecureKeyboardError.TooShort(config.minLength, len),
                    ),
                )
                maybeLockByErrors()
                if (forceDismiss) dismiss()
                return false
            }
            val pin = session.takePin()
            syncDisplay()
            completeEmitted = true
            setState(KeyboardInputState.Completed)
            emit(SecureKeyboardEvent.Completed(pin))
            if (config.shuffleOnComplete) reshuffleAllVisible()
            visible = false
            setState(KeyboardInputState.Idle)
            cancelTimers()
            windowObscured = false
            return true
        } finally {
            submitting.set(false)
        }
    }

    fun onKey(action: KeyAction) {
        if (inputState == KeyboardInputState.Locked || !visible) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.Locked))
            return
        }
        if (config.blockWhenObscured && windowObscured) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.Obscured))
            return
        }
        val session = activeSession() ?: return
        bumpInputTimeout()

        when (action) {
            is KeyAction.CharKey -> {
                val ch = when {
                    action.code == 32 -> ' '
                    action.label.length == 1 && action.label[0].isLetter() -> {
                        if (isUpper) action.label[0].uppercaseChar()
                        else action.label[0].lowercaseChar()
                    }
                    else -> action.code.toChar()
                }
                if (!session.append(ch)) {
                    emit(SecureKeyboardEvent.Error(SecureKeyboardError.TooLong(config.maxLength)))
                }
                syncDisplay()
                if (config.shuffleOnEachKey) reshuffleCurrentMode()
            }
            KeyAction.Delete -> {
                session.delete()
                syncDisplay()
                if (config.shuffleOnEachKey) reshuffleCurrentMode()
            }
            KeyAction.Shift -> {
                if (mode == KeyboardMode.Letter) {
                    isUpper = !isUpper
                }
            }
            KeyAction.ModeNumberLetter -> {
                when (mode) {
                    KeyboardMode.Number ->
                        showLetter(shuffle = panelShuffleEnabled(KeyboardMode.Letter))
                    KeyboardMode.Letter, KeyboardMode.Symbol ->
                        showNumber(shuffle = panelShuffleEnabled(KeyboardMode.Number))
                }
            }
            KeyAction.ModeLetterSymbol -> {
                when (mode) {
                    KeyboardMode.Letter ->
                        showSymbol(shuffle = panelShuffleEnabled(KeyboardMode.Symbol))
                    KeyboardMode.Symbol ->
                        showLetter(shuffle = panelShuffleEnabled(KeyboardMode.Letter))
                    KeyboardMode.Number -> Unit
                }
            }
        }
    }

    private fun applyInitialMode(initialMode: KeyboardMode, shuffle: Boolean) {
        when (initialMode) {
            KeyboardMode.Number -> showNumber(shuffle = shuffle)
            KeyboardMode.Letter -> showLetter(shuffle = shuffle)
            KeyboardMode.Symbol -> showSymbol(shuffle = shuffle)
        }
    }

    private fun panelShuffleEnabled(panel: KeyboardMode): Boolean = when (panel) {
        KeyboardMode.Number -> config.shuffleDigits || config.shuffleFunctionKeys
        KeyboardMode.Letter -> config.shuffleLetters || config.shuffleFunctionKeys
        KeyboardMode.Symbol -> config.shuffleSymbols || config.shuffleFunctionKeys
    }

    /** 仅切换/打开面板时可能 shuffle；敲字符不会调用。 */
    private fun showNumber(shuffle: Boolean) {
        mode = KeyboardMode.Number
        isUpper = false
        if (shuffle) {
            numberRows = shuffleFor(KeyboardMode.Number)
        }
    }

    private fun showLetter(shuffle: Boolean) {
        mode = KeyboardMode.Letter
        isUpper = false
        if (shuffle) {
            letterRows = shuffleFor(KeyboardMode.Letter)
        }
    }

    private fun showSymbol(shuffle: Boolean) {
        mode = KeyboardMode.Symbol
        if (shuffle) {
            symbolRows = shuffleFor(KeyboardMode.Symbol)
        }
    }

    private fun reshuffleAllVisible() {
        if (config.shuffleDigits || config.shuffleFunctionKeys) {
            numberRows = shuffleFor(KeyboardMode.Number)
        }
        if (config.shuffleLetters || config.shuffleFunctionKeys) {
            letterRows = shuffleFor(KeyboardMode.Letter)
        }
        if (config.shuffleSymbols || config.shuffleFunctionKeys) {
            symbolRows = shuffleFor(KeyboardMode.Symbol)
        }
    }

    private fun reshuffleCurrentMode() {
        when (mode) {
            KeyboardMode.Number -> if (config.shuffleDigits || config.shuffleFunctionKeys) {
                numberRows = shuffleFor(KeyboardMode.Number)
            }
            KeyboardMode.Letter -> if (config.shuffleLetters || config.shuffleFunctionKeys) {
                letterRows = shuffleFor(KeyboardMode.Letter)
            }
            KeyboardMode.Symbol -> if (config.shuffleSymbols || config.shuffleFunctionKeys) {
                symbolRows = shuffleFor(KeyboardMode.Symbol)
            }
        }
    }

    private fun shuffleFor(panel: KeyboardMode): List<List<KeySpec>> {
        val template = when (panel) {
            KeyboardMode.Number -> KeyLayouts.numberRows
            KeyboardMode.Letter -> KeyLayouts.letterRows
            KeyboardMode.Symbol -> KeyLayouts.symbolRows
        }
        val shuffleChars = when (panel) {
            KeyboardMode.Number -> config.shuffleDigits
            KeyboardMode.Letter -> config.shuffleLetters
            KeyboardMode.Symbol -> config.shuffleSymbols
        } || config.shuffleFunctionKeys

        return shuffleKeyboardRows(
            template = template,
            shuffleCharacters = shuffleChars,
            shuffleFunctionKeys = config.shuffleFunctionKeys,
            characterFilter = when (panel) {
                KeyboardMode.Number -> ::isDigitKey
                KeyboardMode.Letter -> ::isLetterKey
                KeyboardMode.Symbol -> { _ -> true }
            },
            random = random,
        )
    }

    companion object {
        private const val SHOW_SUPPRESS_MS = 450L
    }

    private fun guardSensitiveOp(): Boolean {
        if (inputState == KeyboardInputState.Locked) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.Locked))
            return false
        }
        if (config.blockWhenObscured && windowObscured) {
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.Obscured))
            return false
        }
        return true
    }

    private fun maybeLockByErrors() {
        val max = config.maxConfirmErrors
        if (max > 0 && confirmErrorCount >= max) {
            lock("max_errors")
        }
    }

    private fun lock(reason: String) {
        lockedReason = reason
        visible = false
        clearAllPins(notify = true)
        setState(KeyboardInputState.Locked)
        cancelTimers()
    }

    private fun setState(state: KeyboardInputState) {
        if (inputState == state) return
        inputState = state
        emit(SecureKeyboardEvent.StateChanged(state))
    }

    private fun sessionFor(targetId: Any): PinSession =
        sessions.getOrPut(targetId) { PinSession(maxLen = config.maxLength) }

    private fun activeSession(): PinSession? =
        activeTargetId?.let { sessionFor(it) }

    private fun writeDisplay(targetId: Any) {
        val session = sessionFor(targetId)
        val text = if (showPlaintext) session.getPin() else session.mask()
        displayByTarget = displayByTarget + (targetId to text)
    }

    private fun refreshAllDisplays() {
        if (sessions.isEmpty()) return
        displayByTarget = sessions.mapValues { (_, session) ->
            if (showPlaintext) session.getPin() else session.mask()
        }
    }

    private fun clearTargetPin(targetId: Any, notify: Boolean) {
        sessions[targetId]?.clear()
        writeDisplay(targetId)
        if (targetId == activeTargetId) {
            syncDisplay(notify)
        } else if (notify) {
            emit(
                SecureKeyboardEvent.ContentChanged(
                    sessions[targetId]?.length() ?: 0,
                    displayByTarget[targetId].orEmpty(),
                ),
            )
        }
    }

    private fun clearActivePin(notify: Boolean) {
        val id = activeTargetId ?: return
        clearTargetPin(id, notify)
    }

    private fun clearAllPins(notify: Boolean) {
        sessions.keys.toList().forEach { id ->
            sessions[id]?.clear()
            writeDisplay(id)
        }
        syncDisplay(notify)
    }

    private fun syncDisplay(notify: Boolean = true) {
        val session = activeSession()
        pinLengthState = session?.length() ?: 0
        maskText = session?.mask().orEmpty()
        displayText = when {
            session == null -> ""
            showPlaintext -> session.getPin()
            else -> maskText
        }
        activeTargetId?.let { writeDisplay(it) }
        if (notify) {
            emit(SecureKeyboardEvent.ContentChanged(pinLengthState, displayText))
        }
    }

    private fun emit(event: SecureKeyboardEvent) {
        listener?.onEvent(event)
    }

    private fun bumpInputTimeout() {
        inputTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        val timeout = config.inputTimeoutMs
        if (timeout <= 0L) return
        val r = Runnable {
            clearActivePin(notify = true)
            emit(SecureKeyboardEvent.Error(SecureKeyboardError.TooShort(config.minLength, 0)))
        }
        inputTimeoutRunnable = r
        mainHandler.postDelayed(r, timeout)
    }

    private fun scheduleLockTimeout() {
        lockTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        val timeout = config.lockAfterTimeoutMs
        if (timeout <= 0L) return
        val r = Runnable { lock("idle_timeout") }
        lockTimeoutRunnable = r
        mainHandler.postDelayed(r, timeout)
    }

    private fun cancelTimers() {
        inputTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        lockTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        inputTimeoutRunnable = null
        lockTimeoutRunnable = null
    }
}
