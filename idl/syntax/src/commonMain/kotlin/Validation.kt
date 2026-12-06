package xyz.malefic.parz.idl.syntax

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.idl.model.Decl
import xyz.malefic.parz.idl.model.SchemaIssueKind
import xyz.malefic.parz.idl.model.SchemaIssueKind.FieldPath.VariantPath
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.validate

/*
 * Validating syntax against the model, and mapping the model's errors back to the source spans they came from.
 */

/**
 * A declaration that passed validation, paired with the [syntax] it was lowered from.
 */
data class Accepted(
    val syntax: DeclSyntax,
    val decl: Decl,
)

/**
 * Lowers this schema and validates it together with the already accepted [existing] declarations.
 *
 * Every new declaration with a schema error (of severity error) is rejected and its errors are reported at their spans; validation then repeats without it, so declarations that only failed because of a rejected one are rejected too.
 *
 * @return Each accepted declaration paired with its syntax.
 */
context(sink: Sink<AnyDiagnostic>)
fun SchemaSyntax.accept(existing: List<Decl>): List<Accepted> {
    var pending = decls.mapNotNull { s -> s.toDecl()?.let { Accepted(s, it) } }
    while (true) {
        val problems = validate(existing + pending.map { it.decl })
        val rejectedLoop =
            pending.filter { (val decl) ->
                problems.diagnostics.any {
                    it.kind.severity == Severity.ERROR &&
                        (it.kind.decl === decl || (it.kind as? SchemaIssueKind.CyclicType)?.path?.contains(decl.name) == true)
                }
            }
        if (rejectedLoop.isEmpty()) {
            problems.diagnostics
                .filter { p -> pending.any { it.decl === p.kind.decl } }
                .forEach { sink.report(it.copy(at = pending.locate(it.kind))) }
            return pending
        }
        problems.diagnostics
            .filter { p -> p.kind.severity == Severity.ERROR && rejectedLoop.any { it.decl === p.kind.decl } }
            .forEach { sink.report(it.copy(at = pending.locate(it.kind))) }
        pending = pending - rejectedLoop.toSet()
    }
}

/**
 * The syntax of the type at [path] in this declaration, or the aliased type if [path] is null.
 */
private fun DeclSyntax.typeAt(
    decl: Decl,
    path: SchemaIssueKind.FieldPath?,
): TypeSyntax? =
    when {
        path == null -> {
            (this as? DeclSyntax.Alias)?.type
        }

        decl is Decl.Record -> {
            (this as DeclSyntax.Record).fields.getOrNull(decl.fields.indexOfFirst { it === path.field })?.type
        }

        decl is Decl.Variant -> {
            val im = decl.members.indexOfFirst { it === (path as VariantPath).member }
            val ip = decl.members[im].payload.indexOfFirst { it === path.field }
            (this as DeclSyntax.Variant)
                .members[im]
                .payload
                .getOrNull(ip)
                ?.type
        }

        else -> {
            null
        }
    }

/**
 * The span in the source of the problem a schema error points at, given each declaration paired with its syntax.
 */
