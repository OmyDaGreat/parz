package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.idl.model.Resolved
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal.Rounding.PROHIBITED
import xyz.malefic.parz.idl.model.Value
import xyz.malefic.parz.idl.model.rescale
import kotlin.text.unicode.codePointAt

/**
 * The canonical order of map keys of type [type], which both encoders (Kotlin and OCaml) must follow exactly:
 *
 * - `bool`: `false` before `true`
 * - `decimal`: by numeric value
 * - `id`: by numeric value
 * - `bytes`: byte by byte unsigned comparison, with prefixes first
 * - `string`: by Unicode code point (not UTF-16 code unit)
 * - variant without payloads (enum): by member tag, so reordering members in the IDL doesn't reorder files
 * - alias: the order of its target
 *
 * Keys must already conform to [type]; the schema's map key check guarantees no other key types reach here.
 */
internal fun keyOrder(
    type: Type,
    schema: Schema,
): Comparator<Value> =
    when (type) {
        Type.Primitive.Bool -> {
            compareBy { (it as Value.Bool).v }
        }

        is Type.Primitive.Decimal -> {
            compareBy { (it as Value.Decimal).rescale(type.scale, PROHIBITED).unscaled }
        }

        is Type.Primitive.Id -> {
            compareBy { (it as Value.Id).index }
        }

        is Type.Primitive.Bytes -> {
            Comparator { a, b ->
                val x = (a as Value.Bytes).toByteArray()
                val y = (b as Value.Bytes).toByteArray()
                for (i in 0 until minOf(x.size, y.size)) if (x[i] != y[i]) return@Comparator x[i].toUByte().compareTo(y[i].toUByte())
                x.size - y.size
            }
        }

        is Type.Primitive.Str -> {
            Comparator { a, b -> compareCodePoints((a as Value.Str).v, (b as Value.Str).v) }
        }

        is Type.Ref -> {
            when (val resolved = schema.resolve(type)) {
                is Resolved.Variant -> {
                    val tags = resolved.decl.members.associate { (val name, val tag) -> name to tag }
                    compareBy { tags[(it as Value.Variant).name] }
                }

                is Resolved.Other -> {
                    keyOrder(resolved.type, schema)
                }

                is Resolved.Record -> {
                    error("Records can't be map keys: ${type.name}")
                }
            }
        }

        else -> {
            error("Not a valid map key type: $type")
        }
    }

/** Compares strings by code point, which differs from UTF-16 order when a character above U+FFFF meets one in U+E000–U+FFFF. */
private fun compareCodePoints(
    a: String,
    b: String,
): Int {
    var i = 0
    while (i < a.length && i < b.length) {
        val x = a.codePointAt(i)
        val y = b.codePointAt(i)
        if (x != y) return x.compareTo(y)
        i += x.size
    }
    return a.length - b.length
}
