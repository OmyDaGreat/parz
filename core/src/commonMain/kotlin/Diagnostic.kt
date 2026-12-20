package xyz.malefic.parz.core

import kotlin.comparisons.compareBy
import kotlin.text.unicode.codePointCount

enum class Severity {
    ERROR,
    WARNING,
    INFO,
}

interface Code {
    val id: String
    val severity: Severity
}

interface DiagnosticKind {
    val code: Code
    val message: String
}

val DiagnosticKind.id get() = code.id
val DiagnosticKind.severity get() = code.severity

typealias Diagnostic<K> = Located<SourceSpan?, K>

fun Diagnostic<DiagnosticKind>.render(source: String): String {
    if (at == null) {
        return "${kind.severity.name.lowercase()}[${kind.id}]: ${kind.message}"
    } else {
        val start = at.start.coerceAtMost(source.length)
        val end = at.end.coerceIn(start, source.length)
        val before = source.substring(0..<start)
        val line = before.count { it == '\n' } + 1
        val lineStart = before.lastIndexOf('\n') + 1
        val column = source.codePointCount(lineStart, start) + 1
        val arrows = source.codePointCount(start, end).coerceAtLeast(1)
        val text = source.substring(lineStart).substringBefore('\n')
        return "${kind.severity.name.lowercase()}[${kind.id}]: ${kind.message} at line $line:$column\n$text\n${" ".repeat(
            column - 1,
        )}${"~".repeat(arrows)}"
    }
}

typealias AnyDiagnostic = Diagnostic<DiagnosticKind>

fun List<AnyDiagnostic>.renderAll(source: String) = sortedWith(compareBy(nullsLast()) { (at) -> at?.start }).map { it.render(source) }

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
