package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import com.ionspin.kotlin.bignum.integer.toBigInteger
import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.core.Severity.WARNING
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.idl.model.Decl.Variant.Member

enum class SchemaCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    UnknownType("IDL101", ERROR),
    DuplicateFieldName("IDL102", ERROR),
    DuplicateMemberName("IDL103", ERROR),
    DuplicateMemberTag("IDL104", ERROR),
    CyclicType("IDL105", ERROR),
    DuplicateDecl("IDL106", ERROR),
    InvalidMapKey("IDL107", ERROR),
    MissingTable("IDL108", WARNING),
    InvalidTarget("IDL109", ERROR),
    MisplacedTable("IDL110", ERROR),
    DuplicateTable("IDL111", ERROR),
}

/**
 * Diagnostics relevant to the parsing and processing of the schema.
 */
sealed class SchemaIssueKind(
    override val code: SchemaCode,
) : DiagnosticKind {
    data class UnknownType(
        val name: String,
    ) : SchemaIssueKind(SchemaCode.UnknownType) {
        override val message get() = "Unknown type: $name"
    }

    data class DuplicateFieldName(
        val name: String,
    ) : SchemaIssueKind(SchemaCode.DuplicateFieldName) {
        override val message get() = "Duplicate field name: $name"
    }

    data class DuplicateMemberName(
        val name: String,
    ) : SchemaIssueKind(SchemaCode.DuplicateMemberName) {
        override val message get() = "Duplicate member name: $name"
    }

    data class DuplicateMemberTag(
        val tag: Int,
    ) : SchemaIssueKind(SchemaCode.DuplicateMemberTag) {
        override val message get() = "Duplicate member tag: $tag"
    }

    data class CyclicType(
        val cycle: List<String>,
    ) : SchemaIssueKind(SchemaCode.CyclicType) {
        override val message get() = "Cyclic type definition: ${cycle.joinToString(" -> ")}"
    }

    data class DuplicateDecl(
        val name: String,
    ) : SchemaIssueKind(SchemaCode.DuplicateDecl) {
        override val message get() = "Duplicate declaration: $name"
    }

    /**
     * A map's key type isn't a bool, string, id, bytes, decimal, or variant without payloads (an enum), directly or through aliases.
     */
    data class InvalidMapKey(
        val key: Type,
    ) : SchemaIssueKind(SchemaCode.InvalidMapKey) {
        override val message get() =
            "Invalid map key: ${key.pretty} (keys must be bool, string, id, bytes, decimal, or an enum)"
    }

    /**
     * An `id<[name]>` is used, but no `table<[name]>` appears anywhere in the schema, so no value could ever hold its entries.
     */
    data class MissingTable(
        val name: String,
    ) : SchemaIssueKind(SchemaCode.MissingTable) {
        override val message get() = "No table<$name> for id<$name>"
    }

    /**
     * An `id<…>` or `table<…>` ([type]) doesn't name a record or variant directly. Ids index tables of declarations, so aliases
     * and unnamed types can't be targets.
     */
    data class InvalidTarget(
        val type: Type,
    ) : SchemaIssueKind(SchemaCode.InvalidTarget) {
        private val target get() = (type as? Type.Collection.Single.Table)?.inner?.pretty ?: (type as Type.Primitive.Id).target
        override val message get() =
            "${if (type is Type.Primitive.Id) "Id" else "Table"} target must be a record or variant: $target"
    }

    data class MisplacedTable(
        val type: Type,
    ) : SchemaIssueKind(SchemaCode.MisplacedTable) {
        override val message get() = "Table<…> must be used as a field type, not nested in another type: ${type.pretty}"
    }

    data class DuplicateTable(
        val target: String,
    ) : SchemaIssueKind(SchemaCode.DuplicateTable) {
        override val message get() = "Duplicate table<$target>"
    }
}

