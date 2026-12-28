package xyz.malefic.parz.tooling.cli

import xyz.malefic.parz.idl.model.Value
import xyz.malefic.parz.ir.get
import xyz.malefic.parz.ir.index
import xyz.malefic.parz.ir.items
import xyz.malefic.parz.ir.orNull
import xyz.malefic.parz.ir.tag
import xyz.malefic.parz.ir.text
import xyz.malefic.parz.ir.toType

/**
 * Prints a decoded IR `Module` as readable ANF text, with names in place of ids and each type where its local or var is bound.
 *
 * The text is for people only: it has no spec and is never parsed back.
 */
class IrPrinter(
    private val module: Value,
) {
    private val lines = mutableListOf<String>()
    private var depth = 0

    private val vars = module["vars"].items
    private val varNames = names(vars)
    private val procNames = names(module["procs"].items)

    private var locals = emptyList<Value>()
    private var localNames = emptyList<String>()
    private var blockNames = emptyList<String>()

    fun print(): String {
        module["statics"].items.forEach(::static)
        module["procs"].items.forEachIndexed { i, p ->
            if (lines.isNotEmpty()) blank()
            proc(procNames[i], p)
        }
        return lines.joinToString("") { "$it\n" }
    }

    private fun proc(
        name: String,
        p: Value,
    ) {
        locals = p["locals"].items
        localNames = names(locals)
        blockNames = names(p["blocks"].items)

        line("proc $name(${p["params"].items.joinToString { param(it) }}) -> ${p["returns"].toType().pretty}")
        indented {
            p["parent"].orNull()?.let { line("in ${nameOf(procNames, it)}") }
            p["statics"].items.forEach(::static)
            p["frame"].items.forEach { line("frame ${varDecl(it)}") }

            val blocks = p["blocks"].items
            val entry = p["entry"].index
            val order = if (entry in blocks.indices) listOf(entry) + blocks.indices.filter { it != entry } else blocks.indices.toList()
            for (i in order) {
                blank()
                val kind = if (i == entry) "entry" else "block"
                line("$kind ${blockNames[i]}(${blocks[i]["params"].items.joinToString { localDecl(it) }}):")
                indented { expr(blocks[i]["body"]) }
            }
        }
    }

    private fun static(s: Value) = line("static ${varDecl(s["var"])} = ${literal(s["init"])}")

    private fun param(p: Value): String =
        when (p.tag) {
            "value" -> localDecl(p["local"])
            "place" -> "place ${varDecl(p["var"])}"
            else -> error("unknown Param `${p.tag}`")
        }

    private fun expr(start: Value) {
        // A chain of lets is a loop, not recursion, so long procedures don't nest deeply.
        var e = start
        while (e.tag == "let") {
            val bind = e["bind"].orNull()
            line(if (bind == null) op(e["value"]) else "let ${localDecl(bind)} = ${op(e["value"])}")
            e = e["body"]
        }
        when (e.tag) {
            "if" -> {
                line("if ${atom(e["cond"])}")
                indented { expr(e["then"]) }
                line("else")
                indented { expr(e["else"]) }
            }

            "jump" -> {
                line("jump ${nameOf(blockNames, e["to"])}(${e["args"].items.joinToString { atom(it) }})")
            }

            "return" -> {
                line("return ${atom(e["value"])}")
            }

            else -> {
                error("unknown Expr `${e.tag}`")
            }
        }
    }

    private fun op(o: Value): String =
        when (o.tag) {
            "load" -> "load ${place(o["from"])}"
            "assign" -> "${place(o["to"])} := ${atom(o["value"])}"
            "arith", "compare" -> "${atom(o["lhs"])} ${symbol(o["op"].tag)} ${atom(o["rhs"])}"
            "neg" -> "-${atom(o["arg"])}"
            "not" -> "not ${atom(o["arg"])}"
            "remainder" -> "${o["op"].tag} ${atom(o["lhs"])} ${atom(o["rhs"])} ${zero(o["zero"])}"
            "div" -> "div ${atom(o["lhs"])} ${atom(o["rhs"])} to ${o["to"].toType().pretty} ${policy(o["policy"])} ${zero(o["zero"])}"
            "convert" -> "convert ${atom(o["from"])} to ${o["to"].toType().pretty} ${policy(o["policy"])}"
            "call" -> "call ${nameOf(procNames, o["target"])}(${o["args"].items.joinToString { arg(it) }})"
            else -> error("unknown Op `${o.tag}`")
        }

    private fun symbol(op: String) =
        when (op) {
            "add" -> "+"
            "sub" -> "-"
            "mul" -> "*"
            "eq" -> "=="
            "ne" -> "!="
            "lt" -> "<"
            "le" -> "<="
            "gt" -> ">"
            "ge" -> ">="
            else -> error("unknown operator `$op`")
        }

    private fun policy(p: Value) = "[rounding ${p["rounding"].tag}, overflow ${handled(p["overflow"])}]"

    private fun zero(z: Value) = "[zero ${handled(z)}]"

    /** A policy member, with a `handler` shown as the block it jumps to. */
    private fun handled(v: Value) = if (v.tag == "handler") "→ ${nameOf(blockNames, v["to"])}" else v.tag

    private fun arg(a: Value): String =
        when (a.tag) {
            "value" -> atom(a["value"])
            "place" -> "place ${place(a["target"])}"
            else -> error("unknown Arg `${a.tag}`")
        }

    private fun atom(a: Value): String =
        when (a.tag) {
            "literal" -> literal(a["value"])
            "local" -> nameOf(localNames, a["at"])
            else -> error("unknown Atom `${a.tag}`")
        }

    private fun place(p: Value): String =
        when (p.tag) {
            "var" -> nameOf(varNames, p["target"])
            else -> error("unknown Place `${p.tag}`")
        }

    private fun literal(l: Value): String =
        when (l.tag) {
            "unit" -> "()"
            "number" -> l["text"].text
            "string", "bytes", "bool" -> l["value"].pretty
            else -> error("unknown Literal `${l.tag}`")
        }

    private fun localDecl(id: Value): String {
        val ty = locals.getOrNull(id.index)?.let { it["ty"].toType().pretty } ?: "?"
        return "${nameOf(localNames, id)}: $ty"
    }

    private fun varDecl(id: Value): String {
        val v = vars.getOrNull(id.index) ?: return "${nameOf(varNames, id)}: ?"
        val layout =
            listOfNotNull(
                v["parent"].orNull()?.let { " in ${nameOf(varNames, it)}" },
                v["overlays"].orNull()?.let { " overlays ${nameOf(varNames, it)}" },
            ).joinToString("")
        return "${nameOf(varNames, id)}: ${v["ty"].toType().pretty}$layout"
    }

    private fun line(s: String) {
        lines += "  ".repeat(depth) + s
    }

    private fun blank() {
        lines += ""
    }

    private inline fun indented(body: () -> Unit) {
        depth++
        body()
        depth--
    }
}

/**
 * Names for a table's entries, by index. A name that is empty or shared gets its index (`a#3`), so the text never hides which entry
 * an id points at.
 */
private fun names(entries: List<Value>): List<String> {
    val raw = entries.map { it["name"].text }
    val counts = raw.groupingBy { it }.eachCount()
    return raw.mapIndexed { i, n -> if (n.isEmpty() || counts.getValue(n) > 1) "$n#$i" else n }
}

/** The name an id points at, or `?n` for an id past the end of its table. */
private fun nameOf(
    names: List<String>,
    id: Value,
) = id.index.let { i -> names.getOrElse(i) { "?$i" } }

/**
 * [module] (a decoded IR `Module`) as readable text.
 */
fun showIr(module: Value): String = IrPrinter(module).print()
