package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.idl.model.Mismatch
import xyz.malefic.parz.idl.model.Reason
import xyz.malefic.parz.idl.model.Reason.Fit.InexactLength
import xyz.malefic.parz.idl.model.Reason.Fit.InexactScale
import xyz.malefic.parz.idl.model.Reason.Fit.NegativeId
import xyz.malefic.parz.idl.model.Reason.Fit.OutOfRange
import xyz.malefic.parz.idl.model.Reason.Fit.TooLong
import xyz.malefic.parz.idl.model.Reason.Fit.TooShort
import xyz.malefic.parz.idl.model.Value

enum class SexpCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    UnexpectedClose("IDL201", ERROR),
    UnclosedList("IDL202", ERROR),
    UnterminatedString("IDL203", ERROR),
    BadEscape("IDL204", ERROR),
}

sealed class SexpErrorKind(
    override val code: SexpCode,
) : DiagnosticKind {
    data object UnexpectedClose : SexpErrorKind(SexpCode.UnexpectedClose) {
        override val message get() = "Unexpected ')'"
    }

    data object UnclosedList : SexpErrorKind(SexpCode.UnclosedList) {
        override val message get() = "Unclosed '('"
    }

    data object UnterminatedString : SexpErrorKind(SexpCode.UnterminatedString) {
        override val message get() = "Unterminated string"
    }

    data object BadEscape : SexpErrorKind(SexpCode.BadEscape) {
        override val message get() = "Invalid escape sequence"
    }
}

enum class CodecCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    Expected("IDL210", ERROR),
    UnknownMember("IDL211", ERROR),
    MissingField("IDL212", ERROR),
    UnknownField("IDL213", ERROR),
    DuplicateField("IDL214", ERROR),
    DoesNotFit("IDL215", ERROR),
    ExpectedOneValue("IDL216", ERROR),
    MissingHeader("IDL217", ERROR),
    UnsupportedVersion("IDL218", ERROR),
    SchemaMismatch("IDL219", ERROR),
    UnknownRootType("IDL220", ERROR),
    WrongRootType("IDL221", ERROR),
    DuplicateKey("IDL222", ERROR),
    BadReference("IDL223", ERROR),
}

sealed class CodecErrorKind(
    override val code: CodecCode,
) : DiagnosticKind {
    data class Expected(
        val what: String,
    ) : CodecErrorKind(CodecCode.Expected) {
        override val message get() = "Expected $what"
    }

    data class UnknownMember(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownMember) {
        override val message get() = "Unknown member '$name'"
    }

    data class MissingField(
        val name: String,
    ) : CodecErrorKind(CodecCode.MissingField) {
        override val message get() = "Missing field '$name'"
    }

    data class UnknownField(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownField) {
        override val message get() = "Unknown field '$name'"
    }

    data class DuplicateField(
        val name: String,
    ) : CodecErrorKind(CodecCode.DuplicateField) {
        override val message get() = "Duplicate field '$name'"
    }

    data class DoesNotFit(
        val reason: Reason,
    ) : CodecErrorKind(CodecCode.DoesNotFit) {
        override val message get() =
            when (reason) {
                is OutOfRange -> "Out of range (unscaled ${reason.min}..${reason.max})"
                is InexactScale -> "Too many decimal places (at most ${reason.expected})"
                is TooLong -> "Too long (${reason.actual} > ${reason.maxLen})"
                is TooShort -> "Too short (${reason.actual} < ${reason.minLen})"
                is InexactLength -> "Expected a length of ${reason.exactLen}, got ${reason.actual}"
                is NegativeId -> "Negative id ${reason.value}"
                else -> "Value does not fit: $reason"
            }
    }

    data class ExpectedOneValue(
        val found: Int,
    ) : CodecErrorKind(CodecCode.ExpectedOneValue) {
        override val message get() = "Expected exactly one value, found $found"
    }

    data object MissingHeader : CodecErrorKind(CodecCode.MissingHeader) {
        override val message get() = "Missing header"
    }

    data class UnsupportedVersion(
        val found: String,
    ) : CodecErrorKind(CodecCode.UnsupportedVersion) {
        override val message get() = "Unsupported format version '$found'"
    }

    data class SchemaMismatch(
        val expected: SchemaId,
        val found: String,
    ) : CodecErrorKind(CodecCode.SchemaMismatch) {
        override val message get() = "Schema mismatch: expected '$expected', found '$found'"
    }

    data class UnknownRootType(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownRootType) {
        override val message get() = "Unknown root type '$name'"
    }

    data class WrongRootType(
        val expected: String,
        val found: String,
    ) : CodecErrorKind(CodecCode.WrongRootType) {
        override val message get() = "Wrong root type: expected '$expected', found '$found'"
    }

    data class DuplicateKey(
        val key: Value,
    ) : CodecErrorKind(CodecCode.DuplicateKey) {
        override val message get() = "Duplicate key '$key'"
    }

    data class BadReference(
        val mismatch: Mismatch,
    ) : CodecErrorKind(CodecCode.BadReference) {
        override val message get() = "Bad reference at ${mismatch.at}: ${mismatch.kind}"
    }
}
