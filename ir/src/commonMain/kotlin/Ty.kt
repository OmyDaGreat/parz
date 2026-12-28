package xyz.malefic.parz.ir

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Value

/**
 * A field of a record, or of a variant's payload.
 */
operator fun Value.get(field: String): Value =
    when (this) {
        is Value.Record -> fields.getValue(field)
        is Value.Variant -> payload.getValue(field)
        else -> error("no field `$field` on a $kind")
    }

/**
 * The items of a `seq` (or `table`) value.
 */
val Value.items: List<Value> get() = (this as Value.Seq).items

/**
 * The member name of a variant value; for an enum, the value itself.
 */
val Value.tag: String get() = (this as Value.Variant).name

/**
 * The text of a `string` value.
 */
val Value.text: String get() = (this as Value.Str).v

/**
 * The index of an `id` value.
 */
val Value.index: Int get() = (this as Value.Id).index

/**
 * The unscaled value of a scale-0 `decimal` value.
 */
val Value.integer: BigInteger get() = (this as Value.Decimal).unscaled

/**
 * An `option` value's inner value, or null for `none`.
 */
fun Value.orNull(): Value? =
    when (this) {
        is Value.Some -> v
        Value.None -> null
        else -> error("expected an option, got a $kind")
    }

/**
 * The IDL type an IR `Ty` value stands for. Every `Ty` member has a counterpart in [Type] (the "duplicate first" decision).
 */
fun Value.toType(): Type =
    when (tag) {
        "unit" -> {
            Type.Primitive.Unit
        }

        "bool" -> {
            Type.Primitive.Bool
        }

        "id" -> {
            Type.Primitive.Id(this["target"].text)
        }

        "bytes" -> {
            Type.Primitive.Bytes(this["minLen"].length(), this["maxLen"].orNull()?.length())
        }

        "string" -> {
            Type.Primitive.Str(this["maxLen"].orNull()?.length())
        }

        "decimal" -> {
            Type.Primitive
                .Decimal(this["min"].orNull()?.integer, this["max"].orNull()?.integer, this["scale"].integer.intValue(true))
        }

        "option" -> {
            Type.Collection.Single.Option(this["inner"].toType())
        }

        "seq" -> {
            Type.Collection.Single.Seq(this["inner"].toType())
        }

        "table" -> {
            Type.Collection.Single.Table(this["inner"].toType())
        }

        "map" -> {
            Type.Collection.Map(this["key"].toType(), this["value"].toType())
        }

        "ref" -> {
            Type.Ref(this["name"].text)
        }

        else -> {
            error("unknown Ty `$tag`")
        }
    }

private fun Value.length(): Long = integer.longValue(true)