fun List<Accepted>.locate(kind: SchemaIssueKind): SourceSpan? {
    val syntax = firstOrNull { it.decl === kind.decl }?.syntax ?: return null
    return when (kind) {
        is SchemaIssueKind.UnknownType -> {
            syntax.typeAt(kind.decl, kind.path)?.find(kind.name)
        }

        is SchemaIssueKind.InvalidMapKey -> {
            syntax.typeAt(kind.decl, kind.path)?.let { it.findMapKey(kind.key) ?: it.span }
        }

        is SchemaIssueKind.DuplicateFieldName -> {
            when (val decl = kind.decl) {
                is Decl.Record -> {
                    val i = decl.fields.indexOfFirst { it === kind.path.field }
                    (syntax as DeclSyntax.Record).fields[i].span
                }

                is Decl.Variant -> {
                    val im = decl.members.indexOfFirst { it === (kind.path as VariantPath).member }
                    val ip = decl.members[im].payload.indexOfFirst { it === kind.path.field }
                    (syntax as DeclSyntax.Variant)
                        .members[im]
                        .payload[ip]
                        .span
                }

                is Decl.Alias -> {
                    null
                }
            }
        }

        is SchemaIssueKind.DuplicateMemberName -> {
            val i = (kind.decl as Decl.Variant).members.indexOfFirst { it === kind.member }
            (syntax as DeclSyntax.Variant).members.getOrNull(i)?.span ?: syntax.span
        }

        is SchemaIssueKind.DuplicateMemberTag -> {
            val i = (kind.decl as Decl.Variant).members.indexOfFirst { it === kind.member }
            (val span, val tagSpan) = (syntax as DeclSyntax.Variant).members.getOrNull(i) ?: return syntax.span
            tagSpan ?: span
        }

        is SchemaIssueKind.CyclicType, is SchemaIssueKind.DuplicateDecl -> {
            syntax.span
        }

        is SchemaIssueKind.MissingTable -> {
            syntax.typeAt(kind.decl, kind.path)?.let { it.findType(Type.Primitive.Id(kind.name)) ?: it.span }
        }

        is SchemaIssueKind.InvalidTarget -> {
            syntax.typeAt(kind.decl, kind.path)?.let { it.findType(kind.type) ?: it.span }
        }

        is SchemaIssueKind.MisplacedTable -> {
            syntax.typeAt(kind.decl, kind.path)?.let { it.findType(kind.type) ?: it.span }
        }

        is SchemaIssueKind.DuplicateTable -> {
            when (val decl = kind.decl) {
                is Decl.Record -> {
                    val i = decl.fields.indexOfFirst { it === kind.path.field }
                    (syntax as DeclSyntax.Record).fields[i].span
                }

                is Decl.Variant -> {
                    val im = decl.members.indexOfFirst { it === (kind.path as VariantPath).member }
                    val ip = decl.members[im].payload.indexOfFirst { it === kind.path.field }
                    (syntax as DeclSyntax.Variant)
                        .members[im]
                        .payload[ip]
                        .span
                }

                is Decl.Alias -> {
                    null
                }
            }
        }
    }
}

/**
 * Finds the span of a given named ref in this type.
 */
internal fun TypeSyntax.find(name: String): SourceSpan? =
    when (this) {
        is TypeSyntax.Named -> if (this.name == name) span else null
        is TypeSyntax.Primitive -> if ((type as? Type.Primitive.Id)?.target == name) span else null
        is TypeSyntax.Option -> inner.find(name)
        is TypeSyntax.Seq -> inner.find(name)
        is TypeSyntax.Map -> key.find(name) ?: value.find(name)
        is TypeSyntax.Table -> inner.find(name)
    }

/**
 * Finds the span of the first map key in this type that lowers to [key].
 */
internal fun TypeSyntax.findMapKey(key: Type): SourceSpan? =
    when (this) {
        is TypeSyntax.Option -> inner.findMapKey(key)
        is TypeSyntax.Seq -> inner.findMapKey(key)
        is TypeSyntax.Map -> if (this.key.toType() == key) this.key.span else this.key.findMapKey(key) ?: value.findMapKey(key)
        is TypeSyntax.Table -> inner.findMapKey(key)
        else -> null
    }

/**
 * Finds the span of the first part of this type (itself included) that lowers to [type].
 */
internal fun TypeSyntax.findType(type: Type): SourceSpan? =
    if (toType() == type) {
        span
    } else {
        when (this) {
            is TypeSyntax.Option -> inner.findType(type)
            is TypeSyntax.Seq -> inner.findType(type)
            is TypeSyntax.Map -> key.findType(type) ?: value.findType(type)
            is TypeSyntax.Table -> inner.findType(type)
            else -> null
        }
    }
