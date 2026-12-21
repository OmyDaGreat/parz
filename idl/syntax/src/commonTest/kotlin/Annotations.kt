package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.id
import xyz.malefic.parz.idl.model.Annotation
import xyz.malefic.parz.idl.model.Annotation.Arg
import xyz.malefic.parz.idl.model.AnnotationSpec
import xyz.malefic.parz.idl.model.ArgSpec
import xyz.malefic.parz.idl.model.Decl.Record
import xyz.malefic.parz.idl.model.Target
import xyz.malefic.parz.idl.model.coreAnnotations
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedInt
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedWord
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Parsing, printing, lowering and locating annotations.
 */
class Annotations {
    private fun names(annotations: List<AnnotationSyntax>) = annotations.map { it.name }

    @Test
    fun onADeclaration() {
        val source = "@internal @level(5, x) record A { x: bool }"
        val decl = decl<DeclSyntax.Record>(source)
        assertEquals(listOf("internal", "level"), names(decl.annotations))
        assertEquals(listOf(Arg.Number(BigInteger(5)), Arg.Word("x")), decl.annotations[1].args)
        assertEquals(listOf(source.span("@internal"), source.span("@level(5, x)")), decl.annotations.map { it.span })
    }

    @Test
    fun declarationSpanStillStartsAtTheKeyword() {
        val source = "@internal record A { x: bool }"
        assertEquals(source.span("record A"), decl<DeclSyntax.Record>(source).span)
    }

    @Test
    fun onEveryKindOfDeclaration() {
        val decls = parsed("@a record R { x: bool } @b variant V { m(x: bool) } @c enum E { e } @d type T = bool").decls
        assertEquals(listOf("a", "b", "c", "d"), decls.flatMap { names(it.annotations) })
    }

    @Test
    fun onFieldsAndMembers() {
        val record = decl<DeclSyntax.Record>("record A { @a x: bool, y: bool, @b @c z: bool }")
        assertEquals(listOf(listOf("a"), emptyList(), listOf("b", "c")), record.fields.map { names(it.annotations) })
        val variant = decl<DeclSyntax.Variant>("variant V { @a m(@b x: bool) = 3, @c n }")
        assertEquals(listOf(listOf("a"), listOf("c")), variant.members.map { names(it.annotations) })
        assertEquals(listOf("b"), names(variant.members[0].payload[0].annotations))
        assertEquals(listOf(3, 4), variant.members.map { it.tag })
    }

    @Test
    fun emptyParenthesesAreNoArguments() = assertEquals(emptyList(), decl<DeclSyntax.Alias>("@a() type T = bool").annotations.single().args)

    @Test
    fun argumentsMayEndWithATrailingComma() =
        assertEquals(listOf(Arg.Word("x")), decl<DeclSyntax.Alias>("@a(x,) type T = bool").annotations.single().args)

    @Test
    fun spanEndsAtTheClosingParenthesis() {
        val source = "type T = bool @a ( x ) type U = bool"
        assertEquals(
            source.span("@a ( x )"),
            parsed(source)
                .decls[1]
                .annotations
                .single()
                .span,
        )
    }

    @Test
    fun aNameMustFollowTheAt() {
        val source = "@(x) type T = bool"
        assertEquals(ExpectedWord::class, error(source).kind::class)
        assertEquals(source.span("("), error(source).at)
    }

    @Test
    fun argumentsAreWordsOrNumbers() {
        val source = "@a(-x) type T = bool"
        assertEquals(ExpectedInt::class, error(source).kind::class)
        assertEquals(source.span("x"), error(source).at)
    }

    @Test
    fun recoveryKeepsTheNextDeclarationsAnnotations() {
        val (value, diagnostics) = SchemaSyntax.parse("record A { x: } @internal @level(1) record B { y: bool }")
        assertEquals(1, diagnostics.size)
        assertEquals(listOf("B"), value.decls.map { it.name })
        assertEquals(listOf("internal", "level"), names(value.decls.single().annotations))
    }

