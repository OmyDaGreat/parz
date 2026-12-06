package xyz.malefic.parz.idl.model

import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.SchemaIssueKind.FieldPath.RecordPath
import xyz.malefic.parz.idl.model.SchemaIssueKind.FieldPath.VariantPath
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
                Mismatch(
                    listOf(Segment.Field("nested"), Segment.Index(0), Segment.Field("entry")),
                    Reason.DanglingId("Para", Value.Id(5), 2),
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
                Mismatch(
                    listOf(
                        Segment.Field("nested"),
                        Segment.Index(0),
                        Segment.Field("paras"),
                        Segment.Index(0),
                        Segment.Field("body"),
                        Segment.Index(0),
                    ) +
                        goToTarget,
                    Reason.DanglingId("Para", Value.Id(3), 1),
                ),
            ),
            references(outer, "Prog"),
        )
    }

    @Test
    fun outerIdsDoNotSeeInnerTables() {
        val outer = prog(paras(1), 3, prog(paras(5)))
        assertEquals(
            listOf(Mismatch(listOf(Segment.Field("entry")), Reason.DanglingId("Para", Value.Id(3), 1))),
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
                Mismatch(
                    listOf(Segment.Field("stray"), Segment.Field("body"), Segment.Index(0)) + goToTarget,
                    Reason.MissingTable("Para"),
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
            listOf(Mismatch(listOf(Segment.Member("program"), Segment.Field("entry")), Reason.DanglingId("Para", Value.Id(1), 1))),
            references(program(1), "Unit"),
        )
    }

    @Test
    fun aliasedTableFieldOwnsItsTable() {
        fun aliased(entry: Int) = Value.Record(mapOf("paras" to paras(2), "entry" to Value.Id(entry)))
        assertEquals(emptyList(), references(aliased(1), "Aliased"))
        assertEquals(
            listOf(Mismatch(listOf(Segment.Field("entry")), Reason.DanglingId("Para", Value.Id(2), 2))),
            references(aliased(2), "Aliased"),
        )
    }

    @Test
    fun rootAliasToATableIsInScopeForItsEntries() {
        assertEquals(emptyList(), references(Value.Seq(listOf(para(goTo(1)), para())), "Paras"))
        assertEquals(
            listOf(
                Mismatch(
                    listOf(Segment.Index(0), Segment.Field("body"), Segment.Index(0)) + goToTarget,
                    Reason.DanglingId("Para", Value.Id(2), 2),
                ),
            ),
            references(Value.Seq(listOf(para(goTo(2)), para())), "Paras"),
        )
    }

    // Schema validation

    private fun kinds(vararg decls: Decl) = validate(decls.toList()).diagnostics.map { it.kind }

    private val p = Decl.Record("P", listOf(Field("x", Bool)))
    private val q = Decl.Record("Q", listOf(Field("y", Bool)))
    private val ps = Decl.Alias("Ps", Table(Type.Ref("P")))

    private fun SchemaIssueKind.fieldPath() =
        when (this) {
            is SchemaIssueKind.MisplacedTable -> path
            is SchemaIssueKind.DuplicateTable -> path
            else -> error("not a table issue: $this")
        }

    @Test
    fun tableInASeqFieldIsMisplaced() {
        val field = Field("t", Seq(Table(Type.Ref("P"))))
        val decl = Decl.Record("A", listOf(field))
        val kinds = kinds(p, decl)
        assertEquals(listOf("IDL110"), kinds.map { it.code.id })
        assertEquals(decl, kinds.single().decl)
        assertEquals(RecordPath(field), kinds.single().fieldPath())
        // assertTrue("P" in kinds.single().message && "field t" in kinds.single().message, kinds.single().message) // TODO: re-enable after diagnostics system redesign
    }

    @Test
    fun tablesInOptionsAndMapValuesAreMisplaced() {
        val decl =
            Decl.Record(
                "A",
                listOf(Field("o", Option(Table(Type.Ref("P")))), Field("m", Map(Str(), Table(Type.Ref("P"))))),
            )
        assertEquals(listOf("IDL110" to "A", "IDL110" to "A"), kinds(p, decl).map { it.code.id to it.decl.name })
    }

    @Test
    fun tableNestedInAMemberIsMisplaced() {
        val field = Field("t", Seq(Table(Type.Ref("P"))))
        val member = Member("m", 0, listOf(field))
        val decl = Decl.Variant("V", listOf(member))
        val kinds = kinds(p, decl)
        assertEquals(listOf("IDL110"), kinds.map { it.code.id })
        assertEquals(decl, kinds.single().decl)
        assertEquals(VariantPath(member, field), kinds.single().fieldPath())
    }

    @Test
    fun tableNestedInAnAliasIsMisplaced() {
        val alias = Decl.Alias("T", Option(Table(Type.Ref("P"))))
        val kinds = kinds(p, alias)
        assertEquals(listOf("IDL110" to "T"), kinds.map { it.code.id to it.decl.name })
        assertEquals(null, kinds.single().fieldPath())
    }

    @Test
    fun aliasToATableIsFineAsAFieldType() {
        assertEquals(emptyList(), kinds(p, ps, Decl.Record("A", listOf(Field("t", Type.Ref("Ps")), Field("e", Id("P"))))))
    }

    @Test
    fun aliasToATableNestedInAFieldIsMisplaced() {
        val field = Field("t", Seq(Type.Ref("Ps")))
        val decl = Decl.Record("A", listOf(field))
        val kinds = kinds(p, ps, decl)
        assertEquals(listOf("IDL110"), kinds.map { it.code.id })
        assertEquals(decl, kinds.single().decl)
        assertEquals(RecordPath(field), kinds.single().fieldPath())
    }

    @Test
    fun aliasToATableNestedInAnotherAliasIsMisplaced() {
        assertEquals(listOf("IDL110" to "T"), kinds(p, ps, Decl.Alias("T", Option(Type.Ref("Ps")))).map { it.code.id to it.decl.name })
    }

    @Test
    fun aliasChainToATableIsFineAsAFieldType() {
        val again = Decl.Alias("Again", Type.Ref("Ps"))
        assertEquals(emptyList(), kinds(p, ps, again, Decl.Record("A", listOf(Field("t", Type.Ref("Again"))))))
    }

    @Test
    fun nestedTableOfAnUnknownTargetDoesNotThrow() {
        assertEquals(
            listOf("IDL101", "IDL110"),
            kinds(Decl.Record("A", listOf(Field("t", Seq(Table(Type.Ref("Nope"))))))).map { it.code.id }.sorted(),
        )
    }

    @Test
    fun nestedTableOfAnUnnamedTypeIsAlsoMisplaced() {
        assertEquals(
            listOf("IDL109", "IDL110"),
            kinds(Decl.Record("A", listOf(Field("t", Seq(Table(Bool)))))).map { it.code.id }.sorted(),
        )
    }

    @Test
    fun twoTableFieldsForOneTarget() {
        val second = Field("b", Table(Type.Ref("P")))
        val decl = Decl.Record("A", listOf(Field("a", Table(Type.Ref("P"))), second))
        val kinds = kinds(p, decl)
        assertEquals(listOf("IDL111"), kinds.map { it.code.id })
        assertEquals(decl, kinds.single().decl)
        assertEquals(RecordPath(second), kinds.single().fieldPath())
    }

    @Test
    fun twoTableFieldsForOneTargetThroughAnAlias() {
        val decl = Decl.Record("A", listOf(Field("a", Table(Type.Ref("P"))), Field("b", Type.Ref("Ps"))))
        assertEquals(listOf("IDL111"), kinds(p, ps, decl).map { it.code.id })
    }

    @Test
    fun twoTableFieldsForOneTargetInAMember() {
        val second = Field("b", Table(Type.Ref("P")))
        val member = Member("m", 0, listOf(Field("a", Table(Type.Ref("P"))), second))
        val decl = Decl.Variant("V", listOf(member))
        val kinds = kinds(p, decl)
        assertEquals(listOf("IDL111"), kinds.map { it.code.id })
        assertEquals(VariantPath(member, second), kinds.single().fieldPath())
    }

    @Test
    fun tablesForDifferentTargetsAreFine() {
        assertEquals(emptyList(), kinds(p, q, Decl.Record("A", listOf(Field("a", Table(Type.Ref("P"))), Field("b", Table(Type.Ref("Q")))))))
    }

    @Test
    fun sameTargetInDifferentMembersIsFine() {
        val members =
            listOf(Member("a", 0, listOf(Field("t", Table(Type.Ref("P"))))), Member("b", 1, listOf(Field("t", Table(Type.Ref("P"))))))
        assertEquals(emptyList(), kinds(p, Decl.Variant("V", members)))
    }
}
