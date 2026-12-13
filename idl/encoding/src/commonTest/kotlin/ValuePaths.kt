package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.idl.model.Segment
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Type.Collection.Map
import xyz.malefic.parz.idl.model.Type.Collection.Single.Option
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Finding the source span a value path points at with [Sexp.at].
 */
class ValuePaths {
    private fun spanAt(
        source: String,
        type: Type,
        vararg path: Segment,
    ) = collecting { readSexps(source) }.value.single().at(path.toList(), decodeOk(source, type))

    @Test
    fun emptyPathIsTheWholeValue() {
        val source = "(true false)"
        assertEquals(source.span(source), spanAt(source, Seq(Bool)))
    }

    @Test
    fun indexAndInner() {
        val source = "((some true) none (some false))"
        assertEquals(source.span("false"), spanAt(source, Seq(Option(Bool)), Segment.Index(2), Segment.Inner))
    }

    @Test
    fun entriesAreFoundByPositionNotByHowTheKeyIsWritten() {
        val source = "((1.0 \"a\") (2.5 \"b\"))"
        val type = Map(decimal(0, 1000, 2), Str())
        assertEquals(source.span("\"b\""), spanAt(source, type, Segment.Entry(dec(250, 2))))
        assertEquals(source.span("2.5"), spanAt(source, type, Segment.Key(dec(250, 2))))
    }

    @Test
    fun recordFieldsAndVariantMembers() {
        val source = "((lines (((amount 1.00) (note none)))) (status (failed (why \"card\") (code 255))))"
        assertEquals(source.span("1.00"), spanAt(source, order, Segment.Field("lines"), Segment.Index(0), Segment.Field("amount")))
        assertEquals(
            source.span("255"),
            spanAt(source, order, Segment.Field("status"), Segment.Member("failed"), Segment.Field("code")),
        )
    }

    @Test
    fun aPathPastTheSourceStopsAtTheDeepestPartReached() {
        val source = "(true false)"
        assertEquals(source.span(source), spanAt(source, Seq(Bool), Segment.Index(5)))
    }
}
