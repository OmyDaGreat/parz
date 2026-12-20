package xyz.malefic.parz.idl.syntax

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.severity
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

data class FieldSyntax(
    override val name: String,
    override val span: SourceSpan,
    val type: TypeSyntax,
) : PrettySyntax,
    FieldLike {
    override val pretty get() = "$name: ${type.pretty}"

    fun toField() = Decl.Record.Field(name, type.toType())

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
) : PrettySyntax,
    MemberLike {
    override val pretty get() = "$name${payload.takeIf { it.isNotEmpty() }?.let { fields ->
        " (${ fields.joinToString(", ") { it.pretty } })"
    } ?: ""} = $tag"

    fun toMember() = Decl.Variant.Member(name, tag, payload.map { it.toField() })

    companion object {
        fun List<MemberSyntax>.toMembers() = map { it.toMember() }
    }
}

sealed interface DeclSyntax : PrettySyntax {
    val name: String
    override val span: SourceSpan

    context(sink: Sink<AnyDiagnostic>)
    fun toDecl(): Decl?

    data class Record(
        override val name: String,
        override val span: SourceSpan,
        val fields: List<FieldSyntax>,
    ) : DeclSyntax {
        override val pretty get() =
            buildString {
                appendLine("record $name {")
                fields.forEach { field -> appendLine("  ${field.pretty},") }
                append("}")
            }

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() = shaped({ recordShape(name, fields) }) { Decl.Record(name, fields.toFields()) }
    }

    data class Variant(
        override val name: String,
        override val span: SourceSpan,
        val members: List<MemberSyntax>,
        val isEnum: Boolean = false,
    ) : DeclSyntax {
        override val pretty get() =
            buildString {
                appendLine("${if (isEnum) "enum" else "variant"} $name {")
                members.forEach { appendLine("  ${it.pretty},") }
                append("}")
            }

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() = shaped({ variantShape(name, members, isEnum) }) { Decl.Variant(name, members.toMembers(), isEnum) }
    }

    data class Alias(
        override val name: String,
        override val span: SourceSpan,
        val type: TypeSyntax,
    ) : DeclSyntax {
        override val pretty get() = "type $name = ${type.pretty}"

        context(sink: Sink<AnyDiagnostic>)
        override fun toDecl() = shaped({ aliasShape(name) }) { Decl.Alias(name, type.toType()) }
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
