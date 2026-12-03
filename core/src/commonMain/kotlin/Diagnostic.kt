package xyz.malefic.parz.core

import kotlin.text.unicode.codePointCount

enum class Severity {
    ERROR,
    WARNING,
    INFO,
}

interface DiagnosticKind {
    val code: String
    val message: String
    val severity: Severity get() = Severity.ERROR
}

data class SourceSpan(
    val start: Int,
    val end: Int,
) {
    init {
        require(start <= end) { "Invalid source span: start ($start) must be <= end ($end)" }
        require(start >= 0) { "Invalid source span: start ($start) must be >= 0" }
        require(end >= 0) { "Invalid source span: end ($end) must be >= 0" }
    }

    override fun toString() = "@$start..$end"
}

data class Diagnostic<out K : DiagnosticKind>(
    val kind: K,
    val span: SourceSpan?,
) {
    fun render(source: String): String {
        if (span == null) {
            return "${kind.severity}: ${kind.message}"
        } else {
            val start = span.start.coerceAtMost(source.length)
            val end = span.end.coerceIn(start, source.length)
            val before = source.substring(0..<start)
            val line = before.count { it == '\n' } + 1
            val lineStart = before.lastIndexOf('\n') + 1
            // Columns and underlines count code points, so a character above U+FFFF takes one column, not two.
            val column = source.codePointCount(lineStart, start) + 1
            val arrows = source.codePointCount(start, end).coerceAtLeast(1)
            val text = source.substring(lineStart).substringBefore('\n')
            return "${kind.severity}: ${kind.message} at line $line:$column\n$text\n${" ".repeat(column - 1)}${"~".repeat(arrows)}"
        }
    }
}

typealias AnyDiagnostic = Diagnostic<DiagnosticKind>
