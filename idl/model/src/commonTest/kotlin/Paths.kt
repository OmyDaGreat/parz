package xyz.malefic.parz.idl.model

import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.Type.Collection.Single.Option
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Mismatch paths through nested types.
 */
class Paths {
    private val schema =
        Schema(
            listOf(
                Decl.Record("Holder", listOf(Field("expr", Type.Ref("Expr")))),
                Decl.Variant(
                    "Expr",
                    listOf(
                        Member("lit", 0, listOf(Field("text", Str()))),
                        Member("neg", 1, listOf(Field("inner", Type.Ref("Expr")))),
                    ),
                ),
            ),
        )

    private fun lit(text: Value) = Value.Variant("lit", mapOf("text" to text))

    private fun neg(inner: Value) = Value.Variant("neg", mapOf("inner" to inner))

    @Test
    fun optionInner() =
        assertEquals(
            listOf(ConformanceIssue(listOf(Segment.Inner), ConformanceKind.WrongKind("bool", "string"))),
            Option(Bool) check Value.Some(Value.Str("x")),
        )

    @Test
    fun seqIndices() =
        assertEquals(
            listOf(
                ConformanceIssue(listOf(Segment.Index(1)), ConformanceKind.WrongKind("bool", "string")),
                ConformanceIssue(listOf(Segment.Index(3)), ConformanceKind.WrongKind("bool", "void")),
            ),
            Seq(Bool) check Value.Seq(listOf(Value.Bool(true), Value.Str(""), Value.Bool(false), Value.Void)),
        )

    @Test
    fun recordThroughVariants() =
        assertEquals(
            listOf(
                ConformanceIssue(
                    listOf(
                        Segment.Field("expr"),
                        Segment.Member("neg"),
                        Segment.Field("inner"),
                        Segment.Member("lit"),
                        Segment.Field("text"),
                    ),
                    ConformanceKind.WrongKind("string", "bool"),
                ),
            ),
            Type.Ref("Holder").check(Value.Record(mapOf("expr" to neg(lit(Value.Bool(true))))), schema),
        )

    @Test
    fun seqOfRecords() =
        assertEquals(
            listOf(ConformanceIssue(listOf(Segment.Index(1), Segment.Field("expr")), ConformanceKind.MissingField("expr"))),
            Seq(Type.Ref("Holder")).check(
                Value.Seq(listOf(Value.Record(mapOf("expr" to lit(Value.Str("ok")))), Value.Record(emptyMap()))),
                schema,
            ),
        )

    @Test
    fun deepRecursionAccepted() = Type.Ref("Expr").assertAccepts(neg(neg(neg(lit(Value.Str("x"))))), schema = schema)
}
