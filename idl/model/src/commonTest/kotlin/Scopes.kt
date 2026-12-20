package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.id
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateTable
import xyz.malefic.parz.idl.model.SchemaKind.MisplacedTable
import xyz.malefic.parz.idl.model.Type.Collection.Map
import xyz.malefic.parz.idl.model.Type.Collection.Single.Option
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Collection.Single.Table
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Id
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Scoped tables: an `id<T>` points into the innermost `table<T>` held by an enclosing record or member, and a `table<T>` may
 * only be a field's (or an alias's) type (IDL110), at most once per target in one record or member (IDL111).
 */
class Scopes {
    /**
     * ```
     * variant Stmt { goTo(target: id<Para>), stop }
     * record Para { body: seq<Stmt> }
     * record Prog { paras: table<Para>, entry: id<Para>, nested: seq<Prog> }
     * record Pair { prog: Prog, stray: Para }
     * variant Unit { program(paras: table<Para>, entry: id<Para>), empty }
     * type Paras = table<Para>
     * record Aliased { paras: Paras, entry: id<Para> }
     * ```
     */
    private val schema =
        Schema(
            listOf(
                Decl.Variant("Stmt", listOf(Member("goTo", 0, listOf(Field("target", Id("Para")))), Member("stop", 1))),
                Decl.Record("Para", listOf(Field("body", Seq(Type.Ref("Stmt"))))),
                Decl.Record(
                    "Prog",
                    listOf(Field("paras", Table(Type.Ref("Para"))), Field("entry", Id("Para")), Field("nested", Seq(Type.Ref("Prog")))),
                ),
                Decl.Record("Pair", listOf(Field("prog", Type.Ref("Prog")), Field("stray", Type.Ref("Para")))),
                Decl.Variant(
                    "Unit",
                    listOf(
                        Member("program", 0, listOf(Field("paras", Table(Type.Ref("Para"))), Field("entry", Id("Para")))),
                        Member("empty", 1),
                    ),
                ),
                Decl.Alias("Paras", Table(Type.Ref("Para"))),
                Decl.Record("Aliased", listOf(Field("paras", Type.Ref("Paras")), Field("entry", Id("Para")))),
            ),
        )

    private val stop = Value.Variant("stop")

    private fun goTo(n: Int) = Value.Variant("goTo", mapOf("target" to Value.Id(n)))

    private fun para(vararg stmts: Value) = Value.Record(mapOf("body" to Value.Seq(stmts.toList())))

    private fun paras(n: Int) = Value.Seq(List(n) { para(stop) })

    private fun prog(
        paras: Value.Seq,
        entry: Int = 0,
        vararg nested: Value,
    ) = Value.Record(mapOf("paras" to paras, "entry" to Value.Id(entry), "nested" to Value.Seq(nested.toList())))

    private fun references(
        value: Value,
        root: String,
    ) = checkReferences(value, Type.Ref(root), schema)

    private val goToTarget = listOf(Segment.Member("goTo"), Segment.Field("target"))

    // Value checks

    @Test
    fun nestedProgramsEachUseTheirOwnTable() {
        val inner = prog(Value.Seq(listOf(para(goTo(1)), para(goTo(0)))), entry = 1)
        val outer = prog(Value.Seq(listOf(para(goTo(0)))), 0, inner)
        assertEquals(emptyList(), Type.Ref("Prog").check(outer, schema))
        assertEquals(emptyList(), references(outer, "Prog"))
    }

