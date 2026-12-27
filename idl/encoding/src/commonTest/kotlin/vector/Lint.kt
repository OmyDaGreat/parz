package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.sink
import xyz.malefic.parz.idl.encoding.vectorFiles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.text.unicode.codePointCount

private val inputs = setOf("input.gral", "input.hex")
private val outputs = setOf("canonical.gral", "expect")
private val known =
    buildSet {
        addAll(setOf("schema.parz"))
        addAll(inputs)
        addAll(outputs)
    }
private val schemaIds = schemaCodes.map { it.id }.toSet()
private val inputIds = inputCodes.map { it.id }.toSet()

private fun Iterable<String>.quoted() = joinToString { "`$it`" }

fun lint(files: Map<String, String>): List<ArchiveProblem> =
    collecting {
        val cases = files.flatMap { [file, text] -> lintFile(file, text) }
        cases.groupBy { it.name }.filterValues { it.size > 1 }.forEach { [name, dupes] ->
            dupes.drop(1).forEach { (val file, val line) -> sink().report(ArchiveProblem(file, line, "duplicate case name `$name`")) }
        }
        cases.forEach { lintCase(it) }
    }.diagnostics

context(sink: Sink<ArchiveProblem>)
private fun lintFile(
    file: String,
    text: String,
): List<Case> {
    val cr = text.indexOf('\r')
    if (cr >= 0) {
        sink.report(ArchiveProblem(file, text.take(cr).count { it == '\n' } + 1, "CR found: archives use LF line endings"))
        return emptyList()
    }
    return readArchive(file, text)
}

context(sink: Sink<ArchiveProblem>)
private fun lintCase(case: Case) {
    fun problem(
        line: Int,
        message: String,
    ) = sink.report(ArchiveProblem(case.file, line, "${case.name}: $message"))
    (case.sections.keys - known).forEach { problem(case.sections.getValue(it).line - 1, "unknown section `$it`") }
    if ("schema.parz" !in case.sections) problem(case.line, "missing `schema.parz`")
    if (case.sections.keys.count { it in inputs } != 1) problem(case.line, "needs exactly one of ${inputs.quoted()}")
    if (case.sections.keys.count { it in outputs } != 1) problem(case.line, "needs exactly one of ${outputs.quoted()}")

    val expects = case.expectLines()
    expects.forEach { (val line, val expect) ->
        val (severity, code, at) = expect
        val known = codes[code] ?: return@forEach problem(line, "unknown code `$code`")
        if (severity != known.severity) {
            problem(line, "`$code` is ${known.severity.name.lowercase()}, not ${severity.name.lowercase()}")
        }
        val section = if (code in schemaIds) case.sections["schema.parz"] else case.input
        if (at != null && section != null && !section.contains(at)) problem(line, "`$code` at $at is outside its section")
    }
    val used = expects.map { (val expect) -> expect.code }.filter { it in codes }.toSet()
    if (!(schemaIds.containsAll(used) || inputIds.containsAll(used))) {
        problem(case.line, "expects both schema and input codes: ${used.quoted()}")
    }
}

/**
 * Whether [at] is inside this section's text: a line that exists and a column at most one past its end.
 * The line after a final line feed counts, as the place of an error at the end of the text.
 */
private fun Section.contains(at: At): Boolean {
    val lines = text.split('\n')
    val line = lines.getOrNull(at.line - 1) ?: return false
    return at.column in 1..line.codePointCount(0, line.length) + 1
}

class Lint {
    @Test
    fun vectorsAreWellFormed() {
        assertEquals(emptyList(), lint(vectorFiles).map { it.toString() })
    }
}
