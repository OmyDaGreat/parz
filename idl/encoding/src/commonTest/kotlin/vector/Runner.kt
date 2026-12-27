package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.id
import xyz.malefic.parz.core.severity
import xyz.malefic.parz.idl.encoding.GralFile
import xyz.malefic.parz.idl.encoding.vectorFiles
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.syntax.accept
import xyz.malefic.parz.idl.syntax.lex
import xyz.malefic.parz.idl.syntax.parse
import kotlin.test.Test
import kotlin.test.assertTrue

class Runner {
    @Test
    fun vectorsPass() {
        val failures = mutableListOf<String>()
        val linted = lint(vectorFiles).mapTo(HashSet()) { it.file }
        for ([path] in vectorFiles.filterKeys { it in linted }) {
            failures += "$path: skipped, fails lint"
        }
        for ([path, text] in vectorFiles.filterKeys { it !in linted }) {
            val cases = collecting { readArchive(path, text) }.value
            cases.forEach { failures += runCase(it) }
        }
        assertTrue(failures.isEmpty(), "${failures.size} vector failure(s):\n" + failures.joinToString("\n"))
    }
}

/**
 * Runs one linted [case] and returns its failures, empty if it passes.
 *
 * The schema is parsed and accepted; if it has errors, they are the result. Otherwise the input is decoded.
 * A case with `expect` compares every diagnostic from both stages with it. A `canonical.gral` case ignores warnings, must have no errors,
 * and must encode to exactly its `canonical.gral` text, which must itself decode and encode to the same bytes.
 */
fun runCase(case: Case): List<String> {
    val failures = mutableListOf<String>()

    fun fail(message: String) {
        failures += "${case.file}:${case.line}: ${case.name}: $message"
    }

    val hasExpect = "expect" in case.sections
    val expected = collecting { case.expects() }.value
    val schemaText = case.sections.getValue("schema.parz").text
    val input = case.input?.text ?: return listOf("${case.file}:${case.line}: ${case.name}: no input")

    fun compare(actual: List<Expect>) {
        val missing = expected.toMutableList()
        val unexpected = mutableListOf<Expect>()
        for (got in actual.filter { hasExpect || it.severity == Severity.ERROR }) {
            val exact = missing.indexOf(got)
            val loose =
                missing.indexOfFirst { (val severity, val code, val at) -> at == null && severity == got.severity && code == got.code }
            val match = if (exact >= 0) exact else loose
            if (match >= 0) missing.removeAt(match) else unexpected += got
        }
        missing.forEach { fail("expected `${it.show()}`, not reported") }
        unexpected.forEach { fail("unexpected `${it.show()}`") }
    }

    val [accepted, schemaDiagnostics] = collecting { parse(lex(schemaText)).accept(emptyList()) }
    val schemaExpects = schemaDiagnostics.expects(schemaText)
    if (schemaDiagnostics.any { it.kind.severity == Severity.ERROR }) {
        compare(schemaExpects)
        return failures
    }

    val schema = Schema(accepted.map { it.decl })
    val [decoded, decodeDiagnostics] = GralFile.decode(input, schema)
    compare(schemaExpects + decodeDiagnostics.expects(input))
    if (hasExpect || decoded == null) return failures

    val canonical = case.sections.getValue("canonical.gral").text
    val encoded = GralFile.encode(decoded.value, decoded.root, schema, decoded.id)
    if (encoded != canonical) fail("encodes to `${encoded.escaped()}`, not `${canonical.escaped()}`")

    val [again, againDiagnostics] = GralFile.decode(canonical, schema)
    if (again == null) {
        fail("`canonical.gral` doesn't decode: ${againDiagnostics.expects(canonical).joinToString { "`${it.show()}`" }}")
    } else if (GralFile.encode(again.value, again.root, schema, again.id) != canonical) {
        fail("`canonical.gral` isn't canonical: it doesn't re-encode to itself")
    }
    return failures
}

/**
 * These diagnostics as expectations, with positions in [text].
 */
private fun List<AnyDiagnostic>.expects(text: String) =
    map { (val at, val kind) -> Expect(kind.severity, kind.id, at?.let { At.of(text, it.start) }) }

/**
 * This expectation as an `expect` line.
 */
private fun Expect.show() = listOfNotNull(severity.name.lowercase(), code, at?.toString()).joinToString(" ")

private fun String.escaped() = replace("\r", "\\r").replace("\n", "\\n")
