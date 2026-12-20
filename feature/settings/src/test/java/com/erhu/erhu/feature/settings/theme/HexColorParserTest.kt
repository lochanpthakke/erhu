package com.erhu.erhu.feature.settings.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexColorParserTest {
    @Test
    fun parsesStandardAndShorthandHexFormats() {
        assertEquals(0xFF00BCD4.toInt(), parseHexColorOrNull("#00BCD4"))
        assertEquals(0xFF00BCD4.toInt(), parseHexColorOrNull("00bcd4"))
        assertEquals(0xFF00BCD4.toInt(), parseHexColorOrNull("  #00bcd4  "))
        assertEquals(0xFF00AAFF.toInt(), parseHexColorOrNull("#0AF"))
        assertEquals(0xFF00AAFF.toInt(), parseHexColorOrNull("0af"))
        assertEquals(0xFF112233.toInt(), parseHexColorOrNull("#80112233"))
        assertEquals(0xFF112233.toInt(), parseHexColorOrNull("AA112233"))
    }

    @Test
    fun returnsNullForInvalidInputs() {
        assertNull(parseHexColorOrNull(""))
        assertNull(parseHexColorOrNull("#"))
        assertNull(parseHexColorOrNull("#12"))
        assertNull(parseHexColorOrNull("#12345"))
        assertNull(parseHexColorOrNull("#GGGGGG"))
        assertNull(parseHexColorOrNull("not-a-color"))
    }
}