    @Test
    fun innerTableHidesTheOuterOne() {
        val outer = prog(paras(10), 0, prog(paras(2), entry = 5))
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(Segment.Field("nested"), Segment.Index(0), Segment.Field("entry")),
                    ConformanceKind.DanglingId("Para", Value.Id(5), 2),
                ),
            ),
            references(outer, "Prog"),
        )
    }

    @Test
    fun innerIdsInsideTableEntriesUseTheInnerTable() {
        val inner = prog(Value.Seq(listOf(para(goTo(3)))))
        val outer = prog(paras(10), 0, inner)
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(
                        Segment.Field("nested"),
                        Segment.Index(0),
                        Segment.Field("paras"),
                        Segment.Index(0),
                        Segment.Field("body"),
                        Segment.Index(0),
                    ) +
                        goToTarget,
                    ConformanceKind.DanglingId("Para", Value.Id(3), 1),
                ),
            ),
            references(outer, "Prog"),
        )
    }

    @Test
    fun outerIdsDoNotSeeInnerTables() {
        val outer = prog(paras(1), 3, prog(paras(5)))
        assertEquals(
            listOf(ConformanceIssue(listOf(Segment.Field("entry")), ConformanceKind.DanglingId("Para", Value.Id(3), 1))),
            references(outer, "Prog"),
        )
    }

    @Test
    fun siblingProgramsHaveTheirOwnTables() {
        val value = Value.Seq(listOf(prog(paras(1)), prog(paras(3), entry = 2)))
        assertEquals(emptyList(), checkReferences(value, Seq(Type.Ref("Prog")), schema))
    }

    @Test
    fun idInASiblingSubtreeHasNoTable() {
        val value = Value.Record(mapOf("prog" to prog(paras(3)), "stray" to para(goTo(0))))
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(Segment.Field("stray"), Segment.Field("body"), Segment.Index(0)) + goToTarget,
                    ConformanceKind.MissingTable("Para"),
                ),
            ),
            references(value, "Pair"),
        )
    }

    @Test
    fun memberPayloadOwnsItsTable() {
        fun program(entry: Int) = Value.Variant("program", mapOf("paras" to paras(1), "entry" to Value.Id(entry)))
        assertEquals(emptyList(), references(program(0), "Unit"))
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(Segment.Member("program"), Segment.Field("entry")),
                    ConformanceKind.DanglingId("Para", Value.Id(1), 1),
                ),
            ),
            references(program(1), "Unit"),
        )
    }

    @Test
    fun aliasedTableFieldOwnsItsTable() {
        fun aliased(entry: Int) = Value.Record(mapOf("paras" to paras(2), "entry" to Value.Id(entry)))
        assertEquals(emptyList(), references(aliased(1), "Aliased"))
        assertEquals(
            listOf(ConformanceIssue(listOf(Segment.Field("entry")), ConformanceKind.DanglingId("Para", Value.Id(2), 2))),
            references(aliased(2), "Aliased"),
        )
    }

    @Test
    fun rootAliasToATableIsInScopeForItsEntries() {
        assertEquals(emptyList(), references(Value.Seq(listOf(para(goTo(1)), para())), "Paras"))
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(Segment.Index(0), Segment.Field("body"), Segment.Index(0)) + goToTarget,
                    ConformanceKind.DanglingId("Para", Value.Id(2), 2),
                ),
            ),
            references(Value.Seq(listOf(para(goTo(2)), para())), "Paras"),
        )
    }

    // Schema validation

    private val p = Decl.Record("P", listOf(Field("x", Bool)))
    private val q = Decl.Record("Q", listOf(Field("y", Bool)))
    private val ps = Decl.Alias("Ps", Table(Type.Ref("P")))
    private val tableOfP = Table(Type.Ref("P"))

    @Test
    fun tableInASeqFieldIsMisplaced() {
        val issues = issues(p, Decl.Record("A", listOf(Field("t", Seq(tableOfP)))))
        assertEquals(listOf(issue(1, MisplacedTable(tableOfP), DeclLocation(field = 0, type = path(Step.Inner)))), issues)
        assertEquals("`table<P>` must be a field's whole type, not nested in another type", issues.single().kind.message)
    }

    @Test
    fun tablesInOptionsAndMapValuesAreMisplaced() =
        assertEquals(
            listOf(
                issue(1, MisplacedTable(tableOfP), DeclLocation(field = 0, type = path(Step.Inner))),
                issue(1, MisplacedTable(tableOfP), DeclLocation(field = 1, type = path(Step.Value))),
            ),
            issues(p, Decl.Record("A", listOf(Field("o", Option(tableOfP)), Field("m", Map(Str(), tableOfP))))),
        )

    @Test
    fun tableNestedInAMemberIsMisplaced() =
        assertEquals(
            listOf(issue(1, MisplacedTable(tableOfP), DeclLocation(member = 0, field = 0, type = path(Step.Inner)))),
            issues(p, Decl.Variant("V", listOf(Member("m", 0, listOf(Field("t", Seq(tableOfP))))))),
        )

    @Test
    fun tableNestedInAnAliasIsMisplaced() =
        assertEquals(
            listOf(issue(1, MisplacedTable(tableOfP), DeclLocation(type = path(Step.Inner)))),
            issues(p, Decl.Alias("T", Option(tableOfP))),
        )

    @Test
    fun aliasToATableIsFineAsAFieldType() {
        assertEquals(emptyList(), issues(p, ps, Decl.Record("A", listOf(Field("t", Type.Ref("Ps")), Field("e", Id("P"))))))
    }

    @Test
    fun aliasToATableNestedInAFieldIsMisplaced() =
        assertEquals(
            listOf(issue(2, MisplacedTable(Type.Ref("Ps")), DeclLocation(field = 0, type = path(Step.Inner)))),
            issues(p, ps, Decl.Record("A", listOf(Field("t", Seq(Type.Ref("Ps")))))),
        )

    @Test
    fun aliasToATableNestedInAnotherAliasIsMisplaced() =
        assertEquals(
            listOf(issue(2, MisplacedTable(Type.Ref("Ps")), DeclLocation(type = path(Step.Inner)))),
            issues(p, ps, Decl.Alias("T", Option(Type.Ref("Ps")))),
        )

    @Test
    fun aliasChainToATableIsFineAsAFieldType() {
        val again = Decl.Alias("Again", Type.Ref("Ps"))
        assertEquals(emptyList(), issues(p, ps, again, Decl.Record("A", listOf(Field("t", Type.Ref("Again"))))))
    }

    @Test
    fun nestedTableOfAnUnknownTargetDoesNotThrow() {
        assertEquals(
            listOf("IDL101", "IDL110"),
            kinds(Decl.Record("A", listOf(Field("t", Seq(Table(Type.Ref("Nope"))))))).map { it.id }.sorted(),
        )
    }

    @Test
    fun nestedTableOfAnUnnamedTypeIsAlsoMisplaced() {
        assertEquals(
            listOf("IDL109", "IDL110"),
            kinds(Decl.Record("A", listOf(Field("t", Seq(Table(Bool)))))).map { it.id }.sorted(),
        )
    }

    @Test
    fun twoTableFieldsForOneTarget() {
        val issues = issues(p, Decl.Record("A", listOf(Field("a", tableOfP), Field("b", tableOfP))))
        assertEquals(listOf(issue(1, DuplicateTable("P"), DeclLocation(field = 1))), issues)
        assertEquals("duplicate `table<P>`", issues.single().kind.message)
    }

    @Test
    fun twoTableFieldsForOneTargetThroughAnAlias() =
        assertEquals(
            listOf(issue(2, DuplicateTable("P"), DeclLocation(field = 1))),
            issues(p, ps, Decl.Record("A", listOf(Field("a", tableOfP), Field("b", Type.Ref("Ps"))))),
        )

    @Test
    fun twoTableFieldsForOneTargetInAMember() =
        assertEquals(
            listOf(issue(1, DuplicateTable("P"), DeclLocation(member = 0, field = 1))),
            issues(p, Decl.Variant("V", listOf(Member("m", 0, listOf(Field("a", tableOfP), Field("b", tableOfP)))))),
        )

    @Test
    fun tablesForDifferentTargetsAreFine() {
        assertEquals(emptyList(), issues(p, q, Decl.Record("A", listOf(Field("a", tableOfP), Field("b", Table(Type.Ref("Q")))))))
    }

    @Test
    fun sameTargetInDifferentMembersIsFine() {
        val members = listOf(Member("a", 0, listOf(Field("t", tableOfP))), Member("b", 1, listOf(Field("t", tableOfP))))
        assertEquals(emptyList(), issues(p, Decl.Variant("V", members)))
    }
}
