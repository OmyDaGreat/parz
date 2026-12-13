package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyName
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRange
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRecord
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyVariant
import xyz.malefic.parz.idl.model.ShapeErrorKind.EnumPayload
import xyz.malefic.parz.idl.model.ShapeErrorKind.NegativeTag
import xyz.malefic.parz.idl.model.ShapeErrorKind.NonPositiveLength
import xyz.malefic.parz.idl.model.ShapeErrorKind.VariantNoPayloads
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Shape errors: problems a single declaration or type has on its own, checked on construction.
 */
class Shape {
    private fun record(
        name: String,
        vararg fields: String,
    ) = collecting { recordShape(name, fields.map(::named)) }.diagnostics

    private fun named(name: String) =
        object : FieldLike {
            override val name = name
        }

    private fun member(
        name: String,
        tag: Int,
        vararg payload: String,
    ) = object : MemberLike {
        override val name = name
        override val tag = tag
        override val payload = payload.map(::named)
    }

    private fun variant(
        vararg members: MemberLike,
        isEnum: Boolean = false,
        name: String = "V",
    ) = collecting { variantShape(name, members.toList(), isEnum) }.diagnostics

    private fun shape(
        kind: ShapeErrorKind,
        at: DeclLocation = DeclLocation(),
    ) = ShapeIssue(at, kind)

    @Test
    fun leafChecks() {
        assertEquals(EmptyName, nameShape(""))
        assertEquals(EmptyName, nameShape("  "))
        assertNull(nameShape("x"))
        assertEquals(NegativeTag(-1), tagShape(-1))
        assertNull(tagShape(0))
        assertEquals(NonPositiveLength(0), strShape(0))
        assertNull(strShape(1))
        assertEquals(EmptyRange(BigInteger(2), BigInteger(1)), decimalShape(BigInteger(2), BigInteger(1)))
        assertNull(decimalShape(BigInteger(-1), BigInteger(-1)))
    }

    @Test
    fun recordIssuesAreLocated() {
        assertEquals(emptyList(), record("R", "x"))
        assertEquals(listOf(shape(EmptyName), shape(EmptyRecord)), record(""))
        assertEquals(listOf(shape(EmptyName, DeclLocation(field = 1))), record("R", "x", " "))
    }

    @Test
    fun variantIssuesAreLocated() {
        assertEquals(listOf(shape(EmptyVariant)), variant())
        assertEquals(
            listOf(
                shape(EmptyName, DeclLocation(member = 1)),
                shape(NegativeTag(-2), DeclLocation(member = 1, tag = true)),
                shape(EmptyName, DeclLocation(member = 1, field = 0)),
            ),
            variant(member("a", 0, "x"), member("", -2, "")),
        )
    }

    @Test
    fun enumMembersMustNotHavePayloads() =
        assertEquals(
            listOf(shape(EnumPayload("b"), DeclLocation(member = 1))),
            variant(member("a", 0), member("b", 1, "x"), isEnum = true),
        )

    @Test
    fun variantWithoutPayloadsIsOnlyInfo() {
        assertEquals(listOf(shape(VariantNoPayloads)), variant(member("a", 0), member("b", 1)))
        assertEquals(Severity.INFO, VariantNoPayloads.severity)
        assertEquals(emptyList(), variant(member("a", 0), member("b", 1, "x")))
        assertEquals(emptyList(), variant(member("a", 0), isEnum = true))
        val _ = Decl.Variant("V", listOf(Member("a", 0)))
    }

    @Test
    fun wideDecimalBoundsAreAllowed() {
        val bound = BigInteger.TEN.pow(38).dec()
        val _ = Type.Primitive.Decimal(-bound, bound, 0)
        val _ = Type.Primitive.Decimal(BigInteger.ZERO, BigInteger(2).pow(64).dec(), 0)
    }

    @Test
    fun constructorsRejectBadShapes() {
        assertFailsWith<IllegalArgumentException> { Decl.Record("R", emptyList()) }
        assertFailsWith<IllegalArgumentException> { Decl.Variant("V", emptyList()) }
        assertFailsWith<IllegalArgumentException> { Field("", Bool) }
        assertFailsWith<IllegalArgumentException> { Field("  ", Bool) }
        assertFailsWith<IllegalArgumentException> { Member("", 0) }
        assertFailsWith<IllegalArgumentException> { Member("m", -1) }
        assertFailsWith<IllegalArgumentException> {
            Decl.Variant("E", listOf(Member("a", 0, listOf(Field("x", Bool)))), isEnum = true)
        }
    }

    @Test
    fun declNamesMustNotBeEmpty() {
        assertFailsWith<IllegalArgumentException> { Decl.Record("", listOf(Field("x", Bool))) }
        assertFailsWith<IllegalArgumentException> { Decl.Variant("", listOf(Member("a", 0))) }
        assertFailsWith<IllegalArgumentException> { Decl.Alias("", Bool) }
    }

    @Test
    fun messages() {
        assertEquals("Name must not be empty", EmptyName.message)
        assertEquals("Variant member tag -1 must be non-negative", NegativeTag(-1).message)
        assertEquals("Payload of variant member 'a' must be empty when declared as enum", EnumPayload("a").message)
        assertEquals("Range must not be empty or negative: [2, 1]", EmptyRange(BigInteger(2), BigInteger(1)).message)
    }
}
