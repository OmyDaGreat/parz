package xyz.malefic.parz.idl.encoding

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.idl.encoding.CodecErrorKind.ExpectedOneValue
import xyz.malefic.parz.idl.encoding.CodecErrorKind.MissingHeader
import xyz.malefic.parz.idl.encoding.CodecErrorKind.SchemaMismatch
import xyz.malefic.parz.idl.encoding.CodecErrorKind.UnknownRootType
import xyz.malefic.parz.idl.encoding.CodecErrorKind.UnsupportedVersion
import xyz.malefic.parz.idl.encoding.CodecErrorKind.WrongRootType
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.Value
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Files: `(parz <format version> (schema <name> <version>) <Root>)` followed by the body.
 */
class Headers {
    private val id = SchemaId("shop", 1)

    private val header = "(parz 1 (schema shop 1) Line)"

    private val body = "((amount 12.34) (note none))"

    private fun file(
        header: String = this.header,
        body: String = this.body,
    ) = "$header\n$body\n"

    /**
     * The single error reading [text]'s header, underlined at [at] (or with no span if [at] is null).
     */
    private fun headerError(
        text: String,
        at: String?,
        id: SchemaId? = this.id,
    ): AnyDiagnostic {
        val (value, diagnostics) = ParzFile.read(text, shop, id)
        assertNull(value, "expected no file reading:\n$text")
        assertEquals(1, diagnostics.size, "expected one error reading:\n$text\ngot $diagnostics")
        assertEquals(at?.let { text.span(it) }, diagnostics.single().at, "span reading:\n$text")
        return diagnostics.single()
    }

    private fun decodedFile(
        text: String,
        expected: Type.Ref? = null,
    ): Value {
        val (value, diagnostics) = ParzFile.decode(text, shop, id, expected)
        assertEquals(emptyList(), diagnostics, "unexpected errors decoding:\n$text")
        assertEquals(id, value!!.id, "id decoding:\n$text")
        return value.value
    }

    @Test fun encodedFileText() = assertEquals(file(), ParzFile.encode(lineValue(1234), line, shop, id))

    @Test fun encodedBodyIsOneLineHoweverLong() {
        val text = ParzFile.encode(lineValue(1234, "n".repeat(200)), line, shop, id)
        assertEquals(3, text.split("\n").size, text)
        assertEquals("", text.split("\n").last())
    }

    @Test fun formattedFileDecodesToTheSameValueAndReencodesCanonically() =
        listOf(1, 10, 80).forEach { width ->
            val value = lineValue(1234, "a note")
            val formatted = ParzFile.format(value, line, shop, id, width)
            assertEquals(value, decodedFile(formatted), "width $width")
            assertEquals(ParzFile.encode(value, line, shop, id), ParzFile.encode(decodedFile(formatted), line, shop, id), "width $width")
            assertTrue(ParzFile.sameUpToLayout(formatted, ParzFile.encode(value, line, shop, id)), "width $width")
        }

    @Test fun differentValuesAreNotTheSameUpToLayout() =
        assertFalse(
            ParzFile.sameUpToLayout(file(body = "((amount 12.3) (note none))"), file()),
        )

    @Test fun headerStaysOnOneLineWhenTheBodyWraps() {
        val text = ParzFile.format(lineValue(1234, "a note"), line, shop, id, width = 10)
        assertEquals(header, text.lines().first())
        assertEquals(true, text.lines().size > 3, "body should wrap at width 10:\n$text")
        assertEquals(lineValue(1234, "a note"), decodedFile(text))
    }

    @Test fun roundTrip() {
        listOf(
            lineValue(-5, "x") to line,
            pending to status,
            failed("card", 3) to status,
            Value.Record(mapOf("lines" to Value.Seq(listOf(lineValue(100))), "status" to pending)) to order,
            dec(-5, 2) to amount,
        ).forEach { [value, root] ->
            assertEquals(value, decodedFile(ParzFile.encode(value, root, shop, id)), "$value as $root")
            assertEquals(value, decodedFile(ParzFile.encode(value, root, shop, id), expected = root), "$value as $root, expected")
        }
    }

