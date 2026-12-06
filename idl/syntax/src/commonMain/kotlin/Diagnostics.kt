package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.idl.model.ShapeErrorKind
import kotlin.text.unicode.CodePoint

typealias SyntaxDiagnostic = Diagnostic<SyntaxErrorKind>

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

sealed class SyntaxErrorKind(
    override val code: Code,
) : DiagnosticKind {
    data class UnexpectedCharacter(
        val char: CodePoint,
    ) : SyntaxErrorKind(SyntaxCode.UnexpectedCharacter) {
        override val message get() = "Unexpected character '$char'"
    }

    data class InlineDecl(
        val keyword: String,
    ) : SyntaxErrorKind(SyntaxCode.InlineDecl) {
        override val message get() = "Inline $keyword declarations are not allowed"
    }

    data class ExpectedDeclKeyword(
        val found: Token,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedDeclKeyword) {
        override val message get() = "Expected 'record', 'variant', 'enum', or 'type', but instead found ${found.pretty()}"
    }

    data class ExpectedSymbol(
        val expected: Char,
        val found: Token,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedSymbol) {
        override val message get() = "Expected '$expected', but instead found ${found.pretty()}"
    }

    data class ExpectedWord(
        val found: Token,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedWord) {
        override val message get() = "Expected a word, but instead found ${found.pretty()}"
    }

    data class ExpectedInt(
        val found: Token,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedInt) {
        override val message get() = "Expected an integer, but instead found ${found.pretty()}"
    }

    data class ExpectedOption(
        val options: List<String>,
        val found: String,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedOption) {
        override val message get() = "Expected one of ${options.joinToString { "'$it'" }}, but instead found '$found'"
    }

    data class PrecisionOutOfRange(
        val value: BigInteger,
    ) : SyntaxErrorKind(SyntaxCode.PrecisionOutOfRange) {
        override val message get() = "Precision must be between 0 and 38"
    }

    data class ExpectedDecimalBounds(
        val found: Token,
    ) : SyntaxErrorKind(SyntaxCode.ExpectedDecimalBounds) {
        override val message get() = "Expected ',' or '..' in the decimal type, but instead found ${found.pretty()}"
    }

    data class InvalidType(
        val error: ShapeErrorKind,
    ) : SyntaxErrorKind(error.code) {
        override val message get() = error.message
    }

    data class IntegerOutOfRange(
        val value: BigInteger,
        val target: String,
    ) : SyntaxErrorKind(SyntaxCode.IntegerOutOfRange) {
        override val message get() = "Integer value $value is out of range for $target"
    }

    data class EmptyPayload(
        val memberName: String,
    ) : SyntaxErrorKind(SyntaxCode.EmptyPayload) {
        override val message get() = "Payload of variant member '$memberName' must not be empty if parentheses are used"
    }
}
