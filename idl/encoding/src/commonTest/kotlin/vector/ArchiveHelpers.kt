package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Checked
import xyz.malefic.parz.core.collecting
import kotlin.test.assertEquals

data class CheckedCases(
    val checked: Checked<List<Case>, ArchiveProblem>,
) {
    val cases get() = checked.value
    val diagnostics get() = checked.diagnostics
}

fun Checked<List<Case>, ArchiveProblem>.wrap() = CheckedCases(this)

/**
 * Reads [text] as the archive `t.vectors`.
 */
fun archive(text: String) = collecting { readArchive("t.vectors", text) }.wrap()

/**
 * Reads [text], failing the test if it has any problems.
 */
fun archiveOk(text: String): List<Case> {
    (val cases, val diagnostics) = archive(text)
    assertEquals(emptyList(), diagnostics, "unexpected problems reading:\n$text")
    return cases
}

/**
 * Each of [lines] followed by a line feed.
 */
fun lines(vararg lines: String) = lines.joinToString("") { "$it\n" }

/**
 * The problems reading [text], as `line: message`.
 */
fun problems(text: String) = archive(text).diagnostics.map { (val line, val message) -> "$line: $message" }

/**
 * The text of each section of [case], by name.
 */
fun texts(case: Case) = case.sections.mapValues { it.value.text }
