package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.idl.model.Reason.DanglingId
import xyz.malefic.parz.idl.model.Reason.ExtraField
import xyz.malefic.parz.idl.model.Reason.InexactLength
import xyz.malefic.parz.idl.model.Reason.InexactScale
import xyz.malefic.parz.idl.model.Reason.MissingField
import xyz.malefic.parz.idl.model.Reason.MissingTable
import xyz.malefic.parz.idl.model.Reason.NegativeId
import xyz.malefic.parz.idl.model.Reason.OutOfRange
import xyz.malefic.parz.idl.model.Reason.TooLong
import xyz.malefic.parz.idl.model.Reason.TooShort
import xyz.malefic.parz.idl.model.Reason.UnknownMember
import xyz.malefic.parz.idl.model.Reason.WrongKind
import xyz.malefic.parz.idl.model.Rounding.PROHIBITED
import kotlin.text.unicode.codePointCount

/**
 * A mismatch between a type and a value.
 */
typealias Mismatch = Located<List<Segment>, Reason>

/**
 * A segment of a path, used to locate mismatches.
 */
sealed interface Segment {
    /**
     * A field in a Record or Variant member payload.
     */
    data class Field(
        val name: String,
    ) : Segment

    /**
     * A member in a Variant.
     */
    data class Member(
        val name: String,
    ) : Segment

    /**
     * An index in a [Type.Collection.Single.Seq] or [Type.Collection.Single.Table].
     */
    data class Index(
        val i: Int,
    ) : Segment

    /**
     * A key in a [Type.Collection.Map].
     */
    data class Key(
        val key: Value,
    ) : Segment

    /**
     * The value stored under [key] in a [Type.Collection.Map].
     */
    data class Entry(
        val key: Value,
    ) : Segment

    /**
     * An inner value in a [Type.Collection.Single.Option].
     */
    data object Inner : Segment
}

/**
 * This path as it reads in a message: `.field` (no dot at the start), `::member`, `[index]`, `[key]` for the value under a map
 * key, `{key}` for the key itself, and `?` for an option's inner value. The empty path is `root`.
 */
val List<Segment>.pretty: String get() =
    if (isEmpty()) {
        "root"
    } else {
        buildString {
            for (segment in this@pretty) {
                append(
                    when (segment) {
                        is Segment.Field -> if (isEmpty()) segment.name else ".${segment.name}"
                        is Segment.Member -> if (isEmpty()) segment.name else "::${segment.name}"
                        is Segment.Index -> "[${segment.i}]"
                        is Segment.Entry -> "[${segment.key.pretty}]"
                        is Segment.Key -> "{${segment.key.pretty}}"
                        Segment.Inner -> "?"
                    },
                )
            }
        }
    }

/**
 * A reason for a mismatch.
 */
sealed interface Reason {
    val message: String

    /**
     * The value has a kind differing from the type.
     */
    data class WrongKind(
        val expected: String,
        val actual: String,
    ) : Reason {
        override val message get() = "expected `$expected`, found `$actual`"
    }

    /**
     * The value has a member not reflected in the type.
     */
    data class UnknownMember(
        val name: String,
    ) : Reason {
        override val message get() = "unknown member `$name`"
    }

    /**
     * The value is missing a field from the type.
     */
    data class MissingField(
        val name: String,
    ) : Reason {
        override val message get() = "missing field `$name`"
    }

    /**
     * The value has a field not reflected in the type.
     */
    data class ExtraField(
        val name: String,
    ) : Reason {
        override val message get() = "unknown field `$name`"
    }

    /**
     * The id is at or past the end of its target's table, which has [size] entries.
     */
    data class DanglingId(
        val target: String,
        val id: Value.Id,
        val size: Int,
    ) : Reason {
        override val message get() =
            "id `${id.index}` is past the end of `table<$target>`, which has $size ${if (size == 1) "entry" else "entries"}"
    }

    /**
     * There's an id for [target] but no `table<target>` under the root value.
     */
    data class MissingTable(
        val target: String,
    ) : Reason {
        override val message get() = "no `table<$target>` under the root value"
    }

