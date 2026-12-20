package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Code
import xyz.malefic.parz.core.DiagnosticKind
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Severity.ERROR
import xyz.malefic.parz.core.Severity.WARNING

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
    UnknownAnnotation("IDL112", WARNING),
    MisplacedAnnotation("IDL113", ERROR),
    BadAnnotationArguments("IDL114", ERROR),
    DuplicateAnnotation("IDL115", ERROR),
    InternalReference("IDL116", WARNING),
}

/**
 * A schema issue located at a declaration, or a part of one.
 */
typealias SchemaIssue = Located<SchemaLocation, SchemaKind>

/**
 * Diagnostics relevant to the parsing and processing of the schema.
 */
sealed class SchemaKind(
    override val code: SchemaCode,
) : DiagnosticKind {
    data class UnknownType(
        val name: String,
    ) : SchemaKind(SchemaCode.UnknownType) {
        override val message get() = "unknown type `$name`"
    }

    data class DuplicateFieldName(
        val name: String,
    ) : SchemaKind(SchemaCode.DuplicateFieldName) {
        override val message get() = "duplicate field name `$name`"
    }

    data class DuplicateMemberName(
        val name: String,
    ) : SchemaKind(SchemaCode.DuplicateMemberName) {
        override val message get() = "duplicate member name `$name`"
    }

    data class DuplicateMemberTag(
        val tag: Int,
    ) : SchemaKind(SchemaCode.DuplicateMemberTag) {
        override val message get() = "duplicate member tag `$tag`"
    }

    data class CyclicType(
        val cycle: List<String>,
    ) : SchemaKind(SchemaCode.CyclicType) {
        override val message get() = "cyclic type definition `${cycle.joinToString(" -> ")}`"
    }

    data class DuplicateDecl(
        val name: String,
    ) : SchemaKind(SchemaCode.DuplicateDecl) {
        override val message get() = "duplicate declaration `$name`"
    }

    /**
     * A map's key type isn't a bool, string, id, bytes, decimal, or variant without payloads (an enum), directly or through aliases.
     */
    data class InvalidMapKey(
        val key: Type,
    ) : SchemaKind(SchemaCode.InvalidMapKey) {
        override val message get() =
            "invalid map key `${key.pretty}` (keys must be bool, string, id, bytes, decimal, or an enum)"
    }

    /**
     * An `id<[name]>` is used, but no `table<[name]>` appears anywhere in the schema, so no value could ever hold its entries.
     */
    data class MissingTable(
        val name: String,
    ) : SchemaKind(SchemaCode.MissingTable) {
        override val message get() = "no `table<$name>` for `id<$name>`"
    }

    /**
     * An `id<…>` or `table<…>` ([type]) doesn't name a record or variant directly. Ids index tables of declarations, so aliases
     * and unnamed types can't be targets.
     */
    data class InvalidTarget(
        val type: Type,
    ) : SchemaKind(SchemaCode.InvalidTarget) {
        private val target get() = (type as? Type.Collection.Single.Table)?.inner?.pretty ?: (type as Type.Primitive.Id).target
        override val message get() =
            "`${if (type is Type.Primitive.Id) "id" else "table"}` target must be a record or variant, found `$target`"
    }

    data class MisplacedTable(
        val type: Type,
    ) : SchemaKind(SchemaCode.MisplacedTable) {
        override val message get() = "`${type.pretty}` must be a field's whole type, not nested in another type"
    }

    data class DuplicateTable(
        val target: String,
    ) : SchemaKind(SchemaCode.DuplicateTable) {
        override val message get() = "duplicate `table<$target>`"
    }

    data class UnknownAnnotation(
        val name: String,
    ) : SchemaKind(SchemaCode.UnknownAnnotation) {
        override val message get() = "unknown annotation `@$name`"
    }

    data class MisplacedAnnotation(
        val name: String,
        val target: Target,
        val allowed: Set<Target>,
    ) : SchemaKind(SchemaCode.MisplacedAnnotation) {
        override val message get() =
            "`@$name` can't be on a ${target.pretty}, only on a ${Target.entries.filter { it in allowed }.joinToString(" or ") { it.pretty }}"
    }

    data class BadAnnotationArguments(
        val name: String,
        val spec: AnnotationSpec,
        val actual: List<Annotation.Arg>,
    ) : SchemaKind(SchemaCode.BadAnnotationArguments) {
        override val message get() = "`@$name` takes ${spec.pretty}, not ${Annotation(name, actual).pretty.removePrefix("@$name").ifEmpty {
            "no arguments"
        }}"
    }

    data class DuplicateAnnotation(
        val name: String,
    ) : SchemaKind(SchemaCode.DuplicateAnnotation) {
        override val message get() = "duplicate annotation `@$name`"
    }

    data class InternalReference(
        val name: String,
    ) : SchemaKind(SchemaCode.InternalReference) {
        override val message get() = "`$name` is `@internal` but is used by something that isn't"
    }
}