    @Test
    fun recoverySkipsAFieldsAnnotations() {
        val (value, diagnostics) = SchemaSyntax.parse("record A { x: , @internal y: bool } type B = bool")
        assertEquals(1, diagnostics.size)
        assertEquals(listOf("B"), value.decls.map { it.name })
    }

    @Test
    fun recoveryAtAnUnclosedArgumentList() {
        val (value, diagnostics) = SchemaSyntax.parse("record A { x: } @a(x")
        assertEquals(1, diagnostics.size)
        assertEquals(emptyList(), value.decls)
    }

    @Test
    fun loweringKeepsEveryAnnotation() {
        (val fields, val annotations) = lowered("@internal record A { @a(1) x: bool }").value.single() as Record
        assertEquals(listOf(Annotation("internal")), annotations)
        assertEquals(listOf(Annotation("a", listOf(Arg.Number(BigInteger(1))))), fields.single().annotations)
        val variant = lowered("enum E { @internal a }").value.single() as xyz.malefic.parz.idl.model.Decl.Variant
        assertEquals(listOf(Annotation("internal")), variant.members.single().annotations)
    }

    @Test
    fun printing() {
        assertEquals("@internal\n@a(x, 1)\nrecord A {\n  @b x: bool,\n}", parsed("@internal @a(x, 1) record A { @b x: bool }").pretty)
        assertEquals("enum E {\n  @internal a = 0,\n}", parsed("enum E { @internal a }").pretty)
        assertEquals("@internal\ntype T = bool", parsed("@internal type T = bool").pretty)
    }

    @Test
    fun printingRoundTrips() {
        val source = "@internal record A { @a x: bool } variant V { @b m(@c(1, y) x: bool) = 2, n } @d type T = A"
        val first = parsed(source)
        assertEquals(lower(first).value, lower(parsed(first.pretty)).value)
    }

    @Test
    fun unknownAnnotationIsLocatedAtTheAnnotation() {
        fun at(source: String) = assertEquals(listOf("IDL112" to source.span("@nope")), located(source))
        at("@nope type A = bool")
        at("record A { @nope x: bool }")
        at("enum E { a, @nope b }")
        at("variant V { m(@internal @nope x: bool) }")
    }

    @Test
    fun duplicateIsLocatedAtTheRepeat() {
        val source = "@internal @internal type A = bool"
        assertEquals(listOf("IDL115" to source.span("@internal", 1)), located(source))
    }

    @Test
    fun badArgumentsAreLocatedAtTheAnnotation() {
        val source = "record A { @internal(x) x: bool }"
        assertEquals(listOf("IDL114" to source.span("@internal(x)")), located(source))
    }

    @Test
    fun internalReferenceIsLocatedAtTheName() {
        val source = "record A { h: seq<H> } @internal record H { x: bool }"
        assertEquals(listOf("IDL116" to source.span("H")), located(source))
    }

    private fun accepting(
        source: String,
        known: Map<String, AnnotationSpec> = coreAnnotations,
    ) = collecting { parsed(source).accept(emptyList(), known) }

    @Test
    fun acceptChecksAgainstTheGivenAnnotations() {
        val level = coreAnnotations + ("level" to AnnotationSpec(setOf(Target.MEMBER), listOf(ArgSpec.Number(1..49))))
        val source = "enum E { @level(5) a }"
        assertEquals(listOf("IDL112"), accepting(source).diagnostics.map { it.kind.id })
        assertEquals(emptyList(), accepting(source, level).diagnostics)
        val (value, diagnostics) = accepting("enum E { @level(50) a }", level)
        assertEquals(listOf("IDL114"), diagnostics.map { it.kind.id })
        assertEquals(emptyList(), value)
    }

    @Test
    fun warningsDontRejectADeclaration() {
        val (value, diagnostics) = accepting("@nope record A { h: H } @internal record H { x: bool }")
        assertEquals(listOf("IDL112", "IDL116"), diagnostics.map { it.kind.id })
        assertEquals(listOf("A", "H"), value.map { it.decl.name })
    }
}