    /**
     * The id value is negative and should be non-negative.
     */
    data class NegativeId(
        val value: Int,
    ) : Reason {
        override val message get() = "id `$value` must be non-negative"
    }

    /**
     * The value is out of the range of the type.
     */
    data class OutOfRange(
        val value: Value.Decimal,
        val min: Value.Decimal,
        val max: Value.Decimal,
    ) : Reason {
        override val message get() = "`${value.text()}` is out of range `${min.text()}..${max.text()}`"
    }

    /**
     * The value is longer than the maximum length of the type.
     */
    data class TooLong(
        val maxLen: Long,
        val actual: Long,
    ) : Reason {
        override val message get() = "too long: length $actual, at most $maxLen"
    }

    /**
     * The value is shorter than the minimum length of the type.
     */
    data class TooShort(
        val minLen: Long,
        val actual: Long,
    ) : Reason {
        override val message get() = "too short: length $actual, at least $minLen"
    }

    /**
     * The value does not have the expected length from the type.
     */
    data class InexactLength(
        val exactLen: Long,
        val actual: Long,
    ) : Reason {
        override val message get() = "expected length $exactLen, found $actual"
    }

    /**
     * The value has a different scale than the type.
     */
    data class InexactScale(
        val expected: Int,
        val actual: Int,
    ) : Reason {
        override val message get() = "expected at most $expected decimal places, found $actual"
    }
}

/**
 * Report a mismatch at [path].
 */
context(sink: Sink<Mismatch>)
private fun mismatch(
    path: List<Segment>,
    reason: Reason,
) = sink.report(Mismatch(path, reason))

/**
 * Expect a value to be of a certain kind, reporting [WrongKind] at [path] otherwise.
 *
 * @param kind The expected kind of the type
 * @param v The value to be checked
 * @param f Called with the value if it has the expected kind
 */
context(_: Sink<Mismatch>)
private inline fun <reified V : Value> expect(
    kind: String,
    v: Value,
    path: List<Segment>,
    f: (V) -> Unit = {},
) = if (v is V) f(v) else mismatch(path, WrongKind(kind, v.kind))

/**
 * Check a value against a type, resolving any [Type.Ref] through [schema].
 *
 * Decimals are checked strictly: a value is never rounded or clamped, so an inexact or out of range one is a mismatch.
 */
fun Type.check(
    v: Value,
    schema: Schema,
): List<Mismatch> = collecting { checkInto(v, schema) }.diagnostics

/**
 * Check a value against a type, reporting each mismatch to the sink as it's found, with paths starting from [path].
 */
context(_: Sink<Mismatch>)
fun Type.checkInto(
    v: Value,
    schema: Schema,
    path: List<Segment> = emptyList(),
) {
    when (this) {
        Type.Primitive.Void -> {
            expect<Value.Void>(kind, v, path)
        }

        Type.Primitive.Bool -> {
            expect<Value.Bool>(kind, v, path)
        }

        is Type.Primitive.Id -> {
            expect<Value.Id>(kind, v, path) {
                if (it.index < 0) mismatch(path, NegativeId(it.index))
            }
        }

        is Type.Primitive.Bytes -> {
            expect<Value.Bytes>(kind, v, path) {
                val size = it.size.toLong()
                if (exact) {
                    if (size != maxLen) mismatch(path, InexactLength(maxLen, size))
                } else {
                    if (size > maxLen) mismatch(path, TooLong(maxLen, size))
                    if (size < minLen) mismatch(path, TooShort(minLen, size))
                }
            }
        }

        is Type.Primitive.Str -> {
            expect<Value.Str>(kind, v, path) {
                val length = it.v.codePointCount(0, it.v.length)
                if (length > maxLen) mismatch(path, TooLong(maxLen, length.toLong()))
            }
        }

        is Type.Primitive.Decimal -> {
            expect<Value.Decimal>(kind, v, path) { dec ->
                if (!dec.isExactAt(scale)) mismatch(path, InexactScale(scale, dec.scale))
                val common = maxOf(scale, dec.scale)
                val factor = BigInteger.TEN.pow(common - scale)
                if (dec.rescale(common, PROHIBITED).unscaled !in min * factor..max * factor) {
                    mismatch(path, OutOfRange(dec, Value.Decimal(min, scale), Value.Decimal(max, scale)))
                }
            }
        }

        is Type.Collection.Single.Option -> {
            when (v) {
                is Value.None -> Unit
                is Value.Some -> inner.checkInto(v.v, schema, path + Segment.Inner)
                else -> mismatch(path, WrongKind(kind, v.kind))
            }
        }

        is Type.Collection.Single.Seq -> {
            expect<Value.Seq>(kind, v, path) { seq -> checkItems(inner, seq, schema, path) }
        }

        is Type.Collection.Single.Table -> {
            expect<Value.Seq>(kind, v, path) { seq -> checkItems(inner, seq, schema, path) }
        }

        is Type.Collection.Map -> {
            expect<Value.Map>(kind, v, path) { map ->
                map.entries.forEach { (key, value) ->
                    keys.checkInto(key, schema, path + Segment.Key(key))
                    values.checkInto(value, schema, path + Segment.Entry(key))
                }
            }
        }

        is Type.Ref -> {
            when (val resolved = schema.resolve(this)) {
                is Resolved.Record -> resolved.decl.checkInto(v, schema, path)
                is Resolved.Variant -> resolved.decl.checkInto(v, schema, path)
                is Resolved.Other -> resolved.type.checkInto(v, schema, path)
            }
        }
    }
}

