package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.idl.model.ShapeKind
import kotlin.text.unicode.CodePoint

enum class SyntaxCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    UnexpectedCharacter("IDL001", ERROR),
    InlineDecl("IDL002", ERROR),
    ExpectedDeclKeyword("IDL003", ERROR),
    ExpectedSymbol("IDL004", ERROR),
    ExpectedWord("IDL005", ERROR),
    ExpectedInt("IDL006", ERROR),
    ExpectedOption("IDL007", ERROR),
    PrecisionOutOfRange("IDL008", ERROR),
    ExpectedDecimalBounds("IDL009", ERROR),
    IntegerOutOfRange("IDL011", ERROR),
    EmptyPayload("IDL012", ERROR),
}

typealias SyntaxIssue = Diagnostic<SyntaxKind>

sealed class SyntaxKind(
    override val code: Code,
) : DiagnosticKind {
    data class UnexpectedCharacter(
        val char: CodePoint,
    ) : SyntaxKind(SyntaxCode.UnexpectedCharacter) {
        override val message get() = "unexpected character `$char`"
    }

    data class InlineDecl(
        val keyword: String,
    ) : SyntaxKind(SyntaxCode.InlineDecl) {
        override val message get() = "inline `$keyword` declarations are not allowed"
    }

    data class ExpectedDeclKeyword(
        val found: Token,
    ) : SyntaxKind(SyntaxCode.ExpectedDeclKeyword) {
        override val message get() = "expected `record`, `variant`, `enum`, or `type`, found ${found.pretty}"
    }

    data class ExpectedSymbol(
        val expected: Char,
        val found: Token,
    ) : SyntaxKind(SyntaxCode.ExpectedSymbol) {
        override val message get() = "expected `$expected`, found ${found.pretty}"
    }

    data class ExpectedWord(
        val found: Token,
    ) : SyntaxKind(SyntaxCode.ExpectedWord) {
        override val message get() = "expected a word, found ${found.pretty}"
    }

    data class ExpectedInt(
        val found: Token,
    ) : SyntaxKind(SyntaxCode.ExpectedInt) {
        override val message get() = "expected an integer, found ${found.pretty}"
    }

    /**
     * A word that isn't one of a fixed set of [options]. Unused since rounding and overflow left the decimal type but kept for future `@rounding(…)` and `@overflow(…)` annotations.
     */
    data class ExpectedOption(
        val options: List<String>,
        val found: String,
    ) : SyntaxKind(SyntaxCode.ExpectedOption) {
        override val message get() = "expected one of ${options.joinToString { "`$it`" }}, found `$found`"
    }

    data class PrecisionOutOfRange(
        val value: BigInteger,
    ) : SyntaxKind(SyntaxCode.PrecisionOutOfRange) {
        override val message get() = "precision must be between 0 and 38, found `$value`"
    }

    data class ExpectedDecimalBounds(
        val found: Token,
    ) : SyntaxKind(SyntaxCode.ExpectedDecimalBounds) {
        override val message get() = "expected `,` or `..` in the decimal type, found ${found.pretty}"
    }

    data class InvalidType(
        val error: ShapeKind,
    ) : SyntaxKind(error.code) {
        override val message get() = error.message
    }

    data class IntegerOutOfRange(
        val value: BigInteger,
        val target: String,
    ) : SyntaxKind(SyntaxCode.IntegerOutOfRange) {
        override val message get() = "integer `$value` is out of range for `$target`"
    }

    data class EmptyPayload(
        val memberName: String,
    ) : SyntaxKind(SyntaxCode.EmptyPayload) {
        override val message get() = "payload of member `$memberName` must not be empty when parentheses are used"
    }
}
