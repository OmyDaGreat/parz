package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR

enum class ShapeCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    EmptyRecord("IDL120", ERROR),
    EmptyVariant("IDL121", ERROR),
    EmptyName("IDL122", ERROR),
    NegativeTag("IDL123", ERROR),
    EmptyRange("IDL124", ERROR),
    NonPositiveLength("IDL125", ERROR),
    EnumPayload("IDL126", ERROR),
    NegativeLength("IDL127", ERROR),
    VariantNoPayloads("IDL128", Severity.INFO),
}

/**
 * A shape issue located within one declaration.
 */
typealias ShapeIssue = Located<DeclLocation, ShapeKind>

/**
 * Diagnostics relevant to the shapes of types and declarations.
 */
sealed class ShapeKind(
    override val code: ShapeCode,
) : DiagnosticKind {
    data object EmptyRecord : ShapeKind(ShapeCode.EmptyRecord) {
        override val message get() = "record must have at least one field"
    }

    data object EmptyVariant : ShapeKind(ShapeCode.EmptyVariant) {
        override val message get() = "variant must have at least one member"
    }

    data object EmptyName : ShapeKind(ShapeCode.EmptyName) {
        override val message get() = "name must not be empty"
    }

    data class NegativeTag(
        val tag: Int,
    ) : ShapeKind(ShapeCode.NegativeTag) {
        override val message get() = "member tag `$tag` must be non-negative"
    }

    data class EmptyRange(
        val min: BigInteger,
        val max: BigInteger,
    ) : ShapeKind(ShapeCode.EmptyRange) {
        override val message get() = "range `$min..$max` is empty"
    }

    data class NonPositiveLength(
        val length: Long,
    ) : ShapeKind(ShapeCode.NonPositiveLength) {
        override val message get() = "length `$length` must be positive"
    }

    data class EnumPayload(
        val member: String,
    ) : ShapeKind(ShapeCode.EnumPayload) {
        override val message get() = "enum member `$member` must not have a payload"
    }

    data class NegativeLength(
        val length: Long,
    ) : ShapeKind(ShapeCode.NegativeLength) {
        override val message get() = "length `$length` must be non-negative"
    }

    data object VariantNoPayloads : ShapeKind(ShapeCode.VariantNoPayloads) {
        override val message get() = "no member of this variant has a payload; it could be an `enum`"
    }
}
