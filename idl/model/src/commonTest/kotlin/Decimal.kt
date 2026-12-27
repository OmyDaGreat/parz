package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.ONE
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.TEN
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.TWO
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.ZERO
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class Decimal {
    @Test fun nonDecimal() = Decimal(ZERO, ZERO, 0).assertRejectsOtherKinds()

    @Test
    fun invalidBounds() {
        assertFailsWith<IllegalArgumentException> { Decimal(ONE, ZERO, 0) }
        assertFailsWith<IllegalArgumentException> { Decimal(TEN, -TEN, 2) }
    }

    @Test
    fun outOfRange() {
        Decimal(ZERO, ZERO, 0).assertRejects(dec(1), dec(-1))
        Decimal(-TEN, TEN, 0).assertRejects(dec(TEN + 1), dec(-TEN - 1))
        Decimal(ZERO, TEN, 2).assertRejects(dec(-1, 2))
        Decimal(ZERO, TEN.pow(2), 2).assertRejects(dec(1004, 3))
        Decimal(-TWO.pow(128), TWO.pow(128), 0).assertRejects(dec(TWO.pow(128) + 1))
    }

    @Test
    fun mismatchReasons() {
        val inexactAndOutOfRange =
            listOf(
                mismatch(ConformanceKind.InexactScale(2, 3)),
                mismatch(ConformanceKind.OutOfRange(dec(1004, 3), dec(0, 2), dec(TEN.pow(2), 2))),
            )
        assertEquals(inexactAndOutOfRange, Decimal(ZERO, TEN.pow(2), 2) check dec(1004, 3))
        assertEquals("`1.004` is out of range `0.00..1.00`", inexactAndOutOfRange.last().kind.message)
        assertEquals(listOf(mismatch(ConformanceKind.InexactScale(2, 3))), Decimal(ZERO, TEN.pow(5), 2) check dec(500001, 3))
        assertEquals(
            listOf(mismatch(ConformanceKind.OutOfRange(dec(TEN.pow(5) + 1, 2), dec(0, 2), dec(TEN.pow(5), 2)))),
            Decimal(ZERO, TEN.pow(5), 2) check dec(TEN.pow(5) + 1, 2),
        )
    }

    @Test
    fun isDecimal() {
        Decimal(-TEN, TEN, 0).assertAccepts(dec(0), dec(1), dec(-1), dec(TEN), dec(-TEN))
        Decimal(ZERO, ZERO, 0).assertAccepts(dec(0, -1))
        Decimal(-ONE, ONE, 0).assertAccepts(dec(10, 1))
        Decimal(-TEN.pow(4), TEN.pow(4), 2).assertAccepts(dec(1234, 2), dec(-TEN.pow(4), 2))
        Decimal(ONE, ONE, 3).assertAccepts(dec(1, 3))
        Decimal(-TWO.pow(128), TWO.pow(128), 0).assertAccepts(dec(TWO.pow(128)))
    }

    @Test
    fun rescaleRounding() {
        val inputs = listOf(55, 25, 16, 11, 10, 5, 1, -1, -5, -10, -11, -16, -25, -55).map { dec(it, 1) }
        val expected =
            mapOf(
                Rounding.AWAY_FROM_ZERO to listOf(6, 3, 2, 2, 1, 1, 1, -1, -1, -1, -2, -2, -3, -6),
                Rounding.TOWARDS_ZERO to listOf(5, 2, 1, 1, 1, 0, 0, 0, 0, -1, -1, -1, -2, -5),
                Rounding.CEILING to listOf(6, 3, 2, 2, 1, 1, 1, 0, 0, -1, -1, -1, -2, -5),
                Rounding.FLOOR to listOf(5, 2, 1, 1, 1, 0, 0, -1, -1, -1, -2, -2, -3, -6),
                Rounding.ROUND_HALF_AWAY_FROM_ZERO to listOf(6, 3, 2, 1, 1, 1, 0, 0, -1, -1, -1, -2, -3, -6),
                Rounding.ROUND_HALF_TOWARDS_ZERO to listOf(5, 2, 2, 1, 1, 0, 0, 0, 0, -1, -1, -2, -2, -5),
                Rounding.ROUND_HALF_CEILING to listOf(6, 3, 2, 1, 1, 1, 0, 0, 0, -1, -1, -2, -2, -5),
                Rounding.ROUND_HALF_FLOOR to listOf(5, 2, 2, 1, 1, 0, 0, 0, -1, -1, -1, -2, -3, -6),
                Rounding.ROUND_HALF_TO_EVEN to listOf(6, 2, 2, 1, 1, 0, 0, 0, 0, -1, -1, -2, -2, -6),
                Rounding.ROUND_HALF_TO_ODD to listOf(5, 3, 2, 1, 1, 1, 0, 0, -1, -1, -1, -2, -3, -5),
            )
        expected.forEach { [rounding, outputs] ->
            inputs.zip(outputs).forEach { [input, output] ->
                assertExact(dec(output), input.rescale(0, rounding), "$input with $rounding")
            }
        }

        listOf(
            Triple(dec(12349, 4), 2, dec(123, 2)),
            Triple(dec(12350, 4), 2, dec(124, 2)),
            Triple(dec(12450, 4), 2, dec(124, 2)),
            Triple(dec(124501, 5), 2, dec(125, 2)),
            Triple(dec(12), -1, dec(1, -1)),
        ).forEach { [input, scale, output] ->
            assertExact(output, input.rescale(scale, Rounding.ROUND_HALF_TO_EVEN), "$input to scale $scale")
        }

        assertExact(dec(1500, 3), dec(15, 1).rescale(3, Rounding.PROHIBITED))
        assertExact(dec(1), dec(10, 1).rescale(0, Rounding.PROHIBITED))
        assertFailsWith<ArithmeticException> { dec(11, 1).rescale(0, Rounding.PROHIBITED) }
    }

    @Test
    fun coerce() {
        val max = TEN.pow(5) - 1
        val pic = Decimal(-max, max, 2)
        val policy = { overflow: Overflow, rounding: Rounding -> DecimalPolicy(rounding, overflow) }

        val erroring = policy(Overflow.ERROR, Rounding.TOWARDS_ZERO)
        assertExact(dec(max, 2), pic.coerce(dec(999991, 3), erroring))
        assertFailsWith<ArithmeticException> { pic.coerce(dec(TEN.pow(5), 2), erroring) }
        assertFailsWith<ArithmeticException> { pic.coerce(dec(999995, 3), policy(Overflow.ERROR, Rounding.ROUND_HALF_AWAY_FROM_ZERO)) }

        val saturating = policy(Overflow.SATURATE, Rounding.TOWARDS_ZERO)
        assertExact(dec(max, 2), pic.coerce(dec(123456, 2), saturating))
        assertExact(dec(-max, 2), pic.coerce(dec(-123456, 2), saturating))
        assertExact(dec(max, 2), pic.coerce(dec(999995, 3), policy(Overflow.SATURATE, Rounding.ROUND_HALF_AWAY_FROM_ZERO)))
        assertFailsWith<ArithmeticException> { pic.coerce(dec(1234, 3), policy(Overflow.SATURATE, Rounding.PROHIBITED)) }

        val truncating = policy(Overflow.TRUNCATE_HIGH, Rounding.TOWARDS_ZERO)
        assertExact(dec(23456, 2), pic.coerce(dec(123456, 2), truncating))
        assertExact(dec(-23456, 2), pic.coerce(dec(-123456, 2), truncating))
        assertFailsWith<ArithmeticException> { Decimal(ZERO, BigInteger(500), 0).coerce(dec(600), truncating) }

        val byte = Decimal(BigInteger(-128), BigInteger(127), 0)
        val wrapping = DecimalPolicy(rounding = Rounding.TOWARDS_ZERO, overflow = Overflow.WRAP)
        assertExact(dec(-128), byte.coerce(dec(128), wrapping))
        assertExact(dec(127), byte.coerce(dec(-129), wrapping))
        assertExact(dec(44), byte.coerce(dec(300), wrapping))
        assertExact(dec(5), byte.coerce(dec(5), wrapping))
    }

    @Test
    fun coerceDefaultsToTowardsZeroThenError() {
        val pic = Decimal(-TEN.pow(3), TEN.pow(3), 2)
        assertExact(dec(-999, 2), pic.coerce(dec(-9999, 3), DecimalPolicy(Rounding.TOWARDS_ZERO, Overflow.ERROR)))
        assertFailsWith<ArithmeticException> { pic.coerce(dec(1001, 2), DecimalPolicy(Rounding.TOWARDS_ZERO, Overflow.ERROR)) }
    }

    @Test
    fun equalityIsNumeric() {
        assertEquals(dec(10, 1), dec(100, 2))
        assertEquals(dec(1), dec(1000, 3))
        assertEquals(dec(100), dec(1, -2))
        assertEquals(dec(-150, 2), dec(-15, 1))
        assertEquals(dec(0, 5), dec(0, -3))
        assertNotEquals(dec(15, 1), dec(16, 1))
        assertNotEquals(dec(1), dec(-1))
        assertNotEquals(dec(1, 1), dec(1, -1))
    }

    @Test
    fun equalDecimalsHashAlike() {
        listOf(dec(10, 1) to dec(100, 2), dec(100) to dec(1, -2), dec(0, 3) to dec(0, -2), dec(-120, 3) to dec(-12, 2)).forEach { [a, b] ->
            assertEquals(a.hashCode(), b.hashCode(), "$a and $b")
        }
        assertEquals(1, setOf(dec(1), dec(10, 1), dec(100, 2), dec(1, 0)).size)
    }

    @Test
    fun aMapHoldsOneKeyPerNumber() {
        val map = Value.Map(mapOf(dec(10, 1) to Value.Bool(true), dec(100, 2) to Value.Bool(false)))
        assertEquals(1, map.entries.size)
        assertEquals(emptyList(), Type.Collection.Map(Decimal(ZERO, TEN.pow(3), 2), Type.Primitive.Bool) check map)
    }

    @Test
    fun theSameRangeAndScaleIsOneType() {
        assertEquals(Decimal(-TEN, TEN, 1), Decimal(-TEN, TEN, 1))
        assertEquals("decimal(-10..10, 1)", Decimal(-TEN, TEN, 1).pretty)
    }
}
