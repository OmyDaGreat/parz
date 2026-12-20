package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.id
import xyz.malefic.parz.idl.model.SchemaKind
import xyz.malefic.parz.idl.model.ShapeKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.text.unicode.toCodePoint

/**
 * Every diagnostic kind has its own stable `IDLnnn` code.
 */
class Codes {
    private val token = Token.EOF(0)

    private val syntax =
        listOf(
            SyntaxKind.UnexpectedCharacter('x'.toCodePoint()),
            SyntaxKind.InlineDecl("record"),
            SyntaxKind.ExpectedDeclKeyword(token),
            SyntaxKind.ExpectedSymbol('x', token),
            SyntaxKind.ExpectedWord(token),
            SyntaxKind.ExpectedInt(token),
            SyntaxKind.ExpectedOption(emptyList(), ""),
            SyntaxKind.PrecisionOutOfRange(BigInteger.ZERO),
            SyntaxKind.ExpectedDecimalBounds(token),
            SyntaxKind.IntegerOutOfRange(BigInteger.ZERO, "Int"),
            SyntaxKind.EmptyPayload("m"),
        )

    private val shape =
        listOf(
            ShapeKind.EmptyRecord,
            ShapeKind.EmptyVariant,
            ShapeKind.EmptyName,
            ShapeKind.NegativeTag(-1),
            ShapeKind.EmptyRange(BigInteger.ONE, BigInteger.ZERO),
            ShapeKind.NonPositiveLength(0),
            ShapeKind.EnumPayload("m"),
            ShapeKind.NegativeLength(-1),
            ShapeKind.VariantNoPayloads,
        )

    private val schema =
        listOf(
            SchemaKind.UnknownType("X"),
            SchemaKind.DuplicateFieldName("f"),
            SchemaKind.DuplicateMemberName("m"),
            SchemaKind.DuplicateMemberTag(0),
            SchemaKind.CyclicType(emptyList()),
            SchemaKind.DuplicateDecl("A"),
        )

    @Test
    fun codesAreUnique() {
        val codes =
            buildList {
                addAll(this@Codes.syntax)
                addAll(this@Codes.shape)
                addAll(this@Codes.schema)
            }.map { it.id }
        assertEquals(codes, codes.distinct(), "duplicate codes: ${codes.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }

    @Test
    fun codesAreWellFormed() =
        buildList {
            addAll(this@Codes.syntax)
            addAll(this@Codes.shape)
            addAll(this@Codes.schema)
        }.forEach { assertTrue(Regex("IDL\\d{3}").matches(it.id), it.id) }

    @Test
    fun releasedCodesAreStable() {
        assertEquals(
            listOf("IDL120", "IDL121", "IDL122", "IDL123", "IDL124", "IDL125", "IDL126", "IDL127", "IDL128"),
            shape.map { it.id },
        )
        assertEquals(listOf("IDL101", "IDL102", "IDL103", "IDL104", "IDL105", "IDL106"), schema.map { it.id })
    }

    @Test
    fun invalidTypeUsesWrappedCode() {
        val wrapped = ShapeKind.NonPositiveLength(0)
        assertEquals(wrapped.id, SyntaxKind.InvalidType(wrapped).id)
        assertEquals(wrapped.message, SyntaxKind.InvalidType(wrapped).message)
    }
}
