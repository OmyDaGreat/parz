package xyz.malefic.parz.tooling.cli

import xyz.malefic.parz.core.render
import xyz.malefic.parz.idl.encoding.ParzFile
import xyz.malefic.parz.idl.encoding.decodeLenient
import xyz.malefic.parz.idl.encoding.encode
import xyz.malefic.parz.idl.encoding.format
import xyz.malefic.parz.idl.encoding.sameUpToLayout
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.model.Type
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

class Directive(
    val name: String,
    val usage: String,
    val help: String,
    val action: Session.(args: List<String>) -> Unit,
)

val directives: Map<String, Directive> =
    listOf(
        Directive("help", "#help", "Show this list") {
            directives.values.forEach { println("  ${it.usage.padEnd(16)} ${it.help}") }
        },
        Directive("list", "#list", "List declarations in the session") {
            decls.keys.forEach { println("  $it") }
        },
        Directive("show", "#show <name>", "Show the value of a declaration") { args ->
            val name = args.singleOrNull() ?: return@Directive println("usage: #show <name>")
            decls[name]?.let { println(it.syntax.pretty) } ?: println("no declaration named `$name`")
        },
        Directive("reset", "#reset", "Clear the session") { decls.clear() },
        Directive("debug", "#debug", "Toggle debug output") {
            debug = !debug
            println("debug ${if (debug) "on" else "off"}")
        },
        Directive("load", "#load <file>", "Run a file as an entry") { args ->
            val path = Path(args.singleOrNull() ?: return@Directive println("usage: #load <file>"))
            if (path.exists()) run(path.readText()) else println("file not found: `$path`")
        },
        Directive("check", "#check <file> [Root]", "Check a value file against the session") { args ->
            val text =
                Path(args.firstOrNull() ?: return@Directive println("usage: #check <file> [Root]")).let {
                    if (it.exists()) it.readText() else return@Directive println("file not found: `$it`")
                }
            val schema = Schema(decls.values.map { it.decl })
            val expectedRoot = args.getOrNull(1)?.let(Type::Ref)
            (val file = value, val diags = diagnostics) = ParzFile.decodeLenient(text, schema, expected = expectedRoot)
            diags.sortedWith(compareBy(nullsLast()) { it.at?.start }).map { it.render(text) }.let { rendered ->
                if (rendered.isNotEmpty()) {
                    println(rendered.joinToString("\n\n"))
                } else {
                    val (id, root, value) = file!!
                    val canonical = ParzFile.encode(value, root, schema, id)
                    val note =
                        when {
                            text == canonical -> "canonical"
                            ParzFile.sameUpToLayout(text, canonical) -> "canonical up to layout"
                            else -> "not canonical"
                        }
                    println("ok ($note): ${root.name} in schema $id\n${ParzFile.format(value, root, schema, id)}")
                }
            }
        },
        Directive("quit", "#quit", "Exit") { running = false },
    ).associateBy { it.name }

fun Session.directive(line: String) {
    val words =
        line
            .trim()
            .removePrefix("#")
            .removeSuffix(";;")
            .split("\\s+".toRegex())
    val d = directives[words.first()] ?: return println("unknown directive `#${words.first()}`; try `#help`")
    d.action(this, words.drop(1))
}
