package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.idl.model.Mismatch
import xyz.malefic.parz.idl.model.Reason
import xyz.malefic.parz.idl.model.Value
import xyz.malefic.parz.idl.model.pretty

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
        override val message get() = "unexpected `)`"
    }

    data object UnclosedList : SexpErrorKind(SexpCode.UnclosedList) {
        override val message get() = "unclosed `(`"
    }

    data object UnterminatedString : SexpErrorKind(SexpCode.UnterminatedString) {
        override val message get() = "unterminated string"
    }

    data object BadEscape : SexpErrorKind(SexpCode.BadEscape) {
        override val message get() = "invalid escape sequence"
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
        override val message get() = "expected $what"
    }

    data class UnknownMember(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownMember) {
        override val message get() = "unknown member `$name`"
    }

    data class MissingField(
        val name: String,
    ) : CodecErrorKind(CodecCode.MissingField) {
        override val message get() = "missing field `$name`"
    }

    data class UnknownField(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownField) {
        override val message get() = "unknown field `$name`"
    }

    data class DuplicateField(
        val name: String,
    ) : CodecErrorKind(CodecCode.DuplicateField) {
        override val message get() = "duplicate field `$name`"
    }

    data class DoesNotFit(
        val reason: Reason,
    ) : CodecErrorKind(CodecCode.DoesNotFit) {
        override val message get() = reason.message
    }

    data class ExpectedOneValue(
        val found: Int,
    ) : CodecErrorKind(CodecCode.ExpectedOneValue) {
        override val message get() = "expected exactly one value, found $found"
    }

    data object MissingHeader : CodecErrorKind(CodecCode.MissingHeader) {
        override val message get() = "missing header"
    }

    data class UnsupportedVersion(
        val found: String,
    ) : CodecErrorKind(CodecCode.UnsupportedVersion) {
        override val message get() = "unsupported format version `$found`"
    }

    data class SchemaMismatch(
        val expected: SchemaId,
        val found: String,
    ) : CodecErrorKind(CodecCode.SchemaMismatch) {
        override val message get() = "expected schema `$expected`, found `$found`"
    }

    data class UnknownRootType(
        val name: String,
    ) : CodecErrorKind(CodecCode.UnknownRootType) {
        override val message get() = "unknown root type `$name`"
    }

    data class WrongRootType(
        val expected: String,
        val found: String,
    ) : CodecErrorKind(CodecCode.WrongRootType) {
        override val message get() = "expected root type `$expected`, found `$found`"
    }

    data class DuplicateKey(
        val key: Value,
    ) : CodecErrorKind(CodecCode.DuplicateKey) {
        override val message get() = "duplicate key `${key.pretty}`"
    }

    data class BadReference(
        val mismatch: Mismatch,
    ) : CodecErrorKind(CodecCode.BadReference) {
        override val message get() = "bad reference at `${mismatch.at.pretty}`: ${mismatch.kind.message}"
    }
}
