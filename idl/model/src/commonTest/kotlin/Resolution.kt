package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.ok
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Looking up and resolving declarations in a [Schema].
 */
class Resolution {
    private val record = Decl.Record("R", listOf(Field("x", Bool)))
    private val variant = Decl.Variant("V", listOf(Member("a", 0)))
    private val schema =
        Schema(
            listOf(
                record,
                variant,
                Decl.Alias("ToR", Type.Ref("R")),
                Decl.Alias("ToToR", Type.Ref("ToR")),
                Decl.Alias("Flag", Bool),
            ),
        )

    @Test
    fun get() {
        assertEquals(record, schema["R"])
        assertNull(schema["Missing"])
    }

    @Test
    fun resolveDecls() {
        assertEquals(Resolved.Record(record), schema.resolve(Type.Ref("R")))
        assertEquals(Resolved.Variant(variant), schema.resolve(Type.Ref("V")))
    }

    @Test
    fun resolveThroughAliases() {
        assertEquals(Resolved.Record(record), schema.resolve(Type.Ref("ToToR")))
        assertEquals(Resolved.Other(Bool), schema.resolve(Type.Ref("Flag")))
    }

    @Test
    fun resolveNonRef() = assertEquals(Resolved.Other(Seq(Bool)), schema.resolve(Seq(Bool)))

    @Test
    fun resolveUnknown() {
        assertFailsWith<IllegalStateException> { schema.resolve(Type.Ref("Missing")) }
    }

    @Test
    fun invalidSchemaThrows() {
        assertFailsWith<IllegalArgumentException> { Schema(listOf(Decl.Alias("A", Type.Ref("Missing")))) }
    }

    @Test
    fun emptySchema() {
        assertTrue(Schema.EMPTY.decls.isEmpty())
        assertTrue(Schema.EMPTY.validate().ok)
    }

    @Test
    fun validateMatchesFreeFunction() = assertEquals(validate(schema.decls), schema.validate())
}
