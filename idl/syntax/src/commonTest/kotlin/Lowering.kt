package xyz.malefic.parz.idl.syntax

import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.idl.model.Decl
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRecord
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyVariant
import xyz.malefic.parz.idl.model.ShapeErrorKind.EnumPayload
import xyz.malefic.parz.idl.model.ShapeErrorKind.VariantNoPayloads
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Type.Collection.Single.Option
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Turning syntax into model declarations with [DeclSyntax.toDecl].
 */
class Lowering {
    @Test
    fun record() {
        (val value, val diagnostics) = lowered("record A { x: bool, y: seq<B> }")
        assertEquals(emptyList(), diagnostics)
        assertEquals(listOf(Decl.Record("A", listOf(Field("x", Bool), Field("y", Seq(Type.Ref("B")))))), value)
    }

    @Test
    fun variant() {
        (val value, val diagnostics) = lowered("variant V { a(x: bool), b = 4 }")
        assertEquals(emptyList(), diagnostics)
        assertEquals(listOf(Decl.Variant("V", listOf(Member("a", 0, listOf(Field("x", Bool))), Member("b", 4)))), value)
    }

    @Test
    fun enum() =
        assertEquals(listOf(Decl.Variant("E", listOf(Member("a", 0), Member("b", 1)), isEnum = true)), lowered("enum E { a, b }").value)

    @Test
    fun alias() = assertEquals(listOf(Decl.Alias("T", Option(Bool))), lowered("type T = option<bool>").value)

    @Test
    fun emptyRecord() {
        val source = "record A {}"
        (val value, val diagnostics) = lowered(source)
        assertEquals(listOf(null), value)
        assertEquals(listOf(Diagnostic(source.span("record A"), EmptyRecord)), diagnostics)
    }

    @Test
    fun emptyVariant() {
        val source = "enum E {}"
        (val value, val diagnostics) = lowered(source)
        assertEquals(listOf(null), value)
        assertEquals(listOf(Diagnostic(source.span("enum E"), EmptyVariant)), diagnostics)
    }

    @Test
    fun enumWithFields() {
        val source = "enum E { b, a(x: bool) }"
        (val value, val diagnostics) = lowered(source)
        assertEquals(listOf(null), value)
        assertEquals(
            listOf(Diagnostic(source.span("a"), EnumPayload("a"))),
            diagnostics,
        )
    }

    @Test
    fun variantWithoutPayloadsIsLoweredWithAnInfo() {
        val source = "variant V { a, b }"
        (val value, val diagnostics) = lowered(source)
        assertEquals(listOf(Decl.Variant("V", listOf(Member("a", 0), Member("b", 1)))), value)
        assertEquals(listOf(Diagnostic(source.span("variant V"), VariantNoPayloads)), diagnostics)
    }

    @Test
    fun badDeclDoesNotStopOthers() = assertEquals(listOf(null, Decl.Alias("T", Bool)), lowered("record A {}\ntype T = bool").value)
}
