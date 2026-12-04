package com.ltym.sbk.core

import java.security.SecureRandom

/**
 * PIN 影子缓冲：明文不进 UI，只进会话映射缓冲。
 * 会话映射加密是应用层混淆，不是商用密码机级别。
 */
class PinSession(
    maxLen: Int = MAX_PIN_LEN,
    private val sessionKeyLen: Int = SESSION_KEY_LEN,
) {
    private var maxLen: Int = maxLen.coerceIn(1, 64)
    private var sessionKey = ByteArray(sessionKeyLen)
    private var pinBuffer = CharArray(this.maxLen)
    private var pinLength = 0
    private val random = SecureRandom()

    init {
        renewSessionKey()
    }

    fun updateMaxLength(newMax: Int) {
        val capped = newMax.coerceIn(1, 64)
        if (capped == maxLen) return
        val oldPlain = getPin()
        maxLen = capped
        pinBuffer = CharArray(maxLen)
        sessionKey = ByteArray(sessionKeyLen)
        pinLength = 0
        renewSessionKey()
        oldPlain.take(maxLen).forEach { append(it) }
    }

    private fun mapEncrypt(plain: Char, index: Int): Char {
        val key = sessionKey[index % sessionKeyLen].toInt() and 0xFF
        val pos = (index * 0x5B + 0x1F) and 0xFF
        return (plain.code xor key xor pos).toChar()
    }

    fun append(c: Char): Boolean {
        if (pinLength >= maxLen) return false
        pinBuffer[pinLength] = mapEncrypt(c, pinLength)
        pinLength++
        return true
    }

    fun delete() {
        if (pinLength <= 0) return
        pinLength--
        pinBuffer[pinLength] = '\u0000'
    }

    fun getPin(): String {
        if (pinLength <= 0) return ""
        val plain = CharArray(pinLength)
        try {
            for (i in 0 until pinLength) {
                plain[i] = mapEncrypt(pinBuffer[i], i)
            }
            return String(plain)
        } finally {
            plain.fill('\u0000')
        }
    }

    fun takePin(): String = getPin().also { clear() }

    fun clear() {
        pinBuffer.fill('\u0000')
        pinLength = 0
        sessionKey.fill(0)
        renewSessionKey()
    }

    fun length(): Int = pinLength

    fun maxLength(): Int = maxLen

    fun mask(): String = MASK.toString().repeat(pinLength)

    private fun renewSessionKey() {
        random.nextBytes(sessionKey)
    }

    companion object {
        const val MAX_PIN_LEN = 16
        const val SESSION_KEY_LEN = 32
        const val MASK = '•'
    }
}
