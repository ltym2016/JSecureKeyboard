package com.ltym.sbk.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSessionTest {
    @Test
    fun appendAndGetPin_roundTrip() {
        val session = PinSession()
        "1234".forEach { assertTrue(session.append(it)) }
        assertEquals(4, session.length())
        assertEquals("••••", session.mask())
        assertEquals("1234", session.getPin())
    }

    @Test
    fun takePin_clearsBuffer() {
        val session = PinSession()
        "ab".forEach { session.append(it) }
        assertEquals("ab", session.takePin())
        assertEquals(0, session.length())
        assertEquals("", session.getPin())
    }

    @Test
    fun maxLength_ignoredBeyond() {
        val session = PinSession(maxLen = 16)
        repeat(20) { session.append('9') }
        assertEquals(16, session.length())
        assertFalse(session.append('0'))
    }

    @Test
    fun delete_works() {
        val session = PinSession()
        "12".forEach { session.append(it) }
        session.delete()
        assertEquals("1", session.getPin())
    }

    @Test
    fun shuffle_keepsTenDigits() {
        val shuffled = shuffleNumberRows()
        val digits = shuffled.flatten()
            .mapNotNull { (it.action as? KeyAction.CharKey)?.code }
            .filter { it in '0'.code..'9'.code }
            .sorted()
        assertEquals((0..9).map { ('0'.code + it) }, digits)
        val lastRow = shuffled.last()
        assertTrue(lastRow[0].action is KeyAction.ModeNumberLetter)
        assertTrue(lastRow[2].action is KeyAction.Delete)
    }

    @Test
    fun shuffleLetters_keepsFunctionKeysAndSpace() {
        val shuffled = shuffleKeyboardRows(
            template = KeyLayouts.letterRows,
            shuffleCharacters = true,
            shuffleFunctionKeys = false,
            characterFilter = ::isLetterKey,
        )
        val flat = shuffled.flatten()
        assertTrue(flat.any { it.action is KeyAction.Shift })
        assertTrue(flat.any { it.action is KeyAction.Delete })
        assertTrue(flat.any { it.action is KeyAction.ModeNumberLetter })
        // 空格槽位固定在底行中间
        val space = shuffled.last()[1]
        assertTrue(space.action is KeyAction.CharKey && (space.action as KeyAction.CharKey).code == 32)
    }
}
