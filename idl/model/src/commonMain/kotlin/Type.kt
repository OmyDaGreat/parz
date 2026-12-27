package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger

/**
 * The type system for the IDL.
 */
sealed interface Type {
    val kind: String
    val pretty: String

    /**
     * A primitive type. Can be a void, bool, str, or decimal
     */
    sealed interface Primitive : Type {
        /**
         * A void type. Analogous to [Unit].
         */
        data object Void : Primitive {
            override val kind get() = "void"
            override val pretty get() = "void"
        }

        /**
         * A boolean type.
         */
        data object Bool : Primitive {
            override val kind get() = "bool"
            override val pretty get() = "bool"
        }

        /**
         * An id type.
         * @param target The target of the id.
         */
        data class Id(
            val target: String,
        ) : Primitive {
            override val kind get() = "id"
            override val pretty get() = "id<$target>"
        }

        /**
         * A bytes type.
         * @param minLen The minimum length of the bytes.
         * @param maxLen The maximum length of the bytes, or null for no maximum.
         */
        data class Bytes(
            val minLen: Long = 0,
            val maxLen: Long? = null,
        ) : Primitive {
            /**
             * A bytes type with an exact, predetermined length.
             * @param exactLen The exact length of the bytes.
             */
            constructor(exactLen: Long) : this(exactLen, exactLen)

            /**
             * A bytes type with length defined through a range.
             * @param range The range for the length of the bytes.
             */
            constructor(range: ClosedRange<Long>) : this(range.start, range.endInclusive)

            override val kind get() = "bytes"
            override val pretty get() =
                when {
                    maxLen == null && minLen == 0L -> "bytes"
                    maxLen == null -> "bytes($minLen..)"
                    exact -> "bytes($maxLen)"
                    minLen == 0L -> "bytes(..$maxLen)"
                    else -> "bytes($minLen..$maxLen)"
                }

            /**
             * Whether this is a bytes type with an exact length.
             */
            val exact = minLen == maxLen

            init {
                requireShape(bytesShape(minLen, maxLen))
            }
        }

        /**
         * A string type. Its length is counted in Unicode code points, so a character above U+FFFF counts once.
         * @param maxLen The maximum length, or null for no maximum. 0 is allowed: `string(0)` holds only `""`.
         */
        data class Str(
            val maxLen: Long? = null,
        ) : Primitive {
            override val kind get() = "string"
            override val pretty get() = if (maxLen == null) "string" else "string($maxLen)"

            init {
                maxLen?.apply { requireShape(strShape(this)) }
            }
        }

        /**
         * A decimal type: the values from [min] to [max] (inclusive, unscaled) at [scale]. [Decimal] types with a [scale] of 0 are
         * referred to as integers.
         *
         * A type is only a set of values. How a computed number is fitted into one (rounding and overflow) is a [DecimalPolicy] given
         * to [coerce], not part of the type.
         *
         * @param bounds The inclusive range of unscaled values. If null, the range is unbounded.
         * @param scale The scale of the decimal type. The number of digits to the right of the decimal point.
         */
        data class Decimal(
            val bounds: Bounds,
            val scale: Int,
        ) : Primitive {
            /**
             * An inclusive range of [BigInteger]s. A null side is open: `Bounds(0, null)` is every non-negative integer, and
             * `Bounds(null, null)` is every integer.
             */
            data class Bounds(
                val min: BigInteger?,
                val max: BigInteger?,
            ) {
                /**
                 * Whether [value] is within both sides that are closed.
                 */
                operator fun contains(value: BigInteger) = (min == null || value >= min) && (max == null || value <= max)

                /**
                 * Both sides multiplied by [factor], open sides staying open.
                 */
                operator fun times(factor: BigInteger) = Bounds(min?.times(factor), max?.times(factor))

                /**
                 * The range as written in a decimal type: `min..max`, with an open side left out (`0..`, `..5`, `..`).
                 */
                val pretty get() = "${min ?: ""}..${max ?: ""}"
            }

            val min = bounds.min
            val max = bounds.max

            constructor(min: BigInteger, max: BigInteger, scale: Int) : this(Bounds(min, max), scale)

            companion object {
                val integerShorthandMap =
                    mapOf(
                        "u8" to Bounds(BigInteger.ZERO, BigInteger(2).pow(8).dec()),
                        "u16" to Bounds(BigInteger.ZERO, BigInteger(2).pow(16).dec()),
                        "u32" to Bounds(BigInteger.ZERO, BigInteger(2).pow(32).dec()),
                        "u64" to Bounds(BigInteger.ZERO, BigInteger(2).pow(64).dec()),
                        "i8" to Bounds(BigInteger(2).pow(7).negate(), BigInteger(2).pow(7).dec()),
                        "i16" to Bounds(BigInteger(2).pow(15).negate(), BigInteger(2).pow(15).dec()),
                        "i32" to Bounds(BigInteger(2).pow(31).negate(), BigInteger(2).pow(31).dec()),
                        "i64" to Bounds(BigInteger(2).pow(63).negate(), BigInteger(2).pow(63).dec()),
                    )

                val shorthandIntegerMap = integerShorthandMap.entries.associate { [name, bounds] -> bounds to name }
            }

            override val kind get() = "decimal"
            override val pretty: String get() {
                if (min == null || max == null) return "decimal(${bounds.pretty}, $scale)"
                val shorthand = shorthandIntegerMap[bounds].takeIf { scale == 0 }
                val precision = (0..38).firstOrNull { BigInteger.TEN.pow(it).dec() == max }.takeIf { min == -max }
                return when {
                    shorthand != null -> shorthand
                    precision != null -> "decimal($precision, $scale)"
                    else -> "decimal($min..$max, $scale)"
                }
            }

            init {
                if (min != null && max != null) requireShape(decimalShape(min, max))
            }
        }
    }

    /**
     * A collection type. Can be an option, a sequence, or a map.
     */
    sealed interface Collection : Type {
        /**
         * A single-value collection type. Can be an option, a sequence, or a table.
         */
        sealed interface Single : Collection {
            val inner: Type
            override val pretty get() = "$kind<${inner.pretty}>"

            /**
             * An option type (nullability). Allows for nested nullability.
             * @param inner The type of the option.
             */
            data class Option(
                override val inner: Type,
            ) : Single {
                override val kind get() = "option"
            }

            /**
             * A sequence type. Analogous to [List].
             * @param inner The type of the sequence's inner value.
             */
            data class Seq(
                override val inner: Type,
            ) : Single {
                override val kind get() = "seq"
            }

            /**
             * A table type.
             * @param inner The type of the table's inner value.
             */
            data class Table(
                override val inner: Type,
            ) : Single {
                override val kind get() = "table"
            }
        }

        /**
         * A map type. Analogous to [kotlin.collections.Map].
         * @param keys The type of the map's keys.
         * @param values The type of the map's values.
         */
        data class Map(
            val keys: Type,
            val values: Type,
        ) : Collection {
            override val kind get() = "map"
            override val pretty get() = "map<${keys.pretty}, ${values.pretty}>"
        }
    }

    data class Ref(
        val name: String,
    ) : Type {
        override val kind get() = "ref"
        override val pretty: String get() = name
    }
}
