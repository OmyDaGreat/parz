package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Sink

/**
 * The case's input text, from `input.parz` or the already decoded `input.hex`.
 */
val Case.input get() = sections["input.parz"] ?: sections["input.hex"]

/**
 * A problem with the archive's structure, at [line] of [file] described by [message].
 */
data class ArchiveProblem(
    val file: String,
    val line: Int,
    val message: String,
) {
    override fun toString() = "$file:$line: $message"
}

private val caseMarker = Regex("""== (\S(?:.*\S)?) ==""")
private val sectionMarker = Regex("""-- (\S(?:.*\S)?) --""")

/**
 * Splits the conformance vector archive [text] of [file] into cases.
 *
 * A case starts at a `== name ==` line and a section at a `-- name --` line. A section holds every line between its marker and the next one, including the line feed that ends its last line, so text written normally ends in a line feed.
 * Anything that can't be written that way (no final line feed, a CR, a line that looks like a marker) goes in an `input.hex` section: hex digit pairs of UTF-8 bytes, whitespace ignored.
 *
 * Reports text outside any section, repeated sections, and bad hex. A case with a problem in one of its sections keeps the others.
 *
 * @param file The name of the file containing the archive.
 * @param text The text of the archive.
 * @return The list of cases in the archive.
 */
context(sink: Sink<ArchiveProblem>)
fun readArchive(
    file: String,
    text: String,
): List<Case> {
    data class Open(
        val name: String,
        val line: Int,
    )
    val cases = mutableListOf<Case>()
    var case: Open? = null
    val sections = linkedMapOf<String, Section>()
    var section: Open? = null
    var start = 0
    var stray: Int? = null

    fun closeSection(end: Int) {
        val (name, line) = section ?: return
        val body = text.substring(start, end)
        val content = if (name.endsWith(".hex")) hex(file, name, line, body) ?: return else body
        if (sections.put(name, Section(content, line)) != null) sink.report(ArchiveProblem(file, line - 1, "repeated section `$name`"))
    }

    fun closeCase(end: Int) {
        closeSection(end)
        val (name, line) = case ?: return sections.clear()
        cases += Case(file, name, line, sections.toMap())
        sections.clear()
    }

    var offset = 0
    var line = 1
    while (offset < text.length) {
        val lineEnd = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
        val next = minOf(lineEnd + 1, text.length)
        val content = text.substring(offset, lineEnd)
        val caseMatch = caseMarker.matchEntire(content)
        val sectionMatch = sectionMarker.matchEntire(content)
        when {
            caseMatch != null -> {
                closeCase(offset)
                case = Open(caseMatch.groupValues[1], line)
                section = null
                stray = null
            }

            sectionMatch != null -> {
                closeSection(offset)
                if (case == null) sink.report(ArchiveProblem(file, line, "section outside any case"))
                section = Open(sectionMatch.groupValues[1], line + 1)
                start = next
                stray = null
            }

            section == null && content.isNotBlank() && stray == null -> {
                stray = line
                sink.report(ArchiveProblem(file, line, if (case == null) "text before the first case" else "text outside any section"))
            }
        }
        offset = next
        line++
    }
    closeCase(text.length)
    return cases
}

/**
 * Decodes [body], hex digit pairs with whitespace ignored, as UTF-8; null after reporting if it isn't.
 */
context(sink: Sink<ArchiveProblem>)
private fun hex(
    file: String,
    name: String,
    line: Int,
    body: String,
): String? {
    val digits = body.filterNot { it.isWhitespace() }
    val problem =
        when {
            digits.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' } -> "`$name` holds a character that isn't a hex digit"
            digits.length % 2 != 0 -> "`$name` has an odd number of hex digits"
            else -> null
        }
    if (problem != null) {
        sink.report(ArchiveProblem(file, line, problem))
        return null
    }
    val bytes = ByteArray(digits.length / 2) { digits.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    return try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        sink.report(ArchiveProblem(file, line, "`$name` isn't valid UTF-8"))
        null
    }
}
