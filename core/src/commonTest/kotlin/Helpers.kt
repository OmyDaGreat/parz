package xyz.malefic.parz.core

/**
 * Codes for test diagnostics: one per severity.
 */
enum class TestCode(
    override val id: String,
    override val severity: Severity,
) : Code {
    Error("T001", Severity.ERROR),
    Warning("T002", Severity.WARNING),
}

/**
 * A diagnostic kind for tests, with a configurable message and code.
 */
data class TestKind(
    override val message: String = "boom",
    override val code: TestCode = TestCode.Error,
) : DiagnosticKind

fun diagnostic(
    start: Int,
    end: Int,
    message: String = "boom",
) = Diagnostic(SourceSpan(start, end), TestKind(message))
