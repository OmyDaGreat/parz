package xyz.malefic.parz.core

/**
 * A functional interface that represents a sink for reporting diagnostics of type [E].
 */
fun interface Sink<in E> {
    fun report(e: E)
}

/**
 * A data class that represents a result of a computation along with any diagnostics that were reported during the computation.
 */
data class Checked<out R, out E>(
    val value: R,
    val diagnostics: List<E>,
)

/**
 * Returns true if there are no error diagnostics.
 */
val Checked<*, Located<*, DiagnosticKind>>.ok get() = diagnostics.none { it.kind.code.severity == Severity.ERROR }

/**
 * A type alias for a checked result with no return value.
 */
typealias Errors<E> = Checked<Unit, E>

/**
 * Collects diagnostics reported to the sink during the execution of the given block and returns them along with the result of the block.
 */
fun <R, E> collecting(block: context(Sink<E>) () -> R): Checked<R, E> {
    val diagnostics = mutableListOf<E>()
    val result = block { diagnostics += it }
    return Checked(result, diagnostics)
}

/**
 * Quick access to the current sink in a context where it is available.
 */
context(sink: Sink<T>)
fun <T> sink() = sink
