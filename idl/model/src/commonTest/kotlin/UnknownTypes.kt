package xyz.malefic.parz.idl.model

import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.SchemaIssueKind.UnknownType
import xyz.malefic.parz.idl.model.Step.Inner
import xyz.malefic.parz.idl.model.Step.Key
import xyz.malefic.parz.idl.model.Step.Value
import xyz.malefic.parz.idl.model.Type.Collection.Map
import xyz.malefic.parz.idl.model.Type.Collection.Single.Option
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import kotlin.test.Test
import kotlin.test.assertEquals

class UnknownTypes {
    private val nope = Type.Ref("Nope")

    @Test
    fun inRecordField() {
        val issues = issues(Decl.Record("A", listOf(Field("x", nope))))
        assertEquals(listOf(issue(0, UnknownType("Nope"), DeclLocation(field = 0, type = path()))), issues)
        assertEquals("unknown type `Nope`", issues.single().kind.message)
    }

    @Test
    fun insideContainers() =
        assertEquals(
            listOf(issue(0, UnknownType("Nope"), DeclLocation(field = 0, type = path(Inner, Inner)))),
            issues(Decl.Record("A", listOf(Field("x", Seq(Option(nope)))))),
        )

    @Test
    fun onePerField() =
        assertEquals(
            listOf(
                issue(0, UnknownType("Nope"), DeclLocation(field = 0, type = path())),
                issue(0, UnknownType("Nope"), DeclLocation(field = 1, type = path())),
            ),
            issues(Decl.Record("A", listOf(Field("x", nope), Field("y", nope)))),
        )

    @Test
    fun everyOccurrenceInOneTypeIsReported() =
        assertEquals(
            listOf(
                issue(0, UnknownType("Nope"), DeclLocation(field = 0, type = path(Key))),
                issue(0, UnknownType("Nope"), DeclLocation(field = 0, type = path(Value))),
            ),
            issues(Decl.Record("A", listOf(Field("m", Map(nope, nope))))),
        )

    @Test
    fun inVariantMember() =
        assertEquals(
            listOf(issue(0, UnknownType("Nope"), DeclLocation(member = 0, field = 0, type = path()))),
            issues(Decl.Variant("V", listOf(Member("lit", 0, listOf(Field("x", nope)))))),
        )

    @Test
    fun inAlias() =
        assertEquals(listOf(issue(0, UnknownType("Nope"), DeclLocation(type = path(Inner)))), issues(Decl.Alias("A", Option(nope))))

    @Test
    fun caseSensitive() =
        assertEquals(
            listOf(issue(0, UnknownType("foo"), DeclLocation(field = 0, type = path()))),
            issues(Decl.Record("A", listOf(Field("x", Type.Ref("foo")))), Decl.Alias("Foo", Bool)),
        )

    @Test
    fun knownTypesPass() {
        assertEquals(
            emptyList(),
            issues(
                Decl.Record("A", listOf(Field("b", Type.Ref("B")))),
                Decl.Alias("B", Seq(Type.Ref("C"))),
                Decl.Variant("C", listOf(Member("a", 0))),
            ),
        )
    }

    @Suppress("KotlinMisorderedAssertEqualsArguments")
    @Test
    fun refs() {
        assertEquals(setOf("A"), Type.Ref("A").refs())
        assertEquals(setOf("A"), Seq(Option(Type.Ref("A"))).refs())
        assertEquals(emptySet(), Bool.refs())
        assertEquals(emptySet(), Seq(Str()).refs())
    }
}
