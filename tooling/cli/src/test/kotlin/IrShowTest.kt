package xyz.malefic.parz.tooling.cli

import kotlin.io.path.Path
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class IrShowTest {
    private val session = Session()

    private fun ir(
        mode: String,
        text: String,
    ): String {
        val file = createTempFile(suffix = ".gral")
        try {
            file.writeText(text)
            return session.directiveOutput("#ir $mode $file")
        } finally {
            file.deleteIfExists()
        }
    }

    private val absSum = Path("../../ir/golden/abs-sum.gral").readText()

    private val ok = "ok (canonical up to layout): Module in schema ir 0\n"

    @Test
    fun showGolden() =
        assertEquals(
            ok +
                "proc abs_sum() -> bool\n" +
                "  static x: decimal(3, 0) = 0\n" +
                "  static y: decimal(3, 0) = 0\n" +
                "  static total: decimal(5, 2) = 0.00\n" +
                "\n" +
                "  entry entry():\n" +
                "    let a: decimal(3, 0) = load x\n" +
                "    let b: decimal(3, 0) = load y\n" +
                "    let s: decimal(-1998..1998, 0) = a + b\n" +
                "    let c: bool = s >= 0\n" +
                "    if c\n" +
                "      jump join(s)\n" +
                "    else\n" +
                "      let n: decimal(-1998..1998, 0) = -s\n" +
                "      jump join(n)\n" +
                "\n" +
                "  block join(v: decimal(-1998..1998, 0)):\n" +
                "    let w: decimal(5, 2) = convert v to decimal(5, 2) [rounding prohibited, overflow → overflow]\n" +
                "    total := w\n" +
                "    return true\n" +
                "\n" +
                "  block overflow():\n" +
                "    return false\n",
            ir("show", absSum),
        )

    @Test
    fun showCallsPlacesFramesAndDuplicateNames() =
        assertEquals(
            ok +
                "static g: bool = true\n" +
                "\n" +
                "proc main() -> unit\n" +
                "  frame t: decimal(0..9, 0)\n" +
                "\n" +
                "  entry start():\n" +
                "    call bump(place t)\n" +
                "    return ()\n" +
                "\n" +
                "proc bump(place p: decimal(0..9, 0)) -> unit\n" +
                "  in main\n" +
                "\n" +
                "  entry b():\n" +
                "    let a#0: bool = load g\n" +
                "    let a#1: bool = not a#0\n" +
                "    return ()\n",
            ir("show", calls),
        )

    @Test
    fun checkPrintsOnlyTheOkLine() = assertEquals(ok, ir("check", absSum))

    @Test
    fun brokenFileShowsDiagnosticsAndNoProgram() {
        val out = ir("show", absSum.replace("    (returns bool)\n", ""))
        assertContains(out, "IDL212")
        assertFalse(out.contains("proc abs_sum"))
    }

    @Test
    fun usage() {
        val usage = "usage: #ir check|show <file>\n"
        assertEquals(usage, session.directiveOutput("#ir"))
        assertEquals(usage, session.directiveOutput("#ir show"))
        assertEquals(usage, session.directiveOutput("#ir sho x.gral"))
        assertEquals(usage, session.directiveOutput("#ir show a.gral b.gral"))
    }

    @Test
    fun missingFile() = assertEquals("file not found: `nope.gral`\n", session.directiveOutput("#ir show nope.gral"))

    private val calls =
        "(gral 1 (schema ir 0) Module)\n" +
            "((vars\n" +
            "  (((name \"g\") (ty bool) (parent none) (overlays none))\n" +
            "   ((name \"p\") (ty (decimal (min (some 0)) (max (some 9)) (scale 0))) (parent none) (overlays none))\n" +
            "   ((name \"t\") (ty (decimal (min (some 0)) (max (some 9)) (scale 0))) (parent none) (overlays none))))\n" +
            " (statics (((var 0) (init (bool (value true))))))\n" +
            " (procs\n" +
            "  (((name \"main\") (params ()) (returns unit) (parent none) (statics ()) (frame (2)) (locals ())\n" +
            "    (blocks\n" +
            "     (((name \"start\") (params ())\n" +
            "       (body\n" +
            "        (let (bind none) (value (call (target 1) (args ((place (target (var (target 2))))))))\n" +
            "         (body (return (value (literal (value unit))))))))))\n" +
            "    (entry 0))\n" +
            "   ((name \"bump\") (params ((place (var 1)))) (returns unit) (parent (some 0)) (statics ()) (frame ())\n" +
            "    (locals (((name \"a\") (ty bool)) ((name \"a\") (ty bool))))\n" +
            "    (blocks\n" +
            "     (((name \"b\") (params ())\n" +
            "       (body\n" +
            "        (let (bind (some 0)) (value (load (from (var (target 0)))))\n" +
            "         (body\n" +
            "          (let (bind (some 1)) (value (not (arg (local (at 0)))))\n" +
            "           (body (return (value (literal (value unit))))))))))))\n" +
            "    (entry 0)))))\n"
}
