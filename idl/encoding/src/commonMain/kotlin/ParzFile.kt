package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Checked
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.ok
import xyz.malefic.parz.core.sink
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Value
import xyz.malefic.parz.idl.model.checkReferences

const val FORMAT_VERSION = 1

/**
 * A representation of an S Expression file
 */
data class ParzFile(
    val id: SchemaId,
    val root: Type.Ref,
    val rootSpan: SourceSpan?,
    val body: List<Sexp>,
) {
    companion {
        private fun encodeInternal(
            value: Value,
            root: Type.Ref,
            schema: Schema,
            id: SchemaId,
        ): SexpFile {
            val header = header(id, root)
            val body = encode(value, root, schema)
            val references = checkReferences(value, root, schema)
            require(references.isEmpty()) { "Value has bad references: $references" }
            return SexpFile(header, body)
        }

        /**
         * Canonically encodes a given value into a file (string w/ header and body).
         */
        fun encode(
            value: Value,
            root: Type.Ref,
            schema: Schema,
            id: SchemaId,
        ): String {
            val (header, body) = encodeInternal(value, root, schema, id)
            return "${header.print()}\n${body.print()}\n"
        }

        /**
         * Prettily encodes a given value into a file (string w/ header and body).
         */
        fun format(
            value: Value,
            root: Type.Ref,
            schema: Schema,
            id: SchemaId,
            width: Int = 80,
        ): String {
            val (header, body) = encodeInternal(value, root, schema, id)
            return "${header.print()}\n${body.pretty(width)}\n"
        }

        /**
         * Whether [text] and [other] hold the same S-expressions, differing only in layout: whitespace, comments, and how characters in strings are escaped. Both should already read without errors; anything unreadable is left out of the comparison.
         */
        fun sameUpToLayout(
            text: String,
            other: String,
        ): Boolean {
            fun forms(source: String) = collecting { readSexps(source).map { it.print() } }.value
            return forms(text) == forms(other)
        }

        /**
         * Strictly decodes a given file (string w/ header and body) into a value. Either returns a value or diagnostics.
         */
        fun decode(
            text: String,
            schema: Schema,
            id: SchemaId? = null,
            expected: Type.Ref? = null,
        ): Checked<DecodedFile?, AnyDiagnostic> =
            decodeLenient(text, schema, id, expected).let {
                if (it.ok) it else Checked(null, it.diagnostics)
            }

        /**
         * Leniently decodes a given file (string w/ header and body) into a value. Returns a value w/ diagnostics when the only problems are recoverable read errors.
         */
        fun decodeLenient(
            text: String,
            schema: Schema,
            id: SchemaId? = null,
            expected: Type.Ref? = null,
        ): Checked<DecodedFile?, AnyDiagnostic> =
            collecting {
                val (value, diagnostics) = read(text, schema, id)
                diagnostics.forEach(sink()::report)
                if (value == null) return@collecting null

                fun reportNull(
                    e: CodecErrorKind,
                    span: SourceSpan? = value.rootSpan,
                ) = null.also { sink().report(Diagnostic(span, e)) }

                if (expected != null && value.root != expected) {
                    return@collecting reportNull(CodecErrorKind.WrongRootType(expected.name, value.root.name))
                }
                if (value.body.size != 1) {
                    return@collecting reportNull(CodecErrorKind.ExpectedOneValue(value.body.size), null)
                }
                val body = value.body.single()
                decode(body, value.root, schema)
                    ?.also { decoded ->
                        checkReferences(decoded, value.root, schema).forEach {
                            reportNull(CodecErrorKind.BadReference(it), body.at(it.at, decoded) ?: value.rootSpan)
                        }
                    }?.let { DecodedFile(value.id, value.root, it) }
            }

        fun read(
            text: String,
            schema: Schema,
            id: SchemaId? = null,
        ): Checked<ParzFile?, AnyDiagnostic> =
            collecting {
                fun fail(
                    kind: CodecErrorKind,
                    span: SourceSpan?,
                ) = null.also { sink().report(Diagnostic(span, kind)) }

                val sexps = readSexps(text)
                val parts = (sexps.firstOrNull() as? Sexp.List)?.items
                val header = parts?.firstOrNull() as? Sexp.Atom
                if (header?.text != "parz") {
                    return@collecting fail(CodecErrorKind.MissingHeader, sexps.firstOrNull()?.span)
                }

                fun malformed(span: SourceSpan? = null) =
                    fail(
                        CodecErrorKind.Expected("`(parz <version> (schema <name> <version>) <Root>)`"),
                        span ?: sexps.first().span,
                    )

                val versionPart = parts.getOrNull(1) ?: return@collecting malformed()
                val (text, span) = versionPart as? Sexp.Atom ?: return@collecting malformed(parts[1].span)
                if (text != FORMAT_VERSION.toString()) return@collecting fail(CodecErrorKind.UnsupportedVersion(text), span)

                val givenSchemaPart = parts.getOrNull(2) ?: return@collecting malformed()
                val givenSchema = givenSchemaPart as? Sexp.List ?: return@collecting malformed(givenSchemaPart.span)
                val headerSchema = givenSchema.items.map { (it as? Sexp.Atom)?.text }
                if (headerSchema.firstOrNull() != "schema") return@collecting malformed(givenSchema.span)
                val headerId =
                    SchemaId(
                        headerSchema.getOrNull(1) ?: return@collecting malformed(givenSchema.items.getOrNull(1)?.span ?: givenSchema.span),
                        headerSchema.getOrNull(2)?.let { v -> v.toIntOrNull()?.takeIf { "$it" == v && it >= 0 } }
                            ?: return@collecting malformed(givenSchema.items.getOrNull(2)?.span ?: givenSchema.span),
                    )
                if (givenSchema.items.size != 3) return@collecting malformed(givenSchema.items.getOrNull(3)?.span ?: givenSchema.span)
                if (id != null &&
                    headerId != id
                ) {
                    return@collecting fail(CodecErrorKind.SchemaMismatch(id, givenSchema.print()), givenSchema.span)
                }

                val rootPart = parts.getOrNull(3) ?: return@collecting malformed()
                val [rText, rSpan] = rootPart as? Sexp.Atom ?: return@collecting malformed(rootPart.span)
                if (rText !in schema.decls.map { it.name }) {
                    return@collecting fail(CodecErrorKind.UnknownRootType(rText), rSpan)
                }

                if ((parts.getOrNull(4)) != null) return@collecting malformed(parts[4].span)

                ParzFile(headerId, Type.Ref(rText), rSpan, sexps.drop(1))
            }
    }
}