context(_: Sink<Mismatch>)
private fun checkItems(
    inner: Type,
    seq: Value.Seq,
    schema: Schema,
    path: List<Segment>,
) = seq.items.forEachIndexed { i, item -> inner.checkInto(item, schema, path + Segment.Index(i)) }

/**
 * Check a value against a record declaration:
 * - Every field must be present
 * - No extra fields may be present
 * - Each field must match up
 */
context(_: Sink<Mismatch>)
private fun Decl.Record.checkInto(
    v: Value,
    schema: Schema,
    path: List<Segment>,
) = expect<Value.Record>("record", v, path) { checkFields(fields, it.fields, schema, path) }

/**
 * Check a value against a variant declaration:
 * - Its name must be one of the members
 * - Every field must be present
 * - No extra fields may be present
 * - Each field must match up
 */
context(_: Sink<Mismatch>)
private fun Decl.Variant.checkInto(
    v: Value,
    schema: Schema,
    path: List<Segment>,
) = expect<Value.Variant>("variant", v, path) { (val name, val payload) ->
    val member = members.find { it.name == name }
    if (member == null) {
        mismatch(path, UnknownMember(name))
    } else {
        checkFields(member.payload, payload, schema, path + Segment.Member(member.name))
    }
}

context(_: Sink<Mismatch>)
private fun checkFields(
    declared: List<Decl.Record.Field>,
    actual: Value.Fields,
    schema: Schema,
    path: List<Segment>,
) {
    declared.forEach { (val name, val type) ->
        val fieldPath = path + Segment.Field(name)
        val value = actual[name]
        if (value != null) type.checkInto(value, schema, fieldPath) else mismatch(fieldPath, MissingField(name))
    }
    val names = declared.mapTo(HashSet()) { it.name }
    actual.keys.filter { it !in names }.forEach { mismatch(path + Segment.Field(it), ExtraField(it)) }
}

/**
 * Check that every `id<T>` inside [value] indexes the nearest enclosing `table<T>`:
 * - An id's table is the closest one owned on the way from the root down to it ([owned]); an inner table hides an outer one
 *   for the same target, and tables in sibling subtrees are out of scope
 * - When [root] is itself a `table<T>` (directly or through an alias), it is in scope everywhere below it
 * - Every id needs a table in scope for its target ([MissingTable])
 * - Every id must be less than that table's size ([DanglingId])
 *
 * [value] must already conform to [root] (see [check]); ids are walked everywhere, including inside table entries and map keys.
 */
