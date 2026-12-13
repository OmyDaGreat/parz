package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger

/**
 * Concrete values for the [Type] system. Used for conformance vectors and literals.
 */
sealed interface Value {
    val kind: String

    /**
     * This value as it would be written in a `.parz` file, as near as that can be told without its type: a decimal keeps its own
     * scale, and a table prints like a seq.
     */
    val pretty: String

    data object Void : Value {
        override val kind get() = "void"
        override val pretty get() = "()"
    }

    data class Bool(
        val v: Boolean,
    ) : Value {
        override val kind get() = "bool"
        override val pretty get() = v.toString()
    }

    data class Id(
        val index: Int,
    ) : Value {
        override val kind get() = "id"
        override val pretty get() = index.toString()
    }

    class Bytes(
        bytes: ByteArray,
    ) : Value {
        override val kind get() = "bytes"
        override val pretty get() = "#x${hex()}"
        private val data = bytes.copyOf()

        fun toByteArray() = data.copyOf()

        val size get() = data.size

        fun hex() = data.toHexString()

        override fun toString() = hex()

        override fun equals(other: Any?) = other is Bytes && data.contentEquals(other.data)

        override fun hashCode() = data.contentHashCode()
    }

    data class Str(
        val v: String,
    ) : Value {
        override val kind get() = "string"
        override val pretty get() = quoted(v)
    }

    data class Decimal(
        val unscaled: BigInteger,
        val scale: Int,
    ) : Value {
        override val kind get() = "decimal"
        override val pretty get() = text()
    }

    data object None : Value {
        override val kind get() = "none"
        override val pretty get() = "none"
    }

    data class Some(
        val v: Value,
    ) : Value {
        override val kind get() = "some"
        override val pretty get() = "(some ${v.pretty})"
    }

    data class Seq(
        val items: List<Value>,
    ) : Value {
        override val kind get() = "seq"
        override val pretty get() = items.joinToString(" ", "(", ")") { it.pretty }
    }

    data class Map(
        val entries: kotlin.collections.Map<Value, Value>,
    ) : Value {
        override val kind get() = "map"
        override val pretty get() = entries.entries.joinToString(" ", "(", ")") { "(${it.key.pretty} ${it.value.pretty})" }
    }

    typealias Fields = kotlin.collections.Map<String, Value>

    data class Record(
        val fields: Fields,
    ) : Value {
        override val kind get() = "record"
        override val pretty get() = "(${fields.pretty})"
    }

    data class Variant(
        val name: String,
        val payload: Fields = emptyMap(),
    ) : Value {
        override val kind get() = "variant"
        override val pretty get() = if (payload.isEmpty()) name else "($name ${payload.pretty})"
    }
}

/**
 * Fields as a `.parz` file writes them inside a record or variant: `(name value) ...`.
 */
private val Value.Fields.pretty get() = entries.joinToString(" ") { "(${it.key} ${it.value.pretty})" }

/**
 * [s] as a `.parz` string literal, escaped the way the encoder escapes it.
 */
private fun quoted(s: String) =
    buildString {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.isISOControl()) append("\\u{").append(c.code.toString(16)).append('}') else append(c)
            }
        }
        append('"')
    }
