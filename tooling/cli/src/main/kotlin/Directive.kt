package xyz.malefic.parz.tooling.cli

import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.idl.encoding.DecodedFile
import xyz.malefic.parz.idl.encoding.GralFile
import xyz.malefic.parz.idl.encoding.SchemaId
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.ir.irSchema
import xyz.malefic.parz.ir.irSchemaId
import xyz.malefic.parz.ir.irSchemaRoot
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
            val path = args.singleOrNull() ?: return@Directive println("usage: #load <file>")
            run(readOrComplain(path) ?: return@Directive)
        },
        Directive("check", "#check <file> [Root]", "Check a value file against the session") { args ->
            val path = args.firstOrNull() ?: return@Directive println("usage: #check <file> [Root]")
            val text = readOrComplain(path) ?: return@Directive
            val schema = Schema(decls.values.map { it.decl })
            val expectedRoot = args.getOrNull(1)?.let(Type::Ref)
            val (sId = id, root, value) = report(text, schema, null, expectedRoot) ?: return@Directive
            println(GralFile.format(value, root, schema, sId))
        },
        Directive("ir", "#ir check|show <file>", "Check an IR file, or show it as readable text") { args ->
            if (args.size != 2 || args[0] !in setOf("check", "show")) return@Directive println("usage: #ir check|show <file>")
            val [mode, path] = args
            val text = readOrComplain(path) ?: return@Directive
            val file = report(text, irSchema, irSchemaId, irSchemaRoot) ?: return@Directive
            if (mode == "show") print(showIr(file.value))
        },
        Directive("quit", "#quit", "Exit") { running = false },
    ).associateBy { it.name }

/**
 * Decodes [text] against [schema] and prints its diagnostics, or a one-line `ok` saying whether it is canonical.
 * Returns the decoded file only when there are no diagnostics.
 */
private fun report(
    text: String,
    schema: Schema,
    id: SchemaId?,
    expected: Type.Ref?,
): DecodedFile? {
    val [file, diagnostics] = GralFile.decodeLenient(text, schema, id, expected)
    val rendered = diagnostics.renderAll(text)
    if (rendered.isNotEmpty() || file == null) {
        println(rendered.joinToString("\n\n"))
        return null
    }
    val canonical = GralFile.encode(file.value, file.root, schema, file.id)
    val note =
        when {
            text == canonical -> "canonical"
            GralFile.sameUpToLayout(text, canonical) -> "canonical up to layout"
            else -> "not canonical"
        }
    println("ok ($note): ${file.root.name} in schema ${file.id}")
    return file
}

/**
 * The text of the file at [path], or null after saying it wasn't found.
 */
private fun readOrComplain(path: String): String? {
    val file = Path(path)
    if (file.exists()) return file.readText()
    println("file not found: `$file`")
    return null
}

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
