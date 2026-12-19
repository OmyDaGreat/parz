package xyz.malefic.parz.idl.encoding.vector

import kotlin.test.Test
import kotlin.test.assertEquals

class ArchiveProblems {
    @Test
    fun textBeforeTheFirstCase() {
        assertEquals(listOf("2: text before the first case"), problems(lines("", "stray", "== a ==")))
    }

    @Test
    fun textBeforeTheFirstSection() {
        assertEquals(listOf("2: text outside any section"), problems(lines("== a ==", "stray", "-- s --")))
    }

    @Test
    fun strayTextIsReportedOncePerRun() {
        assertEquals(listOf("2: text outside any section"), problems(lines("== a ==", "x", "y", "", "z", "-- s --")))
    }

    @Test
    fun strayTextAfterEachMarkerIsReportedSeparately() {
        assertEquals(
            listOf("1: text before the first case", "3: text outside any section", "5: text outside any section"),
            problems(lines("x", "== a ==", "y", "== b ==", "z")),
        )
    }

    @Test
    fun strayTextDoesNotStopTheCase() {
        val (cases) = archive(lines("== a ==", "stray", "-- s --", "x"))
        assertEquals(listOf(mapOf("s" to "x\n")), cases.map(::texts))
    }

    @Test
    fun sectionOutsideAnyCase() {
        assertEquals(listOf("1: section outside any case"), problems(lines("-- s --", "x", "== a ==")))
    }

    @Test
    fun sectionOutsideAnyCaseIsNotGivenToTheNextCase() {
        val (cases) = archive(lines("-- s --", "x", "== a ==", "-- t --", "y"))
        assertEquals(listOf(mapOf("t" to "y\n")), cases.map(::texts))
    }

    @Test
    fun repeatedSectionIsReportedAtItsSecondMarker() {
        assertEquals(listOf("4: repeated section `s`"), problems(lines("== a ==", "-- s --", "x", "-- s --", "y")))
    }

    @Test
    fun sameSectionInTwoCasesIsFine() {
        assertEquals(emptyList(), problems(lines("== a ==", "-- s --", "== b ==", "-- s --")))
    }

    @Test
    fun problemsNameTheFile() {
        assertEquals(listOf("t.vectors:1: text before the first case"), archive("x\n").diagnostics.map { it.toString() })
    }

    @Test
    fun markerWithACarriageReturnIsNotAMarker() {
        assertEquals(listOf("1: text before the first case"), problems("== a ==\r\n-- s --\r\n"))
    }
}
