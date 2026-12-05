package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.idl.model.ShapeErrorKind
import kotlin.text.unicode.CodePoint

typealias SyntaxDiagnostic = Diagnostic<SyntaxErrorKind>

sealed interface SyntaxErrorKind : DiagnosticKind {
    data class UnexpectedCharacter(
        val char: CodePoint,
    ) : SyntaxErrorKind {
        override val code get() = "IDL001"
        override val message get() = "Unexpected character '$char'"
    }

    data class InlineDecl(
        val keyword: String,
    ) : SyntaxErrorKind {
        override val code get() = "IDL002"
        override val message get() = "Inline $keyword declarations are not allowed"
    }

    data class ExpectedDeclKeyword(
        val found: Token,
    ) : SyntaxErrorKind {
        override val code get() = "IDL003"
        override val message get() = "Expected 'record', 'variant', 'enum', or 'type', but instead found ${found.pretty()}"
    }

    data class ExpectedSymbol(
        val expected: Char,
        val found: Token,
    ) : SyntaxErrorKind {
        override val code get() = "IDL004"
        override val message get() = "Expected '$expected', but instead found ${found.pretty()}"
    }

    data class ExpectedWord(
        val found: Token,
    ) : SyntaxErrorKind {
        override val code get() = "IDL005"
        override val message get() = "Expected a word, but instead found ${found.pretty()}"
    }

    data class ExpectedInt(
        val found: Token,
    ) : SyntaxErrorKind {
        override val code get() = "IDL006"
        override val message get() = "Expected an integer, but instead found ${found.pretty()}"
    }

    data class ExpectedOption(
        val options: List<String>,
        val found: String,
    ) : SyntaxErrorKind {
        override val code get() = "IDL007"
        override val message get() = "Expected one of ${options.joinToString { "'$it'" }}, but instead found '$found'"
    }

    data class PrecisionOutOfRange(
        val value: BigInteger,
    ) : SyntaxErrorKind {
        override val code get() = "IDL008"
        override val message get() = "Precision must be between 0 and 38"
    }

    data class ExpectedDecimalBounds(
        val found: Token,
    ) : SyntaxErrorKind {
        override val code get() = "IDL009"
        override val message get() = "Expected ',' or '..' in the decimal type, but instead found ${found.pretty()}"
    }

    data class InvalidType(
        val error: ShapeErrorKind,
    ) : SyntaxErrorKind {
        override val code get() = error.code
        override val message get() = error.message
    }

    data class IntegerOutOfRange(
        val value: BigInteger,
        val target: String,
    ) : SyntaxErrorKind {
        override val code get() = "IDL011"
        override val message get() = "Integer value $value is out of range for $target"
    }

    data class EmptyPayload(
        val memberName: String,
    ) : SyntaxErrorKind {
        override val code get() = "IDL012"
        override val message get() = "Payload of variant member '$memberName' must not be empty if parentheses are used"
    }
}
