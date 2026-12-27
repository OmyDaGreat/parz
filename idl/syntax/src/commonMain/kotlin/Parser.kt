package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.idl.model.Annotation
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Bytes
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal
import xyz.malefic.parz.idl.model.Type.Primitive.Id
import xyz.malefic.parz.idl.model.Type.Primitive.Str
import xyz.malefic.parz.idl.model.Type.Primitive.Void
import xyz.malefic.parz.idl.model.bytesShape
import xyz.malefic.parz.idl.model.decimalShape
import xyz.malefic.parz.idl.model.strShape
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedDecimalBounds
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedDeclKeyword
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedInt
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedSymbol
import xyz.malefic.parz.idl.syntax.SyntaxKind.ExpectedWord
import xyz.malefic.parz.idl.syntax.SyntaxKind.InlineDecl
import xyz.malefic.parz.idl.syntax.SyntaxKind.IntegerOutOfRange
import xyz.malefic.parz.idl.syntax.SyntaxKind.InvalidType
import xyz.malefic.parz.idl.syntax.SyntaxKind.PrecisionOutOfRange
import xyz.malefic.parz.idl.syntax.TypeSyntax.Primitive

/** An item parsed between an [open] and a [close] symbol, such as the `bool` in `seq<bool>`. */
private data class Enclosed<out T>(
    val open: Token.Symbol,
    val inner: T,
    val close: Token.Symbol,
)

/**
 * Parses a lexed source ([tokens]) into a schema, collecting every syntax diagnostic.
 *
 * @param tokens The list of tokens to parse.
 * @param sink The sink to report diagnostics to.
 * @return The parsed [SchemaSyntax].
 */
context(sink: Sink<SyntaxIssue>)
fun parse(tokens: List<Token>) = Parser(tokens, sink).schema()

@Suppress("ObjectInheritsException")
private object Abort : Exception()

/**
 * A parser for the Parz IDL syntax.
 *
 * @property tokens The list of tokens to parse.
 * @property sink The sink to report diagnostics to.
 */
