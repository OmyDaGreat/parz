package xyz.malefic.parz.core

import kotlin.test.Test
import kotlin.test.assertEquals

class Render {
    @Test
    fun withoutSpan() = assertEquals("error[T001]: boom", Diagnostic(null, TestKind()).render("anything"))

    @Test
    fun firstLine() =
        assertEquals(
            "error[T001]: boom at line 1:8\nrecord A { }\n       ~",
            diagnostic(7, 8).render("record A { }"),
        )

    @Test
    fun laterLine() =
        assertEquals(
            "error[T001]: boom at line 2:4\ncd ef\n   ~~",
            diagnostic(6, 8).render("ab\ncd ef\ngh"),
        )

    @Test
    fun underlinesWholeSpan() =
        assertEquals(
            "error[T001]: boom at line 1:1\nrecord A\n~~~~~~",
            diagnostic(0, 6).render("record A"),
        )

    @Test
    fun emptySpanStillUnderlines() =
        assertEquals(
            "error[T001]: boom at line 1:9\nrecord A\n        ~",
            diagnostic(8, 8).render("record A"),
        )

    @Test
    fun spanAtStartOfLine() =
        assertEquals(
            "error[T001]: boom at line 2:1\nsecond\n~~~~~~",
            diagnostic(6, 12).render("first\nsecond"),
        )

    @Test
    fun columnsCountCodePoints() =
        assertEquals(
            "error[T001]: boom at line 1:3\n😀 😀x\n  ~",
            diagnostic(3, 5).render("😀 😀x"),
        )

    @Test
    fun usesMessageAndSeverity() =
        assertEquals(
            "error[T001]: custom at line 1:1\nx\n~",
            diagnostic(0, 1, "custom").render("x"),
        )
}
