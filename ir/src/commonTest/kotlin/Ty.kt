import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.idl.model.Decl
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Value
import xyz.malefic.parz.ir.irSchema
import xyz.malefic.parz.ir.toType
import kotlin.test.Test
import kotlin.test.assertEquals

class Ty {
    private fun ty(
        name: String,
        vararg fields: Pair<String, Value>,
    ) = Value.Variant(name, mapOf(*fields))

    private fun int(n: Int) = Value.Decimal(BigInteger(n), 0)

    @Test
    fun everyTyMemberIsCovered() {
        val ty = irSchema.decls.single { it.name == "Ty" } as Decl.Variant
        assertEquals(
            listOf("unit", "bool", "id", "bytes", "string", "decimal", "option", "seq", "table", "map", "ref"),
            ty.members.map { it.name },
        )
    }

    @Test
    fun primitives() {
        assertEquals(Type.Primitive.Unit, ty("unit").toType())
        assertEquals(Type.Primitive.Bool, ty("bool").toType())
        assertEquals(Type.Primitive.Id("Proc"), ty("id", "target" to Value.Str("Proc")).toType())
    }

    @Test
    fun lengths() {
        assertEquals(Type.Primitive.Bytes(4, null), ty("bytes", "minLen" to int(4), "maxLen" to Value.None).toType())
        assertEquals(Type.Primitive.Bytes(0, 16), ty("bytes", "minLen" to int(0), "maxLen" to Value.Some(int(16))).toType())
        assertEquals(Type.Primitive.Str(null), ty("string", "maxLen" to Value.None).toType())
        assertEquals(Type.Primitive.Str(10), ty("string", "maxLen" to Value.Some(int(10))).toType())
    }

    @Test
    fun decimals() {
        assertEquals(
            Type.Primitive.Decimal(BigInteger(-999), BigInteger(999), 2),
            ty("decimal", "min" to Value.Some(int(-999)), "max" to Value.Some(int(999)), "scale" to int(2)).toType(),
        )
        assertEquals(
            Type.Primitive.Decimal(BigInteger(0), null, 0),
            ty("decimal", "min" to Value.Some(int(0)), "max" to Value.None, "scale" to int(0)).toType(),
        )
        assertEquals(
            Type.Primitive.Decimal(null, null, 3),
            ty("decimal", "min" to Value.None, "max" to Value.None, "scale" to int(3)).toType(),
        )
    }

    @Test
    fun collectionsAndRefs() {
        val bool = ty("bool")
        assertEquals(Type.Collection.Single.Option(Type.Primitive.Bool), ty("option", "inner" to bool).toType())
        assertEquals(Type.Collection.Single.Seq(Type.Primitive.Bool), ty("seq", "inner" to bool).toType())
        assertEquals(
            Type.Collection.Single.Table(Type.Ref("Proc")),
            ty("table", "inner" to ty("ref", "name" to Value.Str("Proc"))).toType(),
        )
        assertEquals(
            Type.Collection.Map(Type.Primitive.Str(null), Type.Primitive.Bool),
            ty("map", "key" to ty("string", "maxLen" to Value.None), "value" to bool).toType(),
        )
    }
}