internal class Parser(
    private val tokens: List<Token>,
    private val sink: Sink<SyntaxIssue>,
) {
    private var pos = 0

    private val current get() = tokens[pos]
    private val prior get() = tokens[pos - 1]
    private val here get() = current.span
    private val done get() = current is Token.EOF

    private fun fail(
        kind: SyntaxKind,
        at: SourceSpan,
    ): Nothing {
        sink.report(Diagnostic(at, kind))
        throw Abort
    }

    fun schema() =
        SchemaSyntax(
            buildList {
                while (!done) {
                    val start = pos
                    try {
                        add(decl())
                    } catch (_: Abort) {
                        if (pos == start) pos++
                        skipToNext()
                    }
                }
            },
        )

    private val declKeywords = listOf("record", "variant", "enum", "type")

    private fun skipToNext() {
        while (!done) {
            fun isDeclStart(i: Int): Boolean {
                val t = tokens.getOrNull(i) ?: return false
                return t is Token.Word && t.text in declKeywords && tokens.getOrNull(i + 1) is Token.Word
            }
            if (isDeclStart(pos)) return
            if (annotationRunEnd(pos)?.let(::isDeclStart) == true) return
            pos++
        }
    }

    private fun annotationRunEnd(from: Int): Int? {
        var i = from
        while (tokens[i].isSymbol('@')) {
            if (tokens[++i] !is Token.Word) return null
            if (tokens[++i].isSymbol('(')) {
                while (!tokens[++i].isSymbol(')')) {
                    if (tokens[i] is Token.EOF) return null
                }
                i++
            }
        }
        return i
    }

    private fun type(): TypeSyntax {
        val (text, span) = word()
        return when (text) {
            "void" -> {
                Primitive(Void, span)
            }

            "bool" -> {
                Primitive(Bool, span)
            }

            "id" -> {
                id(span)
            }

            "bytes" -> {
                bytes(span)
            }

            "string" -> {
                string(span)
            }

            "decimal" -> {
                decimal(span)
            }

            in Decimal.integerShorthandMap.keys -> {
                Primitive(Decimal(Decimal.integerShorthandMap[text]!!, 0), span)
            }

            "option" -> {
                angled { type() }.let { (val inner, val close) -> TypeSyntax.Option(inner, SourceSpan(span.start, close.span.end)) }
            }

            "seq" -> {
                seq(span)
            }

            "map" -> {
                map(span)
            }

            "table" -> {
                table(span)
            }

            in declKeywords -> {
                fail(InlineDecl(text), span)
            }

            else -> {
                TypeSyntax.Named(text, span)
            }
        }
    }

    private fun annotations() =
        buildList {
            while (peek('@')) {
                val at = expect('@')
                val [name, nameSpan] = word()
                val args = if (peek('(')) delimited('(', ')') { arg() } else null
                add(AnnotationSyntax(name, args?.inner.orEmpty(), SourceSpan(at.span.start, (args?.close?.span ?: nameSpan).end)))
            }
        }

    private fun arg() =
        when (val token = current) {
            is Token.Word -> Annotation.Arg.Word(token.text).also { pos++ }
            is Token.Number -> Annotation.Arg.Number(token.bigInt).also { pos++ }
            is Token.Symbol if token.char == '-' -> Annotation.Arg.Number(signed().bigInt)
            else -> fail(ExpectedWord(token), token.span)
        }

    private fun decl(): DeclSyntax {
        val annotations = annotations()
        val keywordToken = word()
        val [keyword, kSpan] = keywordToken
        val [name, nSpan] = word()
        val newSpan = SourceSpan(kSpan.start, nSpan.end)
        return when (keyword) {
            "record" -> DeclSyntax.Record(name, newSpan, fields('{' to '}'), annotations)
            "variant" -> DeclSyntax.Variant(name, newSpan, members(), false, annotations)
            "enum" -> DeclSyntax.Variant(name, newSpan, members(), true, annotations)
            "type" -> expect('=').let { DeclSyntax.Alias(name, newSpan, type(), annotations) }
            else -> fail(ExpectedDeclKeyword(keywordToken), kSpan)
        }
    }

    private fun peek(c: Char): Boolean = current.let { token -> token is Token.Symbol && token.char == c }

    private fun accept(c: Char): Boolean = peek(c).also { if (it) pos++ }

    @IgnorableReturnValue
    private fun expect(c: Char): Token.Symbol {
        if (!accept(c)) fail(ExpectedSymbol(c, current), current.span)
        return prior as Token.Symbol
    }

    private fun word(): Token.Word {
        val token = current as? Token.Word ?: fail(ExpectedWord(current), current.span)
        pos++
        return token
    }

    private fun int(): Token.Number {
        val token = current as? Token.Number ?: fail(ExpectedInt(current), current.span)
        pos++
        return token
    }

    private fun signed(): Token.Number {
        val token = current
        if (token is Token.Symbol && token.char == '-') {
            pos++
            (val text, val span) = current as? Token.Number ?: fail(ExpectedInt(current), current.span)
            pos++
            return Token.Number("-$text", SourceSpan(token.span.start, span.end))
        }
        return int()
    }

    private fun <T> delimited(
        open: Char,
        close: Char,
        item: (Int) -> T,
    ): Enclosed<List<T>> {
        val startToken = expect(open)
        val result =
            buildList {
                while (!accept(close)) {
                    add(item(size))
                    if (!accept(',')) {
                        expect(close)
                        break
                    }
                }
            }
        return Enclosed(startToken, result, prior as Token.Symbol)
    }

    private fun id(keywordSpan: SourceSpan): Primitive {
        (val inner, val close) = angled { word() }
        val newSpan = SourceSpan(keywordSpan.start, close.span.end)
        return Primitive(Id(inner.text), newSpan)
    }

    private fun bytes(span: SourceSpan): Primitive {
        var endSpan = span.end
        return Primitive(
            if (accept('(')) {
                val minOrExactToken = int()
                if (accept('.') && accept('.')) {
                    if (peek('.')) fail(ExpectedDecimalBounds(current), current.span)
                    val minLen = minOrExactToken.exactLong()
                    val maxLenToken = int()
                    val maxLen = maxLenToken.exactLong()
                    bytesShape(minLen, maxLen)?.let { fail(InvalidType(it), minOrExactToken.span) }
                    endSpan = expect(')').span.end
                    Bytes(minLen..maxLen)
                } else {
                    val exactLen = minOrExactToken.exactLong()
                    bytesShape(exactLen, exactLen)?.let { fail(InvalidType(it), minOrExactToken.span) }
                    endSpan = expect(')').span.end
                    Bytes(exactLen)
                }
            } else {
                Bytes(0..Long.MAX_VALUE)
            },
            SourceSpan(span.start, endSpan),
        )
    }

    private fun string(span: SourceSpan): Primitive {
        var endSpan = span.end
        return Primitive(
            if (accept('(')) {
                val n = int()
                val maxLen = n.exactLong()
                strShape(maxLen)?.let { fail(InvalidType(it), n.span) }
                endSpan = expect(')').span.end
                Str(maxLen)
            } else {
                Str()
            },
            SourceSpan(span.start, endSpan),
        )
    }

    private fun fields(delimiter: Pair<Char, Char>): List<FieldSyntax> = delimited(delimiter.first, delimiter.second) { field() }.inner

    private fun members(): List<MemberSyntax> {
        expect('{')
        var lastTag = -1
        return buildList {
            while (!accept('}')) {
                val member = member(++lastTag)
                add(member)
                lastTag = member.tag
                if (!accept(',')) {
                    expect('}')
                    break
                }
            }
        }
    }

    private fun field(): FieldSyntax {
        val annotations = annotations()
        val (text, span) = word()
        expect(':')
        return FieldSyntax(text, span, type(), annotations)
    }

    private fun member(autoTag: Int): MemberSyntax {
        val annotations = annotations()
        val (text, span) = word()
        var payload: List<FieldSyntax> = emptyList()
        val emptyPayloadSpanStart = here.start
        if (peek('(')) {
            payload =
                fields('(' to ')').ifEmpty { fail(SyntaxKind.EmptyPayload(text), SourceSpan(emptyPayloadSpanStart, prior.span.end)) }
        }
        if (!accept('=')) return MemberSyntax(text, span, autoTag, null, payload, annotations)
        val tagSpan = here
        return MemberSyntax(text, span, int().exactInt(), tagSpan, payload, annotations)
    }

    private fun <T> angled(inner: () -> T) = Enclosed(expect('<'), inner(), expect('>'))

    private fun seq(keywordSpan: SourceSpan): TypeSyntax.Seq {
        (val inner, val close) = angled { type() }
        val newSpan = SourceSpan(keywordSpan.start, close.span.end)
        return TypeSyntax.Seq(inner, newSpan)
    }

    private fun map(keywordSpan: SourceSpan): TypeSyntax.Map {
        (val inner, val close) = delimited('<', '>') { type() }
        val newSpan = SourceSpan(keywordSpan.start, close.span.end)
        if (inner.size < 2) fail(ExpectedWord(close), inner.getOrNull(0)?.span ?: SourceSpan(close.span.start, close.span.end))
        if (inner.size > 2) fail(ExpectedSymbol('>', Token.Word(inner[2].toType().kind, inner[2].span)), inner[2].span)
        return TypeSyntax.Map(inner.first(), inner[1], newSpan)
    }

    private fun table(keywordSpan: SourceSpan): TypeSyntax.Table {
        (val inner, val close) = angled { type() }
        val newSpan = SourceSpan(keywordSpan.start, close.span.end)
        return TypeSyntax.Table(inner, newSpan)
    }

    private fun decimal(keywordSpan: SourceSpan): Primitive {
        expect('(')
        val bounds = if (accept('.')) unbounded() else bounds()
        expect(',')
        val scale = signed().exactInt()
        val endSpan = expect(')').span.end
        return Primitive(Decimal(bounds, scale), SourceSpan(keywordSpan.start, endSpan))
    }

    /**
     * The rest of an open range `..`, after its first `.`: no bounds.
     */
    private fun unbounded(): Decimal.Bounds? {
        if (!accept('.')) fail(ExpectedDecimalBounds(current), current.span)
        if (peek('.')) fail(ExpectedDecimalBounds(current), current.span)
        return null
    }

    /**
     * Either a precision or a `min..max` range.
     */
    private fun bounds(): Decimal.Bounds {
        val firstSpan = here
        val first = signed().bigInt
        if (peek(',')) {
            if (first !in BigInteger.ZERO..BigInteger(38)) fail(PrecisionOutOfRange(first), firstSpan)
            val bound = BigInteger.TEN.pow(first).dec()
            return Decimal.Bounds(-bound, bound)
        }
        if (!(accept('.') && accept('.'))) fail(ExpectedDecimalBounds(current), current.span)
        if (peek('.')) fail(ExpectedDecimalBounds(current), current.span)
        val max = signed().bigInt
        decimalShape(first, max)?.let { fail(InvalidType(it), firstSpan) }
        return Decimal.Bounds(first, max)
    }

    private fun Token.Number.exactInt(): Int =
        bigInt.let {
            try {
                it.intValue(exactRequired = true)
            } catch (_: ArithmeticException) {
                fail(IntegerOutOfRange(it, "Int"), span)
            }
        }

    private fun Token.Number.exactLong(): Long =
        bigInt.let {
            try {
                it.longValue(exactRequired = true)
            } catch (_: ArithmeticException) {
                fail(IntegerOutOfRange(it, "Long"), span)
            }
        }
}
