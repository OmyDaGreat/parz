package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.id
import xyz.malefic.parz.idl.model.Reason
import kotlin.test.Test
import kotlin.test.assertEquals

class Codes {
    private val kinds =
        listOf(
            ReadKind.UnexpectedClose,
            ReadKind.UnclosedList,
            ReadKind.UnterminatedString,
            ReadKind.BadEscape,
        )

    @Test
    fun codes() = assertEquals(listOf("IDL201", "IDL202", "IDL203", "IDL204"), kinds.map { it.id })

    @Test
    fun messages() =
        assertEquals(
            listOf("unexpected `)`", "unclosed `(`", "unterminated string", "invalid escape sequence"),
            kinds.map { it.message },
        )

    private val decodeKinds =
        listOf(
            DecodeKind.Expected("a decimal"),
            DecodeKind.UnknownMember("m"),
            DecodeKind.MissingField("f"),
            DecodeKind.UnknownField("f"),
            DecodeKind.DuplicateField("f"),
            DecodeKind.DoesNotFit(Reason.TooLong(1, 2)),
            DecodeKind.ExpectedOneValue(0),
            DecodeKind.MissingHeader,
            DecodeKind.UnsupportedVersion("2"),
            DecodeKind.SchemaMismatch(SchemaId("ir", 3), "(schema ir 2)"),
            DecodeKind.UnknownRootType("Nope"),
            DecodeKind.WrongRootType("Program", "Line"),
        )

    @Test
    fun codecCodes() =
        assertEquals(
            listOf(
                "IDL210",
                "IDL211",
                "IDL212",
                "IDL213",
                "IDL214",
                "IDL215",
                "IDL216",
                "IDL217",
                "IDL218",
                "IDL219",
                "IDL220",
                "IDL221",
            ),
            decodeKinds.map { it.id },
        )

    @Test
    fun codecMessages() =
        assertEquals(
            listOf(
                "expected a decimal",
                "unknown member `m`",
                "missing field `f`",
                "unknown field `f`",
                "duplicate field `f`",
                "too long: length 2, at most 1",
                "expected exactly one value, found 0",
                "missing header",
                "unsupported format version `2`",
                "expected schema `ir 3`, found `(schema ir 2)`",
                "unknown root type `Nope`",
                "expected root type `Program`, found `Line`",
            ),
            decodeKinds.map { it.message },
        )
}
