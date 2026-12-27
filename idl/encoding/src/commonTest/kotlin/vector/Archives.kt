package xyz.malefic.parz.idl.encoding.vector

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Archives {
    @Test
    fun emptyArchiveHasNoCases() {
        assertEquals(emptyList(), archiveOk(""))
    }

    @Test
    fun blankLinesBeforeTheFirstCaseAreAllowed() {
        assertEquals(listOf("a"), archiveOk(lines("", "  ", "== a ==")).map { it.name })
    }

    @Test
    fun oneCaseWithSections() {
        val case =
            archiveOk(
                lines(
                    "== shorthand ==",
                    "-- schema.parz --",
                    "alias A = u8",
                    "-- input.gral --",
                    "(gral 1 (schema t 1) A)",
                    "1",
                    "-- canonical.gral --",
                    "(gral 1 (schema t 1) A)",
                    "1",
                ),
            ).single()
        assertEquals("t.vectors", case.file)
        assertEquals("shorthand", case.name)
        assertEquals(
            mapOf(
                "schema.parz" to "alias A = u8\n",
                "input.gral" to "(gral 1 (schema t 1) A)\n1\n",
                "canonical.gral" to "(gral 1 (schema t 1) A)\n1\n",
            ),
            texts(case),
        )
    }

    @Test
    fun sectionsKeepTheirOrder() {
        val case = archiveOk(lines("== a ==", "-- z --", "-- a --", "-- m --")).single()
        assertEquals(listOf("z", "a", "m"), case.sections.keys.toList())
    }

    @Test
    fun severalCases() {
        val cases = archiveOk(lines("== a ==", "-- x --", "1", "== b ==", "-- x --", "2", "== c =="))
        assertEquals(listOf("a", "b", "c"), cases.map { it.name })
        assertEquals(listOf(mapOf("x" to "1\n"), mapOf("x" to "2\n"), emptyMap()), cases.map(::texts))
    }

    @Test
    fun caseAndSectionNamesMayHoldSpaces() {
        (val name, val sections) = archiveOk(lines("== a long name ==", "-- two words --")).single()
        assertEquals("a long name", name)
        assertEquals(setOf("two words"), sections.keys)
    }

    @Test
    fun aSectionKeepsTheLineFeedOfItsLastLine() {
        assertEquals("x\n", texts(archiveOk(lines("== a ==", "-- s --", "x", "-- t --")).single())["s"])
    }

    @Test
    fun anEmptySectionIsEmptyText() {
        assertEquals(mapOf("s" to "", "t" to ""), texts(archiveOk(lines("== a ==", "-- s --", "-- t --")).single()))
    }

    @Test
    fun blankLinesBeforeTheNextCaseBelongToTheSection() {
        assertEquals("x\n\n", texts(archiveOk(lines("== a ==", "-- s --", "x", "", "== b ==")).first())["s"])
    }

    @Test
    fun theLastSectionOfAFileWithoutAFinalLineFeedHasNone() {
        assertEquals("x", texts(archiveOk("== a ==\n-- s --\nx").single())["s"])
    }

    @Test
    fun sectionTextIsKeptExactly() {
        val text = "  (a  ; comment\n\t\"$\\\" é 😀)\r\n\n"
        assertEquals(text, texts(archiveOk("== a ==\n-- s --\n$text-- t --\n").single())["s"])
    }

    @Test
    fun lineThatOnlyResemblesAMarkerIsText() {
        val body = lines("==a==", "--  s --", "-- s ", " -- s --", "== a == x", "-- --")
        assertEquals(body, texts(archiveOk(lines("== a ==", "-- s --") + body).single())["s"])
    }

    @Test
    fun caseLineIsItsMarker() {
        assertEquals(listOf(2, 5), archiveOk(lines("", "== a ==", "-- s --", "x", "== b ==")).map { it.line })
    }

    @Test
    fun sectionLineIsItsFirstLine() {
        val case = archiveOk(lines("== a ==", "-- s --", "x", "y", "-- t --", "-- u --", "z")).single()
        assertEquals(mapOf("s" to 3, "t" to 6, "u" to 7), case.sections.mapValues { it.value.line })
    }

    @Test
    fun inputIsTheParzSection() {
        assertEquals("x\n", archiveOk(lines("== a ==", "-- input.gral --", "x")).single().input?.text)
    }

    @Test
    fun inputIsTheDecodedHexSection() {
        assertEquals("(a)", archiveOk(lines("== a ==", "-- input.hex --", "28 61 29")).single().input?.text)
    }

    @Test
    fun noInputSection() {
        assertNull(archiveOk(lines("== a ==", "-- schema.parz --")).single().input)
    }
}
