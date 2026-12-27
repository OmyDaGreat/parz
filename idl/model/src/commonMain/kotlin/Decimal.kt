package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal

/**
 * How to fit a number to a scale that can't hold it exactly, inspired by [com.ionspin.kotlin.bignum.decimal.RoundingMode]. Part of
 * a [DecimalPolicy].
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
 * What to do with a number that is still outside a [Decimal]'s range after rounding. Part of a [DecimalPolicy].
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

/**
 * Convert a decimal to a string, optionally rescaling it to [scale] first.
 */
fun Value.Decimal.text(scale: Int = this.scale): String {
    var unscaled = unscaled
    if (scale != this.scale) unscaled = rescale(scale, Rounding.PROHIBITED).unscaled
    if (scale <= 0) return (unscaled * BigInteger.TEN.pow(-scale)).toString()
    val digits = unscaled.abs().toString().padStart(scale + 1, '0')
    val sign = if (unscaled.signum() < 0) "-" else ""
    return sign + digits.dropLast(scale) + "." + digits.takeLast(scale)
}

/**
 * Rescale a decimal to a new scale, using [rounding] when the new scale cannot represent the value exactly.
 *
 * @throws ArithmeticException if [rounding] is [Rounding.PROHIBITED] and the value is inexact at [newScale]
 */
fun Value.Decimal.rescale(
    newScale: Int,
    rounding: Rounding,
): Value.Decimal {
    if (newScale >= scale) return Value.Decimal(unscaled * BigInteger.TEN.pow(newScale - scale), newScale)

    val divisor = BigInteger.TEN.pow(scale - newScale)
    val (quotient, remainder) = unscaled divrem divisor
    if (remainder.isZero()) return Value.Decimal(quotient, newScale)

    val signedUnit = remainder.signum()
    val half = (remainder.abs() * 2).compareTo(divisor)
    val even = (quotient % 2).isZero()
    val away =
        when (rounding) {
            Rounding.FLOOR -> {
                signedUnit < 0
            }

            Rounding.CEILING -> {
                signedUnit > 0
            }

            Rounding.AWAY_FROM_ZERO -> {
                true
            }

            Rounding.TOWARDS_ZERO -> {
                false
            }

            Rounding.ROUND_HALF_AWAY_FROM_ZERO -> {
                half >= 0
            }

            Rounding.ROUND_HALF_TOWARDS_ZERO -> {
                half > 0
            }

            Rounding.ROUND_HALF_CEILING -> {
                half > 0 || (half == 0 && signedUnit > 0)
            }

            Rounding.ROUND_HALF_FLOOR -> {
                half > 0 || (half == 0 && signedUnit < 0)
            }

            Rounding.ROUND_HALF_TO_EVEN -> {
                half > 0 || (half == 0 && !even)
            }

            Rounding.ROUND_HALF_TO_ODD -> {
                half > 0 || (half == 0 && even)
            }

            Rounding.PROHIBITED -> {
                throw ArithmeticException(
                    "Rounding prohibited: $this is inexact at scale $newScale",
                )
            }
        }

    return Value.Decimal(if (away) quotient + signedUnit else quotient, newScale)
}

infix fun Value.Decimal.isExactAt(newScale: Int) = newScale >= scale || unscaled % BigInteger.TEN.pow(scale - newScale) == BigInteger.ZERO

/**
 * How a computed number is fitted into a [Decimal] type. The type itself carries no policy: a schema or field gives a default (as
 * an annotation, once those exist), and an IR operation can give its own.
 */
data class DecimalPolicy(
    val rounding: Rounding,
    val overflow: Overflow,
)

/**
 * Coerce a decimal [value] into this type under [policy]: rescale it to [scale] with its rounding, then apply its overflow if the
 * result falls outside [bounds]. A value can only overflow a closed side.
 *
 * [Overflow.TRUNCATE_HIGH] keeps as many low-order digits as the wider of the closed sides has, keeping the sign.
 *
 * [Overflow.WRAP] wraps modulo the size of the range, so -128..127 at scale 0 behaves like a signed byte. It needs both sides closed.
 *
 * [Overflow.SATURATE] clamps to the side that was overflowed.
 *
 * @throws ArithmeticException if rounding is prohibited and the value is inexact, if the overflow is [Overflow.ERROR] and the value
 * is out of range, if truncation still leaves it out of range, or if the overflow is [Overflow.WRAP] and a side is open
 */
fun Decimal.coerce(
    value: Value.Decimal,
    policy: DecimalPolicy,
): Value.Decimal {
    val rounded = value.rescale(scale, policy.rounding)
    val unscaled = rounded.unscaled
    if (unscaled in bounds) return rounded
    val range = bounds.pretty

    val coerced =
        when (policy.overflow) {
            Overflow.ERROR -> {
                throw ArithmeticException("Decimal overflow: $rounded is outside $range at scale $scale")
            }

            Overflow.TRUNCATE_HIGH -> {
                val digits = listOfNotNull(min, max).maxOf { it.numberOfDecimalDigits() }
                (unscaled % BigInteger.TEN.pow(digits)).also {
                    if (it !in bounds) {
                        throw ArithmeticException("Decimal overflow: $rounded is outside $range at scale $scale after truncation")
                    }
                }
            }

            Overflow.WRAP -> {
                if (min == null || max == null) {
                    throw ArithmeticException("Decimal overflow: can't wrap $rounded into $range, which has an open side")
                }
                min + ((unscaled - min) mod (max - min + 1))
            }

            Overflow.SATURATE -> {
                if (min != null && unscaled < min) min else max!!
            }
        }

    return Value.Decimal(coerced, scale)
}
