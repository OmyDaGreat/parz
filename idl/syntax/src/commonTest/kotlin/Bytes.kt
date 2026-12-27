package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.id
import xyz.malefic.parz.idl.model.ShapeKind.EmptyRange
import xyz.malefic.parz.idl.model.ShapeKind.NegativeLength
import xyz.malefic.parz.idl.model.Type.Primitive.Bytes
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedDecimalBounds
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedInt
import xyz.malefic.parz.idl.syntax.SyntaxKind.IntegerOutOfRange
import xyz.malefic.parz.idl.syntax.SyntaxKind.InvalidType
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Parsing and printing `bytes`, `bytes(n)`, and `bytes(min..max)`.
 */
class Bytes {
    private fun assertRoundTrips(text: String) {
        val printed = typeOf(text).pretty
        assertEquals(typeOf(text).toType(), typeOf(printed).toType(), "$text printed as $printed")
    }

    @Test
    fun forms() {
        assertEquals(Bytes(), typeOf("bytes").toType())
        assertEquals(Bytes(), typeOf("bytes(..)").toType())
        assertEquals(Bytes(3L, null), typeOf("bytes(3..)").toType())
        assertEquals(Bytes(0L, 5L), typeOf("bytes(..5)").toType())
        assertEquals(Bytes(4L), typeOf("bytes(4)").toType())
        assertEquals(Bytes(0L), typeOf("bytes(0)").toType())
        assertEquals(Bytes(1L..5L), typeOf("bytes(1..5)").toType())
        assertEquals(Bytes(0L..5L), typeOf("bytes(0..5)").toType())
        assertEquals(Bytes(Long.MAX_VALUE), typeOf("bytes(${Long.MAX_VALUE})").toType())
    }

    @Test
    fun printsShortestForm() {
        assertEquals("bytes", typeOf("bytes").pretty)
        assertEquals("bytes(4)", typeOf("bytes(4)").pretty)
        assertEquals("bytes(4)", typeOf("bytes(4..4)").pretty)
        assertEquals("bytes(0)", typeOf("bytes(0..0)").pretty)
        assertEquals("bytes(1..5)", typeOf("bytes(1..5)").pretty)
        assertEquals("bytes(..5)", typeOf("bytes(0..5)").pretty)
        assertEquals("bytes(3..)", typeOf("bytes(3..)").pretty)
        assertEquals("bytes", typeOf("bytes(..)").pretty)
    }

    @Test
    fun roundTrips() =
        listOf("bytes", "bytes(0)", "bytes(4)", "bytes(0..0)", "bytes(1..5)", "bytes(3..3)", "bytes(3..)", "bytes(..5)")
            .forEach(::assertRoundTrips)

    @Test
    fun spans() {
        listOf("bytes", "bytes(4)", "bytes(1..5)").forEach { text ->
            val source = "type T = $text"
            assertEquals(source.span(text), decl<DeclSyntax.Alias>(source).type.span, text)
        }
    }

    @Test
    fun insideContainers() =
        assertEquals("record A {\n  x: option<seq<bytes(2)>>,\n}", parsed("record A { x: option<seq<bytes(2)>> }").pretty)

    @Test
    fun emptyRange() {
        val source = "type T = bytes(5..2)"
        val (at, kind) = error(source)
        assertEquals(InvalidType(EmptyRange(BigInteger(5), BigInteger(2))), kind)
        assertEquals("IDL124", kind.id)
        assertEquals(source.span("5"), at)
    }

    @Test
    fun negativeLengthsDoNotLex() {
        val source = "type T = bytes(-1)"
        assertEquals(ExpectedInt(Token.Symbol('-', source.span("-"))), error(source).kind)
    }

    @Test
    fun negativeLengthKind() = assertEquals("IDL127", InvalidType(NegativeLength(-1)).id)

    @Test
    fun tripleDotRange() {
        val source = "type T = bytes(1...5)"
        val (at, kind) = error(source)
        assertEquals(ExpectedDecimalBounds::class, kind::class)
        assertEquals(source.span(".", 2), at)
    }

    @Test
    fun emptyParens() {
        val source = "type T = bytes()"
        assertEquals(ExpectedInt(Token.Symbol(')', source.span(")"))), error(source).kind)
    }

    @Test
    fun missingUpperBoundIsOpen() = assertEquals(Bytes(1L, null), typeOf("bytes(1..)").toType())

    @Test
    fun threeDots() {
        val source = "type T = bytes(1...5)"
        assertEquals(ExpectedDecimalBounds(Token.Symbol('.', source.span(".", 2))), error(source).kind)
    }

    @Test
    fun lengthBeyondLong() {
        val source = "type T = bytes(99999999999999999999)"
        val (at, kind) = error(source)
        assertEquals(IntegerOutOfRange(BigInteger.parseString("99999999999999999999"), "Long"), kind)
        assertEquals(source.span("99999999999999999999"), at)
    }

    @Test
    fun upperBoundBeyondLong() {
        val source = "type T = bytes(1..99999999999999999999)"
        assertEquals(IntegerOutOfRange(BigInteger.parseString("99999999999999999999"), "Long"), error(source).kind)
    }
}
