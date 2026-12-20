package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import kotlin.text.unicode.codePointCount

/**
 * Represents a location in a source file.
 *
 * @param line The line number in the source file.
 * @param column The column number in the source file (counted with code points).
 */
data class At(
    val line: Int,
    val column: Int,
) {
    override fun toString() = "$line:$column"

    companion {
        fun of(
            text: String,
            offset: Int,
        ): At {
            val line = text.take(offset).count { it == '\n' } + 1
            val column = text.take(offset).substringAfterLast('\n').codePointCount(0, offset - text.take(offset).lastIndexOf('\n') - 1) + 1
            return At(line, column)
        }
    }
}

/**
 * Represents an expected error in a test case.
 *
 * @param severity The severity of the error.
 * @param code The error code.
 * @param at The location of the error in the source file.
 */
data class Expect(
    val severity: Severity,
    val code: String,
    val at: At?,
)

/**
 * Represents an expected error in a test case, along with the line number in the archive where it is written.
 *
 * @param line The line number in the archive where the expected error is written.
 * @param expect The expected error.
 */
data class LinedExpect(
    val line: Int,
    val expect: Expect,
)

context(sink: Sink<ArchiveProblem>)
fun Case.expects(): List<Expect> = expectLines().map { it.expect }

/**
 * The expected diagnostics of this case, each with the archive line it's written on. Reports lines that don't parse and leaves them out.
 */
context(sink: Sink<ArchiveProblem>)
fun Case.expectLines(): List<LinedExpect> {
    (val text, val line) = sections["expect"] ?: return emptyList()
    return text.lines().mapIndexedNotNull { offset, content ->
        if (content.isBlank()) return@mapIndexedNotNull null
        val at = line + offset

        fun report(message: String) = null.also { sink.report(ArchiveProblem(file, at, "$name: $message")) }

        val parts = content.trim().split(Regex("\\s+"))
        if (parts.size > 3) return@mapIndexedNotNull report("too many parts in expect line")
        val severity =
            Severity.entries.find { it.name.lowercase() == parts[0] }
                ?: return@mapIndexedNotNull report("unknown severity `${parts[0]}`")
        val code = parts.getOrNull(1) ?: return@mapIndexedNotNull report("missing code")
        val location =
            parts.getOrNull(2)?.let {
                location(it) ?: return@mapIndexedNotNull report("invalid location `$it`, expected `line:column`")
            }
        LinedExpect(at, Expect(severity, code, location))
    }
}

/**
 * Parses `line:column`, or null if [text] isn't that.
 */
private fun location(text: String): At? {
    val parts = text.split(":")
    if (parts.size != 2) return null
    return At(parts[0].toIntOrNull() ?: return null, parts[1].toIntOrNull() ?: return null)
}
