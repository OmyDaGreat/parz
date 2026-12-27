package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR

enum class ConformanceCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    WrongKind("IDL301", ERROR),
    UnknownMember("IDL302", ERROR),
    MissingField("IDL303", ERROR),
    ExtraField("IDL304", ERROR),
    DanglingId("IDL305", ERROR),
    MissingTable("IDL306", ERROR),
    NegativeId("IDL307", ERROR),
    OutOfRange("IDL308", ERROR),
    TooLong("IDL309", ERROR),
    TooShort("IDL310", ERROR),
    InexactLength("IDL311", ERROR),
    InexactScale("IDL312", ERROR),
}

/**
 * A value that doesn't conform to its type, located by the path to the offending part.
 */
typealias ConformanceIssue = Located<List<Segment>, ConformanceKind>

/**
 * Diagnostics relevant to whether a value conforms to its type.
 */
sealed class ConformanceKind(
    override val code: ConformanceCode,
) : DiagnosticKind {
    /**
     * The value has a kind differing from the type.
     */
    data class WrongKind(
        val expected: String,
        val actual: String,
    ) : ConformanceKind(ConformanceCode.WrongKind) {
        override val message get() = "expected `$expected`, found `$actual`"
    }

    /**
     * The value has a member not reflected in the type.
     */
    data class UnknownMember(
        val name: String,
    ) : ConformanceKind(ConformanceCode.UnknownMember) {
        override val message get() = "unknown member `$name`"
    }

    /**
     * The value is missing a field from the type.
     */
    data class MissingField(
        val name: String,
    ) : ConformanceKind(ConformanceCode.MissingField) {
        override val message get() = "missing field `$name`"
    }

    /**
     * The value has a field not reflected in the type.
     */
    data class ExtraField(
        val name: String,
    ) : ConformanceKind(ConformanceCode.ExtraField) {
        override val message get() = "unknown field `$name`"
    }

    /**
     * The id is at or past the end of its target's table, which has [size] entries.
     */
    data class DanglingId(
        val target: String,
        val id: Value.Id,
        val size: Int,
    ) : ConformanceKind(ConformanceCode.DanglingId) {
        override val message get() =
            "id `${id.index}` is past the end of `table<$target>`, which has $size ${if (size == 1) "entry" else "entries"}"
    }

    /**
     * There's an id for [target] but no `table<target>` under the root value.
     */
    data class MissingTable(
        val target: String,
    ) : ConformanceKind(ConformanceCode.MissingTable) {
        override val message get() = "no `table<$target>` under the root value"
    }

    /**
     * The id value is negative and should be non-negative.
     */
    data class NegativeId(
        val value: Int,
    ) : ConformanceKind(ConformanceCode.NegativeId) {
        override val message get() = "id `$value` must be non-negative"
    }

    /**
     * The value is out of the range of the type. [min] or [max] is null when that side of the type is open.
     */
    data class OutOfRange(
        val value: Value.Decimal,
        val min: Value.Decimal?,
        val max: Value.Decimal?,
    ) : ConformanceKind(ConformanceCode.OutOfRange) {
        override val message get() = "`${value.text()}` is out of range `${min?.text() ?: ""}..${max?.text() ?: ""}`"
    }

    /**
     * The value is longer than the maximum length of the type.
     */
    data class TooLong(
        val maxLen: Long,
        val actual: Long,
    ) : ConformanceKind(ConformanceCode.TooLong) {
        override val message get() = "too long: length $actual, at most $maxLen"
    }

    /**
     * The value is shorter than the minimum length of the type.
     */
    data class TooShort(
        val minLen: Long,
        val actual: Long,
    ) : ConformanceKind(ConformanceCode.TooShort) {
        override val message get() = "too short: length $actual, at least $minLen"
    }

    /**
     * The value does not have the expected length from the type.
     */
    data class InexactLength(
        val exactLen: Long,
        val actual: Long,
    ) : ConformanceKind(ConformanceCode.InexactLength) {
        override val message get() = "expected length $exactLen, found $actual"
    }

    /**
     * The value has a different scale than the type.
     */
    data class InexactScale(
        val expected: Int,
        val actual: Int,
    ) : ConformanceKind(ConformanceCode.InexactScale) {
        override val message get() = "expected at most $expected decimal places, found $actual"
    }
}
