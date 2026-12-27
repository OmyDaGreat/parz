package xyz.malefic.parz.tooling.cli

import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DirectiveTest {
    private val session = Session()

    @Test
    fun helpListsEveryDirective() {
        val out = session.directiveOutput("#help")
        directives.values.forEach { assertContains(out, it.usage) }
    }

    @Test
    fun list() {
        session.output("record A { x: bool }\ntype B = A")
        assertEquals("  A\n  B\n", session.directiveOutput("#list"))
    }

    @Test
    fun show() {
        session.output("record A { x: bool }")
        assertEquals("record A {\n  x: bool,\n}\n", session.directiveOutput("#show A"))
        assertEquals("no declaration named `Z`\n", session.directiveOutput("#show Z"))
        assertEquals("usage: #show <name>\n", session.directiveOutput("#show"))
        assertEquals("usage: #show <name>\n", session.directiveOutput("#show A B"))
    }

    @Test
    fun trailingTerminatorIgnored() {
        session.output("record A { x: bool }")
        assertEquals("record A {\n  x: bool,\n}\n", session.directiveOutput("#show A;;"))
    }

    @Test
    fun reset() {
        session.output("record A { x: bool }")
        session.directiveOutput("#reset")
        assertTrue(session.decls.isEmpty())
    }

    @Test
    fun debugToggles() {
        assertEquals("debug on\n", session.directiveOutput("#debug"))
        assertTrue(session.debug)
        assertEquals("debug off\n", session.directiveOutput("#debug"))
        assertFalse(session.debug)
    }

    @Test
    fun load() {
        val file = createTempFile(suffix = ".parz")
        try {
            file.writeText("record A { x: bool }")
            session.directiveOutput("#load $file")
            assertEquals(listOf("A"), session.decls.keys.toList())
        } finally {
            file.deleteIfExists()
        }
    }

    private fun check(text: String): String {
        session.output("record Line { amount: decimal(9, 2), note: option<string> }")
        val file = createTempFile(suffix = ".gral")
        try {
            file.writeText(text)
            return session.directiveOutput("#check $file")
        } finally {
            file.deleteIfExists()
        }
    }

    private val header = "(gral 1 (schema shop 1) Line)"

    @Test
    fun checkCanonical() =
        assertEquals(
            "ok (canonical): Line in schema shop 1\n$header\n((amount 12.34) (note none))\n\n",
            check("$header\n((amount 12.34) (note none))\n"),
        )

    @Test
    fun checkCanonicalUpToLayout() =
        assertContains(
            check("$header\n; a comment\n((amount 12.34)\n   (note   none))\n"),
            "ok (canonical up to layout): Line in schema shop 1",
        )

    @Test
    fun checkNotCanonical() {
        val out = check("$header\n((amount 12.3) (note none))\n")
        assertContains(out, "ok (not canonical): Line in schema shop 1")
        assertContains(out, "(amount 12.30)")
    }

    @Test
    fun checkShowsTheFormattedValue() {
        val note = "n".repeat(50)
        val out = check("$header\n((amount 1.00) (note (some \"$note\")))\n")
        assertContains(out, "ok (canonical): Line")
        assertContains(out, "((amount 1.00)\n  (note (some \"$note\")))")
    }

    @Test
    fun checkReportsErrorsInstead() {
        val out = check("$header\n((amount 12.345) (note none))\n")
        assertContains(out, "error[IDL312]:")
        assertFalse("ok (" in out, out)
    }

    @Test
    fun loadMissingFile() = assertContains(session.directiveOutput("#load /no/such/file.parz"), "file not found: `/no/such/file.parz`")

    @Test
    fun loadUsage() = assertEquals("usage: #load <file>\n", session.directiveOutput("#load"))

    @Test
    fun quit() {
        session.directiveOutput("#quit")
        assertFalse(session.running)
    }

    @Test
    fun unknownDirective() = assertEquals("unknown directive `#nope`; try `#help`\n", session.directiveOutput("#nope"))
}