    @Test fun withoutAnExpectedRootAnyDeclaredRootIsAccepted() {
        assertEquals(lineValue(1234), decodedFile(file()))
        assertEquals(pending, decodedFile(file("(parz 1 (schema shop 1) Status)", "pending")))
    }

    @Test fun decodedFileCarriesTheHeader() {
        assertEquals(DecodedFile(id, line, lineValue(1234)), ParzFile.decode(file(), shop, id).value)
        assertEquals(DecodedFile(id, status, pending), ParzFile.decode(file("(parz 1 (schema shop 1) Status)", "pending"), shop).value)
        assertEquals(
            DecodedFile(SchemaId("other", 4), line, lineValue(1234)),
            ParzFile.decode(file("(parz 1 (schema other 4) Line)"), shop).value,
        )
    }

    @Test fun decodedFileRootIsTheExpectedRoot() = assertEquals(line, ParzFile.decode(file(), shop, id, expected = line).value!!.root)

    @Test fun wrongRootType() {
        val text = file()
        val (value, diagnostics) = ParzFile.decode(text, shop, id, expected = order)
        assertNull(value)
        assertEquals(listOf(WrongRootType("Order", "Line")), diagnostics.map { it.kind })
        assertEquals(text.span("Line"), diagnostics.single().at)
    }

    @Test fun readFileKeepsTheRawBody() {
        val (value, diagnostics) = ParzFile.read(file(body = "a (b c) \"d\""), shop, id)
        assertEquals(emptyList(), diagnostics)
        assertEquals(line, value!!.root)
        assertEquals(listOf(atom("a"), list(atom("b"), atom("c")), str("d")), value.body.withoutSpans())
    }

    @Test fun readFileAllowsAnEmptyBody() = assertEquals(emptyList(), ParzFile.read(header, shop, id).value!!.body)

    @Test fun bodyMustBeExactlyOneValue() {
        assertEquals(listOf(ExpectedOneValue(0)), ParzFile.decode(header, shop, id).diagnostics.map { it.kind })
        assertEquals(listOf(ExpectedOneValue(2)), ParzFile.decode(file(body = "$body $body"), shop, id).diagnostics.map { it.kind })
    }

    @Test fun emptyInputHasNoHeader() = assertEquals(MissingHeader, headerError("", at = null).kind)

    @Test fun bareValueHasNoHeader() = assertEquals(MissingHeader, headerError(body, at = body).kind)

    @Test fun otherHeadsAreNotHeaders() {
        assertEquals(MissingHeader, headerError("(json 1 (schema shop 1) Line)", at = "(json 1 (schema shop 1) Line)").kind)
        assertEquals(MissingHeader, headerError("parz", at = "parz").kind)
    }

    @Test fun unsupportedFormatVersion() {
        listOf("2", "0", "01", "1.0", "x").forEach { version ->
            val text = "(parz $version (schema shop 1) Line)"
            assertEquals(UnsupportedVersion(version), headerError(text, at = version).kind, text)
        }
    }

    @Test fun unsupportedVersionMessage() = assertEquals("unsupported format version `2`", UnsupportedVersion("2").message)

    @Test fun schemaMismatch() {
        listOf("(schema other 1)", "(schema shop 2)", "(schema shop 0)").forEach { given ->
            val text = "(parz 1 $given Line)"
            assertEquals(SchemaMismatch(id, given), headerError(text, at = given).kind, text)
        }
    }

    @Test fun withoutAnExpectedIdAnySchemaIsAccepted() {
        listOf("(schema shop 1)" to SchemaId("shop", 1), "(schema other 7)" to SchemaId("other", 7), "(schema ir 0)" to SchemaId("ir", 0))
            .forEach { [given, expected] ->
                val text = file("(parz 1 $given Line)")
                val (value, diagnostics) = ParzFile.read(text, shop, id = null)
                assertEquals(emptyList(), diagnostics, text)
                assertEquals(expected, value!!.id, text)
                assertEquals(lineValue(1234), ParzFile.decode(text, shop, id = null).value?.value, text)
            }
    }

    @Test fun readFileReportsTheHeaderId() = assertEquals(id, ParzFile.read(header, shop, id).value!!.id)

