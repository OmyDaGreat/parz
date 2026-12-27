package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.TEN
import com.ionspin.kotlin.bignum.integer.BigInteger.Companion.TWO
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenBounds {
    private fun int(value: Int) = BigInteger(value)

    private val any = Decimal(Decimal.Bounds(null, null), 0)
    private val natural = Decimal(Decimal.Bounds(int(0), null), 0)
    private val atMostFive = Decimal(Decimal.Bounds(null, int(5)), 2)

    private fun policy(overflow: Overflow) = DecimalPolicy(Rounding.TOWARDS_ZERO, overflow)

    @Test
    fun unboundedAcceptsAnyInteger() = any.assertAccepts(dec(0), dec(-1), dec(TWO.pow(512)), dec(-TWO.pow(512)))

    @Test
    fun unboundedStillChecksScale() = any.assertRejects(dec(1, 1))

    @Test
    fun lowerBoundOnly() {
        natural.assertAccepts(dec(0), dec(1), dec(TWO.pow(512)))
        natural.assertRejects(dec(-1), dec(-TWO.pow(512)))
    }

    @Test
    fun upperBoundOnly() {
        atMostFive.assertAccepts(dec(5, 2), dec(-TWO.pow(512), 2), dec(0))
        atMostFive.assertRejects(dec(6, 2), dec(1))
    }

    @Test
    fun outOfRangeShowsTheOpenSide() {
        val low = natural check dec(-1)
        assertEquals(listOf(mismatch(ConformanceKind.OutOfRange(dec(-1), dec(0), null))), low)
        assertEquals("`-1` is out of range `0..`", low.single().kind.message)

        val high = atMostFive check dec(6, 2)
        assertEquals(listOf(mismatch(ConformanceKind.OutOfRange(dec(6, 2), null, dec(5, 2)))), high)
        assertEquals("`0.06` is out of range `..0.05`", high.single().kind.message)
    }

    @Test
    fun boundsContain() {
        assertTrue(int(-7) in Decimal.Bounds(null, null))
        assertTrue(int(7) in Decimal.Bounds(int(7), null))
        assertFalse(int(6) in Decimal.Bounds(int(7), null))
        assertTrue(int(-7) in Decimal.Bounds(null, int(-7)))
        assertFalse(int(-6) in Decimal.Bounds(null, int(-7)))
    }

    @Test
    fun boundsScale() {
        assertEquals(Decimal.Bounds(int(-30), null), Decimal.Bounds(int(-3), null) * TEN)
        assertEquals(Decimal.Bounds(null, null), Decimal.Bounds(null, null) * TEN)
    }

    @Test
    fun printing() {
        assertEquals("decimal(.., 0)", any.pretty)
        assertEquals("decimal(0.., 0)", natural.pretty)
        assertEquals("decimal(..5, 2)", atMostFive.pretty)
    }

    @Test
    fun noShapeCheckWithAnOpenSide() {
        // Only a closed range can be empty.
        val _ = Decimal(Decimal.Bounds(int(5), null), 0)
        val _ = Decimal(Decimal.Bounds(null, int(-5)), 0)
        assertFailsWith<IllegalArgumentException> { Decimal(int(5), int(-5), 0) }
    }

    @Test
    fun coerceIntoUnboundedNeverOverflows() {
        Overflow.entries.forEach { overflow ->
            assertExact(dec(TWO.pow(512)), any.coerce(dec(TWO.pow(512)), policy(overflow)), overflow.name)
        }
    }

    @Test
    fun coerceErrorsPastTheClosedSide() {
        assertFailsWith<ArithmeticException> { natural.coerce(dec(-1), policy(Overflow.ERROR)) }
        assertExact(dec(TWO.pow(512)), natural.coerce(dec(TWO.pow(512)), policy(Overflow.ERROR)))
    }

    @Test
    fun coerceSaturatesToTheClosedSide() {
        assertExact(dec(0), natural.coerce(dec(-40), policy(Overflow.SATURATE)))
        assertExact(dec(5, 2), atMostFive.coerce(dec(900, 2), policy(Overflow.SATURATE)))
    }

    @Test
    fun coerceTruncatesToTheClosedSidesDigits() {
        val atMost99 = Decimal(Decimal.Bounds(null, int(99)), 0)
        assertExact(dec(34), atMost99.coerce(dec(1234), policy(Overflow.TRUNCATE_HIGH)))
        // Truncation keeps the sign, so a negative value stays below a lower bound of 0.
        assertFailsWith<ArithmeticException> { natural.coerce(dec(-1234), policy(Overflow.TRUNCATE_HIGH)) }
    }

    @Test
    fun coerceCannotWrapWithAnOpenSide() {
        assertFailsWith<ArithmeticException> { natural.coerce(dec(-1), policy(Overflow.WRAP)) }
        assertFailsWith<ArithmeticException> { atMostFive.coerce(dec(6, 2), policy(Overflow.WRAP)) }
    }
}