data class DeclLocation(
    val member: Int? = null,
    val field: Int? = null,
    val type: TypePath? = null,
    val tag: Boolean = false,
)

data class SchemaLocation(
    val decl: Int,
    val part: DeclLocation = DeclLocation(),
)
typealias SchemaIssue = Located<SchemaLocation, SchemaIssueKind>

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
    VariantNoPayloads("IDL128", Severity.INFO), // TODO: Add ShapeErrorKind for this
}

/**
 * Diagnostics relevant to the shapes of types and declarations.
 */
sealed class ShapeErrorKind(
    override val code: ShapeCode,
) : DiagnosticKind {
    data object EmptyRecord : ShapeErrorKind(ShapeCode.EmptyRecord) {
        override val message get() = "Record must have at least one field"

        fun check(fields: List<*>) = listOfNotNull(EmptyRecord.takeIf { fields.isEmpty() })
    }

    data object EmptyVariant : ShapeErrorKind(ShapeCode.EmptyVariant) {
        override val message get() = "Variant must have at least one member"

        fun check(members: List<*>) = listOfNotNull(EmptyVariant.takeIf { members.isEmpty() })
    }

    data object EmptyName : ShapeErrorKind(ShapeCode.EmptyName) {
        override val message get() = "Name must not be empty"

        fun check(name: String) = listOfNotNull(EmptyName.takeIf { name.isBlank() })
    }

    data class NegativeTag(
        val tag: Int,
    ) : ShapeErrorKind(ShapeCode.NegativeTag) {
        override val message get() = "Variant member tag $tag must be non-negative"

        companion {
            fun check(tag: Int) = listOfNotNull(NegativeTag(tag).takeIf { tag < 0 })
        }
    }

    data class EmptyRange(
        val min: BigInteger,
        val max: BigInteger,
    ) : ShapeErrorKind(ShapeCode.EmptyRange) {
        override val message get() = "Range must not be empty or negative: [$min, $max]"

        companion {
            fun check(
                min: BigInteger,
                max: BigInteger,
            ) = listOfNotNull(EmptyRange(min, max).takeIf { min > max })

            fun check(
                min: Long,
                max: Long,
            ) = listOfNotNull(EmptyRange(min.toBigInteger(), max.toBigInteger()).takeIf { min > max })
        }
    }

    data class NonPositiveLength(
        val length: Long,
    ) : ShapeErrorKind(ShapeCode.NonPositiveLength) {
        override val message get() = "Length $length must be positive"

        companion {
            fun check(maxLen: Long) = listOfNotNull(NonPositiveLength(maxLen).takeIf { maxLen <= 0 })
        }
    }

    data class EnumPayload(
        val member: Member,
    ) : ShapeErrorKind(ShapeCode.EnumPayload) {
        override val message get() = "Payload of variant member '${member.name}' must be empty when declared as enum"

        companion {
            fun check(member: Member) = listOfNotNull(EnumPayload(member).takeIf { member.payload.isNotEmpty() })
        }
    }

    data class NegativeLength(
        val length: Long,
    ) : ShapeErrorKind(ShapeCode.NegativeLength) {
        override val message get() = "Length $length must be non-negative"

        companion {
            fun check(length: Long) = listOfNotNull(NegativeLength(length).takeIf { length < 0 })
        }
    }
}

/**
 * Reports a list of shape errors.
 * @param span The span to report the errors at.
 * @return `true` if the list is empty, `false` otherwise.
 */
context(sink: Sink<AnyDiagnostic>)
fun List<ShapeErrorKind>.reportAt(span: SourceSpan?) = isEmpty().also { forEach { sink.report(Diagnostic(span, it)) } }

/**
 * Requires that the list of shape errors is empty, throwing an exception with a message if not.
 */
fun requireShape(errors: List<ShapeErrorKind>) =
    require(errors.isEmpty()) {
        "Shape validation failed: ${errors.joinToString { it.message }}"
    }
