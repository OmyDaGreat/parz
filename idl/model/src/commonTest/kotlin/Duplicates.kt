package xyz.malefic.parz.idl.model

import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateDecl
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateFieldName
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateMemberName
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateMemberTag
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import kotlin.test.Test
import kotlin.test.assertEquals

class Duplicates {
    private val flag = Field("x", Bool)

    @Test
    fun duplicateDecl() {
        val issues = issues(Decl.Record("A", listOf(flag)), Decl.Alias("A", Bool))
        assertEquals(listOf(issue(1, DuplicateDecl("A"))), issues)
        assertEquals("duplicate declaration `A`", issues.single().kind.message)
    }

    @Test
    fun duplicateDeclIgnoresCaseAndUnderscores() =
        assertEquals(listOf(issue(1, DuplicateDecl("foobar"))), issues(Decl.Alias("Foo_Bar", Bool), Decl.Alias("foobar", Bool)))

    @Test
    fun duplicateDeclIsNotValidatedFurther() =
        assertEquals(listOf(issue(1, DuplicateDecl("A"))), issues(Decl.Alias("A", Bool), Decl.Alias("A", Type.Ref("Nope"))))

    @Test
    fun duplicateDeclIsLocatedAtItsOwnIndex() =
        assertEquals(
            listOf(issue(2, DuplicateDecl("A"))),
            issues(Decl.Alias("A", Bool), Decl.Alias("B", Bool), Decl.Alias("A", Bool)),
        )

    @Test
    fun duplicateRecordField() {
        val issues = issues(Decl.Record("A", listOf(Field("myField", Bool), Field("my_field", Str()))))
        assertEquals(listOf(issue(0, DuplicateFieldName("my_field"), DeclLocation(field = 1))), issues)
        assertEquals("duplicate field name `my_field`", issues.single().kind.message)
    }

    @Test
    fun duplicateMemberField() {
        val decl = Decl.Variant("V", listOf(Member("m", 0, listOf(flag, Field("x", Str())))))
        assertEquals(listOf(issue(0, DuplicateFieldName("x"), DeclLocation(member = 0, field = 1))), issues(decl))
    }

    @Test
    fun sameFieldInDifferentMembers() {
        assertEquals(emptyList(), issues(Decl.Variant("V", listOf(Member("a", 0, listOf(flag)), Member("b", 1, listOf(flag))))))
    }

    @Test
    fun duplicateMemberName() {
        val issues = issues(Decl.Variant("V", listOf(Member("pending", 0), Member("Pending", 1))))
        assertEquals(listOf(issue(0, DuplicateMemberName("Pending"), DeclLocation(member = 1))), issues)
        assertEquals("duplicate member name `Pending`", issues.single().kind.message)
    }

    @Test
    fun duplicateMemberTag() {
        val issues = issues(Decl.Variant("V", listOf(Member("a", 3), Member("b", 3))))
        assertEquals(listOf(issue(0, DuplicateMemberTag(3), DeclLocation(member = 1, tag = true))), issues)
        assertEquals("duplicate member tag `3`", issues.single().kind.message)
    }

    @Test
    fun nameAndTagBothDuplicated() =
        assertEquals(
            listOf(
                issue(0, DuplicateMemberName("a"), DeclLocation(member = 1)),
                issue(0, DuplicateMemberTag(0), DeclLocation(member = 1, tag = true)),
            ),
            issues(Decl.Variant("V", listOf(Member("a", 0), Member("a", 0)))),
        )

    @Test
    fun generatorDistinct() {
        assertEquals("foobar", "Foo_Bar".generatorDistinct())
        assertEquals("foobar", "fooBar".generatorDistinct())
        assertEquals("foobar", "__foo__bar__".generatorDistinct())
    }
}
