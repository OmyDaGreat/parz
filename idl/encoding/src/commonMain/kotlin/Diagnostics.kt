package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.idl.model.Mismatch
import xyz.malefic.parz.idl.model.Reason
import xyz.malefic.parz.idl.model.Reason.Fit.InexactLength
import xyz.malefic.parz.idl.model.Reason.Fit.InexactScale
import xyz.malefic.parz.idl.model.Reason.Fit.NegativeId
import xyz.malefic.parz.idl.model.Reason.Fit.OutOfRange
import xyz.malefic.parz.idl.model.Reason.Fit.TooLong
import xyz.malefic.parz.idl.model.Reason.Fit.TooShort
import xyz.malefic.parz.idl.model.Value

sealed interface SexpErrorKind : DiagnosticKind {
    data object UnexpectedClose : SexpErrorKind {
        override val code get() = "IDL201"
        override val message get() = "Unexpected ')'"
    }

    data object UnclosedList : SexpErrorKind {
        override val code get() = "IDL202"
        override val message get() = "Unclosed '('"
    }

    data object UnterminatedString : SexpErrorKind {
        override val code get() = "IDL203"
        override val message get() = "Unterminated string"
    }

    data object BadEscape : SexpErrorKind {
        override val code get() = "IDL204"
        override val message get() = "Invalid escape sequence"
    }
}

sealed interface CodecErrorKind : DiagnosticKind {
    data class Expected(
        val what: String,
    ) : CodecErrorKind {
        override val code get() = "IDL210"
        override val message get() = "Expected $what"
    }

    data class UnknownMember(
        val name: String,
    ) : CodecErrorKind {
        override val code get() = "IDL211"
        override val message get() = "Unknown member '$name'"
    }

    data class MissingField(
        val name: String,
    ) : CodecErrorKind {
        override val code get() = "IDL212"
        override val message get() = "Missing field '$name'"
    }

    data class UnknownField(
        val name: String,
    ) : CodecErrorKind {
        override val code get() = "IDL213"
        override val message get() = "Unknown field '$name'"
    }

    data class DuplicateField(
        val name: String,
    ) : CodecErrorKind {
        override val code get() = "IDL214"
        override val message get() = "Duplicate field '$name'"
    }

    data class DoesNotFit(
        val reason: Reason,
    ) : CodecErrorKind {
        override val code get() = "IDL215"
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
    ) : CodecErrorKind {
        override val code get() = "IDL216"
        override val message get() = "Expected exactly one value, found $found"
    }

    data object MissingHeader : CodecErrorKind {
        override val code get() = "IDL217"
        override val message get() = "Missing header"
    }

    data class UnsupportedVersion(
        val found: String,
    ) : CodecErrorKind {
        override val code get() = "IDL218"
        override val message get() = "Unsupported format version '$found'"
    }

    data class SchemaMismatch(
        val expected: SchemaId,
        val found: String,
    ) : CodecErrorKind {
        override val code get() = "IDL219"
        override val message get() = "Schema mismatch: expected '$expected', found '$found'"
    }

    data class UnknownRootType(
        val name: String,
    ) : CodecErrorKind {
        override val code get() = "IDL220"
        override val message get() = "Unknown root type '$name'"
    }

    data class WrongRootType(
        val expected: String,
        val found: String,
    ) : CodecErrorKind {
        override val code get() = "IDL221"
        override val message get() = "Wrong root type: expected '$expected', found '$found'"
    }

    data class DuplicateKey(
        val key: Value,
    ) : CodecErrorKind {
        override val code get() = "IDL222"
        override val message get() = "Duplicate key '$key'"
    }

    data class BadReference(
        val mismatch: Mismatch,
    ) : CodecErrorKind {
        override val code get() = "IDL223"
        override val message get() = "Bad reference at ${mismatch.path}: ${mismatch.reason}"
    }
}
