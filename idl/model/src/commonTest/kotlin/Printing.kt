package xyz.malefic.parz.idl.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Printing values and value paths for messages.
 */
class Printing {
    private val hi = Value.Str("hi")

    @Test
    fun primitivesPrintAsInAParzFile() {
        assertEquals("()", Value.Void.pretty)
        assertEquals("true", Value.Bool(true).pretty)
        assertEquals("3", Value.Id(3).pretty)
        assertEquals("#xc1c2", Value.Bytes(byteArrayOf(0xc1.toByte(), 0xc2.toByte())).pretty)
        assertEquals("-1.05", dec(-105, 2).pretty)
        assertEquals("\"a \\\"b\\\"\\n\\\\ \\u{1b}\"", Value.Str("a \"b\"\n\\ \u001b").pretty)
    }

    @Test
    fun containersPrintAsInAParzFile() {
        assertEquals("none", Value.None.pretty)
        assertEquals("(some (some ()))", Value.Some(Value.Some(Value.Void)).pretty)
        assertEquals("(true false)", Value.Seq(listOf(Value.Bool(true), Value.Bool(false))).pretty)
        assertEquals("((\"hi\" 1) (\"yo\" 2))", Value.Map(mapOf(hi to dec(1), Value.Str("yo") to dec(2))).pretty)
        assertEquals("((x \"hi\") (y none))", Value.Record(mapOf("x" to hi, "y" to Value.None)).pretty)
        assertEquals("pending", Value.Variant("pending").pretty)
        assertEquals("(failed (reason \"hi\"))", Value.Variant("failed", mapOf("reason" to hi)).pretty)
    }

    @Test
    fun emptyPathIsTheRoot() = assertEquals("root", emptyList<Segment>().pretty)

    @Test
    fun pathsReadLikeAccessors() {
        assertEquals(
            "paras[0].body[0]::goTo.target",
            listOf(
                Segment.Field("paras"),
                Segment.Index(0),
                Segment.Field("body"),
                Segment.Index(0),
                Segment.Member("goTo"),
                Segment.Field("target"),
            ).pretty,
        )
        assertEquals("[2]?.x", listOf(Segment.Index(2), Segment.Inner, Segment.Field("x")).pretty)
        assertEquals("goTo.target", listOf(Segment.Member("goTo"), Segment.Field("target")).pretty)
    }

    @Test
    fun mapKeyAndEntryDiffer() {
        assertEquals("m[\"hi\"]", listOf(Segment.Field("m"), Segment.Entry(hi)).pretty)
        assertEquals("m{\"hi\"}", listOf(Segment.Field("m"), Segment.Key(hi)).pretty)
    }
}