/**
 * A representation of a decoded S Expression file
 *
 * Importantly, distinct from [ParzFile] as the latter contains a variable amount of body S Expressions
 */
data class DecodedFile(
    val id: SchemaId,
    val root: Type.Ref,
    val value: Value,
)

/**
 * A representation of a schema ID, which is a name and a version number. The name must be a valid atom (non-empty, no delimiters), and the version must be a non-negative integer.
 */
data class SchemaId(
    val name: String,
    val version: Int,
) {
    init {
        require(name.isNotEmpty() && name.none { it.isDelimiter() }) { "Invalid schema name: '$name'" }
        require(version >= 0) { "Invalid schema version: '$version'" }
    }

    /**
     * Converts the schema ID to an S Expression.
     */
    fun toSexp() = Sexp.List(Sexp.Atom("schema"), Sexp.Atom(name), Sexp.Atom("$version"))

    override fun toString() = "$name $version"
}

/**
 * A representation of a Parz file through S Expressions, consisting of a header and a body. The header contains the format version, schema information, and the root type. The body contains the actual data.
 */
data class SexpFile(
    val header: Sexp.List,
    val body: Sexp,
)

/**
 * The first part of every file: `(parz <version> (schema <name> <version>) <Root>)`.
 * This is the header of the file, which contains the format version, schema information, and the root type.
 */
private fun header(
    id: SchemaId,
    root: Type.Ref,
) = Sexp.List(Sexp.Atom("parz"), Sexp.Atom("$FORMAT_VERSION"), id.toSexp(), Sexp.Atom(root.name))
