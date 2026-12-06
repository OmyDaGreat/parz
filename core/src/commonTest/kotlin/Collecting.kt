package xyz.malefic.parz.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Collecting {
    @Test
    fun keepsValueAndDiagnosticsInOrder() {
        (val value, val diagnostics) =
            collecting<Int, String> {
                contextOf<Sink<String>>().report("first")
                contextOf<Sink<String>>().report("second")
                42
            }
        assertEquals(42, value)
        assertEquals(listOf("first", "second"), diagnostics)
    }

    @Test
    fun okWithoutDiagnostics() = assertTrue(collecting<Unit, AnyDiagnostic> { }.ok)

    @Test
    fun okWithOnlyWarnings() = assertTrue(collecting { sink().report(Diagnostic(null, TestKind(code = TestCode.Warning))) }.ok)

    @Test
    fun notOkWithAnError() =
        assertFalse(
            collecting {
                sink().report(Diagnostic(null, TestKind(code = TestCode.Warning)))
                sink().report(Diagnostic(null, TestKind()))
            }.ok,
        )

    @Test
    fun errorsIsCheckedUnit() {
        (val value, val diagnostics) = collecting<Unit, String> { contextOf<Sink<String>>().report("problem") }
        assertEquals(Unit, value)
        assertEquals(listOf("problem"), diagnostics)
    }

    @Test
    fun sinkReturnsTheContextSink() {
        val result = collecting { sink().report(Diagnostic(null, TestKind())) }
        assertEquals(listOf(Diagnostic(null, TestKind())), result.diagnostics)
    }

    @Test
    fun severityComesFromTheCode() {
        assertEquals(Severity.ERROR, TestKind().severity)
        assertEquals(Severity.WARNING, TestKind(code = TestCode.Warning).severity)
    }
}