    @Test fun malformedSchemaPartsAreMalformedWithOrWithoutAnExpectedId() {
        listOf(
            "(schema shop)" to "(schema shop)",
            "(schema)" to "(schema)",
            "()" to "()",
            "(scheme shop 1)" to "(scheme shop 1)",
            "(schema shop 1 x)" to "x",
            "(schema \"shop\" 1)" to "\"shop\"",
            "(schema (shop) 1)" to "(shop)",
            "(schema shop x)" to "x",
            "(schema shop -1)" to "-1",
            "(schema shop 1.0)" to "1.0",
            "(schema shop 99999999999)" to "99999999999",
        ).forEach { [given, at] ->
            val text = "(parz 1 $given Line)"
            listOf(id, null).forEach { expected ->
                assertIs<CodecErrorKind.Expected>(headerError(text, at, expected).kind, "$text, expecting $expected")
            }
        }
    }

    @Test fun nonCanonicalSchemaVersionsAreMalformed() {
        listOf("01", "+1", "00").forEach { version ->
            val text = "(parz 1 (schema shop $version) Line)"
            listOf(id, null).forEach { expected ->
                assertIs<CodecErrorKind.Expected>(headerError(text, version, expected).kind, "$text, expecting $expected")
            }
        }
    }

    @Test fun schemaMismatchMessage() =
        assertEquals("expected schema `shop 1`, found `(schema shop 2)`", SchemaMismatch(id, "(schema shop 2)").message)

    @Test fun unknownRootType() = assertEquals(UnknownRootType("Nope"), headerError("(parz 1 (schema shop 1) Nope)", at = "Nope").kind)

    @Test fun malformedHeaders() {
        listOf(
            "(parz)" to "(parz)",
            "(parz 1)" to "(parz 1)",
            "(parz 1 (schema shop 1))" to "(parz 1 (schema shop 1))",
            "(parz 1 (schema shop 1) (Line))" to "(Line)",
            "(parz 1 (schema shop 1) \"Line\")" to "\"Line\"",
            "(parz 1 (schema shop 1) Line extra)" to "extra",
            "(parz (1) (schema shop 1) Line)" to "(1)",
            "(parz \"1\" (schema shop 1) Line)" to "\"1\"",
            "(parz 1 schema Line)" to "schema",
            "(parz 1 \"shop\" Line)" to "\"shop\"",
        ).forEach { [text, at] -> assertIs<CodecErrorKind.Expected>(headerError(text, at).kind, text) }
    }

    @Test fun headerErrorsStopBeforeTheBody() {
        val (value, diagnostics) = ParzFile.decode(file("(parz 2 (schema shop 1) Line)", "((amount x))"), shop, id)
        assertNull(value)
        assertEquals(listOf("IDL218"), codes(diagnostics))
    }

    @Test fun bodyErrorsPointIntoTheFile() {
        val text = file(body = "((amount 1.505) (note none))")
        val (value, diagnostics) = ParzFile.decode(text, shop, id)
        assertNull(value)
        assertEquals(listOf("IDL215"), codes(diagnostics))
        assertEquals(text.span("1.505"), diagnostics.single().at)
    }

    @Test fun readErrorsArePassedThrough() =
        assertEquals(
            listOf("IDL204"),
            codes(ParzFile.decode(file("(parz 1 (schema shop 1) Status)", "(failed (why \"\\q\") (code 1))"), shop, id).diagnostics),
        )

    @Suppress("KotlinMisorderedAssertEqualsArguments")
    @Test
    fun schemaIdPrintsAsTheHeaderPart() = assertEquals(list(atom("schema"), atom("ir"), atom("3")), SchemaId("ir", 3).toSexp())

    @Test fun schemaIdToString() = assertEquals("ir 3", SchemaId("ir", 3).toString())

    @Test fun schemaVersionZeroIsAllowed() = assertEquals("ir 0", SchemaId("ir", 0).toString())

    @Test fun invalidSchemaNames() {
        listOf("", "my ir", "ir(2)", "\"ir\"", "a;b", "tab\tname").forEach { name ->
            assertFailsWith<IllegalArgumentException>(name) { SchemaId(name, 1) }
        }
    }

    @Test fun negativeSchemaVersion() {
        assertFailsWith<IllegalArgumentException> { SchemaId("ir", -1) }
    }
}
