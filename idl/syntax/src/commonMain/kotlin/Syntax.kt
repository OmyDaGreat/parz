package xyz.malefic.parz.idl.syntax

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.severity
import xyz.malefic.parz.idl.model.Annotation
import xyz.malefic.parz.idl.model.Decl
import xyz.malefic.parz.idl.model.FieldLike
import xyz.malefic.parz.idl.model.MemberLike
import xyz.malefic.parz.idl.model.ShapeIssue
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.aliasShape
import xyz.malefic.parz.idl.model.recordShape
import xyz.malefic.parz.idl.model.variantShape
import xyz.malefic.parz.idl.syntax.FieldSyntax.Companion.toFields
import xyz.malefic.parz.idl.syntax.MemberSyntax.Companion.toMembers

interface PrettySyntax {
    val span: SourceSpan

    val pretty: String
}

sealed interface TypeSyntax : PrettySyntax {
    override val span: SourceSpan

    fun toType(): Type

    override val pretty get() = toType().pretty

    data class Primitive(
        val type: Type.Primitive,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = type
    }

    data class Named(
        val name: String,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = Type.Ref(name)
    }

    data class Option(
        val inner: TypeSyntax,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = Type.Collection.Single.Option(inner.toType())
    }

    data class Seq(
        val inner: TypeSyntax,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = Type.Collection.Single.Seq(inner.toType())
    }

    data class Map(
        val key: TypeSyntax,
        val value: TypeSyntax,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = Type.Collection.Map(key.toType(), value.toType())
    }

    data class Table(
        val inner: TypeSyntax,
        override val span: SourceSpan,
    ) : TypeSyntax {
        override fun toType() = Type.Collection.Single.Table(inner.toType())
    }
}

data class AnnotationSyntax(
    val name: String,
    val args: List<Annotation.Arg>,
    override val span: SourceSpan,
) : PrettySyntax {
    override val pretty get() = toAnnotation().pretty

    fun toAnnotation() = Annotation(name, args)
}

private fun List<AnnotationSyntax>.toAnnotations() = map { it.toAnnotation() }

/**
 * These annotations written before a field or member, each followed by a space.
 */
private val List<AnnotationSyntax>.inline get() = joinToString("") { "${it.pretty} " }

/**
 * These annotations written before a declaration, each on its own line.
 */
private val List<AnnotationSyntax>.lines get() = joinToString("") { "${it.pretty}\n" }

data class FieldSyntax(
    override val name: String,
    override val span: SourceSpan,
    val type: TypeSyntax,
    val annotations: List<AnnotationSyntax> = emptyList(),
) : PrettySyntax,
    FieldLike {
    override val pretty get() = "${annotations.inline}$name: ${type.pretty}"

    fun toField() = Decl.Record.Field(name, type.toType(), annotations.toAnnotations())

    companion object {
        fun List<FieldSyntax>.toFields() = map { it.toField() }
    }
}

data class MemberSyntax(
    override val name: String,
    override val span: SourceSpan,
    override val tag: Int,
    val tagSpan: SourceSpan?,
    override val payload: List<FieldSyntax> = emptyList(),
    val annotations: List<AnnotationSyntax> = emptyList(),
) : PrettySyntax,
    MemberLike {
    override val pretty get() = "${annotations.inline}$name${payload.takeIf { it.isNotEmpty() }?.let { fields ->
        " (${ fields.joinToString(", ") { it.pretty } })"
    } ?: ""} = $tag"

    fun toMember() = Decl.Variant.Member(name, tag, payload.map { it.toField() }, annotations.toAnnotations())

    companion object {
        fun List<MemberSyntax>.toMembers() = map { it.toMember() }
    }
}

sealed interface DeclSyntax : PrettySyntax {
    val name: String
    override val span: SourceSpan

    context(sink: Sink<AnyDiagnostic>)
    fun toDecl(): Decl?

    val annotations: List<AnnotationSyntax>

    data class Record(
        override val name: String,
        override val span: SourceSpan,
        val fields: List<FieldSyntax>,
        override val annotations: List<AnnotationSyntax> = emptyList(),
    ) : DeclSyntax {
        override val pretty get() =
            buildString {
                append(annotations.lines)
                appendLine("record $name {")
                fields.forEach { field -> appendLine("  ${field.pretty},") }
                append("}")
            }

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() = shaped({ recordShape(name, fields) }) { Decl.Record(name, fields.toFields(), annotations.toAnnotations()) }
    }

    data class Variant(
        override val name: String,
        override val span: SourceSpan,
        val members: List<MemberSyntax>,
        val isEnum: Boolean = false,
        override val annotations: List<AnnotationSyntax> = emptyList(),
    ) : DeclSyntax {
        override val pretty get() =
            buildString {
                append(annotations.lines)
                appendLine("${if (isEnum) "enum" else "variant"} $name {")
                members.forEach { appendLine("  ${it.pretty},") }
                append("}")
            }

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() =
            shaped({ variantShape(name, members, isEnum) }) {
                Decl.Variant(name, members.toMembers(), isEnum, annotations.toAnnotations())
            }
    }

    data class Alias(
        override val name: String,
        override val span: SourceSpan,
        val type: TypeSyntax,
        override val annotations: List<AnnotationSyntax> = emptyList(),
    ) : DeclSyntax {
        override val pretty get() = "${annotations.lines}type $name = ${type.pretty}"

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() = shaped({ aliasShape(name) }) { Decl.Alias(name, type.toType(), annotations.toAnnotations()) }
    }
}

context(sink: Sink<AnyDiagnostic>)
private fun <D : Decl> DeclSyntax.shaped(
    check: context(Sink<ShapeIssue>) () -> Unit,
    build: () -> D,
): D? {
    val issues = collecting(check).diagnostics
    issues.forEach { (val at, val kind) -> sink.report(Diagnostic(spanOf(at), kind)) }
    return if (issues.none { it.kind.severity == Severity.ERROR }) build() else null
}

data class SchemaSyntax(
    val decls: List<DeclSyntax>,
) : PrettySyntax {
    override val span: SourceSpan = if (decls.isEmpty()) SourceSpan(0, 0) else SourceSpan(decls.first().span.start, decls.last().span.end)

    override val pretty get() = decls.joinToString("\n\n") { it.pretty }

    companion {
        /**
         * Lexes and parses [source] into a schema, collecting every syntax diagnostic.
         */
        fun parse(source: String) = collecting { parse(lex(source)) }
    }
}
