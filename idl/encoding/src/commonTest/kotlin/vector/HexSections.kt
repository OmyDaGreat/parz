package xyz.malefic.parz.idl.encoding.vector

import kotlin.test.Test
import kotlin.test.assertEquals

class HexSections {
    private fun hex(body: String) = archive(lines("== a ==", "-- input.hex --") + body)

    private fun decoded(body: String): String? {
        (val cases, val diagnostics) = hex(body)
        assertEquals(emptyList(), diagnostics)
        return cases.single().input?.text
    }

    private fun hexProblems(body: String) = problems(lines("== a ==", "-- input.hex --") + body)

    @Test
    fun noFinalLineFeed() {
        assertEquals("(a)", decoded(lines("28 61 29")))
    }

    @Test
    fun carriageReturnAndLineFeed() {
        assertEquals("(a)\r\n", decoded(lines("28 61 29 0d 0a")))
    }

    @Test
    fun whitespaceIsIgnoredAnywhere() {
        assertEquals("ab", decoded(" 6\t1\n\n 6 2 \r\n"))
    }

    @Test
    fun upperAndLowerCaseDigits() {
        assertEquals("\u00ff\u00ff", decoded(lines("c3bf C3BF")))
    }

    @Test
    fun multiByteCharacters() {
        assertEquals("é😀", decoded(lines("c3 a9 f0 9f 98 80")))
    }

    @Test
    fun emptyHexIsEmptyText() {
        assertEquals("", decoded(""))
    }

    @Test
    fun anyHexSectionIsDecoded() {
        val case = archiveOk(lines("== a ==", "-- other.hex --", "61")).single()
        assertEquals(mapOf("other.hex" to "a"), texts(case))
    }

    @Test
    fun notAHexDigit() {
        assertEquals(listOf("3: `input.hex` holds a character that isn't a hex digit"), hexProblems(lines("28 zz")))
    }

    @Test
    fun nonAsciiDigitIsNotAHexDigit() {
        assertEquals(listOf("3: `input.hex` holds a character that isn't a hex digit"), hexProblems(lines("\u0663\u0663")))
    }

    @Test
    fun oddNumberOfDigits() {
        assertEquals(listOf("3: `input.hex` has an odd number of hex digits"), hexProblems(lines("28 6")))
    }

    @Test
    fun invalidUtf8() {
        assertEquals(listOf("3: `input.hex` isn't valid UTF-8"), hexProblems(lines("ff")))
    }

    @Test
    fun truncatedUtf8() {
        assertEquals(listOf("3: `input.hex` isn't valid UTF-8"), hexProblems(lines("c3")))
    }

    @Test
    fun badHexDropsOnlyThatSection() {
        (val cases) = archive(lines("== a ==", "-- input.hex --", "zz", "-- expect --", "error IDL210"))
        assertEquals(mapOf("expect" to "error IDL210\n"), texts(cases.single()))
    }
}
