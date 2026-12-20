package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.id
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every conformance kind has its own stable `IDL3nn` code.
 */
class Codes {
    private val conformance =
        listOf(
            ConformanceKind.WrongKind("bool", "string"),
            ConformanceKind.UnknownMember("m"),
            ConformanceKind.MissingField("f"),
            ConformanceKind.ExtraField("f"),
            ConformanceKind.DanglingId("P", Value.Id(1), 1),
            ConformanceKind.MissingTable("P"),
            ConformanceKind.NegativeId(-1),
            ConformanceKind.OutOfRange(dec(2), dec(0), dec(1)),
            ConformanceKind.TooLong(1, 2),
            ConformanceKind.TooShort(2, 1),
            ConformanceKind.InexactLength(2, 1),
            ConformanceKind.InexactScale(0, 1),
        )

    @Test
    fun conformanceCodes() =
        assertEquals(
            (301..312).map { "IDL$it" },
            conformance.map { it.id },
        )

    @Test
    fun everyCodeHasAKind() = assertEquals(ConformanceCode.entries, conformance.map { it.code })
}