fun checkReferences(
    value: Value,
    root: Type,
    schema: Schema,
) = collecting {
    val rootTable = (schema.resolve(root) as? Resolved.Other)?.type as? Type.Collection.Single.Table
    val start = (rootTable?.inner as? Type.Ref)?.let { mapOf(it.name to (value as Value.Seq).items.size) }.orEmpty()
    walk(value, root, schema, emptyList(), start) { type, v, path, scope ->
        if (type is Type.Primitive.Id) {
            val size = scope[type.target]
            when {
                size == null -> mismatch(path, MissingTable(type.target))
                (v as Value.Id).index >= size -> mismatch(path, DanglingId(type.target, v, size))
            }
        }
    }
}.diagnostics

/**
 * The tables owned by one record, or one variant member's payload: a `(T, size)` pair for each of the [declared] fields whose
 * type is `table<T>`, directly or through an alias, where `size` is the number of entries in that field's value in [values].
 *
 * Only a field can own a table (IDL110 rejects tables anywhere else), and the schema checker allows one per target (IDL111), so
 * the pairs have distinct targets.
 */
private fun owned(
    declared: List<Decl.Record.Field>,
    values: Value.Fields,
    schema: Schema,
) = declared.mapNotNull { (val name, val type) ->
    val table = (schema.resolve(type) as? Resolved.Other)?.type as? Type.Collection.Single.Table
    (table?.inner as? Type.Ref)?.let { it.name to (values.getValue(name) as Value.Seq).items.size }
}

/**
 * Visit every (type, value, path) inside a value that conforms to [type], parents before children.
 * Only the member a variant actually holds is walked.
 */
private fun walk(
    value: Value,
    type: Type,
    schema: Schema,
    path: List<Segment>,
    scope: Map<String, Int> = emptyMap(),
    visit: (Type, Value, List<Segment>, Map<String, Int>) -> Unit,
) {
    visit(type, value, path, scope)
    when (type) {
        is Type.Primitive -> {}

        is Type.Collection.Single.Option -> {
            if (value is Value.Some) walk(value.v, type.inner, schema, path + Segment.Inner, scope, visit)
        }

        is Type.Collection.Single.Seq -> {
            (value as Value.Seq).items.forEachIndexed { i, item -> walk(item, type.inner, schema, path + Segment.Index(i), scope, visit) }
        }

        is Type.Collection.Single.Table -> {
            (value as Value.Seq).items.forEachIndexed { i, item -> walk(item, type.inner, schema, path + Segment.Index(i), scope, visit) }
        }

        is Type.Collection.Map -> {
            (value as Value.Map).entries.forEach { (val key, val value) ->
                walk(key, type.keys, schema, path + Segment.Key(key), scope, visit)
                walk(value, type.values, schema, path + Segment.Entry(key), scope, visit)
            }
        }

        is Type.Ref -> {
            when (val resolved = schema.resolve(type)) {
                is Resolved.Record -> {
                    val fields = (value as Value.Record).fields
                    val inner = scope + owned(resolved.decl.fields, fields, schema)
                    resolved.decl.fields.forEach { (val name, val type) ->
                        walk(fields.getValue(name), type, schema, path + Segment.Field(name), inner, visit)
                    }
                }

                is Resolved.Variant -> {
                    (val member = name, val payload) = value as Value.Variant
                    val memberPath = path + Segment.Member(member)
                    val memberPayload =
                        resolved.decl.members
                            .first { it.name == member }
                            .payload
                    val inner = scope + owned(memberPayload, payload, schema)
                    memberPayload.forEach { (val name, val type) ->
                        walk(payload.getValue(name), type, schema, memberPath + Segment.Field(name), inner, visit)
                    }
                }

                is Resolved.Other -> {
                    walk(value, resolved.type, schema, path, scope, visit)
                }
            }
        }
    }
}

/**
 * Check a value against a type with no named declarations to resolve against.
 */
infix fun Type.check(v: Value) = check(v, Schema.EMPTY)

/**
 * Convenience method to check a value against a type, ignoring the specifications of mismatches.
 */
fun Type.accepts(
    v: Value,
    schema: Schema,
) = check(v, schema).isEmpty()

/**
 * Convenience method to check a value against a type with no named declarations, ignoring the specifications of mismatches.
 */
infix fun Type.accepts(v: Value) = accepts(v, Schema.EMPTY)
