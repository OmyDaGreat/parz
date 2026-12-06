package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRange
import xyz.malefic.parz.idl.model.ShapeErrorKind.NegativeLength
import xyz.malefic.parz.idl.model.ShapeErrorKind.NonPositiveLength

/**
 * The type system for the IDL.
 */
sealed interface Type {
    val kind: String

    /**
     * A primitive type. Can be a void, bool, str, or decimal
     */
    sealed interface Primitive : Type {
        /**
         * A void type. Analogous to [Unit].
         */
        data object Void : Primitive {
            override val kind get() = "void"
        }

        /**
         * A boolean type.
         */
        data object Bool : Primitive {
            override val kind get() = "bool"
        }

        /**
         * An id type.
         * @param target The target of the id.
         */
        data class Id(
            val target: String,
        ) : Primitive {
            override val kind get() = "id"
        }

        /**
         * A bytes type.
         * @param minLen The minimum length of the bytes.
         * @param maxLen The maximum length of the bytes.
         */
        data class Bytes(
            val minLen: Long,
            val maxLen: Long,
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

            /**
             * Whether this is a bytes type with an exact length.
             */
            val exact = minLen == maxLen

            init {
                requireShape(NegativeLength.check(minLen))
                requireShape(EmptyRange.check(minLen, maxLen))
            }
        }

        /**
         * A string type. Its length is counted in Unicode code points, so a character above U+FFFF counts once.
         */
        data class Str(
            val maxLen: Long = Long.MAX_VALUE,
        ) : Primitive {
            override val kind get() = "string"

            init {
                requireShape(NonPositiveLength.check(maxLen))
            }
        }

        /**
         * A decimal type. [min] and [max] are inclusive unscaled big integers, allowing for easier comparison with the unscaled value of a decimal.
         *
         * [Decimal] types with [scale] of 0 are referred to as Integers.
         */
        data class Decimal(
            val min: BigInteger,
            val max: BigInteger,
            val scale: Int,
            val rounding: Rounding = Rounding.TOWARDS_ZERO,
            val overflow: Overflow = Overflow.ERROR,
        ) : Primitive {
            override val kind get() = "decimal"

            init {
                requireShape(EmptyRange.check(min, max))
            }

            /**
             * [Decimal]'s rounding modes, inspired by [com.ionspin.kotlin.bignum.decimal.RoundingMode].
             */
            enum class Rounding {
                /**
                 * Rounds towards negative infinity.
                 */
                FLOOR,

                /**
                 * Rounds towards positive infinity.
                 */
                CEILING,

                /**
                 * Rounds away from zero.
                 */
                AWAY_FROM_ZERO,

                /**
                 * Rounds towards zero (truncation).
                 */
                TOWARDS_ZERO,

                /**
                 * Rounds towards nearest value at the target's scale, using away from zero as tiebreaker.
                 */
                ROUND_HALF_AWAY_FROM_ZERO,

                /**
                 * Rounds towards nearest value at the target's scale, using towards zero as a tiebreaker.
                 */
                ROUND_HALF_TOWARDS_ZERO,

                /**
                 * Rounds towards nearest value at the target's scale, using towards infinity as tiebreaker.
                 */
                ROUND_HALF_CEILING,

                /**
                 * Rounds towards the nearest value at the target's scale, using towards negative infinity as a tiebreaker.
                 */
                ROUND_HALF_FLOOR,

                /**
                 * Rounds towards the nearest value at the target's scale, using towards even as a tiebreaker.
                 */
                ROUND_HALF_TO_EVEN,

                /**
                 * Rounds towards the nearest value at the target's scale, using towards odd as a tiebreaker.
                 */
                ROUND_HALF_TO_ODD,

                /**
                 * Prohibits rounding.
                 */
                PROHIBITED,
            }

            /**
             * [Decimal]'s overflow modes.
             */
            enum class Overflow {
                /**
                 * Throws an error on overflow.
                 */
                ERROR,

                /**
                 * Truncates the higher-order digits.
                 */
                TRUNCATE_HIGH,

                /**
                 * Wraps around.
                 */
                WRAP,

                /**
                 * Stops at the max/min value.
                 */
                SATURATE,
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
        }
    }

    data class Ref(
        val name: String,
    ) : Type {
        override val kind get() = "ref"
    }
}
