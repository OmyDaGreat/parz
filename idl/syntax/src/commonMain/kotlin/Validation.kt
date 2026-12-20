package xyz.malefic.parz.idl.syntax

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.core.severity
import xyz.malefic.parz.idl.model.AnnotationSpec
import xyz.malefic.parz.idl.model.Decl
import xyz.malefic.parz.idl.model.DeclLocation
import xyz.malefic.parz.idl.model.SchemaIssue
import xyz.malefic.parz.idl.model.SchemaKind
import xyz.malefic.parz.idl.model.SchemaLocation
import xyz.malefic.parz.idl.model.Step
import xyz.malefic.parz.idl.model.TypePath
import xyz.malefic.parz.idl.model.coreAnnotations
import xyz.malefic.parz.idl.model.validate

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
 * Every new declaration with a schema error (of severity error) is rejected and its errors are reported at their spans; validation then repeats without it, so declarations that only failed because of a rejected one are rejected too. A cycle is reported once, at one of its members, but every new declaration in it is rejected.
 *
 * @param known The annotations to check against, as in [validate].
 * @return Each accepted declaration paired with its syntax.
 */
context(sink: Sink<AnyDiagnostic>)
fun SchemaSyntax.accept(
    existing: List<Decl>,
    known: Map<String, AnnotationSpec> = coreAnnotations,
): List<Accepted> {
    var pending = decls.mapNotNull { s -> s.toDecl()?.let { Accepted(s, it) } }
    while (true) {
        val problems = validate(existing + pending.map { it.decl }, known).diagnostics
        val own = problems.mapNotNull { p -> (p.at.decl - existing.size).takeIf { it >= 0 }?.let { IndexedValue(it, p) } }
        val errors = problems.filter { it.kind.severity == Severity.ERROR }
        val inCycles = errors.mapNotNull { it.kind as? SchemaKind.CyclicType }.flatMapTo(HashSet()) { it.cycle }
        val rejected =
            own.filter { (val value) -> value.kind.severity == Severity.ERROR }.mapTo(HashSet()) { it.index } +
                pending.indices.filter { pending[it].decl.name in inCycles }

        fun report(issue: IndexedValue<SchemaIssue>) {
            val (index, value) = issue
            sink.report(Diagnostic(pending[index].syntax.spanOf(value.at.part), value.kind))
        }

        if (rejected.isEmpty()) {
            own.forEach(::report)
            return pending
        }
        own.filter { (val index, val value) -> value.kind.severity == Severity.ERROR && index in rejected }.forEach(::report)
        pending = pending.filterIndexed { i, _ -> i !in rejected }
    }
}

/**
 * The span in the source that [at] points at, given each declaration (in the order it was validated) paired with its syntax.
 */
fun List<Accepted>.locate(at: SchemaLocation) = getOrNull(at.decl)?.syntax?.spanOf(at.part)

/**
 * The span of the part of this declaration that [at] points at: a member (or its tag), a field's name, a type within a field or
 * the aliased type, or else the whole declaration.
 */
fun DeclSyntax.spanOf(at: DeclLocation): SourceSpan {
    val member = at.member?.let { (this as? DeclSyntax.Variant)?.members?.getOrNull(it) }
    val fields = member?.payload ?: (this as? DeclSyntax.Record)?.fields
    val field = at.field?.let { fields?.getOrNull(it) }
    val type = at.type
    val annotation = at.annotation
    return when {
        annotation != null -> (field?.annotations ?: member?.annotations ?: annotations).getOrNull(annotation)?.span ?: span
        type != null -> (field?.type ?: (this as? DeclSyntax.Alias)?.type)?.at(type) ?: span
        field != null -> field.span
        member != null -> if (at.tag) member.tagSpan ?: member.span else member.span
        else -> span
    }
}

/**
 * The span of the part of this type at [path], or of the deepest part the path reaches.
 */
fun TypeSyntax.at(path: TypePath): SourceSpan = path.fold(this) { type, step -> type.child(step) ?: return type.span }.span

private fun TypeSyntax.child(step: Step): TypeSyntax? =
    when (this) {
        is TypeSyntax.Option -> inner.takeIf { step == Step.Inner }
        is TypeSyntax.Seq -> inner.takeIf { step == Step.Inner }
        is TypeSyntax.Table -> inner.takeIf { step == Step.Inner }
        is TypeSyntax.Map -> if (step == Step.Key) key else value.takeIf { step == Step.Value }
        else -> null
    }
